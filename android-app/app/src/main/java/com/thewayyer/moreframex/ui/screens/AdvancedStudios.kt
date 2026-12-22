package com.thewayyer.moreframex.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.BuildConfig
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.MotionQuality
import com.thewayyer.moreframex.domain.OptimizationMode
import com.thewayyer.moreframex.domain.PerformanceProfile
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.QueueItemStatus
import com.thewayyer.moreframex.domain.VideoCodecOption
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.engine.xengine.XCoreState
import com.thewayyer.moreframex.ui.components.ChipButton
import com.thewayyer.moreframex.ui.components.FilterSlider
import com.thewayyer.moreframex.ui.components.FrameInterpolationVisualizer
import com.thewayyer.moreframex.ui.components.MetricTile
import com.thewayyer.moreframex.ui.components.SectionHeader
import com.thewayyer.moreframex.ui.components.TelemetrySparkline
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.GlassCard
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun ResettableSlider(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FilterSlider(label, value, range, onChange)
        if (value != 0) {
            Text(
                "Reset $label",
                color = XColors.AccentCyan,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.End)
                    .clickable { onChange(0) }
                    .padding(bottom = 4.dp)
            )
        }
    }
}

/** New Screen 1: Advanced Enhancement Studio (Picture Quality & AI-free local detail). */
@Composable
fun AdvancedEnhancementStudioScreen(
    filters: FilterParams,
    onUpdateFilters: (FilterParams) -> Unit,
    onResetAll: () -> Unit,
    onOpenColorGrading: () -> Unit,
    onOpenNoiseReduction: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Advanced Enhancement",
                subtitle = "AI-free local detail, HDR-style tone mapping & dehaze"
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipButton("Color Grading", false, onOpenColorGrading, XColors.AccentViolet)
                ChipButton("Noise Reduction", false, onOpenNoiseReduction, XColors.AccentCyan)
            }
        }
        item {
            GlassCard(highlightColor = XColors.AccentCyan) {
                Text("Picture Quality & Detail", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ResettableSlider("Sharpness", filters.sharpness, 0..100) { onUpdateFilters(filters.copy(sharpness = it)) }
                ResettableSlider("Edge Enhance", filters.edgeEnhance, 0..100) { onUpdateFilters(filters.copy(edgeEnhance = it)) }
                ResettableSlider("Texture Preserve", filters.texturePreserve, 0..100) { onUpdateFilters(filters.copy(texturePreserve = it)) }
                ResettableSlider("HDR Tone Map", filters.hdrToneMap, 0..100) { onUpdateFilters(filters.copy(hdrToneMap = it)) }
                ResettableSlider("Dehaze", filters.dehaze, 0..100) { onUpdateFilters(filters.copy(dehaze = it)) }
                ResettableSlider("Highlights", filters.highlights, -50..50) { onUpdateFilters(filters.copy(highlights = it)) }
                ResettableSlider("Shadows", filters.shadows, -50..50) { onUpdateFilters(filters.copy(shadows = it)) }
            }
        }
        item {
            OutlinedButton(onClick = onResetAll, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset All Enhancement Controls", color = XColors.StatusRed, fontWeight = FontWeight.Bold)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 2: Color Grading Studio (Exposure, White Balance, Tint, Gamma, Vibrance, RGB Channels). */
@Composable
fun ColorGradingStudioScreen(
    filters: FilterParams,
    onUpdateFilters: (FilterParams) -> Unit,
    onResetAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Color Grading Studio",
                subtitle = "Exposure, white balance, gamma, vibrance & RGB gains"
            )
        }
        item {
            GlassCard(highlightColor = XColors.AccentViolet) {
                Text("Primary Tone & Balance", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ResettableSlider("Exposure", filters.exposure, -50..50) { onUpdateFilters(filters.copy(exposure = it)) }
                ResettableSlider("Brightness", filters.brightness, -50..50) { onUpdateFilters(filters.copy(brightness = it)) }
                ResettableSlider("Contrast", filters.contrast, -50..50) { onUpdateFilters(filters.copy(contrast = it)) }
                ResettableSlider("Gamma", filters.gamma, -50..50) { onUpdateFilters(filters.copy(gamma = it)) }
                ResettableSlider("Temperature", filters.warmth, -50..50) { onUpdateFilters(filters.copy(warmth = it)) }
                ResettableSlider("Tint", filters.tint, -50..50) { onUpdateFilters(filters.copy(tint = it)) }
                ResettableSlider("Saturation", filters.saturation, -50..50) { onUpdateFilters(filters.copy(saturation = it)) }
                ResettableSlider("Vibrance", filters.vibrance, -50..50) { onUpdateFilters(filters.copy(vibrance = it)) }
            }
        }
        item {
            GlassCard {
                Text("RGB Channel Balance", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ResettableSlider("Red Gain", filters.redGain, -50..50) { onUpdateFilters(filters.copy(redGain = it)) }
                ResettableSlider("Green Gain", filters.greenGain, -50..50) { onUpdateFilters(filters.copy(greenGain = it)) }
                ResettableSlider("Blue Gain", filters.blueGain, -50..50) { onUpdateFilters(filters.copy(blueGain = it)) }
            }
        }
        item {
            OutlinedButton(onClick = onResetAll, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Color Grading", color = XColors.StatusRed, fontWeight = FontWeight.Bold)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 3: Noise Reduction Studio (Spatial, Temporal, Deblock, Grain). */
@Composable
fun NoiseReductionStudioScreen(
    filters: FilterParams,
    onUpdateFilters: (FilterParams) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Noise Reduction Studio",
                subtitle = "Spatial, motion-aware temporal, deblocking & grain control"
            )
        }
        item {
            GlassCard(highlightColor = XColors.AccentCyan) {
                ResettableSlider("Spatial Denoise", filters.noiseReduction, 0..100) { onUpdateFilters(filters.copy(noiseReduction = it)) }
                ResettableSlider("Temporal Denoise (Motion-Aware)", filters.temporalDenoise, 0..100) { onUpdateFilters(filters.copy(temporalDenoise = it)) }
                ResettableSlider("Block / Compression Deblock", filters.deblockArtifacts, 0..100) { onUpdateFilters(filters.copy(deblockArtifacts = it)) }
                ResettableSlider("Texture Preserve", filters.texturePreserve, 0..100) { onUpdateFilters(filters.copy(texturePreserve = it)) }
                ResettableSlider("Film Grain Control", filters.grain, 0..100) { onUpdateFilters(filters.copy(grain = it)) }
            }
        }
        item {
            GlassCard {
                Text("Active Implementation Note", color = XColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Spatial NR uses edge-preserving neighborhood smoothing; Temporal NR blends low-delta pixels to prevent ghosting; Deblock targets 8×8 macroblock boundaries.",
                    color = XColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 4: Frame Interpolation Lab. */
@Composable
fun FrameInterpolationLabScreen(
    config: ProcessingConfig,
    onUpdateConfig: (ProcessingConfig) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Frame Interpolation Lab",
                subtitle = "Motion quality, scene-cut gating, VFR & pacing controls"
            )
        }
        item {
            GlassCard(highlightColor = XColors.AccentViolet) {
                FrameInterpolationVisualizer(
                    multiplier = config.fpsMultiplier,
                    blockSize = config.blockSize,
                    searchRadius = config.searchRadius,
                    motionActive = true
                )
                Spacer(Modifier.height(10.dp))
                Text("Motion Estimation Quality", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MotionQuality.entries.forEach { q ->
                        ChipButton(q.label, config.motionQuality == q, {
                            onUpdateConfig(config.copy(motionQuality = q, blockSize = q.blockSize, searchRadius = q.searchRadius))
                        }, XColors.AccentViolet)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { m ->
                        ChipButton("${m}× Gen", config.fpsMultiplier == m, { onUpdateConfig(config.copy(fpsMultiplier = m)) }, XColors.AccentCyan)
                    }
                }
            }
        }
        item {
            GlassCard {
                LabToggle("Scene-Cut Detection", "Falls back cleanly on hard cuts to prevent warping", config.sceneCutDetection) {
                    onUpdateConfig(config.copy(sceneCutDetection = it))
                }
                LabToggle("Prevent Frame Duplication", "Monotonic timestamp scheduling for genuine synthesis", config.preventFrameDuplication) {
                    onUpdateConfig(config.copy(preventFrameDuplication = it))
                }
                LabToggle("Variable Frame-Rate (VFR) Handling", "Normalizes jittery camera PTS gaps safely", config.handleVariableFrameRate) {
                    onUpdateConfig(config.copy(handleVariableFrameRate = it))
                }
                Spacer(Modifier.height(6.dp))
                ResettableSlider("Motion Blur Reduction", config.motionBlurReduction, 0..100) {
                    onUpdateConfig(config.copy(motionBlurReduction = it))
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LabToggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = XColors.TextMuted, fontSize = 10.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = XColors.AccentCyan, checkedTrackColor = XColors.ElectricBlue)
        )
    }
}

/** New Screen 5: Batch Processing Queue with Pause/Resume/Cancel. */
@Composable
fun ProcessingQueueScreen(
    state: XCoreState,
    onAddBatch: () -> Unit,
    onStartQueue: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: (String) -> Unit,
    onClearCompleted: () -> Unit
) {
    val active = state.status == XEngineStatus.PROCESSING || state.status == XEngineStatus.THROTTLED || state.status == XEngineStatus.PAUSED
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Processing Queue",
                subtitle = "${state.queue.size} video(s) · Batch offline processing"
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ElevatedActionButton("Add Multiple Videos", onAddBatch, Modifier.weight(1f))
                if (active) {
                    OutlinedButton(onClick = { if (state.paused) onResume() else onPause() }, shape = RoundedCornerShape(14.dp)) {
                        Text(if (state.paused) "Resume" else "Pause", color = XColors.AccentCyan)
                    }
                } else {
                    OutlinedButton(onClick = onStartQueue, shape = RoundedCornerShape(14.dp)) {
                        Text("Start Queue", color = XColors.StatusGreen)
                    }
                }
            }
        }
        if (active) {
            item {
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text("Cancel Active Processing", color = XColors.StatusRed, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (state.queue.isEmpty()) {
            item {
                GlassCard {
                    Text("Queue is empty", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Tap Add Multiple Videos to batch-process clips sequentially with automatic memory cleanup.", color = XColors.TextSecondary, fontSize = 11.sp)
                }
            }
        } else {
            items(state.queue, key = { it.id }) { item ->
                GlassCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.displayName, color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.presetName} · ${item.config.resolutionCap}p · ${item.config.fpsMultiplier}×", color = XColors.TextSecondary, fontSize = 10.sp)
                        }
                        StatusBadge(
                            item.status.label,
                            when (item.status) {
                                QueueItemStatus.COMPLETED -> XColors.StatusGreen
                                QueueItemStatus.FAILED, QueueItemStatus.CANCELLED -> XColors.StatusRed
                                QueueItemStatus.PROCESSING -> XColors.AccentCyan
                                else -> XColors.ElectricBlue
                            }
                        )
                    }
                    if (item.status == QueueItemStatus.PROCESSING) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { (item.progressPct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)))
                    }
                    if (item.errorMessage != null) {
                        Text(item.errorMessage, color = XColors.StatusRed, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { onRemove(item.id) }, shape = RoundedCornerShape(10.dp)) {
                        Text("Remove", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                }
            }
            item {
                OutlinedButton(onClick = onClearCompleted, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Clear Finished Items", color = XColors.TextSecondary)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 6: Export Configuration. */
@Composable
fun ExportConfigurationScreen(
    config: ProcessingConfig,
    onUpdateConfig: (ProcessingConfig) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Export Configuration", "Codec, bitrate, resolution cap & audio preservation")
        }
        item {
            GlassCard {
                Text("Video Codec", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { c ->
                        ChipButton(c.label, config.codec == c, { onUpdateConfig(config.copy(codec = c)) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                FilterSlider("Bitrate (Mbps · 0 = Auto)", config.bitrateMbps, 0..100, { onUpdateConfig(config.copy(bitrateMbps = it)) })
                Spacer(Modifier.height(8.dp))
                LabToggle("Preserve Original Audio", "Copies audio track with synced timestamps when present", config.preserveAudio) {
                    onUpdateConfig(config.copy(preserveAudio = it))
                }
                LabToggle("Low-Memory Mode", "Tight buffer pool for 2–3 GB RAM devices (incl. Redmi Y1)", config.lowMemoryMode) {
                    onUpdateConfig(config.copy(lowMemoryMode = it))
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 7: Preset Manager (7 real presets + Optimization modes). */
@Composable
fun PresetManagerScreen(
    profiles: List<PerformanceProfile>,
    activeProfileId: String,
    optimizationMode: OptimizationMode,
    onSelectProfile: (PerformanceProfile) -> Unit,
    onSelectOptimization: (OptimizationMode) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Preset Manager", "7 real engine presets & hardware optimization modes")
        }
        item {
            GlassCard {
                Text("Optimization Mode", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptimizationMode.entries.forEach { m ->
                        ChipButton(m.label, optimizationMode == m, { onSelectOptimization(m) }, XColors.AccentViolet)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(optimizationMode.description, color = XColors.TextSecondary, fontSize = 11.sp)
            }
        }
        items(profiles, key = { it.id }) { p ->
            val selected = p.id == activeProfileId
            GlassCard(
                highlightColor = if (selected) XColors.AccentCyan else XColors.BorderGlass,
                onClick = { onSelectProfile(p) }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    StatusBadge(if (selected) "Active" else "${p.config.resolutionCap}p · ${p.config.fpsMultiplier}×", if (selected) XColors.StatusGreen else XColors.ElectricBlue)
                }
                Spacer(Modifier.height(4.dp))
                Text(p.description, color = XColors.TextSecondary, fontSize = 11.sp)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 8: Detailed Performance Monitor. */
@Composable
fun DetailedPerformanceMonitorScreen(state: XCoreState, onTrimMemory: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Performance Monitor", "Live memory pool, thermal pacing & throughput") }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Used Heap", "${state.memorySnapshot.usedHeapMb} MB", XColors.AccentCyan, Modifier.weight(1f))
                MetricTile("Max Heap", "${state.memorySnapshot.maxHeapMb} MB", XColors.TextPrimary, Modifier.weight(1f))
                MetricTile("Reuse Hits", "${state.memorySnapshot.reuseHits}", XColors.StatusGreen, Modifier.weight(1f))
            }
        }
        item {
            GlassCard {
                Text("FPS Throughput History", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                TelemetrySparkline(state.fpsHistory)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onTrimMemory, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Trim X-Memory Buffer Pool Now", color = XColors.AccentCyan)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 9: Processing Error Viewer. */
@Composable
fun ProcessingErrorViewerScreen(state: XCoreState, onClear: () -> Unit) {
    val dateFmt = SimpleDateFormat("MMM d · HH:mm:ss", Locale.US)
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                "Error Viewer",
                "${state.crashLogs.size} captured engine error(s)",
                trailing = {
                    if (state.crashLogs.isNotEmpty()) {
                        OutlinedButton(onClick = onClear) { Text("Clear", color = XColors.StatusRed, fontSize = 11.sp) }
                    }
                }
            )
        }
        if (state.crashLogs.isEmpty()) {
            item {
                GlassCard(highlightColor = XColors.StatusGreen.copy(alpha = 0.5f)) {
                    Text("No processing errors recorded.", color = XColors.StatusGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            items(state.crashLogs) { err ->
                GlassCard(highlightColor = XColors.StatusRed.copy(alpha = 0.45f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusBadge(err.module, XColors.StatusRed)
                        Text(dateFmt.format(Date(err.timestampMs)), color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(err.message, color = XColors.TextPrimary, fontSize = 12.sp)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** New Screen 10: Application Diagnostics. */
@Composable
fun ApplicationDiagnosticsScreen(state: XCoreState, onRefresh: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                "Application Diagnostics",
                "More FrameX v${BuildConfig.VERSION_NAME} · Sukhman Singh",
                trailing = { OutlinedButton(onClick = onRefresh) { Text("Re-Run", color = XColors.AccentCyan, fontSize = 11.sp) } }
            )
        }
        item {
            GlassCard {
                Text("Runtime Snapshot", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Package: ${BuildConfig.APPLICATION_ID}", color = XColors.TextSecondary, fontSize = 11.sp)
                Text("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})", color = XColors.TextSecondary, fontSize = 11.sp)
                Text("Optimization: ${state.optimizationMode.label}", color = XColors.AccentCyan, fontSize = 11.sp)
                Text("Queue Pending: ${state.queue.count { it.status == QueueItemStatus.PENDING }} · History: ${state.history.size}", color = XColors.TextMuted, fontSize = 10.sp)
            }
        }
        items(state.diagnostics, key = { it.key }) { d ->
            GlassCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.label, color = XColors.TextSecondary, fontSize = 12.sp)
                    StatusBadge(d.availability.name, XColors.AccentCyan)
                }
                Text(d.value, color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(d.note, color = XColors.TextMuted, fontSize = 10.sp)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
