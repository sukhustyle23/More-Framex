package com.thewayyer.moreframex.domain

enum class InterpolationMode(val label: String) {
    MOTION_COMPENSATED("Motion-Compensated Interpolation"),
    FRAME_BLEND("Frame Blending (Fallback)"),
    OFF("Off (Filters Only)")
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

data class FilterParams(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val sharpness: Int = 0,
    val noiseReduction: Int = 0
)

data class ProcessingConfig(
    val interpolationMode: InterpolationMode = InterpolationMode.MOTION_COMPENSATED,
    val fpsMultiplier: Int = 2,
    val targetFpsCap: Int = 30,
    val resolutionCap: Int = 480,
    val codec: VideoCodecOption = VideoCodecOption.AVC,
    val bitrateMbps: Int = 0, // 0 = auto-recommended
    val blockSize: Int = 16,
    val searchRadius: Int = 8,
    val thermalSafeGuard: Boolean = true,
    val filters: FilterParams = FilterParams()
) {
    fun clampedForRedmiY1(enabled: Boolean): ProcessingConfig {
        if (!enabled) return this
        return copy(
            resolutionCap = resolutionCap.coerceAtMost(480),
            blockSize = 16,
            searchRadius = searchRadius.coerceAtMost(8),
            targetFpsCap = targetFpsCap.coerceAtMost(30),
            fpsMultiplier = fpsMultiplier.coerceAtMost(2),
            thermalSafeGuard = true,
            filters = filters.copy(noiseReduction = filters.noiseReduction.coerceAtMost(30))
        )
    }
}

data class PerformanceProfile(
    val id: String,
    val name: String,
    val description: String,
    val isBuiltIn: Boolean,
    val config: ProcessingConfig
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
        HighSpecPreset("hs-fhd-60", "Full HD 60 FPS", 1080, 1920, 1080, 60, 12, VideoCodecOption.AVC, "1080p at 60 FPS — baseline for 30->60 motion interpolation."),
        HighSpecPreset("hs-fhd-120", "Full HD 120 FPS", 1080, 1920, 1080, 120, 22, VideoCodecOption.HEVC, "1080p at 120 FPS — requires encoder high-rate timestamp support."),
        HighSpecPreset("hs-2k-60", "2K 60 FPS", 1440, 2560, 1440, 60, 24, VideoCodecOption.HEVC, "1440p QHD at 60 FPS — offline high-bitrate render."),
        HighSpecPreset("hs-2k-120", "2K 120 FPS", 1440, 2560, 1440, 120, 40, VideoCodecOption.HEVC, "1440p QHD at 120 FPS — heavy RAM and encoder throughput."),
        HighSpecPreset("hs-4k-30", "4K 30 FPS", 2160, 3840, 2160, 30, 35, VideoCodecOption.HEVC, "3840x2160 UHD at 30 FPS — detail-first offline processing."),
        HighSpecPreset("hs-4k-60", "4K 60 FPS", 2160, 3840, 2160, 60, 60, VideoCodecOption.HEVC, "3840x2160 UHD at 60 FPS — requires capable hardware encoder."),
        HighSpecPreset("hs-4k-120", "4K 120 FPS", 2160, 3840, 2160, 120, 100, VideoCodecOption.HEVC, "3840x2160 UHD at 120 FPS — unsupported on Redmi Y1 and most mid-range SoCs.")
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
    fun evaluatePreset(preset: HighSpecPreset, redmiSafeMode: Boolean): Pair<PresetSupportStatus, String> {
        if (redmiSafeMode && (preset.resolutionCap > 480 || preset.targetFps > 30)) {
            return PresetSupportStatus.UNSUPPORTED to "Blocked by Redmi Y1 Safe Mode (480p / 30 fps cap)."
        }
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
            return PresetSupportStatus.UNSUPPORTED to "No device MediaCodec encoder reports support for ${preset.targetWidth}x${preset.targetHeight} @ ${preset.targetFps} fps."
        }
        if (preset.resolutionCap >= 1440 || preset.targetFps >= 90 || availableRamMb < 1500) {
            return PresetSupportStatus.OFFLINE_SLOW to "Encoder supported, but CPU frame synthesis will run offline/slower than real time."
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

object DefaultProfiles {
    fun builtIns(): List<PerformanceProfile> = listOf(
        PerformanceProfile(
            id = "preset-battery-saver",
            name = "Battery Saver",
            description = "360p cap with lightweight linear frame blending to minimize CPU heat on Snapdragon 435.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.FRAME_BLEND,
                targetFpsCap = 24,
                resolutionCap = 360,
                blockSize = 16,
                searchRadius = 4,
                thermalSafeGuard = true,
                filters = FilterParams(sharpness = 10)
            )
        ),
        PerformanceProfile(
            id = "preset-balanced",
            name = "Balanced",
            description = "Recommended for Redmi Y1 / Android 12 ROM: 480p cap, 16x16 motion estimation.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                targetFpsCap = 30,
                resolutionCap = 480,
                blockSize = 16,
                searchRadius = 8,
                thermalSafeGuard = true,
                filters = FilterParams(contrast = 6, sharpness = 20)
            )
        ),
        PerformanceProfile(
            id = "preset-performance",
            name = "Performance",
            description = "720p cap with finer 8x8 blocks. May run slower than real time on entry-level SoCs.",
            isBuiltIn = true,
            config = ProcessingConfig(
                interpolationMode = InterpolationMode.MOTION_COMPENSATED,
                targetFpsCap = 60,
                resolutionCap = 720,
                blockSize = 8,
                searchRadius = 12,
                thermalSafeGuard = false,
                filters = FilterParams(contrast = 10, saturation = 8, sharpness = 35, noiseReduction = 15)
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
