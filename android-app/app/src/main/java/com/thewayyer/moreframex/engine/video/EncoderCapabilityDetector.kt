package com.thewayyer.moreframex.engine.video

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.WindowManager
import com.thewayyer.moreframex.domain.CodecCapabilityEntry
import com.thewayyer.moreframex.domain.EncoderCapabilitySummary
import com.thewayyer.moreframex.domain.VideoCodecOption

/**
 * Inspects real Android MediaCodecList video encoders, RAM, storage, thermal state,
 * and display refresh rate. Never fabricates 4K or 120 FPS hardware support.
 */
object EncoderCapabilityDetector {

    fun detect(context: Context): EncoderCapabilitySummary {
        val entries = mutableListOf<CodecCapabilityEntry>()
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var maxW = 640
        var maxH = 480
        var maxFps = 30

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            for (codecOption in VideoCodecOption.entries) {
                if (!info.supportedTypes.any { it.equals(codecOption.mimeType, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(codecOption.mimeType) }.getOrNull() ?: continue
                val vCaps = caps.videoCapabilities ?: continue

                val wUpper = vCaps.supportedWidths.upper
                val hUpper = vCaps.supportedHeights.upper
                val hw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true)
                }

                val s1080p120 = runCatching { vCaps.areSizeAndRateSupported(1920, 1080, 120.0) }.getOrDefault(false)
                val s1440p60 = runCatching { vCaps.areSizeAndRateSupported(2560, 1440, 60.0) }.getOrDefault(false)
                val s1440p120 = runCatching { vCaps.areSizeAndRateSupported(2560, 1440, 120.0) }.getOrDefault(false)
                val s4k30 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 30.0) }.getOrDefault(false)
                val s4k60 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 60.0) }.getOrDefault(false)
                val s4k120 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 120.0) }.getOrDefault(false)

                if (wUpper > maxW || hUpper > maxH) {
                    maxW = maxOf(maxW, wUpper)
                    maxH = maxOf(maxH, hUpper)
                }
                when {
                    s1080p120 || s1440p120 || s4k120 -> maxFps = maxOf(maxFps, 120)
                    s1440p60 || s4k60 || runCatching { vCaps.areSizeAndRateSupported(1920, 1080, 60.0) }.getOrDefault(false) ->
                        maxFps = maxOf(maxFps, 60)
                }

                entries.add(
                    CodecCapabilityEntry(
                        codec = codecOption,
                        codecName = info.name,
                        hardwareAccelerated = hw,
                        maxWidth = wUpper,
                        maxHeight = hUpper,
                        supports1080p120 = s1080p120,
                        supports1440p60 = s1440p60,
                        supports1440p120 = s1440p120,
                        supports4k30 = s4k30,
                        supports4k60 = s4k60,
                        supports4k120 = s4k120
                    )
                )
            }
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val availRamMb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.availMem / (1024L * 1024L)
        } else 0L

        val outDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val freeStorage = runCatching { StatFs(outDir.absolutePath).availableBytes }.getOrDefault(0L)

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                else -> "Unknown"
            }
        } else "Unavailable (API < 29)"

        val refreshHz = runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.refreshRate
        }.getOrNull()

        return EncoderCapabilitySummary(
            codecs = entries,
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            maxSupportedFps = maxFps,
            availableRamMb = availRamMb,
            availableStorageBytes = freeStorage,
            thermalStatusLabel = thermalLabel,
            displayRefreshHz = refreshHz
        )
    }
}
