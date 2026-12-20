package com.thewayyer.moreframex.engine.video

import com.thewayyer.moreframex.domain.FilterParams
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class MotionVector(
    val blockX: Int,
    val blockY: Int,
    val dx: Int,
    val dy: Int,
    val sad: Int
)

/**
 * Pure Kotlin pixel-processing engine tuned for low-RAM Android devices (Redmi Y1 / 4 GB RAM).
 * Uses reusable primitive IntArray/ByteArray buffers to avoid GC thrashing.
 */
object MotionFrameEngine {

    private fun clampByte(value: Int): Int = when {
        value < 0 -> 0
        value > 255 -> 255
        else -> value
    }

    fun computeLuma(argb: IntArray, width: Int, height: Int, out: ByteArray? = null): ByteArray {
        val count = width * height
        val luma = if (out != null && out.size == count) out else ByteArray(count)
        for (i in 0 until count) {
            val px = argb[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            luma[i] = ((77 * r + 150 * g + 29 * b) ushr 8).toByte()
        }
        return luma
    }

    fun estimateMotionVectors(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        height: Int,
        blockSize: Int = 16,
        searchRadius: Int = 8,
        coarseStep: Int = 2
    ): List<MotionVector> {
        val vectors = ArrayList<MotionVector>((width / blockSize) * (height / blockSize))
        val maxX = width - blockSize
        val maxY = height - blockSize

        var by = 0
        while (by <= maxY) {
            var bx = 0
            while (bx <= maxX) {
                var bestDx = 0
                var bestDy = 0
                var bestSad = blockSad(lumaA, lumaB, width, bx, by, bx, by, blockSize)

                if (bestSad > blockSize * blockSize * 2) {
                    var dy = -searchRadius
                    while (dy <= searchRadius) {
                        val refY = by + dy
                        if (refY in 0..maxY) {
                            var dx = -searchRadius
                            while (dx <= searchRadius) {
                                if (dx != 0 || dy != 0) {
                                    val refX = bx + dx
                                    if (refX in 0..maxX) {
                                        val sad = blockSad(lumaA, lumaB, width, bx, by, refX, refY, blockSize)
                                        if (sad < bestSad) {
                                            bestSad = sad
                                            bestDx = dx
                                            bestDy = dy
                                        }
                                    }
                                }
                                dx += coarseStep
                            }
                        }
                        dy += coarseStep
                    }

                    if (coarseStep > 1) {
                        val baseDx = bestDx
                        val baseDy = bestDy
                        for (ry in -1..1) {
                            val candDy = baseDy + ry
                            val refY = by + candDy
                            if (abs(candDy) > searchRadius || refY !in 0..maxY) continue
                            for (rx in -1..1) {
                                val candDx = baseDx + rx
                                val refX = bx + candDx
                                if ((rx == 0 && ry == 0) || abs(candDx) > searchRadius || refX !in 0..maxX) continue
                                val sad = blockSad(lumaA, lumaB, width, bx, by, refX, refY, blockSize)
                                if (sad < bestSad) {
                                    bestSad = sad
                                    bestDx = candDx
                                    bestDy = candDy
                                }
                            }
                        }
                    }
                }

                vectors.add(MotionVector(bx, by, bestDx, bestDy, bestSad))
                bx += blockSize
            }
            by += blockSize
        }
        return vectors
    }

    private fun blockSad(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        ax: Int,
        ay: Int,
        bx: Int,
        by: Int,
        blockSize: Int
    ): Int {
        var sum = 0
        val innerStride = if (blockSize == 16) 2 else 1
        var y = 0
        while (y < blockSize) {
            val rowA = (ay + y) * width + ax
            val rowB = (by + y) * width + bx
            var x = 0
            while (x < blockSize) {
                val a = lumaA[rowA + x].toInt() and 0xFF
                val b = lumaB[rowB + x].toInt() and 0xFF
                sum += abs(a - b)
                x += innerStride
            }
            y += innerStride
        }
        return if (innerStride == 2) sum * 4 else sum
    }

    /** Linear frame blending fallback (clearly NOT motion-compensated interpolation). */
    fun blendFrames(frameA: IntArray, frameB: IntArray, t: Float, out: IntArray? = null): IntArray {
        val len = frameA.size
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

    fun interpolateFrames(
        frameA: IntArray,
        frameB: IntArray,
        vectors: List<MotionVector>,
        width: Int,
        height: Int,
        blockSize: Int,
        t: Float,
        out: IntArray? = null
    ): IntArray {
        val clampedT = t.coerceIn(0f, 1f)
        val invT = 1f - clampedT
        val dst = blendFrames(frameA, frameB, clampedT, out)
        val highErrorThreshold = blockSize * blockSize * 45

        for (vec in vectors) {
            if (vec.dx == 0 && vec.dy == 0) continue
            val reliability = if (vec.sad > highErrorThreshold) 0.35f else 1f
            val shiftAx = (vec.dx * clampedT * reliability).roundToInt()
            val shiftAy = (vec.dy * clampedT * reliability).roundToInt()
            val shiftBx = (vec.dx * invT * reliability).roundToInt()
            val shiftBy = (vec.dy * invT * reliability).roundToInt()

            for (y in 0 until blockSize) {
                val dstY = vec.blockY + y
                val srcAy = (dstY - shiftAy).coerceIn(0, height - 1)
                val srcBy = (dstY + shiftBy).coerceIn(0, height - 1)
                val dstRow = dstY * width
                val aRow = srcAy * width
                val bRow = srcBy * width
                for (x in 0 until blockSize) {
                    val dstX = vec.blockX + x
                    val srcAx = (dstX - shiftAx).coerceIn(0, width - 1)
                    val srcBx = (dstX + shiftBx).coerceIn(0, width - 1)
                    val a = frameA[aRow + srcAx]
                    val b = frameB[bRow + srcBx]
                    val r = clampByte((((a ushr 16) and 0xFF) * invT + ((b ushr 16) and 0xFF) * clampedT).roundToInt())
                    val g = clampByte((((a ushr 8) and 0xFF) * invT + ((b ushr 8) and 0xFF) * clampedT).roundToInt())
                    val bl = clampByte(((a and 0xFF) * invT + (b and 0xFF) * clampedT).roundToInt())
                    dst[dstRow + dstX] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                }
            }
        }
        return dst
    }

    fun applyFilters(
        src: IntArray,
        width: Int,
        height: Int,
        filters: FilterParams,
        out: IntArray? = null
    ): IntArray {
        val len = width * height
        val dst = if (out != null && out.size == len) out else IntArray(len)
        val noFilters = filters.brightness == 0 && filters.contrast == 0 &&
            filters.saturation == 0 && filters.sharpness == 0 && filters.noiseReduction == 0
        if (noFilters) {
            System.arraycopy(src, 0, dst, 0, len)
            return dst
        }

        val brightnessOffset = (filters.brightness / 100f) * 85f
        val contrastFactor = ((filters.contrast + 100) / 100.0).pow(1.35).toFloat()
        val satFactor = (1f + filters.saturation / 100f).coerceAtLeast(0f)

        for (i in 0 until len) {
            val px = src[i]
            var r = (((px ushr 16) and 0xFF) - 128f) * contrastFactor + 128f + brightnessOffset
            var g = (((px ushr 8) and 0xFF) - 128f) * contrastFactor + 128f + brightnessOffset
            var b = ((px and 0xFF) - 128f) * contrastFactor + 128f + brightnessOffset
            if (filters.saturation != 0) {
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                r = lum + (r - lum) * satFactor
                g = lum + (g - lum) * satFactor
                b = lum + (b - lum) * satFactor
            }
            dst[i] = (0xFF shl 24) or
                (clampByte(r.roundToInt()) shl 16) or
                (clampByte(g.roundToInt()) shl 8) or
                clampByte(b.roundToInt())
        }

        if ((filters.noiseReduction > 0 || filters.sharpness > 0) && width >= 3 && height >= 3) {
            val work = dst.copyOf()
            val denoise = (filters.noiseReduction / 100f).coerceIn(0f, 1f)
            val denoiseThresh = 28f + denoise * 28f
            val sharpen = (filters.sharpness / 100f) * 1.15f

            for (y in 1 until height - 1) {
                val row = y * width
                for (x in 1 until width - 1) {
                    val idx = row + x
                    val c = work[idx]
                    val u = work[idx - width]
                    val d = work[idx + width]
                    val l = work[idx - 1]
                    val ri = work[idx + 1]

                    val rOut = spatialChannel(
                        (c ushr 16) and 0xFF, (u ushr 16) and 0xFF, (d ushr 16) and 0xFF,
                        (l ushr 16) and 0xFF, (ri ushr 16) and 0xFF, denoise, denoiseThresh, sharpen
                    )
                    val gOut = spatialChannel(
                        (c ushr 8) and 0xFF, (u ushr 8) and 0xFF, (d ushr 8) and 0xFF,
                        (l ushr 8) and 0xFF, (ri ushr 8) and 0xFF, denoise, denoiseThresh, sharpen
                    )
                    val bOut = spatialChannel(
                        c and 0xFF, u and 0xFF, d and 0xFF,
                        l and 0xFF, ri and 0xFF, denoise, denoiseThresh, sharpen
                    )
                    dst[idx] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                }
            }
        }
        return dst
    }

    private fun spatialChannel(
        center: Int, up: Int, down: Int, left: Int, right: Int,
        denoise: Float, threshold: Float, sharpen: Float
    ): Int {
        val avg = (up + down + left + right) * 0.25f
        var v = center.toFloat()
        if (denoise > 0f) {
            val diff = abs(v - avg)
            if (diff < threshold) {
                val blend = denoise * (1f - diff / threshold) * 0.65f
                v = v * (1f - blend) + avg * blend
            }
        }
        if (sharpen > 0f) {
            v += (v - avg) * sharpen
        }
        return clampByte(v.roundToInt())
    }
}
