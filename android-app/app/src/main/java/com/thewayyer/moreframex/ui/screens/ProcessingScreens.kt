package com.thewayyer.moreframex.ui.screens

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.domain.AppVersionUtils
import com.thewayyer.moreframex.domain.FilterParams
import com.thewayyer.moreframex.domain.HighSpecPresets
import com.thewayyer.moreframex.domain.InterpolationMode
import com.thewayyer.moreframex.domain.PerformanceProfile
import com.thewayyer.moreframex.domain.PresetSupportStatus
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.VideoCodecOption
import com.thewayyer.moreframex.domain.VideoMetadata
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.engine.xengine.XCoreState
import com.thewayyer.moreframex.ui.components.BeforeAfterSlider
import com.thewayyer.moreframex.ui.components.ChipButton
import com.thewayyer.moreframex.ui.components.FilterSlider
import com.thewayyer.moreframex.ui.components.FrameInterpolationVisualizer
import com.thewayyer.moreframex.ui.components.MetricTile
import com.thewayyer.moreframex.ui.components.SectionHeader
import com.thewayyer.moreframex.ui.components.TelemetrySparkline
import com.thewayyer.moreframex.ui.components.VideoThumbnail
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.GlassCard
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import java.util.Locale

@Composable
fun ProcessHubSubNav(
    activeSubTab: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ChipButton("Video Studio", activeSubTab == 0, { onSelect(0) }, XColors.ElectricBlue)
        ChipButton("Interpolation", activeSubTab == 1, { onSelect(1) }, XColors.AccentViolet)
        ChipButton("Enhancement", activeSubTab == 2, { onSelect(2) }, XColors.AccentCyan)
        ChipButton("History", activeSubTab == 3, { onSelect(3) }, XColors.StatusGreen)
    }
}

/** Screen 4: Full Video Processing workspace with real thumbnail, metadata, size estimate & export. */
@Composable
fun VideoProcessingScreen(
    state: XCoreState,
    selectedUri: Uri?,
    videoMeta: VideoMetadata?,
    videoError: String?,
    profiles: List<PerformanceProfile>,
    activeProfileId: String,
    config: ProcessingConfig,
    onSelectProfile: (PerformanceProfile) -> Unit,
    onUpdateConfig: (ProcessingConfig) -> Unit,
    onPickVideo: () -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onOpenEnhancement: () -> Unit
) {
    val isProcessing = state.status == XEngineStatus.PROCESSING || state.status == XEngineStatus.THROTTLED
    val origFps = videoMeta?.frameRate?.toInt() ?: 30
    val targetFps = config.targetFpsCap.coerceAtLeast(origFps)
    val estDims = if (videoMeta != null) {
        AppVersionUtils.fitEvenDimensions(videoMeta.width, videoMeta.height, config.resolutionCap)
    } else {
        AppVersionUtils.fitEvenDimensions(1920, 1080, config.resolutionCap)
    }
    val estBitrateBps = if (config.bitrateMbps > 0) {
        config.bitrateMbps * 1_000_000
    } else {
        AppVersionUtils.recommendedBitrateBps(estDims.second, targetFps, config.codec)
    }
    val estSizeBytes = AppVersionUtils.estimateRequiredStorageBytes(videoMeta?.durationMs ?: 10_000L, estBitrateBps)
    val estSizeMb = estSizeBytes / (1024.0 * 1024.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Video Processing",
                subtitle = "Offline MediaCodec decode, X-Flow & muxer export"
            )
        }

        // Source Video Selection & Real Thumbnail Preview
        item {
            GlassCard(highlightColor = XColors.ElectricBlue) {
                VideoThumbnail(
                    uriString = selectedUri?.toString(),
                    fallbackRes = R.drawable.illust_interpolation,
                    modifier = Modifier.fillMaxWidth().height(166.dp)
                )
                Spacer(Modifier.height(12.dp))
                if (videoMeta != null) {
                    Text(
                        videoMeta.displayName,
                        color = XColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Resolution", "${videoMeta.width}×${videoMeta.height}", XColors.AccentCyan, Modifier.weight(1f))
                        MetricTile("Orig FPS", videoMeta.frameRate?.let { "${String.format(Locale.US, "%.1f", it)}" } ?: "Auto", XColors.TextPrimary, Modifier.weight(1f))
                        MetricTile("Duration", "${String.format(Locale.US, "%.1f", videoMeta.durationMs / 1000.0)}s", XColors.TextPrimary, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Source: ${String.format(Locale.US, "%.1f", videoMeta.sizeBytes / (1024.0 * 1024.0))} MB · ${videoMeta.mimeType}",
                        color = XColors.TextMuted,
                        fontSize = 10.sp
                    )
                } else {
                    Text("No video selected", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Choose any local MP4, MKV, or MOV clip from device storage. All processing stays 100% offline.",
                        color = XColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                if (videoError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(videoError, color = XColors.StatusRed, fontSize = 11.sp)
                }
                Spacer(Modifier.height(12.dp))
                ElevatedActionButton(
                    text = if (selectedUri == null) "Select Video from Device" else "Change Selected Video",
                    accentStart = XColors.SurfaceElevated,
                    accentEnd = XColors.BorderBright,
                    onClick = onPickVideo
                )
            }
        }

        // Performance Profiles
        item {
            GlassCard {
                Text("Performance Profiles", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    profiles.forEach { p ->
                        ChipButton(p.name, p.id == activeProfileId, { onSelectProfile(p) }, XColors.AccentCyan)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val cur = profiles.firstOrNull { it.id == activeProfileId }
                if (cur != null) {
                    Text(cur.description, color = XColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        // Output Resolution, FPS Cap & Interpolation Multiplier
        item {
            GlassCard {
                Text("Output Format & Frame Rate", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("Resolution Cap", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(480 to "480p", 720 to "720p HD", 1080 to "1080p", 1440 to "1440p QHD", 2160 to "2160p 4K").forEach { (h, label) ->
                        ChipButton(label, config.resolutionCap == h, { onUpdateConfig(config.copy(resolutionCap = h)) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Target Output FPS Cap", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(24, 30, 60, 90, 120).forEach { fps ->
                        ChipButton("${fps} FPS", config.targetFpsCap == fps, { onUpdateConfig(config.copy(targetFpsCap = fps)) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Interpolation Multiplier", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { m ->
                        ChipButton("${m}× Gen", config.fpsMultiplier == m, { onUpdateConfig(config.copy(fpsMultiplier = m)) }, XColors.AccentViolet)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Upscaling", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Scale smaller videos up to the selected cap", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = config.allowUpscale,
                        onCheckedChange = { onUpdateConfig(config.copy(allowUpscale = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = XColors.AccentCyan, checkedTrackColor = XColors.ElectricBlue)
                    )
                }
            }
        }

        // Codec, Bitrate & Real Estimated Output File Size
        item {
            GlassCard {
                Text("Codec & Bitrate", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { c ->
                        ChipButton(c.label, config.codec == c, { onUpdateConfig(config.copy(codec = c)) }, XColors.ElectricBlue)
                    }
                }
                Spacer(Modifier.height(10.dp))
                FilterSlider(
                    label = if (config.bitrateMbps == 0) "Bitrate (Auto Recommended)" else "Custom Bitrate (Mbps)",
                    value = config.bitrateMbps,
                    range = 0..100,
                    onChange = { onUpdateConfig(config.copy(bitrateMbps = it)) },
                    accent = XColors.AccentCyan
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Est. Output", "${estDims.first}×${estDims.second}", XColors.TextPrimary, Modifier.weight(1f))
                    MetricTile("Est. Bitrate", "${estBitrateBps / 1_000_000} Mbps", XColors.AccentCyan, Modifier.weight(1f))
                    MetricTile(
                        "Est. Size",
                        if (videoMeta != null) "${String.format(Locale.US, "%.1f", estSizeMb)} MB" else "Select video",
                        XColors.AccentViolet,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                val activeFiltersCount = with(config.filters) {
                    listOf(brightness, contrast, saturation, warmth, sharpness, noiseReduction, temporalDenoise).count { it != 0 }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (activeFiltersCount == 0) "Enhancement filters: Neutral" else "$activeFiltersCount enhancement filter(s) active",
                        color = XColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedButton(onClick = onOpenEnhancement) {
                        Text("Tune Filters", color = XColors.AccentCyan, fontSize = 11.sp)
                    }
                }
            }
        }

        // High-Spec Encoder Capability Gate Matrix
        if (state.encoderCaps != null) {
            item {
                GlassCard {
                    Text("Device Encoder Compatibility", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    HighSpecPresets.all().forEach { preset ->
                        val (status, reason) = state.encoderCaps.evaluatePreset(preset)
                        val accent = when (status) {
                            PresetSupportStatus.SUPPORTED -> XColors.StatusGreen
                            PresetSupportStatus.OFFLINE_SLOW -> XColors.StatusAmber
                            PresetSupportStatus.UNSUPPORTED -> XColors.StatusRed
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.name, color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(reason, color = XColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusBadge(status.label, accent)
                        }
                    }
                }
            }
        }

        // Active Progress & Export CTA
        item {
            GlassCard(highlightColor = if (isProcessing) XColors.AccentCyan else XColors.BorderGlass) {
                val prog = state.exportProgress
                if (isProcessing && prog != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(prog.stageLabel, color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${prog.percent}%", color = XColors.AccentCyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (prog.percent / 100f).coerceIn(0f, 1f) },
                        color = XColors.AccentCyan,
                        trackColor = XColors.BorderGlass,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Frames", "${prog.framesWritten}/${prog.estimatedTotal}", XColors.TextPrimary, Modifier.weight(1f))
                        MetricTile("Measured", "${String.format(Locale.US, "%.1f", prog.measuredFps)} FPS", XColors.AccentCyan, Modifier.weight(1f))
                        MetricTile("Memory", "${prog.memoryUsedMb} MB", XColors.TextPrimary, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    TelemetrySparkline(state.fpsHistory)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onCancelExport, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel Processing", color = XColors.StatusRed, fontWeight = FontWeight.Bold)
                    }
                } else {
                    if (state.lastMessage != null) {
                        Text(
                            state.lastMessage,
                            color = if (state.status == XEngineStatus.ERROR) XColors.StatusRed else XColors.AccentCyan,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    ElevatedActionButton(
                        text = if (selectedUri != null) "Start Processing (${estDims.second}p · ${config.fpsMultiplier}×)" else "Select Video First",
                        enabled = selectedUri != null,
                        onClick = onStartExport
                    )
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

/** Screen 5: Dedicated Frame Interpolation & Motion Estimation Visualizer. */
@Composable
fun FrameInterpolationScreen(
    state: XCoreState,
    videoMeta: VideoMetadata?,
    config: ProcessingConfig,
    onUpdateConfig: (ProcessingConfig) -> Unit,
    onStartExport: () -> Unit,
    hasSelectedVideo: Boolean
) {
    val origFps = videoMeta?.frameRate ?: 30f
    val generatedFps = (origFps * config.fpsMultiplier).coerceAtMost(config.targetFpsCap.toFloat())
    val isProcessing = state.status == XEngineStatus.PROCESSING || state.status == XEngineStatus.THROTTLED

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Frame Interpolation",
                subtitle = "Bidirectional block motion estimation & synthesis"
            )
        }

        // Visual Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, XColors.AccentViolet.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.illust_interpolation),
                    contentDescription = "Optical flow interpolation",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF06090F).copy(alpha = 0.88f))))
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    StatusBadge(state.status.label, if (isProcessing) XColors.AccentCyan else XColors.AccentViolet)
                    Text(
                        "${String.format(Locale.US, "%.0f", origFps)} FPS → ${String.format(Locale.US, "%.0f", generatedFps)} FPS (${config.fpsMultiplier}×)",
                        color = XColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Frame Synthesis Timeline Visualizer
        item {
            GlassCard(highlightColor = XColors.AccentViolet) {
                FrameInterpolationVisualizer(
                    multiplier = config.fpsMultiplier,
                    blockSize = config.blockSize,
                    searchRadius = config.searchRadius,
                    motionActive = config.interpolationMode == InterpolationMode.MOTION_COMPENSATED
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Original FPS", String.format(Locale.US, "%.1f", origFps), XColors.TextPrimary, Modifier.weight(1f))
                    MetricTile("Target FPS", String.format(Locale.US, "%.1f", generatedFps), XColors.AccentCyan, Modifier.weight(1f))
                    MetricTile("Synth/Pair", "${(config.fpsMultiplier - 1).coerceAtLeast(0)}", XColors.AccentViolet, Modifier.weight(1f))
                }
            }
        }

        // Mode & Multiplier Selection
        item {
            GlassCard {
                Text("Interpolation Engine Mode", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                InterpolationMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChipButton(
                            label = mode.label,
                            selected = config.interpolationMode == mode,
                            onClick = { onUpdateConfig(config.copy(interpolationMode = mode)) },
                            accent = XColors.AccentViolet
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Generation Multiplier", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2 to "2× Smooth", 3 to "3× Ultra", 4 to "4× Extreme").forEach { (m, label) ->
                        ChipButton(label, config.fpsMultiplier == m, { onUpdateConfig(config.copy(fpsMultiplier = m)) }, XColors.AccentCyan)
                    }
                }
            }
        }

        // X-Flow Motion Estimation Parameters
        item {
            GlassCard {
                Text("X-Flow Motion Estimation", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("Macroblock Size", color = XColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8 to "8×8 Precision", 16 to "16×16 Balanced", 32 to "32×32 Fast").forEach { (bs, label) ->
                        ChipButton(label, config.blockSize == bs, { onUpdateConfig(config.copy(blockSize = bs)) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                FilterSlider(
                    label = "Search Radius (px)",
                    value = config.searchRadius,
                    range = 4..24,
                    onChange = { onUpdateConfig(config.copy(searchRadius = it)) },
                    accent = XColors.AccentViolet
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Thermal Safe Guard", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Adapts pacing during sustained severe thermal load", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = config.thermalSafeGuard,
                        onCheckedChange = { onUpdateConfig(config.copy(thermalSafeGuard = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = XColors.AccentCyan, checkedTrackColor = XColors.ElectricBlue)
                    )
                }
            }
        }

        // Live Engine Progress
        item {
            GlassCard {
                val prog = state.exportProgress
                if (isProcessing && prog != null) {
                    Text("Processing: ${prog.stageLabel} · ${prog.percent}%", color = XColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (prog.percent / 100f).coerceIn(0f, 1f) },
                        color = XColors.AccentViolet,
                        trackColor = XColors.BorderGlass,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Backend: ${prog.activeBackend} · Dropped: ${prog.droppedFrames}", color = XColors.TextSecondary, fontSize = 11.sp)
                } else {
                    Text("Engine Status: ${state.status.label}", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    ElevatedActionButton(
                        text = if (hasSelectedVideo) "Generate ${config.fpsMultiplier}× Interpolated Video" else "Select Video in Video Studio Tab",
                        enabled = hasSelectedVideo,
                        accentStart = XColors.AccentViolet,
                        accentEnd = XColors.ElectricBlue,
                        onClick = onStartExport
                    )
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

/** Screen 6: Video Enhancement Studio with all 7 controls, Before/After slider, Reset & Apply. */
@Composable
fun VideoEnhancementScreen(
    state: XCoreState,
    filters: FilterParams,
    onUpdateFilters: (FilterParams) -> Unit,
    onReset: () -> Unit,
    onApplyToExport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Video Enhancement",
                subtitle = "X-Enhance pooled color, sharpness & denoise pipeline"
            )
        }

        // Real Before / After Comparison or Illustrated Preview
        item {
            GlassCard(highlightColor = XColors.AccentCyan) {
                val before = state.beforePreview
                val after = state.afterPreview
                if (before != null && after != null && !before.isRecycled && !after.isRecycled) {
                    Text("Real Output Comparison", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    BeforeAfterSlider(before = before, after = after)
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, XColors.BorderBright.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.illust_enhancement_split),
                            contentDescription = "Enhancement split illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatusBadge("Before", XColors.TextSecondary)
                            StatusBadge("After · X-Enhance", XColors.AccentCyan)
                        }
                        Text(
                            "Process a clip to inspect real source vs enhanced frames here.",
                            color = XColors.TextPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // All 7 Real X-Enhance Controls
        item {
            GlassCard {
                Text("Color & Clarity Adjustments", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                FilterSlider("Brightness", filters.brightness, -50..50, { onUpdateFilters(filters.copy(brightness = it)) }, XColors.ElectricBlue)
                FilterSlider("Contrast", filters.contrast, -50..50, { onUpdateFilters(filters.copy(contrast = it)) }, XColors.ElectricBlue)
                FilterSlider("Saturation", filters.saturation, -50..50, { onUpdateFilters(filters.copy(saturation = it)) }, XColors.AccentViolet)
                FilterSlider("Warmth", filters.warmth, -50..50, { onUpdateFilters(filters.copy(warmth = it)) }, XColors.StatusAmber)
                FilterSlider("Sharpness", filters.sharpness, 0..100, { onUpdateFilters(filters.copy(sharpness = it)) }, XColors.AccentCyan)
                FilterSlider("Spatial Denoise", filters.noiseReduction, 0..100, { onUpdateFilters(filters.copy(noiseReduction = it)) }, XColors.AccentCyan)
                FilterSlider("Temporal Denoise", filters.temporalDenoise, 0..100, { onUpdateFilters(filters.copy(temporalDenoise = it)) }, XColors.AccentViolet)
            }
        }

        // Quick Reset & Apply
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Reset All", color = XColors.TextSecondary, fontWeight = FontWeight.Bold)
                }
                ElevatedActionButton(
                    text = "Apply to Processing",
                    onClick = onApplyToExport,
                    modifier = Modifier.weight(1.6f)
                )
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}
