package com.thewayyer.moreframex.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.thewayyer.moreframex.BuildConfig
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.data.update.UpdateCheckResult
import com.thewayyer.moreframex.data.update.UpdateChecker
import com.thewayyer.moreframex.domain.MetricAvailability
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.domain.VideoCodecOption
import com.thewayyer.moreframex.domain.XBackend
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.engine.xengine.XCoreState
import com.thewayyer.moreframex.ui.components.ChipButton
import com.thewayyer.moreframex.ui.components.MetricTile
import com.thewayyer.moreframex.ui.components.SectionHeader
import com.thewayyer.moreframex.ui.components.VideoThumbnail
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.GlassCard
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Helper to safely open a processed video file via AndroidX FileProvider. */
fun openProcessedOutput(context: Context, entry: ProcessingHistoryEntry): String? {
    if (entry.outputUri.isBlank()) return "No output file recorded for this run."
    return runCatching {
        val parsed = Uri.parse(entry.outputUri)
        val shareUri: Uri = when {
            parsed.scheme == "content" -> parsed
            else -> {
                val path = if (parsed.scheme == "file") parsed.path ?: "" else entry.outputUri
                val file = File(path)
                if (!file.exists()) return "Output file was moved or deleted from device storage."
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(shareUri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(viewIntent, "Open Processed Video"))
        null
    }.getOrElse { err ->
        err.message ?: "No video player found to open this file."
    }
}

/** Screen 9: Hardware Monitor showing verified real device metrics, codecs & capabilities. */
@Composable
fun HardwareMonitorScreen(
    state: XCoreState,
    onRefresh: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Hardware Monitor",
                subtitle = "Verified Android API telemetry · Unavailable values labeled honestly",
                trailing = {
                    OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(10.dp)) {
                        Text("Refresh", color = XColors.AccentCyan, fontSize = 11.sp)
                    }
                }
            )
        }

        // Device Summary Card
        item {
            GlassCard(highlightColor = XColors.AccentCyan) {
                Text("${Build.MANUFACTURER} ${Build.MODEL}", color = XColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.HARDWARE}", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("CPU Cores", "${Runtime.getRuntime().availableProcessors()}", XColors.AccentCyan, Modifier.weight(1f))
                    MetricTile("Active Engine", state.activeBackend.label.substringBefore(" "), XColors.AccentViolet, Modifier.weight(1f))
                    MetricTile("Thermal", state.thermalSnapshot?.statusLabel ?: "N/A", XColors.StatusGreen, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Used Heap", "${state.memorySnapshot.usedHeapMb} MB", XColors.TextPrimary, Modifier.weight(1f))
                    MetricTile("Max Heap", "${state.memorySnapshot.maxHeapMb} MB", XColors.TextPrimary, Modifier.weight(1f))
                    MetricTile("Pool Hits", "${state.memorySnapshot.reuseHits}", XColors.AccentCyan, Modifier.weight(1f))
                }
            }
        }

        // GPU Capabilities
        item {
            val gpu = state.gpuCaps
            GlassCard {
                Text("GPU & Graphics Pipeline", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (gpu != null) {
                    Text(gpu.glEsVersionString, color = XColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Vulkan Supported: ${if (gpu.vulkanSupported) "Yes (level ${gpu.vulkanLevel})" else "No"}", color = XColors.TextSecondary, fontSize = 11.sp)
                    Text("Offscreen GLES Ready: ${if (gpu.offscreenComputeReady) "Yes" else "No (X-CPU fallback)"}", color = XColors.TextMuted, fontSize = 10.sp)
                } else {
                    Text("Probing GPU capabilities...", color = XColors.TextMuted, fontSize = 11.sp)
                }
            }
        }

        // Hardware MediaCodec Encoders
        if (state.encoderCaps != null) {
            item {
                GlassCard {
                    Text("Hardware & Software Video Encoders", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Avail RAM: ${state.encoderCaps.availableRamMb} MB · Free Storage: ${state.encoderCaps.availableStorageBytes / (1024L * 1024L * 1024L)} GB",
                        color = XColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    state.encoderCaps.codecs.take(8).forEach { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.codecName, color = XColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${c.codec.label} · Max ${c.maxWidth}×${c.maxHeight}", color = XColors.TextMuted, fontSize = 10.sp)
                            }
                            StatusBadge(
                                if (c.hardwareAccelerated) "HW" else "SW",
                                if (c.hardwareAccelerated) XColors.StatusGreen else XColors.StatusAmber
                            )
                        }
                    }
                }
            }
        }

        // Detailed Diagnostics List
        items(state.diagnostics, key = { it.key }) { d ->
            val accent = when (d.availability) {
                MetricAvailability.MEASURED -> XColors.StatusGreen
                MetricAvailability.LIMITED -> XColors.StatusAmber
                MetricAvailability.UNAVAILABLE -> XColors.TextMuted
            }
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(d.label, color = XColors.TextSecondary, fontSize = 12.sp)
                    StatusBadge(d.availability.name, accent)
                }
                Spacer(Modifier.height(4.dp))
                Text(d.value, color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(d.note, color = XColors.TextMuted, fontSize = 10.sp)
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

/** Screen 10: Real Benchmark Suite, Stability Stress Test & Persisted Benchmark History. */
@Composable
fun BenchmarkScreen(
    state: XCoreState,
    onRunBenchmark: () -> Unit,
    onRunStabilityTest: () -> Unit,
    onClearBenchmarkHistory: () -> Unit
) {
    val running = state.status == XEngineStatus.PROCESSING
    val dateFmt = SimpleDateFormat("MMM d · HH:mm", Locale.US)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Performance Benchmark",
                subtitle = "Genuine CPU/X-Flow throughput & 90-frame stability check"
            )
        }

        item {
            GlassCard(highlightColor = XColors.ElectricBlue) {
                Text("Run Hardware Tests", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Benchmarks execute real motion estimation, interpolation, and enhancement loops locally — zero synthetic scores.",
                    color = XColors.TextSecondary,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(12.dp))
                ElevatedActionButton(
                    text = if (running) "Running Test..." else "Start Benchmark",
                    enabled = !running,
                    onClick = onRunBenchmark
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRunStabilityTest,
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Run 90-Frame Memory Stability Test", color = XColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Latest Stability Test Result
        if (state.stabilityReport != null) {
            val rep = state.stabilityReport
            item {
                GlassCard(highlightColor = if (rep.passed) XColors.StatusGreen else XColors.StatusRed) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Stability Stress Report", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        StatusBadge(if (rep.passed) "PASS" else "WARN", if (rep.passed) XColors.StatusGreen else XColors.StatusRed)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Avg FPS", String.format(Locale.US, "%.1f", rep.avgFps), XColors.AccentCyan, Modifier.weight(1f))
                        MetricTile("Heap Δ", "${rep.heapDeltaMb} MB", if (rep.heapDeltaMb <= 8) XColors.StatusGreen else XColors.StatusAmber, Modifier.weight(1f))
                        MetricTile("Pool Hits", "${rep.poolReuseHits}", XColors.AccentViolet, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(rep.note, color = XColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        // Latest Benchmark Bar Chart Visualization
        val latest = state.benchmarkRecord
        if (latest != null) {
            item {
                val maxFps = latest.stages.maxOfOrNull { it.fps }?.coerceAtLeast(1.0) ?: 1.0
                GlassCard(highlightColor = XColors.AccentViolet) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Latest Result · ${latest.profileName}", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${latest.width}×${latest.height} · ${dateFmt.format(Date(latest.timestampMs))}", color = XColors.TextMuted, fontSize = 10.sp)
                        }
                        StatusBadge("Measured", XColors.AccentCyan)
                    }
                    Spacer(Modifier.height(12.dp))
                    latest.stages.forEach { stage ->
                        val frac = (stage.fps / maxFps).toFloat().coerceIn(0.05f, 1f)
                        Column(modifier = Modifier.padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stage.label, color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${String.format(Locale.US, "%.1f", stage.fps)} FPS · ${String.format(Locale.US, "%.1f", stage.avgMsPerFrame)} ms",
                                    color = XColors.AccentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(XColors.GraphiteBg)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(XColors.ElectricBlue)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Persisted Benchmark History
        if (state.benchmarkHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Benchmark History (${state.benchmarkHistory.size})", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = onClearBenchmarkHistory, shape = RoundedCornerShape(10.dp)) {
                        Text("Clear", color = XColors.StatusRed, fontSize = 10.sp)
                    }
                }
            }
            items(state.benchmarkHistory, key = { it.timestampMs }) { rec ->
                GlassCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.profileName, color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${rec.width}×${rec.height} · ${dateFmt.format(Date(rec.timestampMs))}", color = XColors.TextMuted, fontSize = 10.sp)
                        }
                        val best = rec.stages.maxOfOrNull { it.fps } ?: 0.0
                        StatusBadge("${String.format(Locale.US, "%.1f", best)} Peak FPS", XColors.ElectricBlue)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

/** Screen 11: Processing History with Thumbnails, Open via FileProvider & Delete Entry. */
@Composable
fun ProcessingHistoryScreen(
    entries: List<ProcessingHistoryEntry>,
    onOpenOutput: (ProcessingHistoryEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val dateFmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Processing History",
                subtitle = "${entries.size} recorded offline export(s)",
                trailing = {
                    if (entries.isNotEmpty()) {
                        OutlinedButton(onClick = onClearAll, shape = RoundedCornerShape(10.dp)) {
                            Text("Clear All", color = XColors.StatusRed, fontSize = 11.sp)
                        }
                    }
                }
            )
        }

        if (entries.isEmpty()) {
            item {
                GlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_empty_history),
                            contentDescription = null,
                            modifier = Modifier.size(84.dp)
                        )
                        Text("No exports recorded yet", color = XColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Completed video processing runs appear here with verified output FPS, resolution, and quick playback.",
                            color = XColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoThumbnail(
                            uriString = entry.outputUri,
                            modifier = Modifier.width(96.dp).height(68.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.sourceName, color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${entry.outputResolution} · ${entry.framesWritten} frames", color = XColors.TextSecondary, fontSize = 11.sp)
                            Text("${String.format(Locale.US, "%.1f", entry.measuredFps)} FPS · ${entry.modeLabel}", color = XColors.AccentCyan, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(dateFmt.format(Date(entry.timestampMs)), color = XColors.TextMuted, fontSize = 10.sp)
                        }
                    }
                    if (entry.errorMessage != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(entry.errorMessage, color = XColors.StatusAmber, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onOpenOutput(entry) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Text("Open Output", color = XColors.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { onDeleteEntry(entry.id) }, shape = RoundedCornerShape(10.dp)) {
                            Text("Delete", color = XColors.StatusRed, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

/** Screen 12: Settings with defaults, real storage manager, reduced animations, notifications & About. */
@Composable
fun SettingsScreen(
    storage: MoreFrameXStorage,
    state: XCoreState,
    scope: CoroutineScope,
    preferredBackend: XBackend,
    reducedAnimations: Boolean,
    onBackendChange: (XBackend) -> Unit,
    onReducedAnimationsChange: (Boolean) -> Unit,
    onCalculateStorage: () -> Long,
    onClearCache: () -> Long,
    onClearCrashLogs: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val context = LocalContext.current
    var defaultRes by remember { mutableStateOf(storage.defaultResolutionCap) }
    var defaultMult by remember { mutableStateOf(storage.defaultMultiplier) }
    var defaultCodec by remember { mutableStateOf(storage.defaultCodec) }
    var storageBytes by remember { mutableLongStateOf(0L) }
    var updateState by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.history.size) {
        storageBytes = onCalculateStorage()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Settings",
                subtitle = "Defaults, storage, animations & privacy controls"
            )
        }

        // Appearance & Accessibility
        item {
            GlassCard {
                Text("Appearance & Motion", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduced Animations", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Disables orbital loops and transitions for battery or older GPUs", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = reducedAnimations,
                        onCheckedChange = {
                            storage.reducedAnimations = it
                            onReducedAnimationsChange(it)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = XColors.AccentCyan, checkedTrackColor = XColors.ElectricBlue)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Preferred Compute Backend", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    XBackend.entries.forEach { b ->
                        ChipButton(b.label.substringBefore(" "), preferredBackend == b, { onBackendChange(b) }, XColors.AccentViolet)
                    }
                }
            }
        }

        // Default Export Preferences
        item {
            GlassCard {
                Text("Default Processing Preferences", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Default Resolution Cap", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").forEach { (h, label) ->
                        ChipButton(label, defaultRes == h, {
                            defaultRes = h
                            storage.defaultResolutionCap = h
                        })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Default Interpolation", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { m ->
                        ChipButton("${m}×", defaultMult == m, {
                            defaultMult = m
                            storage.defaultMultiplier = m
                        }, XColors.AccentViolet)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Default Video Codec", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { c ->
                        ChipButton(c.label, defaultCodec == c, {
                            defaultCodec = c
                            storage.defaultCodec = c
                        })
                    }
                }
            }
        }

        // Real Storage Management
        item {
            GlassCard {
                Text("Storage & Cache Management", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("App Movies+Cache", "${String.format(Locale.US, "%.1f", storageBytes / (1024.0 * 1024.0))} MB", XColors.AccentCyan, Modifier.weight(1f))
                    MetricTile("Crash Logs", "${state.crashLogs.size}", if (state.crashLogs.isEmpty()) XColors.StatusGreen else XColors.StatusAmber, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onClearCache()
                            storageBytes = onCalculateStorage()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Clear Temp Cache", color = XColors.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Notifications", color = XColors.TextPrimary, fontSize = 11.sp)
                    }
                }
                if (state.crashLogs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    state.crashLogs.take(3).forEach { log ->
                        Text("• [${log.module}] ${log.message}", color = XColors.StatusAmber, fontSize = 10.sp, maxLines = 2)
                    }
                    OutlinedButton(onClick = onClearCrashLogs, modifier = Modifier.padding(top = 6.dp), shape = RoundedCornerShape(10.dp)) {
                        Text("Clear Diagnostic Logs", color = XColors.StatusRed, fontSize = 10.sp)
                    }
                }
            }
        }

        // About, Privacy & Updates
        item {
            GlassCard(highlightColor = XColors.BorderBright) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.xengine_logo_3d),
                        contentDescription = "More FrameX logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    )
                    Column {
                        Text("More FrameX v${BuildConfig.VERSION_NAME}", color = XColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("by Thewayyer · com.thewayyer.moreframex", color = XColors.AccentCyan, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Privacy: All video decoding, motion estimation, frame synthesis, enhancement filters, and live screen previews execute 100% locally on your device. No videos, telemetry, or analytics are uploaded.",
                    color = XColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onReplayOnboarding, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("View Intro Tour", color = XColors.TextPrimary, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val url = storage.updateEndpointUrl
                            if (url.isBlank()) {
                                updateState = "No HTTPS update manifest URL configured."
                            } else {
                                updateState = "Checking..."
                                scope.launch {
                                    updateState = when (val res = UpdateChecker.check(url, BuildConfig.VERSION_NAME)) {
                                        is UpdateCheckResult.UpToDate -> "Up to date (v${BuildConfig.VERSION_NAME})."
                                        is UpdateCheckResult.UpdateAvailable -> "Update v${res.manifest.version} available."
                                        is UpdateCheckResult.Error -> "Check failed: ${res.message}"
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Check Updates", color = XColors.AccentCyan, fontSize = 11.sp)
                    }
                }
                if (updateState != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(updateState ?: "", color = XColors.TextSecondary, fontSize = 10.sp)
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}
