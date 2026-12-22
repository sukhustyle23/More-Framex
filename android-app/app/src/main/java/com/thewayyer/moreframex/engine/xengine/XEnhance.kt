package com.thewayyer.moreframex.engine.xengine

import com.thewayyer.moreframex.domain.FilterParams
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * X-Enhance: Zero-allocation offline enhancement, color grading, HDR-style tone mapping,
 * dehazing, artifact deblocking, texture-preserving detail enhancement, and motion-aware
 * temporal/spatial noise reduction. Zero fake AI weights; 100% deterministic local math.
 */
object XEnhance {

    fun isNeutral(filters: FilterParams): Boolean =
        filters.brightness == 0 &&
            filters.contrast == 0 &&
            filters.saturation == 0 &&
            filters.exposure == 0 &&
            filters.warmth == 0 &&
            filters.tint == 0 &&
            filters.gamma == 0 &&
            filters.vibrance == 0 &&
            filters.highlights == 0 &&
            filters.shadows == 0 &&
            filters.hdrToneMap == 0 &&
            filters.dehaze == 0 &&
            filters.sharpness == 0 &&
            filters.edgeEnhance == 0 &&
            filters.texturePreserve == 0 &&
            filters.noiseReduction == 0 &&
            filters.temporalDenoise == 0 &&
            filters.deblockArtifacts == 0 &&
            filters.grain == 0 &&
            filters.redGain == 0 &&
            filters.greenGain == 0 &&
            filters.blueGain == 0

    fun applyEnhancements(
        src: IntArray,
        width: Int,
        height: Int,
        filters: FilterParams,
        out: IntArray? = null,
        scratch: IntArray? = null,
        prevFrame: IntArray? = null
    ): IntArray {
        val len = width * height
        val dst = if (out != null && out.size == len) out else IntArray(len)

        if (isNeutral(filters)) {
            System.arraycopy(src, 0, dst, 0, len)
            return dst
        }

        val exposureMul = 2.0.pow(filters.exposure / 50.0).toFloat()
        val brightnessOffset = (filters.brightness / 50f) * 48f
        val contrastFactor = ((filters.contrast + 100) / 100.0).pow(1.35).toFloat()
        val satFactor = (1f + filters.saturation / 50f * 0.8f).coerceAtLeast(0f)
        val vibFactor = (filters.vibrance / 50f) * 0.65f
        val warmthShift = (filters.warmth / 50f) * 26f
        val tintShift = (filters.tint / 50f) * 18f
        val gammaExp = (1f / (1f + filters.gamma / 100f).coerceIn(0.45f, 1.85f))
        val useGamma = filters.gamma != 0
        val shadowLift = (filters.shadows / 50f) * 0.42f
        val highlightShift = (filters.highlights / 50f) * 0.38f
        val hdrAmt = (filters.hdrToneMap / 100f).coerceIn(0f, 1f)
        val dehazeAmt = (filters.dehaze / 100f).coerceIn(0f, 1f)
        val rGain = (1f + filters.redGain / 100f).coerceIn(0.3f, 1.8f)
        val gGain = (1f + filters.greenGain / 100f).coerceIn(0.3f, 1.8f)
        val bGain = (1f + filters.blueGain / 100f).coerceIn(0.3f, 1.8f)

        val temporalStrength = (filters.temporalDenoise / 100f).coerceIn(0f, 1f) * 0.45f
        val hasTemporal = temporalStrength > 0f && prevFrame != null && prevFrame.size >= len
        val temporalThreshold = 22f + filters.temporalDenoise * 0.25f
        val grainStrength = (filters.grain / 100f) * 16f

        for (i in 0 until len) {
            val px = src[i]
            var r = ((px ushr 16) and 0xFF).toFloat()
            var g = ((px ushr 8) and 0xFF).toFloat()
            var b = (px and 0xFF).toFloat()

            // Motion-aware temporal denoise (blends only low-delta static regions to avoid ghosting)
            if (hasTemporal) {
                val prev = prevFrame!![i]
                val pr = (prev ushr 16) and 0xFF
                val pg = (prev ushr 8) and 0xFF
                val pb = prev and 0xFF
                val delta = (abs(r - pr) + abs(g - pg) + abs(b - pb)) / 3f
                if (delta < temporalThreshold) {
                    val w = temporalStrength * (1f - delta / temporalThreshold)
                    r = r * (1f - w) + pr * w
                    g = g * (1f - w) + pg * w
                    b = b * (1f - w) + pb * w
                }
            }

            // Exposure & Dehaze (dark-channel inspired black-point lift/contrast stretch)
            if (filters.exposure != 0) {
                r *= exposureMul
                g *= exposureMul
                b *= exposureMul
            }
            if (dehazeAmt > 0f) {
                val blackLift = 22f * dehazeAmt
                val stretch = 1f / (1f - 0.14f * dehazeAmt)
                r = (r - blackLift) * stretch
                g = (g - blackLift) * stretch
                b = (b - blackLift) * stretch
            }

            // Shadows & Highlights recovery
            if (filters.shadows != 0 || filters.highlights != 0) {
                val lumN = ((0.299f * r + 0.587f * g + 0.114f * b) / 255f).coerceIn(0f, 1f)
                val shMask = (1f - lumN) * (1f - lumN)
                val hiMask = lumN * lumN
                val adj = (shMask * shadowLift + hiMask * highlightShift) * 255f
                r += adj
                g += adj
                b += adj
            }

            // HDR-style soft Reinhard tone mapping
            if (hdrAmt > 0f) {
                val rn = (r / 255f).coerceAtLeast(0f)
                val gn = (g / 255f).coerceAtLeast(0f)
                val bn = (b / 255f).coerceAtLeast(0f)
                val boost = 1f + hdrAmt * 0.9f
                val rHdr = ((rn * boost) / (1f + rn * hdrAmt * 0.85f)) * 255f
                val gHdr = ((gn * boost) / (1f + gn * hdrAmt * 0.85f)) * 255f
                val bHdr = ((bn * boost) / (1f + bn * hdrAmt * 0.85f)) * 255f
                r = r * (1f - hdrAmt * 0.65f) + rHdr * (hdrAmt * 0.65f)
                g = g * (1f - hdrAmt * 0.65f) + gHdr * (hdrAmt * 0.65f)
                b = b * (1f - hdrAmt * 0.65f) + bHdr * (hdrAmt * 0.65f)
            }

            // Contrast, Brightness, Temperature (Warmth), Tint & RGB Channel Gains
            r = ((r - 128f) * contrastFactor + 128f + brightnessOffset + warmthShift + tintShift) * rGain
            g = ((g - 128f) * contrastFactor + 128f + brightnessOffset - tintShift) * gGain
            b = ((b - 128f) * contrastFactor + 128f + brightnessOffset - warmthShift + tintShift) * bGain

            // Gamma adjustment
            if (useGamma) {
                r = (r.coerceIn(0f, 255f) / 255f).pow(gammaExp) * 255f
                g = (g.coerceIn(0f, 255f) / 255f).pow(gammaExp) * 255f
                b = (b.coerceIn(0f, 255f) / 255f).pow(gammaExp) * 255f
            }

            // Saturation & Vibrance
            if (filters.saturation != 0 || filters.vibrance != 0) {
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val mx = maxOf(r, maxOf(g, b))
                val mn = minOf(r, minOf(g, b))
                val curSat = if (mx > 1f) ((mx - mn) / mx).coerceIn(0f, 1f) else 0f
                val effSat = (satFactor + vibFactor * (1f - curSat)).coerceAtLeast(0f)
                r = lum + (r - lum) * effSat
                g = lum + (g - lum) * effSat
                b = lum + (b - lum) * effSat
            }

            // Deterministic lightweight grain
            if (grainStrength > 0f) {
                val h = ((i * 374761393) xor (i ushr 13)) * 1274126177
                val n = (((h xor (h ushr 16)) and 0xFF) / 127.5f - 1f) * grainStrength
                r += n
                g += n
                b += n
            }

            dst[i] = (0xFF shl 24) or
                (clampByte(r.roundToInt()) shl 16) or
                (clampByte(g.roundToInt()) shl 8) or
                clampByte(b.roundToInt())
        }

        val needsSpatial = filters.noiseReduction > 0 || filters.sharpness > 0 ||
            filters.edgeEnhance > 0 || filters.deblockArtifacts > 0

        if (needsSpatial && width >= 3 && height >= 3) {
            val usePooled = scratch == null || scratch.size != len
            val work = if (usePooled) XMemory.acquireIntArray(len) else scratch!!
            try {
                System.arraycopy(dst, 0, work, 0, len)
                val denoise = (filters.noiseReduction / 100f).coerceIn(0f, 1f)
                val texKeep = (filters.texturePreserve / 100f).coerceIn(0f, 1f)
                val denoiseThresh = (26f + denoise * 28f) * (1f - texKeep * 0.55f)
                val sharpen = (filters.sharpness / 100f) * 1.15f
                val edgeGain = (filters.edgeEnhance / 100f) * 0.9f
                val deblock = (filters.deblockArtifacts / 100f).coerceIn(0f, 1f) * 0.55f

                for (y in 1 until height - 1) {
                    val row = y * width
                    val onHBlock = deblock > 0f && (y % 8 == 0 || y % 8 == 7)
                    for (x in 1 until width - 1) {
                        val idx = row + x
                        val c = work[idx]
                        val u = work[idx - width]
                        val d = work[idx + width]
                        val l = work[idx - 1]
                        val ri = work[idx + 1]
                        val isBlockEdge = onHBlock || (deblock > 0f && (x % 8 == 0 || x % 8 == 7))

                        val rOut = spatialChannel(
                            (c ushr 16) and 0xFF, (u ushr 16) and 0xFF, (d ushr 16) and 0xFF,
                            (l ushr 16) and 0xFF, (ri ushr 16) and 0xFF, denoise, denoiseThresh, sharpen, edgeGain, if (isBlockEdge) deblock else 0f
                        )
                        val gOut = spatialChannel(
                            (c ushr 8) and 0xFF, (u ushr 8) and 0xFF, (d ushr 8) and 0xFF,
                            (l ushr 8) and 0xFF, (ri ushr 8) and 0xFF, denoise, denoiseThresh, sharpen, edgeGain, if (isBlockEdge) deblock else 0f
                        )
                        val bOut = spatialChannel(
                            c and 0xFF, u and 0xFF, d and 0xFF,
                            l and 0xFF, ri and 0xFF, denoise, denoiseThresh, sharpen, edgeGain, if (isBlockEdge) deblock else 0f
                        )
                        dst[idx] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                    }
                }
            } finally {
                if (usePooled) XMemory.releaseIntArray(work)
            }
        }
        return dst
    }

    private fun spatialChannel(
        center: Int, up: Int, down: Int, left: Int, right: Int,
        denoise: Float, threshold: Float, sharpen: Float, edgeGain: Float, deblock: Float
    ): Int {
        val avg = (up + down + left + right) * 0.25f
        var v = center.toFloat()
        if (deblock > 0f) {
            val diff = abs(v - avg)
            if (diff < 24f) {
                v = v * (1f - deblock) + avg * deblock
            }
        }
        if (denoise > 0f) {
            val diff = abs(v - avg)
            if (diff < threshold) {
                val blend = denoise * (1f - diff / threshold.coerceAtLeast(1f)) * 0.65f
                v = v * (1f - blend) + avg * blend
            }
        }
        val highPass = v - avg
        if (sharpen > 0f) {
            v += highPass * sharpen
        }
        if (edgeGain > 0f && abs(highPass) > 6f) {
            v += highPass * edgeGain
        }
        return clampByte(v.roundToInt())
    }

    private fun clampByte(value: Int): Int = when {
        value < 0 -> 0
        value > 255 -> 255
        else -> value
    }
}
