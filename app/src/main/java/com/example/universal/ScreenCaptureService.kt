package com.example.universal

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream

class ScreenCaptureService : Service() {

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "ScreenCaptureChannel"
        private const val NOTIFICATION_ID = 999

        /** The screen as it is now, encoded when asked for. Null while nothing is being recorded. */
        val lastCapturedPng: ByteArray?
            get() = instance?.encodeNewestFrame()

        val isReady: Boolean
            get() = instance?.newestFrame != null

        @Volatile
        var instance: ScreenCaptureService? = null
            private set
    }

    private var mediaProjection: MediaProjection? = null
    private var imageReader: ImageReader? = null
    private val frameLock = Any()

    @Volatile
    private var newestFrame: Image? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Preparing screen capture..."))
        Log.i(TAG, "Service created and in foreground.")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data = intent?.getParcelableExtra<Intent>("data")

        if (resultCode == Activity.RESULT_OK && data != null) {
            val pm = getSystemService(MediaProjectionManager::class.java)
            mediaProjection = pm?.getMediaProjection(resultCode, data)

            if (mediaProjection != null) {
                Log.i(TAG, "MediaProjection acquired. Starting capture.")
                startCapture()
            } else {
                Log.e(TAG, "MediaProjection is null.")
                stopSelf()
            }
        } else if (mediaProjection == null) {
            Log.e(TAG, "No valid MediaProjection permission.")
            stopSelf()
        } else {
            Log.w(TAG, "Service restarted with no new permission. Continuing existing capture.")
        }

        return START_STICKY
    }

    private fun startCapture() {
        try {
            closeReader()

            // Android can end a recording by itself. Stop then, so that an old picture is never used.
            val projection = mediaProjection
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (mediaProjection === projection) stopSelf()
                }
            }, null)

            // Get actual display metrics from WindowManager
            val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            val displayMetrics = DisplayMetrics()

            // Get the default display from WindowManager
            @Suppress("DEPRECATION")
            val display = windowManager.defaultDisplay
            display.getRealMetrics(displayMetrics)

            val width = displayMetrics.widthPixels
            val height = displayMetrics.heightPixels
            val density = displayMetrics.densityDpi

            Log.i(TAG, "Display metrics: ${width}x${height} @ ${density}dpi")

            // Create ImageReader: one frame to keep, two for acquireLatestImage to work with
            imageReader = ImageReader.newInstance(
                width,
                height,
                PixelFormat.RGBA_8888,
                3
            )

            // Create VirtualDisplay
            val virtualDisplay = mediaProjection?.createVirtualDisplay(
                "ScreenCaptureDisplay",
                width,
                height,
                density,
                0,
                imageReader?.surface,
                null,
                null
            )

            if (virtualDisplay == null) {
                Log.e(TAG, "Failed to create VirtualDisplay.")
                stopSelf()
                return
            }

            // Android sends a frame only when the screen changes, so always hold on to the newest one.
            imageReader?.setOnImageAvailableListener({ reader ->
                try {
                    synchronized(frameLock) {
                        reader.acquireLatestImage()?.let { frame ->
                            newestFrame?.close()
                            newestFrame = frame
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error receiving a frame", e)
                }
            }, null)

            // Update notification
            val notification = buildNotification("PhoneClaw can see the screen")
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, notification)

        } catch (e: Exception) {
            Log.e(TAG, "Error starting capture", e)
            stopSelf()
        }
    }

    private fun encodeNewestFrame(): ByteArray? = try {
        val bitmap = synchronized(frameLock) {
            val frame = newestFrame ?: return null
            val plane = frame.planes[0]
            // Rows can be padded: copy at the padded width, then crop to the real one.
            val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, frame.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer.apply { rewind() })
            if (padded.width == frame.width) padded else Bitmap.createBitmap(padded, 0, 0, frame.width, frame.height)
        }
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    } catch (e: Exception) {
        Log.e(TAG, "Error encoding the screen", e)
        null
    }

    /** Closing the reader also closes the frames it handed out. */
    private fun closeReader() = synchronized(frameLock) {
        newestFrame = null
        imageReader?.close()
        imageReader = null
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "Service destroying...")

        instance = null
        closeReader()

        mediaProjection?.stop()
        mediaProjection = null

        Log.i(TAG, "Service destroyed.")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(contentText: String): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Screen Capture Active")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen Capture Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing screen capture notification"
                setShowBadge(false)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }
}