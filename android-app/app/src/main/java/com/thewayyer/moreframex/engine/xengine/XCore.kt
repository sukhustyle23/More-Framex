package com.thewayyer.moreframex.engine.xengine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.domain.BenchmarkRecord
import com.thewayyer.moreframex.domain.CrashLogEntry
import com.thewayyer.moreframex.domain.DiagnosticMetric
import com.thewayyer.moreframex.domain.EncoderCapabilitySummary
import com.thewayyer.moreframex.domain.OptimizationMode
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.domain.ProcessingQueueItem
import com.thewayyer.moreframex.domain.QueueItemStatus
import com.thewayyer.moreframex.domain.XBackend
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.domain.XModuleInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class XCoreState(
    val status: XEngineStatus = XEngineStatus.IDLE,
    val paused: Boolean = false,
    val activeBackend: XBackend = XBackend.CPU_MULTICORE,
    val optimizationMode: OptimizationMode = OptimizationMode.AUTO,
    val gpuCaps: XGpu.GpuCapabilities? = null,
    val encoderCaps: EncoderCapabilitySummary? = null,
    val diagnostics: List<DiagnosticMetric> = emptyList(),
    val exportProgress: XExportProgress? = null,
    val fpsHistory: List<Float> = emptyList(),
    val queue: List<ProcessingQueueItem> = emptyList(),
    val activeQueueItemId: String? = null,
    val benchmarkRecord: BenchmarkRecord? = null,
    val benchmarkHistory: List<BenchmarkRecord> = emptyList(),
    val stabilityReport: XAnalyze.StabilityReport? = null,
    val beforePreview: Bitmap? = null,
    val afterPreview: Bitmap? = null,
    val history: List<ProcessingHistoryEntry> = emptyList(),
    val crashLogs: List<CrashLogEntry> = emptyList(),
    val lastMessage: String? = null,
    val memorySnapshot: XMemory.MemorySnapshot = XMemory.snapshot(),
    val thermalSnapshot: XThermal.ThermalSnapshot? = null
)

/**
 * X-Core: Central orchestration controller for all 12 MORE FRAMEX X-ENGINE modules.
 * Supports single exports, batch Processing Queue, pause/resume, cancellation,
 * low-memory trimming, and 100% offline processing. Built by Sukhman Singh / Thewayyer.
 */
class XCore(private val storage: MoreFrameXStorage) {

    private val _state = MutableStateFlow(
        XCoreState(
            benchmarkHistory = storage.loadBenchmarkHistory(),
            benchmarkRecord = storage.loadBenchmarkHistory().firstOrNull(),
            history = storage.loadHistory(),
            crashLogs = storage.loadCrashLogs()
        )
    )
    val state: StateFlow<XCoreState> = _state.asStateFlow()

    @Volatile
    private var pausedFlag: Boolean = false
    private var exportJob: Job? = null
    private var queueJob: Job? = null

    fun setOptimizationMode(mode: OptimizationMode) {
        _state.value = _state.value.copy(optimizationMode = mode)
        if (mode == OptimizationMode.LOW_MEMORY) {
            XMemory.trim()
            _state.value = _state.value.copy(memorySnapshot = XMemory.snapshot())
        }
    }

    fun pauseProcessing() {
        pausedFlag = true
        _state.value = _state.value.copy(
            paused = true,
            status = if (isJobActive()) XEngineStatus.PAUSED else _state.value.status,
            lastMessage = "Processing paused. Tap Resume to continue."
        )
    }

    fun resumeProcessing() {
        pausedFlag = false
        _state.value = _state.value.copy(
            paused = false,
            status = if (isJobActive()) XEngineStatus.PROCESSING else _state.value.status,
            lastMessage = "Processing resumed."
        )
    }

    fun isJobActive(): Boolean = exportJob?.isActive == true || queueJob?.isActive == true

    fun refreshHardware(context: Context, scope: CoroutineScope, preferredBackend: XBackend) {
        scope.launch {
            if (!isJobActive()) _state.value = _state.value.copy(status = XEngineStatus.PROBING)
            val gpuCaps = XGpu.detectCapabilities(context)
            val selectedBackend = XAnalyze.selectActiveBackend(preferredBackend, gpuCaps)
            val caps = XAnalyze.detectEncoders(context)
            val diags = XAnalyze.collectDiagnostics(context)
            val thermal = XThermal.read(context, true)
            _state.value = _state.value.copy(
                status = if (isJobActive()) _state.value.status else XEngineStatus.IDLE,
                activeBackend = selectedBackend,
                gpuCaps = gpuCaps,
                encoderCaps = caps,
                diagnostics = diags,
                thermalSnapshot = thermal,
                memorySnapshot = XMemory.snapshot()
            )
        }
    }

    fun startExport(
        context: Context,
        scope: CoroutineScope,
        inputUri: Uri,
        sourceName: String,
        config: ProcessingConfig
    ) {
        if (isJobActive()) return
        pausedFlag = false
        val effectiveCfg = applyOptimizationMode(config, _state.value.optimizationMode)
        exportJob = scope.launch {
            _state.value = _state.value.copy(
                status = XEngineStatus.PROCESSING,
                paused = false,
                exportProgress = null,
                fpsHistory = emptyList(),
                lastMessage = null
            )
            executeSingleExport(context, inputUri, sourceName, effectiveCfg, queueItemId = null)
        }
    }

    fun enqueueBatch(
        uris: List<Uri>,
        names: List<String>,
        presetName: String,
        config: ProcessingConfig
    ) {
        if (uris.isEmpty()) return
        val added = uris.mapIndexed { idx, uri ->
            ProcessingQueueItem(
                id = UUID.randomUUID().toString(),
                uriString = uri.toString(),
                displayName = names.getOrNull(idx) ?: uri.lastPathSegment ?: "video_${idx + 1}.mp4",
                presetName = presetName,
                config = config
            )
        }
        _state.value = _state.value.copy(
            queue = _state.value.queue + added,
            lastMessage = "Added ${added.size} video(s) to Processing Queue."
        )
    }

    fun removeQueueItem(id: String) {
        if (_state.value.activeQueueItemId == id && queueJob?.isActive == true) {
            cancelExport()
        }
        _state.value = _state.value.copy(queue = _state.value.queue.filterNot { it.id == id })
    }

    fun clearCompletedQueue() {
        _state.value = _state.value.copy(
            queue = _state.value.queue.filter { it.status == QueueItemStatus.PENDING || it.status == QueueItemStatus.PROCESSING }
        )
    }

    fun startQueue(context: Context, scope: CoroutineScope) {
        if (isJobActive()) return
        if (_state.value.queue.none { it.status == QueueItemStatus.PENDING }) {
            _state.value = _state.value.copy(lastMessage = "No pending videos in queue.")
            return
        }
        pausedFlag = false
        queueJob = scope.launch {
            while (true) {
                while (pausedFlag) {
                    delay(200)
                }
                val next = _state.value.queue.firstOrNull { it.status == QueueItemStatus.PENDING } ?: break
                val effectiveCfg = applyOptimizationMode(next.config, _state.value.optimizationMode)
                _state.value = _state.value.copy(
                    status = XEngineStatus.PROCESSING,
                    paused = false,
                    activeQueueItemId = next.id,
                    queue = _state.value.queue.map {
                        if (it.id == next.id) it.copy(status = QueueItemStatus.PROCESSING, progressPct = 0) else it
                    }
                )
                val uri = runCatching { Uri.parse(next.uriString) }.getOrNull()
                if (uri == null) {
                    updateQueueItem(next.id, QueueItemStatus.FAILED, 0, "Invalid video URI")
                    continue
                }
                executeSingleExport(context, uri, next.displayName, effectiveCfg, queueItemId = next.id)
                if (_state.value.status == XEngineStatus.CANCELLED) break
            }
            _state.value = _state.value.copy(activeQueueItemId = null)
        }
    }

    private suspend fun executeSingleExport(
        context: Context,
        inputUri: Uri,
        sourceName: String,
        config: ProcessingConfig,
        queueItemId: String?
    ) {
        val result = XCodec.processAndExport(context, inputUri, sourceName, config) { prog ->
            val nextHist = (_state.value.fpsHistory + prog.measuredFps.toFloat()).takeLast(36)
            _state.value = _state.value.copy(
                status = when {
                    pausedFlag -> XEngineStatus.PAUSED
                    prog.thermalLabel == "Severe" || prog.thermalLabel == "Critical" -> XEngineStatus.THROTTLED
                    else -> XEngineStatus.PROCESSING
                },
                exportProgress = prog,
                fpsHistory = nextHist,
                memorySnapshot = XMemory.snapshot(),
                thermalSnapshot = XThermal.read(context, config.thermalSafeGuard),
                queue = if (queueItemId != null) {
                    _state.value.queue.map {
                        if (it.id == queueItemId) it.copy(progressPct = prog.percent) else it
                    }
                } else _state.value.queue
            )
        }

        result.onSuccess { outcome ->
            val updatedHistory = (listOf(outcome.entry) + _state.value.history).take(40)
            storage.saveHistory(updatedHistory)
            if (queueItemId != null) updateQueueItem(queueItemId, QueueItemStatus.COMPLETED, 100, null)
            _state.value = _state.value.copy(
                status = XEngineStatus.COMPLETED,
                paused = false,
                activeBackend = outcome.usedBackend,
                history = updatedHistory,
                beforePreview = outcome.beforePreview ?: _state.value.beforePreview,
                afterPreview = outcome.afterPreview ?: _state.value.afterPreview,
                lastMessage = outcome.clampedNote ?: "Export complete (${outcome.entry.framesWritten} frames).",
                memorySnapshot = XMemory.snapshot()
            )
        }.onFailure { err ->
            val cancelled = err is CancellationException || (err.message?.contains("cancelled", ignoreCase = true) == true)
            if (!cancelled) {
                recordError("X-Codec", err.message ?: err.javaClass.simpleName)
            }
            if (queueItemId != null) {
                updateQueueItem(
                    queueItemId,
                    if (cancelled) QueueItemStatus.CANCELLED else QueueItemStatus.FAILED,
                    0,
                    err.message
                )
            }
            _state.value = _state.value.copy(
                status = if (cancelled) XEngineStatus.CANCELLED else XEngineStatus.ERROR,
                paused = false,
                lastMessage = err.message ?: if (cancelled) "Export cancelled." else "Export failed.",
                memorySnapshot = XMemory.snapshot()
            )
        }
    }

    private fun updateQueueItem(id: String, status: QueueItemStatus, pct: Int, error: String?) {
        _state.value = _state.value.copy(
            queue = _state.value.queue.map {
                if (it.id == id) it.copy(status = status, progressPct = pct, errorMessage = error) else it
            }
        )
    }

    private fun applyOptimizationMode(cfg: ProcessingConfig, mode: OptimizationMode): ProcessingConfig = when (mode) {
        OptimizationMode.AUTO -> cfg
        OptimizationMode.CPU -> cfg.copy(preferredBackend = XBackend.CPU_MULTICORE)
        OptimizationMode.GPU -> cfg.copy(preferredBackend = XBackend.GPU_GLES)
        OptimizationMode.HARDWARE_CODEC -> cfg.copy(preferredBackend = XBackend.AUTO, thermalSafeGuard = true)
        OptimizationMode.LOW_MEMORY -> cfg.copy(
            lowMemoryMode = true,
            resolutionCap = cfg.resolutionCap.coerceAtMost(720),
            blockSize = cfg.blockSize.coerceAtLeast(16),
            thermalSafeGuard = true
        )
        OptimizationMode.BATTERY_SAVER -> cfg.copy(
            thermalSafeGuard = true,
            fpsMultiplier = cfg.fpsMultiplier.coerceAtMost(2),
            preferredBackend = XBackend.CPU_MULTICORE
        )
    }

    fun cancelExport() {
        pausedFlag = false
        exportJob?.cancel()
        queueJob?.cancel()
        exportJob = null
        queueJob = null
        XMemory.trim()
        _state.value = _state.value.copy(
            status = XEngineStatus.CANCELLED,
            paused = false,
            activeQueueItemId = null,
            lastMessage = "Processing cancelled and memory buffers released.",
            memorySnapshot = XMemory.snapshot()
        )
    }

    fun runBenchmark(context: Context, scope: CoroutineScope, blockSize: Int, searchRadius: Int, profileName: String) {
        scope.launch {
            _state.value = _state.value.copy(status = XEngineStatus.PROCESSING, lastMessage = "Running X-Analyze benchmark...")
            val bench = XAnalyze.runBenchmark(320, 180, blockSize, searchRadius, 4, profileName)
            val updated = (listOf(bench) + _state.value.benchmarkHistory).take(25)
            storage.saveBenchmarkHistory(updated)
            _state.value = _state.value.copy(
                status = XEngineStatus.IDLE,
                benchmarkRecord = bench,
                benchmarkHistory = updated,
                thermalSnapshot = XThermal.read(context, true),
                memorySnapshot = XMemory.snapshot(),
                lastMessage = "Benchmark finished and saved to history."
            )
        }
    }

    fun runStabilityTest(context: Context, scope: CoroutineScope) {
        scope.launch {
            _state.value = _state.value.copy(status = XEngineStatus.PROCESSING, lastMessage = "Running 90-frame memory & stability stress test...")
            val report = XAnalyze.runStabilityTest(320, 180, 90)
            _state.value = _state.value.copy(
                status = if (report.passed) XEngineStatus.COMPLETED else XEngineStatus.ERROR,
                stabilityReport = report,
                thermalSnapshot = XThermal.read(context, true),
                memorySnapshot = XMemory.snapshot(),
                lastMessage = report.note
            )
        }
    }

    fun clearHistory() {
        storage.saveHistory(emptyList())
        _state.value = _state.value.copy(history = emptyList())
    }

    fun deleteHistoryEntry(id: String, deleteFile: Boolean = false) {
        val target = _state.value.history.firstOrNull { it.id == id }
        if (deleteFile && target != null && target.outputUri.isNotBlank()) {
            val file = runCatching {
                val parsed = Uri.parse(target.outputUri)
                if (parsed.scheme == "file") File(parsed.path ?: "") else File(target.outputUri)
            }.getOrNull()
            if (file != null && file.exists()) runCatching { file.delete() }
        }
        val updated = storage.deleteHistoryEntry(id)
        _state.value = _state.value.copy(history = updated, lastMessage = "History entry removed.")
    }

    fun clearBenchmarkHistory() {
        storage.saveBenchmarkHistory(emptyList())
        _state.value = _state.value.copy(benchmarkHistory = emptyList(), benchmarkRecord = null)
    }

    fun calculateExportedStorageBytes(context: Context): Long {
        val dirs = listOfNotNull(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
            context.cacheDir
        )
        return dirs.sumOf { dir ->
            runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
        }
    }

    fun clearExportedCache(context: Context): Long {
        var freed = 0L
        runCatching {
            context.cacheDir.walkBottomUp().forEach { f ->
                if (f.isFile) {
                    val sz = f.length()
                    if (f.delete()) freed += sz
                }
            }
        }
        XMemory.trim()
        _state.value = _state.value.copy(
            memorySnapshot = XMemory.snapshot(),
            lastMessage = if (freed > 0L) "Cleared ${freed / (1024L * 1024L)} MB temporary cache." else "Temporary cache already clean."
        )
        return freed
    }

    fun clearCrashLogs() {
        storage.saveCrashLogs(emptyList())
        _state.value = _state.value.copy(crashLogs = emptyList())
    }

    fun recordError(module: String, message: String) {
        val entry = CrashLogEntry(System.currentTimeMillis(), module, message.take(300))
        val updated = (listOf(entry) + _state.value.crashLogs).take(60)
        storage.saveCrashLogs(updated)
        _state.value = _state.value.copy(crashLogs = updated)
    }

    fun trimMemory() {
        XMemory.trim()
        _state.value = _state.value.copy(memorySnapshot = XMemory.snapshot())
    }

    fun moduleRoster(liveRunning: Boolean): List<XModuleInfo> {
        val s = _state.value
        val active = s.status == XEngineStatus.PROCESSING || s.status == XEngineStatus.THROTTLED
        return listOf(
            XModuleInfo("x-core", "X-Core", "Task orchestration, queue & pause/resume", true, s.status.label),
            XModuleInfo("x-flow", "X-Flow", "Bidirectional optical flow & occlusion map", active, "Coarse-to-fine + FB consistency"),
            XModuleInfo("x-interp", "X-Interpolate", "2× / 3× / 4× bilinear frame synthesis", active, "Scene-cut & blend fallback"),
            XModuleInfo("x-gpu", "X-GPU", "OpenGL ES 2.0 shader & Vulkan probe", s.gpuCaps?.offscreenComputeReady == true, s.gpuCaps?.glEsVersionString ?: "Pending probe"),
            XModuleInfo("x-cpu", "X-CPU", "Multi-core workers, YUV/NV12 & scaling", true, "${Runtime.getRuntime().availableProcessors()} CPU cores"),
            XModuleInfo("x-enhance", "X-Enhance", "HDR tone, dehaze, color, NR & deblock", active, "Zero-alloc pooled chain"),
            XModuleInfo("x-codec", "X-Codec", "Sequential MediaCodec decode/encode + Muxer", active, "Safe MediaFlagTranslator"),
            XModuleInfo("x-live", "X-Live", "MediaProjection 1×–4× live preview", liveRunning, if (liveRunning) "Active (${XLive.liveMultiplier}×)" else "Standby"),
            XModuleInfo("x-memory", "X-Memory", "Bounded array pool & OOM clamping", true, "${s.memorySnapshot.usedHeapMb}/${s.memorySnapshot.maxHeapMb} MB (${s.memorySnapshot.reuseHits} hits)"),
            XModuleInfo("x-thermal", "X-Thermal", "Thermal status & adaptive throttling", true, s.thermalSnapshot?.statusLabel ?: "Pending"),
            XModuleInfo("x-analyze", "X-Analyze", "Hardware probe, benchmark & stress test", true, "${s.encoderCaps?.codecs?.size ?: 0} encoders"),
            XModuleInfo("x-quality", "X-Quality", "PTS-derived FPS, bitrate & audio verifier", true, "${s.history.size} records")
        )
    }
}
