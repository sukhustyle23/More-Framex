package com.thewayyer.moreframex

import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.engine.video.MotionFrameEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MotionFrameEngineTest {

    @Test
    fun blendFramesProducesMidpoint() {
        val a = intArrayOf(0xFF000000.toInt())
        val b = intArrayOf(0xFFFFFFFF.toInt())
        val mid = MotionFrameEngine.blendFrames(a, b, 0.5f)
        val r = (mid[0] ushr 16) and 0xFF
        assertTrue("Expected midpoint near 128, got $r", r in 127..128)
    }

    @Test
    fun motionEstimationDetectsHorizontalShift() {
        val w = 64
        val h = 48
        val frameA = syntheticBox(w, h, 16, 16)
        val frameB = syntheticBox(w, h, 22, 16)
        val lumaA = MotionFrameEngine.computeLuma(frameA, w, h)
        val lumaB = MotionFrameEngine.computeLuma(frameB, w, h)
        val vectors = MotionFrameEngine.estimateMotionVectors(lumaA, lumaB, w, h, 16, 8, 2)
        val target = vectors.first { it.blockX == 16 && it.blockY == 16 }
        assertTrue("Expected dx near 6, got ${target.dx}", target.dx in 4..8)
        assertTrue("Expected dy near 0, got ${target.dy}", abs(target.dy) <= 1)
    }

    @Test
    fun neutralFiltersPreservePixels() {
        val src = intArrayOf(0xFF102030.toInt(), 0xFF8090A0.toInt())
        val out = MotionFrameEngine.applyFilters(src, 2, 1, FilterParams())
        assertEquals(src[0], out[0])
        assertEquals(src[1], out[1])
    }

    private fun syntheticBox(w: Int, h: Int, bx: Int, by: Int): IntArray {
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val inBox = x in bx until (bx + 12) && y in by until (by + 12)
            val v = if (inBox) 235 else (24 + ((x xor y) and 15))
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }
}
