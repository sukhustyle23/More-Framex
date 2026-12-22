package com.thewayyer.moreframex.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.domain.XModuleInfo
import com.thewayyer.moreframex.engine.xengine.XCoreState
import com.thewayyer.moreframex.engine.xengine.XLive
import com.thewayyer.moreframex.engine.xengine.XLiveTelemetry
import com.thewayyer.moreframex.ui.components.ChipButton
import com.thewayyer.moreframex.ui.components.FilterSlider
import com.thewayyer.moreframex.ui.components.MetricTile
import com.thewayyer.moreframex.ui.components.SectionHeader
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.GlassCard
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import java.util.Locale

/** Screen 7: Live Screen Processing powered by MediaProjection & X-Live. */
@Composable
fun LiveProcessingScreen(
    telemetry: XLiveTelemetry,
    captureStatusMessage: String?,
    onStartCapture: (width: Int, height: Int) -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onStopCapture: () -> Unit
) {
    var selectedRes by remember { mutableStateOf(640 to 360) }
    var enhanceOn by remember { mutableStateOf(XLive.enhanceEnabled) }
    var liveMult by remember { mutableStateOf(XLive.liveMultiplier) }
    var gamingRefineOn by remember { mutableStateOf(XLive.gamingRefineEnabled) }
    var liveSharpness by remember { mutableStateOf(XLive.liveFilters.sharpness) }
    var liveContrast by remember { mutableStateOf(XLive.liveFilters.contrast) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Live Processing",
                subtitle = "Real-time MediaProjection frame analysis & X-Enhance",
                trailing = {
                    StatusBadge(
                        text = when {
                            telemetry.running && telemetry.paused -> "Paused"
                            telemetry.running -> "Active · ${liveMult}×"
                            else -> "Standby"
                        },
                        accent = when {
                            telemetry.running && telemetry.paused -> XColors.StatusAmber
                            telemetry.running -> XColors.StatusGreen
                            else -> XColors.TextMuted
                        }
                    )
                }
            )
        }

        // Live Preview Viewport or Custom 3D Illustration
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(XColors.GraphiteBg)
                    .border(
                        1.2.dp,
                        if (telemetry.running) XColors.StatusGreen.copy(alpha = 0.65f) else XColors.BorderBright.copy(alpha = 0.5f),
                        RoundedCornerShape(22.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                val bmp = telemetry.previewBitmap
                if (telemetry.running && bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = remember(bmp) { bmp.asImageBitmap() },
                        contentDescription = "Live processed screen preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    StatusBadge(
                        text = "LIVE · ${telemetry.width}×${telemetry.height} · ${liveMult}×",
                        accent = XColors.StatusGreen,
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.illust_live_capture),
                        contentDescription = "Live screen capture illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF06090F).copy(alpha = 0.86f))))
                    )
                    Column(
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("MediaProjection Foreground Service", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Tap Start Live Capture to grant Android screen-capture consent.", color = XColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // Actual Live Telemetry Tiles
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Captured FPS", if (telemetry.running) String.format(Locale.US, "%.1f", telemetry.capturedFps) else "—", XColors.TextPrimary, Modifier.weight(1f))
                MetricTile("Preview FPS", if (telemetry.running) String.format(Locale.US, "%.1f", telemetry.processedPreviewFps) else "—", XColors.AccentCyan, Modifier.weight(1f))
                MetricTile("Latency", if (telemetry.running) "${String.format(Locale.US, "%.1f", telemetry.latencyMs)} ms" else "—", XColors.AccentViolet, Modifier.weight(1f))
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Dropped", "${telemetry.droppedFrames}", if (telemetry.droppedFrames > 0L) XColors.StatusAmber else XColors.StatusGreen, Modifier.weight(1f))
                MetricTile("Thermal", telemetry.thermalLabel, XColors.TextPrimary, Modifier.weight(1f))
                MetricTile("Memory", "${telemetry.memoryUsedMb} MB", XColors.TextPrimary, Modifier.weight(1f))
            }
        }

        // Capture Resolution, 1x-4x Live Frame Gen & Gaming Refine Settings
        item {
            GlassCard {
                Text("Live Frame Generation Preview", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Off (1×)", 2 to "2× Gen", 3 to "3× Gen", 4 to "4× Gen").forEach { (m, label) ->
                        ChipButton(label, liveMult == m, {
                            liveMult = m
                            XLive.liveMultiplier = m
                            XLive.interpolateExperimentEnabled = m >= 2
                        }, XColors.AccentViolet)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Capture Resolution", color = XColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf((480 to 270) to "480×270", (640 to 360) to "640×360", (1280 to 720) to "1280×720 HD").forEach { (res, label) ->
                        ChipButton(label, selectedRes == res, { selectedRes = res }, XColors.AccentCyan)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gaming Refine Mode", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Boosts contrast, vibrance, edge clarity & shadow detail for game previews", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = gamingRefineOn,
                        onCheckedChange = {
                            gamingRefineOn = it
                            XLive.gamingRefineEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = XColors.StatusGreen, checkedTrackColor = XColors.ElectricBlue)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live X-Enhance Filter", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Apply contrast & sharpening directly to captured frames", color = XColors.TextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = enhanceOn,
                        onCheckedChange = {
                            enhanceOn = it
                            XLive.enhanceEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = XColors.AccentCyan, checkedTrackColor = XColors.ElectricBlue)
                    )
                }
                Spacer(Modifier.height(6.dp))
                FilterSlider("Live Sharpness", liveSharpness, 0..60, {
                    liveSharpness = it
                    XLive.liveFilters = XLive.liveFilters.copy(sharpness = it)
                }, XColors.AccentCyan)
                FilterSlider("Live Contrast", liveContrast, -20..40, {
                    liveContrast = it
                    XLive.liveFilters = XLive.liveFilters.copy(contrast = it)
                }, XColors.ElectricBlue)
            }
        }

        // Start / Pause / Stop Actions
        item {
            GlassCard {
                val err = telemetry.lastError ?: captureStatusMessage
                if (err != null) {
                    Text(err, color = XColors.StatusRed, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                }
                if (!telemetry.running) {
                    ElevatedActionButton(
                        text = "Start Live Capture (${selectedRes.first}×${selectedRes.second})",
                        accentStart = XColors.StatusGreen,
                        accentEnd = XColors.ElectricBlue,
                        onClick = { onStartCapture(selectedRes.first, selectedRes.second) }
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { if (telemetry.paused) onResumeCapture() else onPauseCapture() },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(if (telemetry.paused) "Resume" else "Pause", color = XColors.AccentCyan, fontWeight = FontWeight.Bold)
                        }
                        ElevatedActionButton(
                            text = "Stop Capture",
                            accentStart = XColors.StatusRed,
                            accentEnd = Color(0xFFB91C1C),
                            onClick = onStopCapture,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Honest Android OS Limits Notice
        item {
            GlassCard(highlightColor = XColors.StatusAmber.copy(alpha = 0.5f)) {
                Text("Android OS Platform Limits", color = XColors.StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "More FrameX processes frames captured via official MediaProjection APIs for live preview. Android forbids reading internal FPS counters of external games, injecting frames into other apps, or overriding display hardware refresh rates.",
                    color = XColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
fun EngineHubSubNav(
    activeSubTab: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ChipButton("X-Engine", activeSubTab == 0, { onSelect(0) }, XColors.AccentViolet)
        ChipButton("Hardware", activeSubTab == 1, { onSelect(1) }, XColors.AccentCyan)
        ChipButton("Benchmark", activeSubTab == 2, { onSelect(2) }, XColors.ElectricBlue)
    }
}

/** Screen 8: X-Engine Control Center displaying all 12 real modules with individual diagnostics. */
@Composable
fun XEngineControlCenterScreen(
    state: XCoreState,
    modules: List<XModuleInfo>,
    onRefreshHardware: () -> Unit,
    onTrimMemory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "X-Engine Control Center",
                subtitle = "12 local multimedia modules · Zero cloud dependencies"
            )
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, XColors.BorderBright.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.illust_gpu_cpu_core),
                    contentDescription = "Dual GPU/CPU X-Engine hardware",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF06090F).copy(alpha = 0.90f), Color.Transparent)))
                )
                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusBadge("${modules.count { it.active }}/12 Active", XColors.AccentCyan)
                    Text("Active Backend", color = XColors.TextMuted, fontSize = 10.sp)
                    Text(state.activeBackend.label, color = XColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onRefreshHardware, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("Re-Probe Hardware", color = XColors.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onTrimMemory, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("Trim X-Memory", color = XColors.AccentViolet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        items(modules.chunked(3)) { rowMods ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowMods.forEach { mod ->
                    val iconRes = when (mod.id) {
                        "x-core" -> R.drawable.ic_mod_core
                        "x-gpu" -> R.drawable.ic_mod_gpu
                        "x-cpu" -> R.drawable.ic_mod_cpu
                        "x-flow", "x-interp" -> R.drawable.ic_mod_flow
                        "x-thermal" -> R.drawable.ic_mod_thermal
                        "x-memory" -> R.drawable.ic_mod_memory
                        "x-enhance" -> R.drawable.ic_timeline
                        "x-codec" -> R.drawable.ic_export_video
                        "x-live" -> R.drawable.ic_nav_live
                        else -> R.drawable.ic_nav_engine
                    }
                    val accent = if (mod.active) XColors.AccentCyan else XColors.ElectricBlue
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        highlightColor = if (mod.active) accent.copy(alpha = 0.65f) else XColors.BorderGlass
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = iconRes),
                                    contentDescription = mod.name,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                mod.name,
                                color = XColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                if (mod.active) "Active" else "Standby",
                                color = if (mod.active) XColors.StatusGreen else XColors.TextMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            GlassCard(highlightColor = XColors.StatusGreen.copy(alpha = 0.6f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge("${modules.count { it.active }}/12 Modules Active", XColors.StatusGreen)
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}
