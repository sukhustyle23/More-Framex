package com.thewayyer.moreframex

import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.engine.xengine.FlowVector
import com.thewayyer.moreframex.engine.xengine.XCpu
import com.thewayyer.moreframex.engine.xengine.XEnhance
import com.thewayyer.moreframex.engine.xengine.XFlow
import com.thewayyer.moreframex.engine.xengine.XInterpolate
import com.thewayyer.moreframex.engine.xengine.XMemory
import com.thewayyer.moreframex.engine.xengine.XThermal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Comprehensive JVM unit test suite for MORE FRAMEX X-ENGINE modules.
 */
class XEngineTest {

    @Test
    fun frameCountCalculationsMatch2x3x4xModes() {
        assertEquals(0, XInterpolate.intermediateFrameCount(1))
        assertEquals(1, XInterpolate.intermediateFrameCount(2))
        assertEquals(2, XInterpolate.intermediateFrameCount(3))
        assertEquals(3, XInterpolate.intermediateFrameCount(4))

        assertEquals(10, XInterpolate.totalOutputFrameCount(10, 1))
        assertEquals(19, XInterpolate.totalOutputFrameCount(10, 2))
        assertEquals(28, XInterpolate.totalOutputFrameCount(10, 3))
        assertEquals(37, XInterpolate.totalOutputFrameCount(10, 4))
    }

    @Test
    fun intermediateTimestampsAreStrictlyMonotonic() {
        for (mult in listOf(2, 3, 4)) {
            val pts = XInterpolate.computeIntermediateTimestampsUs(0L, 33_333L, mult)
            assertEquals(mult - 1, pts.size)
            var prev = 0L
            for (t in pts) {
                assertTrue("Expected $t > $prev for ${mult}x", t > prev)
                assertTrue("Expected $t < 33333 for ${mult}x", t < 33_333L)
                prev = t
            }
        }
    }

    @Test
    fun xFlowDetectsShiftAndHighConfidenceOnConsistentBlock() {
        val w = 64
        val h = 48
        val a = syntheticBox(w, h, 16, 16)
        val b = syntheticBox(w, h, 22, 16)
        val la = XFlow.computeLuma(a, w, h)
        val lb = XFlow.computeLuma(b, w, h)
        assertFalse(XFlow.isSceneCut(la, lb))
        val vecs = XFlow.estimateBidirectionalFlow(la, lb, w, h, 16, 8, 2)
        val mv = vecs.first { it.blockX == 16 && it.blockY == 16 }
        assertTrue("Expected dx near 6, got ${mv.dx}", mv.dx in 4..8)
        assertTrue("Expected dy near 0, got ${mv.dy}", abs(mv.dy) <= 1)
        assertTrue("Expected non-zero confidence, got ${mv.confidence}", mv.confidence >= 0.4f)
    }

    @Test
    fun xFlowDetectsSceneCutOnHardTransition() {
        val w = 32
        val h = 32
        val dark = IntArray(w * h) { 0xFF101010.toInt() }
        val bright = IntArray(w * h) { 0xFFEFEFEF.toInt() }
        assertTrue(XFlow.isSceneCut(XFlow.computeLuma(dark, w, h), XFlow.computeLuma(bright, w, h)))
    }

    @Test
    fun xInterpolateProducesGenuineIntermediateFrameNotDuplicate() {
        val w = 64
        val h = 48
        val a = syntheticBox(w, h, 16, 16)
        val b = syntheticBox(w, h, 24, 16)
        val vecs = listOf(FlowVector(16, 16, 8, 0, 100, 1f))
        val mid = XInterpolate.synthesizeFrame(a, b, vecs, w, h, 16, 0.5f, false)
        var diffA = 0
        var diffB = 0
        for (i in a.indices) {
            if (mid[i] != a[i]) diffA++
            if (mid[i] != b[i]) diffB++
        }
        assertTrue("Intermediate frame must differ from frame A", diffA > 0)
        assertTrue("Intermediate frame must differ from frame B", diffB > 0)
    }

    @Test
    fun xEnhanceTemporalDenoiseReducesStaticNoiseWithoutMutatingNeutral() {
        val neutral = IntArray(16) { 0xFF406080.toInt() }
        val kept = XEnhance.applyEnhancements(neutral, 4, 4, FilterParams())
        assertEquals(neutral[0], kept[0])

        val cur = IntArray(16) { 0xFF888888.toInt() }
        val prev = IntArray(16) { 0xFF808080.toInt() }
        val smoothed = XEnhance.applyEnhancements(cur, 4, 4, FilterParams(temporalDenoise = 80), prevFrame = prev)
        val r = (smoothed[0] ushr 16) and 0xFF
        assertTrue("Expected temporal denoise between 0x80 and 0x88, got $r", r in 0x80..0x87)
    }

    @Test
    fun xMemoryPoolReusesBuffersAndClamps4kOnLowHeap() {
        XMemory.resetStatsForTesting()
        val arr1 = XMemory.acquireIntArray(1024)
        XMemory.releaseIntArray(arr1)
        val arr2 = XMemory.acquireIntArray(1024)
        assertEquals(arr1, arr2)
        assertTrue(XMemory.snapshot().reuseHits >= 1L)

        // Simulate 192 MB Java heap (typical Xiaomi Redmi Y1 / 4 GB ROM limit)
        val safeCap = XMemory.recommendSafeResolutionCap(3840, 2160, 2160, 96L * 1024L * 1024L, includeFlow = true)
        assertTrue("Expected 4K to clamp down on 96 MB free heap, got ${safeCap}p", safeCap < 2160)
        XMemory.trim()
    }

    @Test
    fun xThermalPolicyThrottlesAndPausesOnCritical() {
        val nom = XThermal.computePolicy(XThermal.ThermalSeverity.NOMINAL, 32f, 8, true)
        val sev = XThermal.computePolicy(XThermal.ThermalSeverity.SEVERE, 43f, 8, true)
        val crit = XThermal.computePolicy(XThermal.ThermalSeverity.CRITICAL, 47f, 8, true)
        assertEquals(0L, nom.throttleDelayMs)
        assertFalse(nom.shouldPause)
        assertEquals(8, nom.recommendedWorkers)
        assertTrue(sev.throttleDelayMs > nom.throttleDelayMs)
        assertEquals(2, sev.recommendedWorkers)
        assertTrue(crit.shouldPause)
    }

    @Test
    fun xCpuBilinearScaleAndNv12PackerKeepValidBounds() {
        val src = IntArray(8 * 8) { 0xFF2080E0.toInt() }
        val dst = IntArray(16 * 16)
        XCpu.scaleArgbBilinear(src, 8, 8, dst, 16, 16)
        assertEquals(0xFF2080E0.toInt(), dst[0])
        assertEquals(0xFF2080E0.toInt(), dst.last())

        val nv12 = ByteArray(16 * 16 * 3 / 2)
        XCpu.argbToNv12(dst, 16, 16, nv12)
        assertTrue(nv12.any { it.toInt() != 0 })
    }

    @Test
    fun sustained120FrameStressLoopReusesPoolWithoutGrowth() {
        XMemory.resetStatsForTesting()
        val w = 64
        val h = 48
        val len = w * h
        val a = syntheticBox(w, h, 10, 12)
        val b = syntheticBox(w, h, 14, 12)
        val lumaA = XMemory.acquireByteArray(len)
        val lumaB = XMemory.acquireByteArray(len)
        val work = XMemory.acquireIntArray(len)
        val scratch = XMemory.acquireIntArray(len)
        val vecs = ArrayList<FlowVector>(32)
        val filters = FilterParams(contrast = 8, sharpness = 20, temporalDenoise = 20)

        try {
            repeat(120) {
                XFlow.computeLuma(a, w, h, lumaA)
                XFlow.computeLuma(b, w, h, lumaB)
                XFlow.estimateBidirectionalFlow(lumaA, lumaB, w, h, 16, 6, 2, vecs)
                XInterpolate.synthesizeFrame(a, b, vecs, w, h, 16, 0.5f, false, work)
                XEnhance.applyEnhancements(work, w, h, filters, work, scratch, a)
            }
        } finally {
            XMemory.releaseByteArray(lumaA)
            XMemory.releaseByteArray(lumaB)
            XMemory.releaseIntArray(work)
            XMemory.releaseIntArray(scratch)
        }
        val snap = XMemory.snapshot()
        assertEquals("Expected exactly 4 initial buffer allocations", 4L, snap.allocations)
        assertTrue("Pool bytes should stay bounded", snap.poolBytes <= snap.poolCapBytes)
        XMemory.trim()
    }

    private fun syntheticBox(w: Int, h: Int, bx: Int, by: Int): IntArray =
        IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val inBox = x in bx until (bx + 12) && y in by until (by + 12)
            val v = if (inBox) 235 else (24 + ((x xor y) and 15))
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
}
