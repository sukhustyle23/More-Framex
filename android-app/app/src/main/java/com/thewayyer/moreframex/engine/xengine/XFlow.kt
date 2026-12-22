package com.thewayyer.moreframex.engine.xengine

import kotlin.math.abs

/**
 * Motion vector enriched with forward-backward consistency occlusion confidence (0f..1f).
 */
data class FlowVector(
    val blockX: Int,
    val blockY: Int,
    val dx: Int,
    val dy: Int,
    val sad: Int,
    val confidence: Float = 1f
)

/**
 * X-Flow: Hierarchical coarse-to-fine block matching with bidirectional
 * forward-backward consistency occlusion detection and scene-cut gating.
 *
 * Pure Kotlin primitive-array math — works offline on all Android CPUs with zero ML model deps.
 */
object XFlow {

    const val SCENE_CUT_MAD_THRESHOLD = 46f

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

    /** Mean absolute luma difference (0..255) for scene-cut detection. */
    fun computeMeanAbsDiff(lumaA: ByteArray, lumaB: ByteArray, sampleStride: Int = 8): Float {
        val len = minOf(lumaA.size, lumaB.size)
        if (len <= 0) return 0f
        val stride = sampleStride.coerceAtLeast(1)
        var sum = 0L
        var count = 0L
        var i = 0
        while (i < len) {
            val a = lumaA[i].toInt() and 0xFF
            val b = lumaB[i].toInt() and 0xFF
            sum += abs(a - b)
            count++
            i += stride
        }
        return if (count > 0L) sum.toFloat() / count.toFloat() else 0f
    }

    fun isSceneCut(lumaA: ByteArray, lumaB: ByteArray): Boolean =
        computeMeanAbsDiff(lumaA, lumaB) >= SCENE_CUT_MAD_THRESHOLD

    /**
     * Estimates forward motion vectors from frame A to frame B, then performs a fast
     * reverse verification match from B to A to derive per-block occlusion confidence.
     */
    fun estimateBidirectionalFlow(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        height: Int,
        blockSize: Int = 16,
        searchRadius: Int = 8,
        coarseStep: Int = 2,
        outVectors: MutableList<FlowVector>? = null
    ): List<FlowVector> {
        val safeBlock = blockSize.coerceIn(8, 32)
        val safeRadius = searchRadius.coerceIn(2, 16)
        val cols = (width / safeBlock).coerceAtLeast(0)
        val rows = (height / safeBlock).coerceAtLeast(0)
        val vectors = outVectors?.also { it.clear() } ?: ArrayList(cols * rows)

        val maxX = width - safeBlock
        val maxY = height - safeBlock
        if (maxX < 0 || maxY < 0) return vectors

        val highErrorThreshold = safeBlock * safeBlock * 45

        var by = 0
        while (by <= maxY) {
            var bx = 0
            while (bx <= maxX) {
                val (fwdDx, fwdDy, fwdSad) = matchBlock(
                    src = lumaA,
                    ref = lumaB,
                    width = width,
                    bx = bx,
                    by = by,
                    maxX = maxX,
                    maxY = maxY,
                    blockSize = safeBlock,
                    searchRadius = safeRadius,
                    coarseStep = coarseStep
                )

                val confidence = if (fwdDx == 0 && fwdDy == 0) {
                    if (fwdSad > highErrorThreshold) 0.45f else 1f
                } else {
                    val targetX = (bx + fwdDx).coerceIn(0, maxX)
                    val targetY = (by + fwdDy).coerceIn(0, maxY)
                    val (bwdDx, bwdDy, _) = matchBlock(
                        src = lumaB,
                        ref = lumaA,
                        width = width,
                        bx = targetX,
                        by = targetY,
                        maxX = maxX,
                        maxY = maxY,
                        blockSize = safeBlock,
                        searchRadius = (safeRadius / 2 + 2).coerceAtLeast(4),
                        coarseStep = coarseStep
                    )
                    // Forward + backward vectors should cancel (~0) on non-occluded surfaces.
                    val consistencyErr = abs(fwdDx + bwdDx) + abs(fwdDy + bwdDy)
                    val sadPenalty = if (fwdSad > highErrorThreshold) 0.55f else 1f
                    val fbConfidence = when {
                        consistencyErr <= 1 -> 1f
                        consistencyErr <= 3 -> 0.72f
                        consistencyErr <= 5 -> 0.42f
                        else -> 0.15f // Likely occlusion / disocclusion
                    }
                    (fbConfidence * sadPenalty).coerceIn(0f, 1f)
                }

                vectors.add(FlowVector(bx, by, fwdDx, fwdDy, fwdSad, confidence))
                bx += safeBlock
            }
            by += safeBlock
        }
        return vectors
    }

    private data class MatchResult(val dx: Int, val dy: Int, val sad: Int)

    private fun matchBlock(
        src: ByteArray,
        ref: ByteArray,
        width: Int,
        bx: Int,
        by: Int,
        maxX: Int,
        maxY: Int,
        blockSize: Int,
        searchRadius: Int,
        coarseStep: Int
    ): MatchResult {
        var bestDx = 0
        var bestDy = 0
        var bestSad = blockSad(src, ref, width, bx, by, bx, by, blockSize)

        if (bestSad <= blockSize * blockSize * 2) {
            return MatchResult(0, 0, bestSad)
        }

        val step = coarseStep.coerceAtLeast(1)
        var dy = -searchRadius
        while (dy <= searchRadius) {
            val refY = by + dy
            if (refY in 0..maxY) {
                var dx = -searchRadius
                while (dx <= searchRadius) {
                    if (dx != 0 || dy != 0) {
                        val refX = bx + dx
                        if (refX in 0..maxX) {
                            val sad = blockSad(src, ref, width, bx, by, refX, refY, blockSize)
                            if (sad < bestSad) {
                                bestSad = sad
                                bestDx = dx
                                bestDy = dy
                            }
                        }
                    }
                    dx += step
                }
            }
            dy += step
        }

        if (step > 1) {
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
                    val sad = blockSad(src, ref, width, bx, by, refX, refY, blockSize)
                    if (sad < bestSad) {
                        bestSad = sad
                        bestDx = candDx
                        bestDy = candDy
                    }
                }
            }
        }

        return MatchResult(bestDx, bestDy, bestSad)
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
        val innerStride = if (blockSize >= 16) 2 else 1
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
}
