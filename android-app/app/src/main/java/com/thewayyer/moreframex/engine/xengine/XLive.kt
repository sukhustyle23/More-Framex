package com.thewayyer.moreframex.engine.xengine

import android.graphics.Bitmap
import com.thewayyer.moreframex.domain.FilterParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class XLiveTelemetry(
    val running: Boolean = false,
    val paused: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val capturedFps: Double = 0.0,
    val processedPreviewFps: Double = 0.0,
    val latencyMs: Double = 0.0,
    val droppedFrames: Long = 0L,
    val framesProcessed: Long = 0L,
    val memoryUsedMb: Long = 0L,
    val thermalLabel: String = "Nominal",
    val enhanceEnabled: Boolean = true,
    val liveMultiplier: Int = 1,
    val gamingRefineEnabled: Boolean = false,
    val interpolateExperimentEnabled: Boolean = false,
    val lastTimestampNs: Long = 0L,
    val previewBitmap: Bitmap? = null,
    val lastError: String? = null
)

/**
 * X-Live: Shared state and bounded frame-processing logic for MediaProjection capture.
 *
 * Supports 1x (Off), 2x, 3x, and 4x live intermediate preview synthesis plus a Gaming Refine
 * filter chain (contrast, vibrance, sharpness, edge clarity).
 *
 * Clearly distinguishes:
 * - Captured screen FPS (from VirtualDisplay / ImageReader)
 * - Processed preview FPS (after X-Enhance / optional 2x-4x preview synthesis)
 * - External game internal FPS (Unavailable — forbidden by Android OS)
 */
object XLive {

    private val _telemetry = MutableStateFlow(XLiveTelemetry())
    val telemetry: StateFlow<XLiveTelemetry> = _telemetry.asStateFlow()

    @Volatile
    var enhanceEnabled: Boolean = true

    @Volatile
    var liveMultiplier: Int = 1 // 1 = Off, 2 = 2x, 3 = 3x, 4 = 4x

    @Volatile
    var gamingRefineEnabled: Boolean = false

    @Volatile
    var interpolateExperimentEnabled: Boolean = false

    @Volatile
    var liveFilters: FilterParams = FilterParams(contrast = 8, sharpness = 20, saturation = 6)

    fun effectiveLiveFilters(): FilterParams = if (gamingRefineEnabled) {
        liveFilters.copy(
            contrast = (liveFilters.contrast + 10).coerceIn(-50, 50),
            vibrance = (liveFilters.vibrance + 20).coerceIn(-50, 50),
            sharpness = (liveFilters.sharpness + 18).coerceIn(0, 100),
            edgeEnhance = (liveFilters.edgeEnhance + 22).coerceIn(0, 100),
            shadows = (liveFilters.shadows + 10).coerceIn(-50, 50)
        )
    } else {
        liveFilters
    }

    fun update(transform: (XLiveTelemetry) -> XLiveTelemetry) {
        _telemetry.value = transform(_telemetry.value)
    }

    fun reset(error: String? = null) {
        _telemetry.value = XLiveTelemetry(
            enhanceEnabled = enhanceEnabled,
            liveMultiplier = liveMultiplier,
            gamingRefineEnabled = gamingRefineEnabled,
            interpolateExperimentEnabled = liveMultiplier >= 2 || interpolateExperimentEnabled,
            lastError = error
        )
    }
}
