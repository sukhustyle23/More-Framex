package com.thewayyer.moreframex

import com.thewayyer.moreframex.domain.AppVersionUtils
import com.thewayyer.moreframex.domain.CodecCapabilityEntry
import com.thewayyer.moreframex.domain.DefaultProfiles
import com.thewayyer.moreframex.domain.EncoderCapabilitySummary
import com.thewayyer.moreframex.domain.HighSpecPresets
import com.thewayyer.moreframex.domain.PresetSupportStatus
import com.thewayyer.moreframex.domain.VideoCodecOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLogicTest {

    @Test
    fun fitEvenDimensionsProducesEvenValues() {
        val (w, h) = AppVersionUtils.fitEvenDimensions(1920, 1080, 480)
        assertEquals(480, h)
        assertEquals(0, w % 2)
        assertEquals(0, h % 2)
    }

    @Test
    fun fitEvenDimensionsPreserves4kUhd() {
        val (w, h) = AppVersionUtils.fitEvenDimensions(3840, 2160, 2160)
        assertEquals(3840, w)
        assertEquals(2160, h)
    }

    @Test
    fun redmiSafetyClampEnforcesCaps() {
        val perf = DefaultProfiles.builtIns().first { it.id == "preset-performance" }
        val clamped = perf.config.clampedForRedmiY1(true)
        assertEquals(480, clamped.resolutionCap)
        assertEquals(16, clamped.blockSize)
        assertEquals(30, clamped.targetFpsCap)
        assertTrue(clamped.thermalSafeGuard)
    }

    @Test
    fun interpolationMultiplierHandlesHighFpsTargets() {
        assertEquals(2, AppVersionUtils.computeInterpolationMultiplier(30f, 60))
        assertEquals(3, AppVersionUtils.computeInterpolationMultiplier(30f, 90))
        assertEquals(4, AppVersionUtils.computeInterpolationMultiplier(30f, 120))
        assertEquals(2, AppVersionUtils.computeInterpolationMultiplier(60f, 120))
        assertEquals(1, AppVersionUtils.computeInterpolationMultiplier(60f, 60))
    }

    @Test
    fun highSpecPresetsGateByRedmiSafeModeAndEncoderLimits() {
        val presets = HighSpecPresets.all()
        assertEquals(7, presets.size)

        val caps = EncoderCapabilitySummary(
            codecs = listOf(
                CodecCapabilityEntry(
                    codec = VideoCodecOption.AVC,
                    codecName = "OMX.qcom.video.encoder.avc",
                    hardwareAccelerated = true,
                    maxWidth = 1920,
                    maxHeight = 1080,
                    supports1080p120 = false,
                    supports1440p60 = false,
                    supports1440p120 = false,
                    supports4k30 = false,
                    supports4k60 = false,
                    supports4k120 = false
                )
            ),
            maxSupportedWidth = 1920,
            maxSupportedHeight = 1080,
            maxSupportedFps = 60,
            availableRamMb = 2048,
            availableStorageBytes = 5_000_000_000L,
            thermalStatusLabel = "Nominal",
            displayRefreshHz = 60f
        )

        val fhd60 = presets.first { it.id == "hs-fhd-60" }
        val uhd120 = presets.first { it.id == "hs-4k-120" }
        assertEquals(PresetSupportStatus.UNSUPPORTED, caps.evaluatePreset(fhd60, true).first)
        assertEquals(PresetSupportStatus.SUPPORTED, caps.evaluatePreset(fhd60, false).first)
        assertEquals(PresetSupportStatus.UNSUPPORTED, caps.evaluatePreset(uhd120, false).first)
    }

    @Test
    fun semverComparisonOrdersProperly() {
        assertEquals(0, AppVersionUtils.compareSemver("1.0.0", "v1.0.0"))
        assertEquals(-1, AppVersionUtils.compareSemver("1.2.0", "1.10.0"))
        assertEquals(1, AppVersionUtils.compareSemver("2.0.0", "1.9.9"))
    }
}
