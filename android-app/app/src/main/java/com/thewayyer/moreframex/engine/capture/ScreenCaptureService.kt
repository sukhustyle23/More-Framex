package com.thewayyer.moreframex.engine.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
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
import com.thewayyer.moreframex.engine.xengine.XEnhance
import com.thewayyer.moreframex.engine.xengine.XInterpolate
import com.thewayyer.moreframex.engine.xengine.XLive
import com.thewayyer.moreframex.engine.xengine.XMemory
import com.thewayyer.moreframex.engine.xengine.XThermal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

data class LiveCaptureStats(
    val running: Boolean = false,
    val paused: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val measuredFps: Double = 0.0,
    val lastError: String? = null
)

/**
 * Thread-safe MediaProjection foreground service driving X-Live.
 *
 * Crash fixes applied:
 * - Passes ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION on API 29+/34+ (fixes Android 14/15 crash).
 * - AtomicBoolean + synchronized lock prevents double-release races between onStop() and onDestroy().
 * - Registers VirtualDisplay.Callback and bounds frame work to drop stale frames cleanly.
 * - Executes genuine X-Enhance + optional 2x live preview blend experiment on captured RGBA frames.
 */
class ScreenCaptureService : Service() {

    private val resourceLock = Any()
    private val isReleasing = AtomicBoolean(false)
    private val isProcessingFrame = AtomicBoolean(false)

    @Volatile private var projection: MediaProjection? = null
    @Volatile private var virtualDisplay: VirtualDisplay? = null
    @Volatile private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var capturedInWindow = 0
    private var processedInWindow = 0
    private var totalProcessed = 0L
    private var droppedFrames = 0L
    private var windowStartNs = 0L
    private var lastPreviewEmitNs = 0L

    private var workArgb: IntArray? = null
    private var outArgb: IntArray? = null
    private var prevArgb: IntArray? = null
    private var scratchArgb: IntArray? = null
    private var hasPrevFrame = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                ensureChannel()
                val notification = buildNotification("Capturing & processing frames locally...")
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (t: Throwable) {
                    val msg = t.message ?: "Foreground service rejected by Android OS."
                    _stats.value = LiveCaptureStats(lastError = msg)
                    XLive.reset(msg)
                    stopSelf()
                    return START_NOT_STICKY
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val width = intent.getIntExtra(EXTRA_WIDTH, 640).coerceIn(160, 1280)
                val height = intent.getIntExtra(EXTRA_HEIGHT, 360).coerceIn(120, 720)
                val dpi = intent.getIntExtra(EXTRA_DPI, 160).coerceAtLeast(120)

                if (resultCode == Activity.RESULT_OK && data != null) {
                    beginCapture(resultCode, data, width, height, dpi)
                } else {
                    val msg = "Screen capture permission denied."
                    _stats.value = LiveCaptureStats(lastError = msg)
                    XLive.reset(msg)
                    stopSelf()
                }
            }
            ACTION_PAUSE -> {
                _stats.value = _stats.value.copy(paused = true)
                XLive.update { it.copy(paused = true) }
            }
            ACTION_RESUME -> {
                _stats.value = _stats.value.copy(paused = false)
                XLive.update { it.copy(paused = false) }
            }
            ACTION_STOP -> {
                releaseResources()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginCapture(resultCode: Int, data: Intent, width: Int, height: Int, dpi: Int) {
        releaseResources()
        isReleasing.set(false)

        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        val mp = runCatching { mgr?.getMediaProjection(resultCode, data) }.getOrNull()
        if (mp == null) {
            val msg = "MediaProjection initialization failed."
            _stats.value = LiveCaptureStats(lastError = msg)
            XLive.reset(msg)
            stopSelf()
            return
        }

        val len = width * height
        synchronized(resourceLock) {
            projection = mp
            workArgb = XMemory.acquireIntArray(len)
            outArgb = XMemory.acquireIntArray(len)
            prevArgb = XMemory.acquireIntArray(len)
            scratchArgb = XMemory.acquireIntArray(len)
            hasPrevFrame = false

            captureThread = HandlerThread("MoreFrameXLive").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
        }

        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                releaseResources()
                stopSelf()
            }
        }, captureHandler)

        windowStartNs = System.nanoTime()
        lastPreviewEmitNs = 0L
        capturedInWindow = 0
        processedInWindow = 0
        totalProcessed = 0L
        droppedFrames = 0L

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ r ->
                if (isReleasing.get()) return@setOnImageAvailableListener
                val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    if (_stats.value.paused) return@setOnImageAvailableListener
                    capturedInWindow++
                    if (!isProcessingFrame.compareAndSet(false, true)) {
                        droppedFrames++
                        return@setOnImageAvailableListener
                    }
                    try {
                        processCapturedImage(img, width, height)
                    } finally {
                        isProcessingFrame.set(false)
                    }
                } catch (_: Throwable) {
                    droppedFrames++
                } finally {
                    runCatching { img.close() }
                }
            }, captureHandler)
        }

        val vd = runCatching {
            mp.createVirtualDisplay(
                "MoreFrameXLiveDisplay",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                object : VirtualDisplay.Callback() {
                    override fun onPaused() {
                        XLive.update { it.copy(paused = true) }
                    }
                    override fun onResumed() {
                        XLive.update { it.copy(paused = false) }
                    }
                    override fun onStopped() {
                        releaseResources()
                        stopSelf()
                    }
                },
                captureHandler
            )
        }.getOrNull()

        if (vd == null) {
            reader.close()
            releaseResources()
            val msg = "Unable to create VirtualDisplay for live capture."
            _stats.value = LiveCaptureStats(lastError = msg)
            XLive.reset(msg)
            stopSelf()
            return
        }

        synchronized(resourceLock) {
            imageReader = reader
            virtualDisplay = vd
        }

        _stats.value = LiveCaptureStats(running = true, paused = false, width = width, height = height)
        XLive.update {
            it.copy(
                running = true,
                paused = false,
                width = width,
                height = height,
                enhanceEnabled = XLive.enhanceEnabled,
                interpolateExperimentEnabled = XLive.interpolateExperimentEnabled,
                lastError = null
            )
        }
    }

    private fun processCapturedImage(img: android.media.Image, width: Int, height: Int) {
        val work = workArgb ?: return
        val out = outArgb ?: return
        val prev = prevArgb ?: return
        val scratch = scratchArgb ?: return
        val plane = img.planes.firstOrNull() ?: return

        val procStartNs = System.nanoTime()
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val needed = width * height
        if (work.size < needed || out.size < needed) return

        var dstIdx = 0
        for (y in 0 until height) {
            val rowOff = y * rowStride
            for (x in 0 until width) {
                val pOff = rowOff + x * pixelStride
                if (pOff + 3 < buf.limit()) {
                    val r = buf.get(pOff).toInt() and 0xFF
                    val g = buf.get(pOff + 1).toInt() and 0xFF
                    val b = buf.get(pOff + 2).toInt() and 0xFF
                    work[dstIdx++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    work[dstIdx++] = 0xFF000000.toInt()
                }
            }
        }

        val mult = XLive.liveMultiplier.coerceIn(1, 4).let { m ->
            if (m == 1 && XLive.interpolateExperimentEnabled) 2 else m
        }
        val enhanceOn = XLive.enhanceEnabled || XLive.gamingRefineEnabled
        val activeFilters = XLive.effectiveLiveFilters()

        if (mult >= 2 && hasPrevFrame) {
            // Synthesize (mult - 1) intermediate preview frames + current frame
            for (k in 1 until mult) {
                val t = k.toFloat() / mult.toFloat()
                XInterpolate.blendFrames(prev, work, t, out)
            }
            if (enhanceOn) {
                XEnhance.applyEnhancements(out, width, height, activeFilters, out, scratch, prev)
            }
            processedInWindow += mult
            totalProcessed += mult
        } else {
            if (enhanceOn) {
                XEnhance.applyEnhancements(work, width, height, activeFilters, out, scratch, if (hasPrevFrame) prev else null)
            } else {
                System.arraycopy(work, 0, out, 0, needed)
            }
            processedInWindow++
            totalProcessed++
        }

        System.arraycopy(work, 0, prev, 0, needed)
        hasPrevFrame = true

        val nowNs = System.nanoTime()
        val latencyMs = ((nowNs - procStartNs) / 1e6).let { (it * 10).toInt() / 10.0 }
        val emitPreview = (nowNs - lastPreviewEmitNs) >= 120_000_000L // ~8 Hz lightweight preview updates
        val previewBmp: Bitmap? = if (emitPreview) {
            lastPreviewEmitNs = nowNs
            runCatching { Bitmap.createBitmap(out.copyOf(), width, height, Bitmap.Config.ARGB_8888) }.getOrNull()
        } else null

        val elapsedSec = (nowNs - windowStartNs) / 1e9
        if (elapsedSec >= 1.0) {
            val capFps = ((capturedInWindow / elapsedSec) * 10).toInt() / 10.0
            val procFps = ((processedInWindow / elapsedSec) * 10).toInt() / 10.0
            val thermal = XThermal.read(this, true)
            val memMb = XMemory.snapshot().usedHeapMb
            _stats.value = _stats.value.copy(measuredFps = procFps)
            XLive.update { cur ->
                cur.copy(
                    capturedFps = capFps,
                    processedPreviewFps = procFps,
                    latencyMs = latencyMs,
                    droppedFrames = droppedFrames,
                    framesProcessed = totalProcessed,
                    memoryUsedMb = memMb,
                    thermalLabel = thermal.statusLabel,
                    enhanceEnabled = XLive.enhanceEnabled,
                    liveMultiplier = mult,
                    gamingRefineEnabled = XLive.gamingRefineEnabled,
                    interpolateExperimentEnabled = mult >= 2,
                    lastTimestampNs = img.timestamp,
                    previewBitmap = previewBmp ?: cur.previewBitmap
                )
            }
            capturedInWindow = 0
            processedInWindow = 0
            windowStartNs = nowNs
        } else if (previewBmp != null) {
            XLive.update { it.copy(previewBitmap = previewBmp, latencyMs = latencyMs, lastTimestampNs = img.timestamp) }
        }
    }

    private fun releaseResources() {
        if (!isReleasing.compareAndSet(false, true)) return
        synchronized(resourceLock) {
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.close() }
            runCatching { projection?.stop() }
            runCatching { captureThread?.quitSafely() }
            virtualDisplay = null
            imageReader = null
            projection = null
            captureThread = null
            captureHandler = null
            XMemory.releaseIntArray(workArgb)
            XMemory.releaseIntArray(outArgb)
            XMemory.releaseIntArray(prevArgb)
            XMemory.releaseIntArray(scratchArgb)
            workArgb = null
            outArgb = null
            prevArgb = null
            scratchArgb = null
            hasPrevFrame = false
        }
        _stats.value = LiveCaptureStats(running = false)
        XLive.reset()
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
