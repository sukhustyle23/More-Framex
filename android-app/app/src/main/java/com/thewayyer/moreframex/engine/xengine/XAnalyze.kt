package com.thewayyer.moreframex.engine.xengine

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.WindowManager
import com.thewayyer.moreframex.domain.BenchmarkRecord
import com.thewayyer.moreframex.domain.BenchmarkStageResult
import com.thewayyer.moreframex.domain.CodecCapabilityEntry
import com.thewayyer.moreframex.domain.DiagnosticMetric
import com.thewayyer.moreframex.domain.EncoderCapabilitySummary
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.MetricAvailability
import com.thewayyer.moreframex.domain.VideoCodecOption
import com.thewayyer.moreframex.domain.XBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DecimalFormat

/**
 * X-Analyze: Asynchronous hardware capability discovery, automatic backend selection,
 * multi-stage processing benchmark, and sustained memory/stability stress test.
 */
object XAnalyze {

    private val fmt1 = DecimalFormat("#,##0.0")

    data class StabilityReport(
        val framesProcessed: Int,
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val avgFps: Double,
        val startHeapMb: Long,
        val endHeapMb: Long,
        val heapDeltaMb: Long,
        val poolReuseHits: Long,
        val poolAllocations: Long,
        val passed: Boolean,
        val note: String
    )

    suspend fun detectEncoders(context: Context): EncoderCapabilitySummary = withContext(Dispatchers.Default) {
        val entries = mutableListOf<CodecCapabilityEntry>()
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var maxW = 640
        var maxH = 480
        var maxFps = 30

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            for (codecOption in VideoCodecOption.entries) {
                if (!info.supportedTypes.any { it.equals(codecOption.mimeType, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(codecOption.mimeType) }.getOrNull() ?: continue
                val vCaps = caps.videoCapabilities ?: continue

                val wUpper = vCaps.supportedWidths.upper
                val hUpper = vCaps.supportedHeights.upper
                val hw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true)
                }

                val s1080p120 = runCatching { vCaps.areSizeAndRateSupported(1920, 1080, 120.0) }.getOrDefault(false)
                val s1440p60 = runCatching { vCaps.areSizeAndRateSupported(2560, 1440, 60.0) }.getOrDefault(false)
                val s1440p120 = runCatching { vCaps.areSizeAndRateSupported(2560, 1440, 120.0) }.getOrDefault(false)
                val s4k30 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 30.0) }.getOrDefault(false)
                val s4k60 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 60.0) }.getOrDefault(false)
                val s4k120 = runCatching { vCaps.areSizeAndRateSupported(3840, 2160, 120.0) }.getOrDefault(false)

                if (wUpper > maxW || hUpper > maxH) {
                    maxW = maxOf(maxW, wUpper)
                    maxH = maxOf(maxH, hUpper)
                }
                when {
                    s1080p120 || s1440p120 || s4k120 -> maxFps = maxOf(maxFps, 120)
                    s1440p60 || s4k60 || runCatching { vCaps.areSizeAndRateSupported(1920, 1080, 60.0) }.getOrDefault(false) ->
                        maxFps = maxOf(maxFps, 60)
                }

                entries.add(
                    CodecCapabilityEntry(
                        codec = codecOption,
                        codecName = info.name,
                        hardwareAccelerated = hw,
                        maxWidth = wUpper,
                        maxHeight = hUpper,
                        supports1080p120 = s1080p120,
                        supports1440p60 = s1440p60,
                        supports1440p120 = s1440p120,
                        supports4k30 = s4k30,
                        supports4k60 = s4k60,
                        supports4k120 = s4k120
                    )
                )
            }
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val availRamMb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.availMem / (1024L * 1024L)
        } else 0L

        val outDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val freeStorage = runCatching { StatFs(outDir.absolutePath).availableBytes }.getOrDefault(0L)
        val thermal = XThermal.read(context, true)
        val refreshHz = readDisplayRefreshHz(context)

        EncoderCapabilitySummary(
            codecs = entries,
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            maxSupportedFps = maxFps,
            availableRamMb = availRamMb,
            availableStorageBytes = freeStorage,
            thermalStatusLabel = thermal.statusLabel,
            displayRefreshHz = refreshHz
        )
    }

    fun selectActiveBackend(preferred: XBackend, gpuCaps: XGpu.GpuCapabilities): XBackend = when (preferred) {
        XBackend.CPU_MULTICORE -> XBackend.CPU_MULTICORE
        XBackend.GPU_GLES -> if (gpuCaps.offscreenComputeReady) XBackend.GPU_GLES else XBackend.CPU_MULTICORE
        XBackend.AUTO -> if (gpuCaps.offscreenComputeReady) XBackend.GPU_GLES else XBackend.CPU_MULTICORE
    }

    suspend fun collectDiagnostics(context: Context): List<DiagnosticMetric> = withContext(Dispatchers.Default) {
        val metrics = mutableListOf<DiagnosticMetric>()
        val gpuCaps = XGpu.detectCapabilities(context)
        val thermal = XThermal.read(context, true)
        val memSnap = XMemory.snapshot()

        metrics.add(
            DiagnosticMetric(
                "cpu_cores", "CPU Architecture",
                "${Runtime.getRuntime().availableProcessors()} cores (${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"})",
                MetricAvailability.MEASURED,
                "Reported via Runtime.availableProcessors() and Build.SUPPORTED_ABIS."
            )
        )

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024.0 * 1024.0)
            val totalMb = memInfo.totalMem / (1024.0 * 1024.0)
            metrics.add(
                DiagnosticMetric(
                    "ram", "System RAM",
                    "${fmt1.format(availMb)} MB free / ${fmt1.format(totalMb)} MB",
                    MetricAvailability.MEASURED,
                    "ActivityManager.MemoryInfo (lowMemory=${memInfo.lowMemory})."
                )
            )
        }

        metrics.add(
            DiagnosticMetric(
                "java_heap", "X-Memory App Heap",
                "${memSnap.usedHeapMb} / ${memSnap.maxHeapMb} MB (${memSnap.pressure.label})",
                MetricAvailability.MEASURED,
                "Pool reuse hits: ${memSnap.reuseHits}, allocations: ${memSnap.allocations}."
            )
        )

        metrics.add(
            DiagnosticMetric(
                "gles", "OpenGL ES Backend",
                gpuCaps.glEsVersionString,
                if (gpuCaps.offscreenComputeReady) MetricAvailability.MEASURED else MetricAvailability.LIMITED,
                if (gpuCaps.offscreenComputeReady) "Eligible for X-GPU offscreen shader enhancement." else "Using X-CPU fallback."
            )
        )

        metrics.add(
            DiagnosticMetric(
                "vulkan", "Vulkan Hardware",
                if (gpuCaps.vulkanSupported) "Supported (level ${gpuCaps.vulkanLevel})" else "Not Reported",
                if (gpuCaps.vulkanSupported) MetricAvailability.MEASURED else MetricAvailability.UNAVAILABLE,
                "Checked via PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL. X-Engine uses GLES 2.0 + X-CPU today."
            )
        )

        metrics.add(
            DiagnosticMetric(
                "thermal_status", "Thermal & Battery Temp",
                "${thermal.statusLabel}${thermal.batteryTempC?.let { " (${fmt1.format(it)} °C)" } ?: ""}",
                if (thermal.severity == XThermal.ThermalSeverity.UNAVAILABLE) MetricAvailability.UNAVAILABLE else MetricAvailability.MEASURED,
                "Throttle policy: ${thermal.throttleDelayMs} ms cooldown · max ${thermal.recommendedWorkers} workers."
            )
        )

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        metrics.add(
            DiagnosticMetric(
                "storage", "Internal Storage",
                "${fmt1.format(freeGb)} GB free / ${fmt1.format(totalGb)} GB",
                MetricAvailability.MEASURED,
                "Measured via StatFs."
            )
        )

        val refreshHz = readDisplayRefreshHz(context)
        metrics.add(
            DiagnosticMetric(
                "display_hz", "Display Refresh Rate",
                if (refreshHz != null && refreshHz > 0f) "${fmt1.format(refreshHz)} Hz" else "Unavailable",
                if (refreshHz != null && refreshHz > 0f) MetricAvailability.MEASURED else MetricAvailability.UNAVAILABLE,
                "Reported display refresh rate (120 FPS video export does not require a 120 Hz screen)."
            )
        )

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val netLabel = when {
            caps == null -> "Offline (Core Engine Ready)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi (Offline Core Ready)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular (Offline Core Ready)"
            else -> "Connected (Offline Core Ready)"
        }
        metrics.add(
            DiagnosticMetric("network", "Connectivity", netLabel, MetricAvailability.MEASURED, "Core X-Engine requires zero internet or API keys.")
        )

        metrics.add(
            DiagnosticMetric(
                "npu_model", "Neural Model / NPU",
                "Not Bundled (Deterministic X-Flow Active)",
                MetricAvailability.UNAVAILABLE,
                "No RIFE/FILM weights are shipped. Uses real on-device bidirectional optical-flow interpolation."
            )
        )

        metrics.add(
            DiagnosticMetric(
                "gpu_usage", "Live GPU Utilization %",
                "Unavailable (No Public Non-Root API)",
                MetricAvailability.UNAVAILABLE,
                "Android restricts direct Adreno/Mali utilization counters without root."
            )
        )

        metrics.add(
            DiagnosticMetric(
                "game_fps", "External Game FPS Injection",
                "Blocked by Android OS",
                MetricAvailability.UNAVAILABLE,
                "Normal Android apps cannot inject frames into another game's rendering pipeline."
            )
        )

        metrics
    }

    suspend fun runBenchmark(
        width: Int = 320,
        height: Int = 180,
        blockSize: Int = 16,
        searchRadius: Int = 8,
        iterations: Int = 4,
        profileName: String = "Balanced"
    ): BenchmarkRecord = withContext(Dispatchers.Default) {
        val len = width * height
        val frameA = syntheticArgb(width, height, 0)
        val frameB = syntheticArgb(width, height, 6)
        val lumaA = XMemory.acquireByteArray(len)
        val lumaB = XMemory.acquireByteArray(len)
        val work = XMemory.acquireIntArray(len)
        val scratch = XMemory.acquireIntArray(len)
        val safeIter = iterations.coerceAtLeast(1)

        try {
            XFlow.computeLuma(frameA, width, height, lumaA)
            XFlow.computeLuma(frameB, width, height, lumaB)

            val meStart = System.nanoTime()
            var vectors = XFlow.estimateBidirectionalFlow(lumaA, lumaB, width, height, blockSize, searchRadius)
            repeat(safeIter - 1) {
                vectors = XFlow.estimateBidirectionalFlow(lumaA, lumaB, width, height, blockSize, searchRadius)
            }
            val meMs = (System.nanoTime() - meStart) / 1e6

            val intStart = System.nanoTime()
            repeat(safeIter) {
                XInterpolate.synthesizeFrame(frameA, frameB, vectors, width, height, blockSize, 0.5f, false, work)
            }
            val intMs = (System.nanoTime() - intStart) / 1e6

            val blendStart = System.nanoTime()
            repeat(safeIter) {
                XInterpolate.blendFrames(frameA, frameB, 0.5f, work)
            }
            val blendMs = (System.nanoTime() - blendStart) / 1e6

            val filtStart = System.nanoTime()
            val filters = FilterParams(brightness = 6, contrast = 12, saturation = 8, warmth = 4, sharpness = 30, noiseReduction = 20, temporalDenoise = 15)
            repeat(safeIter) {
                XEnhance.applyEnhancements(frameA, width, height, filters, work, scratch, frameB)
            }
            val filtMs = (System.nanoTime() - filtStart) / 1e6

            BenchmarkRecord(
                timestampMs = System.currentTimeMillis(),
                width = width,
                height = height,
                profileName = profileName,
                stages = listOf(
                    stage("X-Flow Bidirectional + Occlusion", meMs, safeIter),
                    stage("X-Interpolate (Bilinear Warp)", intMs, safeIter),
                    stage("Adaptive Blend Fallback", blendMs, safeIter),
                    stage("X-Enhance (Spatial + Temporal)", filtMs, safeIter)
                )
            )
        } finally {
            XMemory.releaseByteArray(lumaA)
            XMemory.releaseByteArray(lumaB)
            XMemory.releaseIntArray(work)
            XMemory.releaseIntArray(scratch)
        }
    }

    /**
     * Sustained stress test simulating a long export using X-Memory pooled buffers
     * to verify zero unbounded memory growth or crash over many frames.
     */
    suspend fun runStabilityTest(
        width: Int = 320,
        height: Int = 180,
        frames: Int = 90
    ): StabilityReport = withContext(Dispatchers.Default) {
        val len = width * height
        val startSnap = XMemory.snapshot()
        val frameA = syntheticArgb(width, height, 0)
        val frameB = syntheticArgb(width, height, 4)
        val lumaA = XMemory.acquireByteArray(len)
        val lumaB = XMemory.acquireByteArray(len)
        val outBuf = XMemory.acquireIntArray(len)
        val scratchBuf = XMemory.acquireIntArray(len)
        val vecs = ArrayList<FlowVector>(256)
        val filters = FilterParams(contrast = 8, sharpness = 22, noiseReduction = 16, temporalDenoise = 20)
        val startNs = System.nanoTime()

        try {
            for (i in 0 until frames) {
                XFlow.computeLuma(frameA, width, height, lumaA)
                XFlow.computeLuma(frameB, width, height, lumaB)
                XFlow.estimateBidirectionalFlow(lumaA, lumaB, width, height, 16, 8, 2, vecs)
                XInterpolate.synthesizeFrame(frameA, frameB, vecs, width, height, 16, 0.5f, false, outBuf)
                XEnhance.applyEnhancements(outBuf, width, height, filters, outBuf, scratchBuf, frameA)
            }
        } finally {
            XMemory.releaseByteArray(lumaA)
            XMemory.releaseByteArray(lumaB)
            XMemory.releaseIntArray(outBuf)
            XMemory.releaseIntArray(scratchBuf)
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1e6).toLong().coerceAtLeast(1L)
        val endSnap = XMemory.snapshot()
        val deltaMb = endSnap.usedHeapMb - startSnap.usedHeapMb
        val avgFps = ((frames * 1000.0) / elapsedMs).let { (it * 10).toInt() / 10.0 }
        val passed = deltaMb <= 24L
        StabilityReport(
            framesProcessed = frames,
            width = width,
            height = height,
            durationMs = elapsedMs,
            avgFps = avgFps,
            startHeapMb = startSnap.usedHeapMb,
            endHeapMb = endSnap.usedHeapMb,
            heapDeltaMb = deltaMb,
            poolReuseHits = endSnap.reuseHits - startSnap.reuseHits,
            poolAllocations = endSnap.allocations - startSnap.allocations,
            passed = passed,
            note = if (passed) "No unbounded heap growth detected across $frames frames."
            else "Heap grew by ${deltaMb} MB; lower resolution or trim X-Memory pool."
        )
    }

    private fun readDisplayRefreshHz(context: Context): Float? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.refreshRate
        } else {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.refreshRate
        }
    }.getOrNull()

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
