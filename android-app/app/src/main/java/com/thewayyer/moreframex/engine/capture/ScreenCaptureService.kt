package com.thewayyer.moreframex.engine.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.thewayyer.moreframex.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveCaptureStats(
    val running: Boolean = false,
    val paused: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val measuredFps: Double = 0.0,
    val lastError: String? = null
)

/**
 * Foreground service implementing Android MediaProjection live screen capture.
 * Releases VirtualDisplay, ImageReader, and MediaProjection cleanly on stop or revocation.
 * Note: Android does NOT allow injecting processed frames into third-party games.
 */
class ScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var framesInWindow = 0
    private var windowStartNs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                ensureChannel()
                startForeground(NOTIFICATION_ID, buildNotification("Capturing frames locally..."))
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val width = intent.getIntExtra(EXTRA_WIDTH, 480).coerceIn(160, 1280)
                val height = intent.getIntExtra(EXTRA_HEIGHT, 270).coerceIn(160, 1280)
                val dpi = intent.getIntExtra(EXTRA_DPI, 160)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    beginCapture(resultCode, data, width, height, dpi)
                } else {
                    _stats.value = LiveCaptureStats(lastError = "Screen capture permission denied.")
                    stopSelf()
                }
            }
            ACTION_PAUSE -> {
                _stats.value = _stats.value.copy(paused = true)
            }
            ACTION_RESUME -> {
                _stats.value = _stats.value.copy(paused = false)
            }
            ACTION_STOP -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginCapture(resultCode: Int, data: Intent, width: Int, height: Int, dpi: Int) {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mgr.getMediaProjection(resultCode, data)
        if (mp == null) {
            _stats.value = LiveCaptureStats(lastError = "MediaProjection initialization failed.")
            stopSelf()
            return
        }
        projection = mp

        captureThread = HandlerThread("MoreFrameXCapture").apply { start() }
        captureHandler = Handler(captureThread!!.looper)

        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                releaseResources()
                stopSelf()
            }
        }, captureHandler)

        windowStartNs = System.nanoTime()
        framesInWindow = 0

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    if (!_stats.value.paused) {
                        framesInWindow++
                        val now = System.nanoTime()
                        val elapsedSec = (now - windowStartNs) / 1e9
                        if (elapsedSec >= 1.0) {
                            val fps = ((framesInWindow / elapsedSec) * 10).toInt() / 10.0
                            _stats.value = _stats.value.copy(measuredFps = fps)
                            framesInWindow = 0
                            windowStartNs = now
                        }
                    }
                } finally {
                    img.close()
                }
            }, captureHandler)
        }

        virtualDisplay = mp.createVirtualDisplay(
            "MoreFrameXPreview",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            captureHandler
        )

        _stats.value = LiveCaptureStats(running = true, paused = false, width = width, height = height)
    }

    private fun releaseResources() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        runCatching { captureThread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        projection = null
        captureThread = null
        captureHandler = null
        _stats.value = LiveCaptureStats(running = false)
    }

    override fun onDestroy() {
        releaseResources()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.capture_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.capture_channel_desc)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()

    companion object {
        const val CHANNEL_ID = "moreframex_capture"
        const val NOTIFICATION_ID = 1042
        const val ACTION_START = "com.thewayyer.moreframex.action.START_CAPTURE"
        const val ACTION_PAUSE = "com.thewayyer.moreframex.action.PAUSE_CAPTURE"
        const val ACTION_RESUME = "com.thewayyer.moreframex.action.RESUME_CAPTURE"
        const val ACTION_STOP = "com.thewayyer.moreframex.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_DPI = "dpi"

        private val _stats = MutableStateFlow(LiveCaptureStats())
        val stats: StateFlow<LiveCaptureStats> = _stats.asStateFlow()
    }
}
