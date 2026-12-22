package com.thewayyer.moreframex.engine.xengine

/**
 * X-Memory: Bounded, thread-safe primitive array pool and Java heap headroom guard.
 * Eliminates repeated 4K/1080p array allocations that trigger GC thrashing and OOM crashes.
 */
object XMemory {

    enum class PressureLevel(val label: String) {
        LOW("Optimal"),
        MODERATE("Moderate"),
        HIGH("High Pressure"),
        CRITICAL("Critical — Clamping")
    }

    data class MemorySnapshot(
        val usedHeapMb: Long,
        val maxHeapMb: Long,
        val freeHeapMb: Long,
        val poolBytes: Long,
        val poolCapBytes: Long,
        val reuseHits: Long,
        val allocations: Long,
        val pressure: PressureLevel
    )

    private val lock = Any()
    private val intPools = HashMap<Int, ArrayDeque<IntArray>>()
    private val bytePools = HashMap<Int, ArrayDeque<ByteArray>>()
    private var currentPoolBytes: Long = 0L
    private var reuseHits: Long = 0L
    private var allocations: Long = 0L

    fun maxPoolBudgetBytes(maxHeapBytes: Long = Runtime.getRuntime().maxMemory()): Long {
        val thirtyFivePct = (maxHeapBytes * 35L) / 100L
        return thirtyFivePct.coerceIn(24L * 1024L * 1024L, 256L * 1024L * 1024L)
    }

    fun acquireIntArray(size: Int): IntArray {
        require(size >= 0) { "Array size must be non-negative: $size" }
        synchronized(lock) {
            val deque = intPools[size]
            if (deque != null && deque.isNotEmpty()) {
                val arr = deque.removeLast()
                currentPoolBytes -= size.toLong() * 4L
                reuseHits++
                return arr
            }
            allocations++
        }
        return IntArray(size)
    }

    fun releaseIntArray(array: IntArray?) {
        if (array == null) return
        val bytes = array.size.toLong() * 4L
        val cap = maxPoolBudgetBytes()
        if (bytes <= 0L || bytes > cap / 2L) return
        synchronized(lock) {
            if (currentPoolBytes + bytes <= cap) {
                val deque = intPools.getOrPut(array.size) { ArrayDeque() }
                if (deque.size < 4) {
                    deque.addLast(array)
                    currentPoolBytes += bytes
                }
            }
        }
    }

    fun acquireByteArray(size: Int): ByteArray {
        require(size >= 0) { "Array size must be non-negative: $size" }
        synchronized(lock) {
            val deque = bytePools[size]
            if (deque != null && deque.isNotEmpty()) {
                val arr = deque.removeLast()
                currentPoolBytes -= size.toLong()
                reuseHits++
                return arr
            }
            allocations++
        }
        return ByteArray(size)
    }

    fun releaseByteArray(array: ByteArray?) {
        if (array == null) return
        val bytes = array.size.toLong()
        val cap = maxPoolBudgetBytes()
        if (bytes <= 0L || bytes > cap / 2L) return
        synchronized(lock) {
            if (currentPoolBytes + bytes <= cap) {
                val deque = bytePools.getOrPut(array.size) { ArrayDeque() }
                if (deque.size < 4) {
                    deque.addLast(array)
                    currentPoolBytes += bytes
                }
            }
        }
    }

    /**
     * Estimates peak working-set bytes required for the video processing pipeline
     * (3 ARGB frames + 1 work + 1 filter + 1 temporal history + 2 luma + 1 NV12 buffer).
     */
    fun estimatePipelineWorkingSetBytes(width: Int, height: Int, includeFlow: Boolean): Long {
        val pixels = width.toLong() * height.toLong()
        val intBuffers = if (includeFlow) 5L else 4L
        val byteBuffers = if (includeFlow) 2L else 0L
        val nv12Bytes = (pixels * 3L) / 2L
        return pixels * (intBuffers * 4L + byteBuffers) + nv12Bytes
    }

    /**
     * Clamps output resolution cap automatically so the working set stays within
     * safe heap headroom (~50% of available heap) and avoids OutOfMemoryError.
     */
    fun recommendSafeResolutionCap(
        srcW: Int,
        srcH: Int,
        requestedCap: Int,
        availableHeapBytes: Long,
        includeFlow: Boolean
    ): Int {
        val safeBudget = (availableHeapBytes * 0.72).toLong().coerceAtLeast(32L * 1024L * 1024L)
        val candidates = listOf(requestedCap, 1440, 1080, 720, 480, 360)
            .filter { it <= requestedCap }
            .distinct()
            .sortedDescending()

        for (cap in candidates) {
            val scale = if (srcH > cap) cap.toDouble() / srcH.coerceAtLeast(1) else 1.0
            val w = (srcW * scale).toInt().coerceAtLeast(16)
            val h = (srcH * scale).toInt().coerceAtLeast(16)
            if (estimatePipelineWorkingSetBytes(w, h, includeFlow) <= safeBudget) {
                return cap
            }
        }
        return 360
    }

    fun availableHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        return (rt.maxMemory() - used).coerceAtLeast(0L)
    }

    fun snapshot(): MemorySnapshot {
        val rt = Runtime.getRuntime()
        val maxB = rt.maxMemory().coerceAtLeast(1L)
        val usedB = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val freeB = (maxB - usedB).coerceAtLeast(0L)
        val ratio = usedB.toDouble() / maxB.toDouble()
        val pressure = when {
            ratio >= 0.85 -> PressureLevel.CRITICAL
            ratio >= 0.70 -> PressureLevel.HIGH
            ratio >= 0.50 -> PressureLevel.MODERATE
            else -> PressureLevel.LOW
        }
        val (pBytes, hits, allocs) = synchronized(lock) {
            Triple(currentPoolBytes, reuseHits, allocations)
        }
        return MemorySnapshot(
            usedHeapMb = usedB / (1024L * 1024L),
            maxHeapMb = maxB / (1024L * 1024L),
            freeHeapMb = freeB / (1024L * 1024L),
            poolBytes = pBytes,
            poolCapBytes = maxPoolBudgetBytes(maxB),
            reuseHits = hits,
            allocations = allocs,
            pressure = pressure
        )
    }

    fun trim() {
        synchronized(lock) {
            intPools.clear()
            bytePools.clear()
            currentPoolBytes = 0L
        }
    }

    fun resetStatsForTesting() {
        synchronized(lock) {
            intPools.clear()
            bytePools.clear()
            currentPoolBytes = 0L
            reuseHits = 0L
            allocations = 0L
        }
    }
}
