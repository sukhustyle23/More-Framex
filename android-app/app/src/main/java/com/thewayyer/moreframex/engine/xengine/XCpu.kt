package com.thewayyer.moreframex.engine.xengine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.floor

/**
 * X-CPU: Multi-core coroutine row-striped processing backend and zero-allocation
 * pixel format converters (ARGB <-> NV12, bilinear scaling).
 */
object XCpu {

    suspend fun processRows(
        height: Int,
        workerCount: Int,
        block: (startY: Int, endYExclusive: Int) -> Unit
    ) {
        val workers = workerCount.coerceIn(1, 8)
        if (workers <= 1 || height < 64) {
            block(0, height)
            return
        }
        val chunk = (height + workers - 1) / workers
        coroutineScope {
            (0 until workers).map { idx ->
                val start = idx * chunk
                val end = (start + chunk).coerceAtMost(height)
                async(Dispatchers.Default) {
                    if (start < end) block(start, end)
                }
            }.awaitAll()
        }
    }

    fun argbToNv12(argb: IntArray, width: Int, height: Int, out: ByteArray) {
        val frameSize = width * height
        val expected = frameSize * 3 / 2
        if (out.size < expected) return
        for (j in 0 until height) {
            val rowOff = j * width
            var yIdx = rowOff
            val uvRowOff = frameSize + (j / 2) * width
            for (i in 0 until width) {
                val px = argb[rowOff + i]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIdx++] = y.coerceIn(0, 255).toByte()
                if ((j and 1) == 0 && (i and 1) == 0) {
                    val uvIdx = uvRowOff + i
                    if (uvIdx + 1 < out.size) {
                        val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                        val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                        out[uvIdx] = u.coerceIn(0, 255).toByte()
                        out[uvIdx + 1] = v.coerceIn(0, 255).toByte()
                    }
                }
            }
        }
    }

    /**
     * Converts semi-planar/planar YUV_420_888 into packed ARGB IntArray without per-frame allocations.
     */
    fun yuv420ToArgb(
        yBytes: ByteArray,
        uBytes: ByteArray,
        vBytes: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        outArgb: IntArray
    ) {
        for (j in 0 until height) {
            val yRow = j * yRowStride
            val uvRow = (j shr 1) * uvRowStride
            val dstRow = j * width
            for (i in 0 until width) {
                val yIndex = yRow + i
                val uvIndex = uvRow + (i shr 1) * uvPixelStride
                val yVal = (if (yIndex < yBytes.size) yBytes[yIndex].toInt() and 0xFF else 16) - 16
                val uVal = (if (uvIndex < uBytes.size) uBytes[uvIndex].toInt() and 0xFF else 128) - 128
                val vVal = (if (uvIndex < vBytes.size) vBytes[uvIndex].toInt() and 0xFF else 128) - 128
                val yScaled = 1192 * yVal.coerceAtLeast(0)
                val r = (yScaled + 1634 * vVal) shr 10
                val g = (yScaled - 833 * vVal - 400 * uVal) shr 10
                val b = (yScaled + 2066 * uVal) shr 10
                outArgb[dstRow + i] = (0xFF shl 24) or
                    (r.coerceIn(0, 255) shl 16) or
                    (g.coerceIn(0, 255) shl 8) or
                    b.coerceIn(0, 255)
            }
        }
    }

    /**
     * Reusable bilinear ARGB scaler avoiding Bitmap.createScaledBitmap allocation storms.
     */
    fun scaleArgbBilinear(
        src: IntArray,
        srcW: Int,
        srcH: Int,
        dst: IntArray,
        dstW: Int,
        dstH: Int
    ) {
        if (srcW == dstW && srcH == dstH) {
            System.arraycopy(src, 0, dst, 0, minOf(src.size, dst.size))
            return
        }
        val xRatio = if (dstW > 1) (srcW - 1).toFloat() / (dstW - 1) else 0f
        val yRatio = if (dstH > 1) (srcH - 1).toFloat() / (dstH - 1) else 0f
        for (y in 0 until dstH) {
            val fy = y * yRatio
            val y0 = floor(fy).toInt().coerceIn(0, srcH - 1)
            val y1 = (y0 + 1).coerceAtMost(srcH - 1)
            val wy = fy - y0
            val invWy = 1f - wy
            val row0 = y0 * srcW
            val row1 = y1 * srcW
            val dstRow = y * dstW
            for (x in 0 until dstW) {
                val fx = x * xRatio
                val x0 = floor(fx).toInt().coerceIn(0, srcW - 1)
                val x1 = (x0 + 1).coerceAtMost(srcW - 1)
                val wx = fx - x0
                val invWx = 1f - wx

                val p00 = src[row0 + x0]
                val p10 = src[row0 + x1]
                val p01 = src[row1 + x0]
                val p11 = src[row1 + x1]

                val w00 = invWx * invWy
                val w10 = wx * invWy
                val w01 = invWx * wy
                val w11 = wx * wy

                val r = (((p00 ushr 16) and 0xFF) * w00 + ((p10 ushr 16) and 0xFF) * w10 +
                    ((p01 ushr 16) and 0xFF) * w01 + ((p11 ushr 16) and 0xFF) * w11).toInt()
                val g = (((p00 ushr 8) and 0xFF) * w00 + ((p10 ushr 8) and 0xFF) * w10 +
                    ((p01 ushr 8) and 0xFF) * w01 + ((p11 ushr 8) and 0xFF) * w11).toInt()
                val b = ((p00 and 0xFF) * w00 + (p10 and 0xFF) * w10 +
                    (p01 and 0xFF) * w01 + (p11 and 0xFF) * w11).toInt()

                dst[dstRow + x] = (0xFF shl 24) or
                    (r.coerceIn(0, 255) shl 16) or
                    (g.coerceIn(0, 255) shl 8) or
                    b.coerceIn(0, 255)
            }
        }
    }
}
