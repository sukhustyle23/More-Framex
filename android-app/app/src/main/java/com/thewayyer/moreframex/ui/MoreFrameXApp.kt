package com.thewayyer.moreframex.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thewayyer.moreframex.BuildConfig
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.data.update.UpdateCheckResult
import com.thewayyer.moreframex.data.update.UpdateChecker
import com.thewayyer.moreframex.domain.AppVersionUtils
import com.thewayyer.moreframex.domain.BenchmarkRecord
import com.thewayyer.moreframex.domain.DiagnosticMetric
import com.thewayyer.moreframex.domain.EncoderCapabilitySummary
import com.thewayyer.moreframex.domain.HighSpecPreset
import com.thewayyer.moreframex.domain.HighSpecPresets
import com.thewayyer.moreframex.domain.PresetSupportStatus
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.domain.VideoMetadata
import com.thewayyer.moreframex.engine.capture.ScreenCaptureService
import com.thewayyer.moreframex.engine.diagnostics.BenchmarkRunner
import com.thewayyer.moreframex.engine.diagnostics.DeviceDiagnosticsCollector
import com.thewayyer.moreframex.engine.video.EncoderCapabilityDetector
import com.thewayyer.moreframex.engine.video.ExportProgress
import com.thewayyer.moreframex.engine.video.VideoMetadataReader
import com.thewayyer.moreframex.engine.video.VideoProcessingPipeline
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Home"),
    VIDEO("Video"),
    CAPTURE("Capture"),
    DIAG("Tools"),
    MORE("More")
}

@Composable
fun MoreFrameXApp(
    storage: MoreFrameXStorage,
    selectedVideoUri: Uri?,
    captureStatusMessage: String?,
    onPickVideo: () -> Unit,
    onStartCapture: () -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onStopCapture: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var darkTheme by remember { mutableStateOf(storage.darkTheme) }
    var redmiSafeMode by remember { mutableStateOf(storage.redmiSafeMode) }
    var profiles by remember { mutableStateOf(storage.loadProfiles()) }
    var activeProfileId by remember { mutableStateOf(storage.activeProfileId) }
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var diagnostics by remember { mutableStateOf<List<DiagnosticMetric>>(emptyList()) }
    var videoMeta by remember { mutableStateOf<VideoMetadata?>(null) }
    var videoError by remember { mutableStateOf<String?>(null) }
    var exportProgress by remember { mutableStateOf<ExportProgress?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<ProcessingHistoryEntry>>(emptyList()) }
    var benchmarkResult by remember { mutableStateOf<BenchmarkRecord?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var encoderCaps by remember { mutableStateOf<EncoderCapabilitySummary?>(null) }
    var selectedPreset by remember { mutableStateOf<HighSpecPreset?>(null) }
    val captureStats by ScreenCaptureService.stats.collectAsState()

    val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()
    val baseConfig = selectedPreset?.let { p ->
        val mult = AppVersionUtils.computeInterpolationMultiplier(videoMeta?.frameRate, p.targetFps)
        activeProfile.config.copy(
            resolutionCap = p.resolutionCap,
            targetFpsCap = p.targetFps,
            fpsMultiplier = mult,
            codec = p.recommendedCodec,
            bitrateMbps = p.recommendedBitrateMbps,
            thermalSafeGuard = false
        )
    } ?: activeProfile.config
    val effectiveConfig = baseConfig.clampedForRedmiY1(redmiSafeMode)

    LaunchedEffect(Unit) {
        diagnostics = DeviceDiagnosticsCollector.collect(context)
        encoderCaps = EncoderCapabilityDetector.detect(context)
    }

    LaunchedEffect(selectedVideoUri) {
        if (selectedVideoUri != null) {
            VideoMetadataReader.read(context, selectedVideoUri)
                .onSuccess { videoMeta = it; videoError = null }
                .onFailure { videoError = it.message ?: "Unable to read video." }
        }
    }

    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = {},
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    AppTab.HOME -> {
                        item {
                            Text("More FrameX", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Thewayyer · v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Active Profile: ${activeProfile.name}", fontWeight = FontWeight.SemiBold)
                                    Text("Mode: ${effectiveConfig.interpolationMode.label}")
                                    Text("Limits: ${effectiveConfig.resolutionCap}p · ${effectiveConfig.targetFpsCap} fps · ${effectiveConfig.blockSize}x${effectiveConfig.blockSize}")
                                }
                            }
                        }
                        items(diagnostics.take(4)) { m ->
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(m.label, fontWeight = FontWeight.Medium)
                                    Text(m.value)
                                }
                            }
                        }
                    }

                    AppTab.VIDEO -> {
                        item {
                            Text("Video Frame Processing (up to 4K / 120 FPS)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickVideo) { Text("Import Video") }
                                OutlinedButton(onClick = { encoderCaps = EncoderCapabilityDetector.detect(context) }) {
                                    Text("Re-probe Encoders")
                                }
                            }
                        }
                        encoderCaps?.let { caps ->
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Hardware Encoder Limits", fontWeight = FontWeight.SemiBold)
                                        Text("Max: ${caps.maxSupportedWidth}x${caps.maxSupportedHeight} @ ${caps.maxSupportedFps} fps · Display: ${caps.displayRefreshHz?.let { "${it} Hz" } ?: "Unknown"}")
                                        Text("RAM free: ${caps.availableRamMb} MB · Storage free: ${caps.availableStorageBytes / (1024L * 1024L)} MB · Thermal: ${caps.thermalStatusLabel}", style = MaterialTheme.typography.bodySmall)
                                        caps.codecs.forEach { c ->
                                            Text("${c.codec.label} (${if (c.hardwareAccelerated) "HW" else "SW"}): 1080p120=${c.supports1080p120} 4K60=${c.supports4k60} 4K120=${c.supports4k120}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            item {
                                Text("High-Spec Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            items(HighSpecPresets.all()) { preset ->
                                val (status, reason) = caps.evaluatePreset(preset, redmiSafeMode)
                                val enabled = status != PresetSupportStatus.UNSUPPORTED
                                Card(Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${preset.name} · ${status.label}", fontWeight = FontWeight.Medium)
                                            Text("${preset.targetWidth}x${preset.targetHeight} @ ${preset.targetFps} fps · ${preset.recommendedBitrateMbps} Mbps · ${preset.recommendedCodec.label}", style = MaterialTheme.typography.bodySmall)
                                            Text(reason, style = MaterialTheme.typography.bodySmall)
                                        }
                                        OutlinedButton(enabled = enabled, onClick = { selectedPreset = preset }) {
                                            Text(if (selectedPreset?.id == preset.id) "Selected" else "Select")
                                        }
                                    }
                                }
                            }
                        }
                        videoError?.let { err ->
                            item { Text(err, color = MaterialTheme.colorScheme.error) }
                        }
                        videoMeta?.let { meta ->
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(meta.displayName, fontWeight = FontWeight.SemiBold)
                                        Text("${meta.width}x${meta.height} · ${meta.mimeType} · ${meta.durationMs / 1000}s · Source FPS: ${meta.frameRate ?: "Unknown"}")
                                        Text("Method: ${effectiveConfig.interpolationMode.label} (${effectiveConfig.fpsMultiplier}x) · Codec: ${effectiveConfig.codec.label}")
                                        Text("Target: ${effectiveConfig.resolutionCap}p @ ${effectiveConfig.targetFpsCap} fps · Bitrate: ${if (effectiveConfig.bitrateMbps > 0) "${effectiveConfig.bitrateMbps} Mbps" else "Auto"}")
                                        Button(
                                            enabled = !isExporting && selectedVideoUri != null,
                                            onClick = {
                                                scope.launch {
                                                    isExporting = true
                                                    val res = VideoProcessingPipeline.processAndExport(
                                                        context, selectedVideoUri!!, meta.displayName, effectiveConfig
                                                    ) { exportProgress = it }
                                                    isExporting = false
                                                    res.onSuccess { history = listOf(it) + history; videoError = null }
                                                        .onFailure { videoError = it.message ?: "Export failed." }
                                                }
                                            }
                                        ) { Text(if (isExporting) "Processing..." else "Export Processed MP4") }
                                        exportProgress?.let { p ->
                                            LinearProgressIndicator(progress = { p.percent / 100f }, modifier = Modifier.fillMaxWidth())
                                            Text("${p.percent}% · ${p.framesWritten}/${p.estimatedTotal} frames · ${p.measuredFps} fps")
                                        }
                                    }
                                }
                            }
                        }
                        items(history) { entry ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${entry.sourceName} · ${entry.status}", fontWeight = FontWeight.Medium)
                                    Text("${entry.outputResolution} · ${entry.measuredFps} fps · ${entry.outputUri}", style = MaterialTheme.typography.bodySmall)
                                    entry.verification?.let { v ->
                                        Text("Verification: ${if (v.overallPassed) "PASSED" else "FAILED"} · Encoded FPS: ${v.measuredOutputFps?.let { String.format("%.1f", it) } ?: "Unverified"} · Codec: ${v.actualCodec} · ${String.format("%.2f", v.actualBitrateMbps)} Mbps", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }

                    AppTab.CAPTURE -> {
                        item {
                            Text("Live Screen Capture", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text("Uses Android MediaProjection foreground service. Cannot inject frames into third-party games.", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onStartCapture, enabled = !captureStats.running) { Text("Start Capture") }
                                if (captureStats.running) {
                                    OutlinedButton(onClick = if (captureStats.paused) onResumeCapture else onPauseCapture) {
                                        Text(if (captureStats.paused) "Resume" else "Pause")
                                    }
                                }
                                OutlinedButton(onClick = onStopCapture, enabled = captureStats.running) { Text("Stop") }
                            }
                            captureStatusMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Running: ${captureStats.running}")
                                    Text("Paused: ${captureStats.paused}")
                                    Text("Resolution: ${captureStats.width}x${captureStats.height}")
                                    Text("Measured Rate: ${captureStats.measuredFps} fps")
                                    captureStats.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }

                    AppTab.DIAG -> {
                        item {
                            Text("Diagnostics & Benchmark", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { diagnostics = DeviceDiagnosticsCollector.collect(context) }) { Text("Refresh") }
                                Button(onClick = {
                                    scope.launch {
                                        benchmarkResult = BenchmarkRunner.run(
                                            width = 320, height = 180,
                                            blockSize = effectiveConfig.blockSize,
                                            searchRadius = effectiveConfig.searchRadius,
                                            iterations = 4,
                                            profileName = activeProfile.name
                                        )
                                    }
                                }) { Text("Run Benchmark") }
                            }
                        }
                        benchmarkResult?.let { bench ->
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Latest Benchmark (${bench.width}x${bench.height})", fontWeight = FontWeight.SemiBold)
                                        bench.stages.forEach { s ->
                                            Text("${s.label}: ${s.avgMsPerFrame} ms/f (${s.fps} fps)")
                                        }
                                    }
                                }
                            }
                        }
                        items(diagnostics) { d ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("${d.label}: ${d.value}", fontWeight = FontWeight.Medium)
                                    Text("${d.availability} · ${d.note}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    AppTab.MORE -> {
                        item {
                            Text("Profiles, Settings & About", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        items(profiles) { p ->
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, fontWeight = FontWeight.SemiBold)
                                        Text(p.description, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(onClick = {
                                        activeProfileId = p.id
                                        storage.activeProfileId = p.id
                                    }, enabled = p.id != activeProfileId) {
                                        Text(if (p.id == activeProfileId) "Active" else "Apply")
                                    }
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Dark Theme")
                                Switch(checked = darkTheme, onCheckedChange = { darkTheme = it; storage.darkTheme = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Redmi Y1 Safe Mode (480p / 30fps cap)")
                                Switch(checked = redmiSafeMode, onCheckedChange = { redmiSafeMode = it; storage.redmiSafeMode = it })
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    updateStatus = when (val r = UpdateChecker.check(storage.updateEndpointUrl, BuildConfig.VERSION_NAME)) {
                                        is UpdateCheckResult.UpToDate -> "Up to date (v${r.manifest.version})"
                                        is UpdateCheckResult.UpdateAvailable -> "Update available: v${r.manifest.version}"
                                        is UpdateCheckResult.Error -> r.message
                                    }
                                }
                            }) { Text("Check for Updates") }
                            updateStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}
