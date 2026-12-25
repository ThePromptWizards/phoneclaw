package com.example.universal

import android.app.NotificationManager
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * What PhoneClaw does to the phone itself. None of it needs AI.
 *
 * Each function returns the sentence to say: what happened, or what is left for the person to do where Android
 * doesn't let an app finish the job. It never claims something that didn't happen.
 */
internal class PhoneActions(private val context: Context) {
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun show(intent: Intent, said: String, otherwise: String): String = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        said
    } catch (e: Exception) {
        Log.w("PhoneActions", "${intent.action} failed: $e")
        otherwise
    }

    fun timer(seconds: Int): String {
        val length = seconds.coerceIn(1, 86_400)
        val parts = listOf(length / 3600 to "hour", length % 3600 / 60 to "minute", length % 60 to "second")
            .filter { it.first > 0 }.joinToString(" ") { (n, unit) -> if (n == 1) "1 $unit" else "$n ${unit}s" }
        return show(
            Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, length).putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "Timer set for $parts", "I can't set a timer, because this phone has no clock app that takes them"
        )
    }

    fun alarm(hour: Int, minute: Int, label: String): String {
        val time = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }.time
        return show(
            Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true).apply { if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label) },
            "Alarm set for ${DateFormat.getTimeFormat(context).format(time)}",
            "I can't set an alarm, because this phone has no clock app that takes them"
        )
    }

    fun flashlight(on: Boolean): String {
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val withLight = cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "This phone has no flashlight"
            cameras.setTorchMode(withLight, on)
            if (on) "Flashlight on" else "Flashlight off"
        } catch (e: Exception) {
            Log.w("PhoneActions", "Flashlight failed: $e")
            "I can't use the flashlight right now. Another app may be using the camera"
        }
    }

    fun home(): String = show(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "", "I can't get to the home screen")

    fun camera(): String = show(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "The camera is open", "I can't find a camera app")

    fun call(number: String): String = show(
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), "Tap the green button to call $number", "I can't find a phone app"
    )

    fun text(number: String, message: String): String = show(
        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", message),
        "Your message is ready. Tap send", "I can't find a messaging app"
    )

    fun wifi(on: Boolean): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val done = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).setWifiEnabled(on)
            if (done) return if (on) "Wi-Fi is on" else "Wi-Fi is off"
        }
        val page = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        return show(Intent(page), yourTurn("Wi-Fi", on), "I can't open the Wi-Fi settings")
    }

    fun bluetooth(on: Boolean): String =
        show(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), yourTurn("Bluetooth", on), "I can't open the Bluetooth settings")

    fun airplaneMode(on: Boolean): String =
        show(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), yourTurn("airplane mode", on), "I can't open the airplane mode settings")

    fun location(on: Boolean): String =
        show(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), yourTurn("location", on), "I can't open the location settings")

    private fun yourTurn(what: String, on: Boolean) =
        "Android lets only you switch $what. Tap the switch to turn it ${if (on) "on" else "off"}"

    fun brightness(percent: Int): String = changeSetting("Brightness set to $percent percent") {
        Settings.System.putInt(it, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(it, Settings.System.SCREEN_BRIGHTNESS, (percent * 255 / 100).coerceIn(1, 255))
    }

    fun autoRotate(on: Boolean): String = changeSetting(if (on) "Auto rotate is on" else "Auto rotate is off") {
        Settings.System.putInt(it, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
    }

    private fun changeSetting(said: String, change: (android.content.ContentResolver) -> Unit): String {
        if (!Settings.System.canWrite(context)) return show(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
            "Switch on Allow for PhoneClaw here, then ask me again", "Android won't let me change that setting"
        )
        change(context.contentResolver)
        return said
    }

    fun doNotDisturb(on: Boolean): String {
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!notifications.isNotificationPolicyAccessGranted) return show(
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            "Switch on PhoneClaw here, then ask me again", "Android won't let me change Do Not Disturb"
        )
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return if (on) "Do Not Disturb is on" else "Do Not Disturb is off"
    }

    fun volumeStep(up: Boolean): String {
        repeat(2) {
            audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI
            )
        }
        val percent = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return "Volume is at ${percent.roundToInt()} percent"
    }

    /** The same as pressing a button on a pair of headphones: it reaches whichever app played last. */
    fun mediaButton(key: Int, said: String): String {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return said
    }

    fun play(song: String, packageName: String?): String {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(packageName)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, song)
        return show(intent, "Asking your music app for $song", "I can't find a music app that plays $song when asked")
    }

    fun directions(place: String): String {
        val to = Uri.encode(place)
        val maps = "Here are directions to $place"
        val said = show(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$to")), maps, "")
        return said.ifEmpty { show(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$to")), "Here is $place on the map", "I can't find a maps app") }
    }

    fun nearby(what: String): String = show(
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(what)}")), "Here is what I found for $what nearby", "I can't find a maps app"
    )

    fun website(address: String): String {
        val page = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(address)) address else "https://$address"
        return show(Intent(Intent.ACTION_VIEW, Uri.parse(page)), "", "I can't open $page")
    }

    fun webSearch(words: String): String =
        website("https://www.google.com/search?q=${Uri.encode(words)}").ifEmpty { "Here is what I found for $words" }

    /** [date] is like 2026-12-31 and [time] like 18:30. Without them the calendar app asks. */
    fun event(title: String, date: String, time: String): String {
        val start = runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$date $time") }.getOrNull()
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, title)
        start?.let { intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it.time) }
        return show(intent, "$title is ready for your calendar. Tap save", "I can't find a calendar app")
    }

    fun time(): String = DateFormat.getTimeFormat(context).format(Calendar.getInstance().time)
    fun date(): String = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Calendar.getInstance().time)

    /** Every icon on the phone, by the name under it. One app can have several, such as Phone and Contacts. */
    fun apps(): Map<String, ComponentName> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .associate { it.loadLabel(context.packageManager).toString() to ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
}
