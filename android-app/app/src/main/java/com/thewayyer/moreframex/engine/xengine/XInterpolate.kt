package com.thewayyer.moreframex.engine.xengine

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * X-Interpolate: Genuine 2x, 3x, and 4x intermediate-frame generator with
 * bilinear sub-pixel motion compensation, occlusion-confidence blending,
 * scene-cut protection, and exact timestamp scheduling.
 *
 * Clearly distinguished from neural/AI interpolation: no fake ML weights are bundled.
 */
object XInterpolate {

    enum class InterpolationBackendLabel(val label: String) {
        OPTICAL_FLOW("X-Flow Bidirectional (Occlusion-Aware)"),
        ADAPTIVE_BLEND("Adaptive Frame Blending (Fallback)"),
        DISABLED("Off (Original Cadence)")
    }

    /**
     * Exact number of frames emitted per source pair for a multiplier:
     * 1x -> 0 intermediate, 2x -> 1 intermediate, 3x -> 2 intermediate, 4x -> 3 intermediate.
     */
    fun intermediateFrameCount(multiplier: Int): Int =
        (multiplier.coerceIn(1, 4) - 1)

    /**
     * Total output frame count for N source frames at the selected multiplier.
     */
    fun totalOutputFrameCount(sourceFrames: Int, multiplier: Int): Int {
        if (sourceFrames <= 0) return 0
        val mult = multiplier.coerceIn(1, 4)
        if (sourceFrames == 1 || mult == 1) return sourceFrames
        return (sourceFrames - 1) * mult + 1
    }

    /**
     * Computes strictly monotonic presentation timestamps (microseconds) for
     * original + synthesized intermediate frames across a source segment.
     */
    fun computeIntermediateTimestampsUs(
        startPtsUs: Long,
        endPtsUs: Long,
        multiplier: Int
    ): List<Long> {
        val mult = multiplier.coerceIn(1, 4)
        if (mult <= 1) return emptyList()
        val span = (endPtsUs - startPtsUs).coerceAtLeast(mult.toLong())
        return List(mult - 1) { idx ->
            val sub = idx + 1
            startPtsUs + ((span * sub) / mult)
        }
    }

    /**
     * Linear frame blending fallback (explicitly labeled as non-motion-compensated).
     */
    fun blendFrames(frameA: IntArray, frameB: IntArray, t: Float, out: IntArray? = null): IntArray {
        val len = minOf(frameA.size, frameB.size)
        val dst = if (out != null && out.size == len) out else IntArray(len)
        val wB = t.coerceIn(0f, 1f)
        val wA = 1f - wB
        for (i in 0 until len) {
            val a = frameA[i]
            val b = frameB[i]
            val r = clampByte((((a ushr 16) and 0xFF) * wA + ((b ushr 16) and 0xFF) * wB).roundToInt())
            val g = clampByte((((a ushr 8) and 0xFF) * wA + ((b ushr 8) and 0xFF) * wB).roundToInt())
            val bl = clampByte(((a and 0xFF) * wA + (b and 0xFF) * wB).roundToInt())
            dst[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return dst
    }

    /**
     * Synthesizes an intermediate frame at phase t in (0, 1) using bidirectional
     * sub-pixel warping weighted by X-Flow occlusion confidence.
     */
    fun synthesizeFrame(
        frameA: IntArray,
        frameB: IntArray,
        vectors: List<FlowVector>,
        width: Int,
        height: Int,
        blockSize: Int,
        t: Float,
        sceneCutDetected: Boolean = false,
        out: IntArray? = null
    ): IntArray {
        val clampedT = t.coerceIn(0f, 1f)
        val invT = 1f - clampedT
        val dst = blendFrames(frameA, frameB, clampedT, out)

        if (sceneCutDetected || vectors.isEmpty()) {
            return dst
        }

        val safeBlock = blockSize.coerceIn(8, 32)
        for (vec in vectors) {
            if (vec.dx == 0 && vec.dy == 0) continue
            val conf = vec.confidence.coerceIn(0f, 1f)
            if (conf <= 0.05f) continue // Occluded region: keep adaptive blend

            val shiftAx = vec.dx * clampedT
            val shiftAy = vec.dy * clampedT
            val shiftBx = vec.dx * invT
            val shiftBy = vec.dy * invT

            val endY = (vec.blockY + safeBlock).coerceAtMost(height)
            val endX = (vec.blockX + safeBlock).coerceAtMost(width)
            for (dstY in vec.blockY until endY) {
                val srcAy = dstY - shiftAy
                val srcBy = dstY + shiftBy
                val dstRow = dstY * width
                for (dstX in vec.blockX until endX) {
                    val srcAx = dstX - shiftAx
                    val srcBx = dstX + shiftBx
                    val a = sampleBilinear(frameA, width, height, srcAx, srcAy)
                    val b = sampleBilinear(frameB, width, height, srcBx, srcBy)
                    val warpR = ((a ushr 16) and 0xFF) * invT + ((b ushr 16) and 0xFF) * clampedT
                    val warpG = ((a ushr 8) and 0xFF) * invT + ((b ushr 8) and 0xFF) * clampedT
                    val warpB = (a and 0xFF) * invT + (b and 0xFF) * clampedT

                    val blendPx = dst[dstRow + dstX]
                    val r = clampByte((warpR * conf + ((blendPx ushr 16) and 0xFF) * (1f - conf)).roundToInt())
                    val g = clampByte((warpG * conf + ((blendPx ushr 8) and 0xFF) * (1f - conf)).roundToInt())
                    val bl = clampByte((warpB * conf + (blendPx and 0xFF) * (1f - conf)).roundToInt())
                    dst[dstRow + dstX] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                }
            }
        }
        return dst
    }

    private fun sampleBilinear(pixels: IntArray, width: Int, height: Int, fx: Float, fy: Float): Int {
        val x0 = floor(fx).toInt().coerceIn(0, width - 1)
        val y0 = floor(fy).toInt().coerceIn(0, height - 1)
        val x1 = (x0 + 1).coerceAtMost(width - 1)
        val y1 = (y0 + 1).coerceAtMost(height - 1)
        val wx = (fx - x0).coerceIn(0f, 1f)
        val wy = (fy - y0).coerceIn(0f, 1f)

        val p00 = pixels[y0 * width + x0]
        val p10 = pixels[y0 * width + x1]
        val p01 = pixels[y1 * width + x0]
        val p11 = pixels[y1 * width + x1]

        val w00 = (1f - wx) * (1f - wy)
        val w10 = wx * (1f - wy)
        val w01 = (1f - wx) * wy
        val w11 = wx * wy

        val r = (((p00 ushr 16) and 0xFF) * w00 + ((p10 ushr 16) and 0xFF) * w10 +
            ((p01 ushr 16) and 0xFF) * w01 + ((p11 ushr 16) and 0xFF) * w11).roundToInt()
        val g = (((p00 ushr 8) and 0xFF) * w00 + ((p10 ushr 8) and 0xFF) * w10 +
            ((p01 ushr 8) and 0xFF) * w01 + ((p11 ushr 8) and 0xFF) * w11).roundToInt()
        val b = ((p00 and 0xFF) * w00 + (p10 and 0xFF) * w10 +
            (p01 and 0xFF) * w01 + (p11 and 0xFF) * w11).roundToInt()

        return (0xFF shl 24) or (clampByte(r) shl 16) or (clampByte(g) shl 8) or clampByte(b)
    }

    private fun clampByte(value: Int): Int = when {
        value < 0 -> 0
        value > 255 -> 255
        else -> value
    }
}
