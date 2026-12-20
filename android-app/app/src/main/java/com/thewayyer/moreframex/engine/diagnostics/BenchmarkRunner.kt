package com.thewayyer.moreframex.engine.diagnostics

import com.thewayyer.moreframex.domain.BenchmarkRecord
import com.thewayyer.moreframex.domain.BenchmarkStageResult
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.engine.video.MotionFrameEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BenchmarkRunner {

    suspend fun run(
        width: Int = 320,
        height: Int = 180,
        blockSize: Int = 16,
        searchRadius: Int = 8,
        iterations: Int = 4,
        profileName: String = "Balanced"
    ): BenchmarkRecord = withContext(Dispatchers.Default) {
        val frameA = syntheticArgb(width, height, 0)
        val frameB = syntheticArgb(width, height, 6)
        val lumaA = MotionFrameEngine.computeLuma(frameA, width, height)
        val lumaB = MotionFrameEngine.computeLuma(frameB, width, height)
        val work = IntArray(width * height)
        val safeIter = iterations.coerceAtLeast(1)

        val meStart = System.nanoTime()
        var vectors = MotionFrameEngine.estimateMotionVectors(lumaA, lumaB, width, height, blockSize, searchRadius)
        repeat(safeIter - 1) {
            vectors = MotionFrameEngine.estimateMotionVectors(lumaA, lumaB, width, height, blockSize, searchRadius)
        }
        val meMs = (System.nanoTime() - meStart) / 1e6

        val intStart = System.nanoTime()
        repeat(safeIter) {
            MotionFrameEngine.interpolateFrames(frameA, frameB, vectors, width, height, blockSize, 0.5f, work)
        }
        val intMs = (System.nanoTime() - intStart) / 1e6

        val blendStart = System.nanoTime()
        repeat(safeIter) {
            MotionFrameEngine.blendFrames(frameA, frameB, 0.5f, work)
        }
        val blendMs = (System.nanoTime() - blendStart) / 1e6

        val filtStart = System.nanoTime()
        val filters = FilterParams(brightness = 6, contrast = 12, saturation = 8, sharpness = 30, noiseReduction = 20)
        repeat(safeIter) {
            MotionFrameEngine.applyFilters(frameA, width, height, filters, work)
        }
        val filtMs = (System.nanoTime() - filtStart) / 1e6

        BenchmarkRecord(
            timestampMs = System.currentTimeMillis(),
            width = width,
            height = height,
            profileName = profileName,
            stages = listOf(
                stage("Motion Estimation", meMs, safeIter),
                stage("Bidirectional Interpolation", intMs, safeIter),
                stage("Frame Blending Fallback", blendMs, safeIter),
                stage("Enhancement Filter Chain", filtMs, safeIter)
            )
        )
    }

    private fun stage(label: String, totalMs: Double, iterations: Int): BenchmarkStageResult {
        val avg = (totalMs / iterations).coerceAtLeast(0.01)
        val fps = 1000.0 / avg
        return BenchmarkStageResult(
            label = label,
            avgMsPerFrame = (avg * 100).toInt() / 100.0,
            fps = (fps * 10).toInt() / 10.0,
            iterations = iterations
        )
    }

    private fun syntheticArgb(width: Int, height: Int, shiftX: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val inBox = x in (width / 4 + shiftX) until (width / 4 + shiftX + 24) &&
                    y in (height / 3) until (height / 3 + 24)
                val v = if (inBox) 220 else (30 + ((x xor y) and 15))
                out[y * width + x] = (0xFF shl 24) or (v shl 16) or ((if (inBox) 160 else v) shl 8) or (if (inBox) 40 else v)
            }
        }
        return out
    }
}
