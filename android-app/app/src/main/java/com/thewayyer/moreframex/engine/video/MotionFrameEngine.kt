package com.thewayyer.moreframex.engine.video

import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.engine.xengine.FlowVector
import com.thewayyer.moreframex.engine.xengine.XEnhance
import com.thewayyer.moreframex.engine.xengine.XFlow
import com.thewayyer.moreframex.engine.xengine.XInterpolate

data class MotionVector(
    val blockX: Int,
    val blockY: Int,
    val dx: Int,
    val dy: Int,
    val sad: Int,
    val confidence: Float = 1f
)

/**
 * Compatibility facade delegating to the unified X-Engine modules
 * (X-Flow, X-Interpolate, X-Enhance) with zero duplicated math.
 */
object MotionFrameEngine {

    fun computeLuma(argb: IntArray, width: Int, height: Int, out: ByteArray? = null): ByteArray =
        XFlow.computeLuma(argb, width, height, out)

    fun estimateMotionVectors(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        height: Int,
        blockSize: Int = 16,
        searchRadius: Int = 8,
        coarseStep: Int = 2
    ): List<MotionVector> =
        XFlow.estimateBidirectionalFlow(lumaA, lumaB, width, height, blockSize, searchRadius, coarseStep)
            .map { MotionVector(it.blockX, it.blockY, it.dx, it.dy, it.sad, it.confidence) }

    fun blendFrames(frameA: IntArray, frameB: IntArray, t: Float, out: IntArray? = null): IntArray =
        XInterpolate.blendFrames(frameA, frameB, t, out)

    fun interpolateFrames(
        frameA: IntArray,
        frameB: IntArray,
        vectors: List<MotionVector>,
        width: Int,
        height: Int,
        blockSize: Int,
        t: Float,
        out: IntArray? = null
    ): IntArray = XInterpolate.synthesizeFrame(
        frameA = frameA,
        frameB = frameB,
        vectors = vectors.map { FlowVector(it.blockX, it.blockY, it.dx, it.dy, it.sad, it.confidence) },
        width = width,
        height = height,
        blockSize = blockSize,
        t = t,
        sceneCutDetected = false,
        out = out
    )

    fun applyFilters(
        src: IntArray,
        width: Int,
        height: Int,
        filters: FilterParams,
        out: IntArray? = null
    ): IntArray = XEnhance.applyEnhancements(src, width, height, filters, out)
}
