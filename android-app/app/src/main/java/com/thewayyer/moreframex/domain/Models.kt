package com.thewayyer.moreframex.domain

enum class InterpolationMode(val label: String) {
    MOTION_COMPENSATED("Motion-Compensated Interpolation"),
    FRAME_BLEND("Frame Blending (Fallback)"),
    OFF("Off (Filters Only)")
}

enum class MotionQuality(val label: String, val blockSize: Int, val searchRadius: Int, val coarseStep: Int) {
    FAST("Fast (Low Power)", 32, 6, 2),
    BALANCED("Balanced", 16, 12, 2),
    HIGH("High Precision", 8, 16, 1)
}

enum class OptimizationMode(val label: String, val description: String) {
    AUTO("Automatic", "Selects best available GPU/CPU/Codec automatically."),
    CPU("CPU Mode", "Forces multi-core X-CPU software pipeline."),
    GPU("GPU Mode", "Prefers OpenGL ES 2.0 offscreen shader acceleration."),
    HARDWARE_CODEC("Hardware Codec", "Minimizes CPU overhead using hardware MediaCodec."),
    LOW_MEMORY("Low Memory", "Tight buffer pool & capped resolution for 2–3 GB RAM devices."),
    BATTERY_SAVER("Battery Conscious", "Thermal guard & balanced clock pacing.")
}

enum class VideoCodecOption(val label: String, val mimeType: String) {
    AVC("H.264 (AVC)", "video/avc"),
    HEVC("H.265 (HEVC)", "video/hevc")
}

enum class PresetSupportStatus(val label: String) {
    SUPPORTED("Supported"),
    OFFLINE_SLOW("Offline · Slow"),
    UNSUPPORTED("Unsupported")
}

enum class MetricAvailability {
    MEASURED, LIMITED, UNAVAILABLE
}

enum class XBackend(val label: String) {
    AUTO("Auto (Best Available)"),
    GPU_GLES("X-GPU (OpenGL ES 2.0)"),
    CPU_MULTICORE("X-CPU (Multi-Core)")
}

enum class XEngineStatus(val label: String) {
    IDLE("Idle"),
    PROBING("Analyzing Hardware"),
    PROCESSING("Processing Video"),
    LIVE("Live Capture Processing"),
    PAUSED("Paused"),
    THROTTLED("Thermal Throttled"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    ERROR("Error")
}

enum class QueueItemStatus(val label: String) {
    PENDING("Queued"),
    PROCESSING("Processing"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    FAILED("Failed")
}

data class XModuleInfo(
    val id: String,
    val name: String,
    val role: String,
    val active: Boolean,
    val detail: String
)

data class CrashLogEntry(
    val timestampMs: Long,
    val module: String,
    val message: String
)

/**
 * Full offline picture-quality, color grading, and noise-reduction parameters.
 * Every field maps directly to real pixel math inside XEnhance.kt.
 */
data class FilterParams(
    // Core tonal & color controls
    val brightness: Int = 0,          // -50..50
    val contrast: Int = 0,            // -50..50
    val saturation: Int = 0,          // -50..50
    val exposure: Int = 0,            // -50..50 (EV-style multiplier)
    val warmth: Int = 0,              // -50..50 (color temperature)
    val tint: Int = 0,                // -50..50 (green <-> magenta)
    val gamma: Int = 0,               // -50..50 (maps to 0.6..1.6)
    val vibrance: Int = 0,            // -50..50 (low-sat boost)
    val highlights: Int = 0,          // -50..50 (highlight recovery/boost)
    val shadows: Int = 0,             // -50..50 (shadow lift/deepen)
    val hdrToneMap: Int = 0,          // 0..100 (local Reinhard HDR curve)
    val dehaze: Int = 0,              // 0..100 (dark-channel contrast stretch)
    // Detail & texture
    val sharpness: Int = 0,           // 0..100 (unsharp mask)
    val edgeEnhance: Int = 0,         // 0..100 (gradient edge emphasis)
    val texturePreserve: Int = 0,     // 0..100 (protects fine detail during NR)
    // Noise & artifact reduction
    val noiseReduction: Int = 0,      // 0..100 (spatial edge-preserving NR)
    val temporalDenoise: Int = 0,     // 0..100 (motion-aware temporal NR)
    val deblockArtifacts: Int = 0,    // 0..100 (8x8 compression block smoothing)
    val grain: Int = 0,               // 0..100 (subtle deterministic film grain)
    // RGB channel balance (-50..50)
    val redGain: Int = 0,
    val greenGain: Int = 0,
    val blueGain: Int = 0
)

data class ProcessingConfig(
    val interpolationMode: InterpolationMode = InterpolationMode.MOTION_COMPENSATED,
    val motionQuality: MotionQuality = MotionQuality.BALANCED,
    val optimizationMode: OptimizationMode = OptimizationMode.AUTO,
    val fpsMultiplier: Int = 2,
    val targetFpsCap: Int = 60,
    val resolutionCap: Int = 1080,
    val customWidth: Int = 0,
    val customHeight: Int = 0,
    val codec: VideoCodecOption = VideoCodecOption.AVC,
    val bitrateMbps: Int = 0, // 0 = auto-recommended
    val blockSize: Int = 16,
    val searchRadius: Int = 12,
    val sceneCutDetection: Boolean = true,
    val motionBlurReduction: Int = 0, // 0..100
    val preventFrameDuplication: Boolean = true,
    val handleVariableFrameRate: Boolean = true,
    val preserveAudio: Boolean = true,
    val thermalSafeGuard: Boolean = true,
    val lowMemoryMode: Boolean = false,
    val preferredBackend: XBackend = XBackend.AUTO,
    val allowUpscale: Boolean = false,
    val filters: FilterParams = FilterParams()
)

data class PerformanceProfile(
    val id: String,
    val name: String,
    val description: String,
    val isBuiltIn: Boolean,
    val config: ProcessingConfig
)

data class ProcessingQueueItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val presetName: String,
    val config: ProcessingConfig,
    val status: QueueItemStatus = QueueItemStatus.PENDING,
    val progressPct: Int = 0,
    val errorMessage: String? = null,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class HighSpecPreset(
    val id: String,
    val name: String,
    val resolutionCap: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val targetFps: Int,
    val recommendedBitrateMbps: Int,
    val recommendedCodec: VideoCodecOption,
    val description: String
)

object HighSpecPresets {
    fun all(): List<HighSpecPreset> = listOf(
        HighSpecPreset("hs-fhd-60", "Full HD 60 FPS", 1080, 1920, 1080, 60, 12, VideoCodecOption.AVC, "1080p at 60 FPS — baseline for 30→60 motion interpolation."),
        HighSpecPreset("hs-fhd-120", "Full HD 120 FPS", 1080, 1920, 1080, 120, 22, VideoCodecOption.HEVC, "1080p at 120 FPS — requires encoder high-rate timestamp support."),
        HighSpecPreset("hs-2k-60", "2K 60 FPS", 1440, 2560, 1440, 60, 24, VideoCodecOption.HEVC, "1440p QHD at 60 FPS — offline high-bitrate render."),
        HighSpecPreset("hs-2k-120", "2K 120 FPS", 1440, 2560, 1440, 120, 40, VideoCodecOption.HEVC, "1440p QHD at 120 FPS — heavy RAM and encoder throughput."),
        HighSpecPreset("hs-4k-30", "4K 30 FPS", 2160, 3840, 2160, 30, 35, VideoCodecOption.HEVC, "3840×2160 UHD at 30 FPS — detail-first offline processing."),
        HighSpecPreset("hs-4k-60", "4K 60 FPS", 2160, 3840, 2160, 60, 60, VideoCodecOption.HEVC, "3840×2160 UHD at 60 FPS — requires capable hardware encoder."),
        HighSpecPreset("hs-4k-120", "4K 120 FPS", 2160, 3840, 2160, 120, 100, VideoCodecOption.HEVC, "3840×2160 UHD at 120 FPS — requires flagship hardware encoder.")
    )
}

data class CodecCapabilityEntry(
    val codec: VideoCodecOption,
    val codecName: String,
    val hardwareAccelerated: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val supports1080p120: Boolean,
    val supports1440p60: Boolean,
    val supports1440p120: Boolean,
    val supports4k30: Boolean,
    val supports4k60: Boolean,
    val supports4k120: Boolean
)

data class EncoderCapabilitySummary(
    val codecs: List<CodecCapabilityEntry>,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val maxSupportedFps: Int,
    val availableRamMb: Long,
    val availableStorageBytes: Long,
    val thermalStatusLabel: String,
    val displayRefreshHz: Float?
) {
    fun evaluatePreset(preset: HighSpecPreset): Pair<PresetSupportStatus, String> {
        val capable = codecs.any { c ->
            when {
                preset.resolutionCap == 2160 && preset.targetFps == 120 -> c.supports4k120
                preset.resolutionCap == 2160 && preset.targetFps == 60 -> c.supports4k60
                preset.resolutionCap == 2160 && preset.targetFps == 30 -> c.supports4k30
                preset.resolutionCap == 1440 && preset.targetFps == 120 -> c.supports1440p120
                preset.resolutionCap == 1440 && preset.targetFps == 60 -> c.supports1440p60
                preset.resolutionCap == 1080 && preset.targetFps == 120 -> c.supports1080p120
                else -> c.maxWidth >= preset.targetWidth && c.maxHeight >= preset.targetHeight
            }
        }
        if (!capable) {
            return PresetSupportStatus.UNSUPPORTED to "No device MediaCodec encoder reports support for ${preset.targetWidth}×${preset.targetHeight} @ ${preset.targetFps} fps."
        }
        if (preset.resolutionCap >= 1440 || preset.targetFps >= 90 || availableRamMb < 1500) {
            return PresetSupportStatus.OFFLINE_SLOW to "Encoder supported — runs offline with X-Memory pooling."
        }
        return PresetSupportStatus.SUPPORTED to "Supported by device MediaCodec."
    }
}

data class OutputQualityCheck(
    val label: String,
    val expected: String,
    val actual: String,
    val passed: Boolean,
    val note: String? = null
)

data class OutputQualityVerification(
    val overallPassed: Boolean,
    val actualWidth: Int,
    val actualHeight: Int,
    val actualDurationMs: Long,
    val actualBitrateMbps: Double,
    val actualCodec: String,
    val measuredOutputFps: Double?,
    val sourceCapturedFps: Double?,
    val targetOutputFps: Int,
    val audioSyncDeltaMs: Long?,
    val checks: List<OutputQualityCheck>
)

/** 7 genuinely distinct built-in presets altering real engine parameters. */
object DefaultProfiles {
    fun builtIns(): List<PerformanceProfile> = listOf(
        PerformanceProfile(
            id = "preset-balanced",
            name = "Balanced",
            description = "1080p / 60 fps with bidirectional X-Flow, subtle sharpening, temporal denoise, and thermal guard.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                motionQuality = MotionQuality.BALANCED,
                optimizationMode = OptimizationMode.AUTO,
                fpsMultiplier = 2,
                targetFpsCap = 60,
                resolutionCap = 1080,
                codec = VideoCodecOption.AVC,
                blockSize = 16,
                searchRadius = 12,
                thermalSafeGuard = true,
                filters = FilterParams(contrast = 6, vibrance = 10, sharpness = 22, temporalDenoise = 14)
            )
        ),
        PerformanceProfile(
            id = "preset-max-quality",
            name = "Maximum Quality",
            description = "1440p / 60 fps HEVC, precision 8×8 flow, HDR tone mapping, dehaze, texture preservation & deblocking.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                motionQuality = MotionQuality.HIGH,
                optimizationMode = OptimizationMode.GPU,
                fpsMultiplier = 2,
                targetFpsCap = 60,
                resolutionCap = 1440,
                codec = VideoCodecOption.HEVC,
                blockSize = 8,
                searchRadius = 16,
                motionBlurReduction = 25,
                thermalSafeGuard = true,
                filters = FilterParams(
                    contrast = 8,
                    vibrance = 14,
                    hdrToneMap = 24,
                    dehaze = 18,
                    sharpness = 30,
                    edgeEnhance = 20,
                    texturePreserve = 65,
                    noiseReduction = 16,
                    temporalDenoise = 24,
                    deblockArtifacts = 22
                )
            )
        ),
        PerformanceProfile(
            id = "preset-smooth-motion",
            name = "Smooth Motion",
            description = "3× motion-compensated frame generation up to 90 FPS with scene-cut safety & anti-duplication.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                motionQuality = MotionQuality.HIGH,
                optimizationMode = OptimizationMode.AUTO,
                fpsMultiplier = 3,
                targetFpsCap = 90,
                resolutionCap = 1080,
                codec = VideoCodecOption.HEVC,
                blockSize = 8,
                searchRadius = 16,
                sceneCutDetection = true,
                preventFrameDuplication = true,
                motionBlurReduction = 35,
                filters = FilterParams(sharpness = 18, temporalDenoise = 18)
            )
        ),
        PerformanceProfile(
            id = "preset-gaming-preview",
            name = "Gaming Preview",
            description = "Crisp 1080p / 120 FPS cap, punchy contrast/vibrance, edge clarity, and fast hardware-codec pacing.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                motionQuality = MotionQuality.BALANCED,
                optimizationMode = OptimizationMode.HARDWARE_CODEC,
                fpsMultiplier = 4,
                targetFpsCap = 120,
                resolutionCap = 1080,
                codec = VideoCodecOption.HEVC,
                blockSize = 16,
                searchRadius = 12,
                motionBlurReduction = 40,
                filters = FilterParams(contrast = 12, vibrance = 22, saturation = 8, sharpness = 36, edgeEnhance = 28, shadows = 12)
            )
        ),
        PerformanceProfile(
            id = "preset-low-memory",
            name = "Low Memory",
            description = "Optimized for 2–3 GB RAM phones (incl. Redmi Y1): 480p cap, 32×32 blocks, low pool & battery guard.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                motionQuality = MotionQuality.FAST,
                optimizationMode = OptimizationMode.LOW_MEMORY,
                fpsMultiplier = 2,
                targetFpsCap = 60,
                resolutionCap = 480,
                codec = VideoCodecOption.AVC,
                blockSize = 32,
                searchRadius = 6,
                lowMemoryMode = true,
                thermalSafeGuard = true,
                filters = FilterParams(sharpness = 14)
            )
        ),
        PerformanceProfile(
            id = "preset-high-res",
            name = "High Resolution",
            description = "4K UHD (2160p) detail-first pipeline with HEVC compression, texture preservation & highlight recovery.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.OFF,
                motionQuality = MotionQuality.BALANCED,
                optimizationMode = OptimizationMode.HARDWARE_CODEC,
                fpsMultiplier = 1,
                targetFpsCap = 60,
                resolutionCap = 2160,
                codec = VideoCodecOption.HEVC,
                blockSize = 16,
                searchRadius = 12,
                allowUpscale = true,
                filters = FilterParams(highlights = -14, shadows = 14, dehaze = 12, sharpness = 26, texturePreserve = 72, deblockArtifacts = 18)
            )
        )
    )
}

data class VideoMetadata(
    val uriString: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameRate: Float?,
    val mimeType: String,
    val sizeBytes: Long
)

data class DiagnosticMetric(
    val key: String,
    val label: String,
    val value: String,
    val availability: MetricAvailability,
    val note: String
)

data class BenchmarkStageResult(
    val label: String,
    val avgMsPerFrame: Double,
    val fps: Double,
    val iterations: Int
)

data class BenchmarkRecord(
    val timestampMs: Long,
    val width: Int,
    val height: Int,
    val profileName: String,
    val stages: List<BenchmarkStageResult>
)

data class ProcessingHistoryEntry(
    val id: String,
    val sourceName: String,
    val outputUri: String,
    val status: String,
    val modeLabel: String,
    val outputResolution: String,
    val framesWritten: Int,
    val measuredFps: Double,
    val timestampMs: Long,
    val errorMessage: String? = null,
    val verification: OutputQualityVerification? = null
)

data class UpdateManifest(
    val version: String,
    val releaseDate: String,
    val releaseNotes: List<String>,
    val downloadUrl: String?
)

object AppVersionUtils {
    fun compareSemver(a: String, b: String): Int {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val maxLen = maxOf(pa.size, pb.size, 3)
        for (i in 0 until maxLen) {
            val na = pa.getOrElse(i) { 0 }
            val nb = pb.getOrElse(i) { 0 }
            if (na < nb) return -1
            if (na > nb) return 1
        }
        return 0
    }

    fun fitEvenDimensions(srcW: Int, srcH: Int, maxHeight: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return 320 to 180
        val scale = if (srcH > maxHeight) maxHeight.toDouble() / srcH else 1.0
        val w = (srcW * scale).toInt().coerceAtLeast(16)
        val h = (srcH * scale).toInt().coerceAtLeast(16)
        return (w - (w % 2)).coerceAtLeast(16) to (h - (h % 2)).coerceAtLeast(16)
    }

    fun computeInterpolationMultiplier(sourceFps: Float?, targetFps: Int): Int {
        val base = if (sourceFps != null && sourceFps > 0f) sourceFps else 30f
        val ratio = targetFps / base
        return when {
            ratio >= 3.5f -> 4
            ratio >= 2.5f -> 3
            ratio >= 1.5f -> 2
            else -> 1
        }
    }

    fun recommendedBitrateBps(height: Int, fps: Int, codec: VideoCodecOption): Int {
        val pixels = (height * 16.0 / 9.0) * height
        val rawMbps = (pixels / (1920.0 * 1080.0)) * (fps / 30.0) * 8.0
        val efficiency = if (codec == VideoCodecOption.HEVC) 0.78 else 1.0
        val mbps = (rawMbps * efficiency).toInt().coerceIn(1, 120)
        return mbps * 1_000_000
    }

    fun estimateRequiredStorageBytes(durationMs: Long, bitrateBps: Int): Long {
        val sec = (durationMs / 1000.0).coerceAtLeast(1.0)
        val bytesPerSec = bitrateBps / 8.0
        return (sec * bytesPerSec * 1.25).toLong().coerceAtLeast(16L * 1024L * 1024L)
    }
}
