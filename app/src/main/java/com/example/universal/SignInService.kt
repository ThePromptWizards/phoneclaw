package com.example.universal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Keeps PhoneClaw awake while someone signs in through the browser.
 *
 * Android freezes an app soon after it leaves the screen, for example while its owner looks up a confirmation
 * email. A frozen app can't receive the browser's approval, so the page would load forever.
 */
class SignInService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, notification())
        } catch (e: RuntimeException) {
            Log.w("SignInService", "Android won't keep PhoneClaw awake: $e")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Signing in", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val back = PendingIntent.getActivity(this, 0, backToPhoneClaw(this), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Waiting for you to sign in")
            .setContentText("PhoneClaw connects once you approve in the browser.")
            .setContentIntent(back)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "sign_in"
        private const val NOTIFICATION_ID = 7302

        /** Best effort: if Android refuses, signing in still works as long as the browser stays open. */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, SignInService::class.java))
            } catch (e: RuntimeException) {
                Log.w("SignInService", "Android won't keep PhoneClaw awake: $e")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SignInService::class.java))
        }

        /** Shows PhoneClaw again and closes whatever was opened on top of it. */
        fun backToPhoneClaw(context: Context): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
