package com.thewayyer.moreframex.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.engine.xengine.XCoreState
import com.thewayyer.moreframex.ui.components.AnimatedSectionEntrance
import com.thewayyer.moreframex.ui.components.AssetBannerCard
import com.thewayyer.moreframex.ui.components.MetricTile
import com.thewayyer.moreframex.ui.components.SectionHeader
import com.thewayyer.moreframex.ui.components.TelemetrySparkline
import com.thewayyer.moreframex.ui.components.VideoThumbnail
import com.thewayyer.moreframex.ui.components.XEngine3DCore
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.GlassCard
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Screen 3: Futuristic Main Dashboard powered strictly by real engine state & history. */
@Composable
fun DashboardScreen(
    state: XCoreState,
    liveRunning: Boolean,
    activeProfileName: String,
    onOpenProcess: () -> Unit,
    onOpenInterpolation: () -> Unit,
    onOpenEnhancement: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenEngine: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBenchmark: () -> Unit,
    onOpenOutput: (ProcessingHistoryEntry) -> Unit
) {
    val dateFmt = SimpleDateFormat("MMM d · HH:mm", Locale.US)
    val effectiveStatus = if (liveRunning && state.status == XEngineStatus.IDLE) XEngineStatus.LIVE else state.status
    val liveFps = state.exportProgress?.measuredFps ?: 0.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // Hero Greeting + 3D X-Engine Centerpiece
        item {
            AnimatedSectionEntrance {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, XColors.BorderBright.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_xengine_bg),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                        alpha = 0.6f
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF06090F).copy(alpha = 0.45f),
                                        Color(0xFF0B1220).copy(alpha = 0.90f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("WELCOME BACK", color = XColors.AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Text("More FrameX Studio", color = XColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Thewayyer · $activeProfileName", color = XColors.TextSecondary, fontSize = 11.sp)
                            }
                            StatusBadge(
                                text = effectiveStatus.label.substringBefore(" "),
                                accent = when (effectiveStatus) {
                                    XEngineStatus.LIVE -> XColors.StatusGreen
                                    XEngineStatus.PROCESSING -> XColors.AccentCyan
                                    XEngineStatus.THROTTLED -> XColors.StatusAmber
                                    XEngineStatus.ERROR -> XColors.StatusRed
                                    else -> XColors.ElectricBlue
                                }
                            )
                        }

                        XEngine3DCore(
                            status = effectiveStatus,
                            backendLabel = state.activeBackend.label,
                            fpsValue = liveFps,
                            compact = true
                        )

                        ElevatedActionButton(
                            text = if (state.status == XEngineStatus.PROCESSING) {
                                "View Active Processing (${state.exportProgress?.percent ?: 0}%)"
                            } else {
                                "Start Video Processing"
                            },
                            onClick = onOpenProcess
                        )
                    }
                }
            }
        }

        // Real Hardware Telemetry Snapshot
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = "Max Encoder",
                    value = state.encoderCaps?.let { "${it.maxSupportedHeight}p / ${it.maxSupportedFps}" } ?: "Probing...",
                    accent = XColors.AccentCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Heap Pool",
                    value = "${state.memorySnapshot.usedHeapMb}/${state.memorySnapshot.maxHeapMb} MB",
                    accent = XColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Thermal",
                    value = state.thermalSnapshot?.statusLabel ?: "Checking",
                    accent = when (state.thermalSnapshot?.statusLabel) {
                        "Severe", "Critical" -> XColors.StatusRed
                        "Moderate" -> XColors.StatusAmber
                        else -> XColors.StatusGreen
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Primary 2x2 Visual Feature Grid
        item {
            SectionHeader("Workspaces", "Select an offline X-Engine module")
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssetBannerCard(
                        imageRes = R.drawable.illust_interpolation,
                        title = "Frame Gen",
                        subtitle = "2× / 3× / 4× motion flow",
                        badge = "X-FLOW",
                        accent = XColors.AccentViolet,
                        heightDp = 128,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenInterpolation
                    )
                    AssetBannerCard(
                        imageRes = R.drawable.illust_live_capture,
                        title = "Live Capture",
                        subtitle = if (liveRunning) "Processing active" else "MediaProjection ready",
                        badge = if (liveRunning) "LIVE" else "X-LIVE",
                        accent = if (liveRunning) XColors.StatusGreen else XColors.AccentCyan,
                        heightDp = 128,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenLive
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssetBannerCard(
                        imageRes = R.drawable.illust_enhancement_split,
                        title = "Enhance",
                        subtitle = "Color, sharpen & denoise",
                        badge = "X-ENHANCE",
                        accent = XColors.ElectricBlue,
                        heightDp = 128,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenEnhancement
                    )
                    AssetBannerCard(
                        imageRes = R.drawable.illust_gpu_cpu_core,
                        title = "Hardware",
                        subtitle = "${state.encoderCaps?.codecs?.size ?: 0} encoders detected",
                        badge = "MONITOR",
                        accent = XColors.AccentCyan,
                        heightDp = 128,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenMonitor
                    )
                }
            }
        }

        // Real-time Performance Graph & Quick Actions
        item {
            GlassCard(highlightColor = XColors.BorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Measured Throughput", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (state.fpsHistory.isNotEmpty()) "Live samples from active X-Codec run" else "Run export or benchmark to plot real FPS",
                            color = XColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    StatusBadge("${state.history.size} Runs", XColors.ElectricBlue)
                }
                Spacer(Modifier.height(10.dp))
                TelemetrySparkline(
                    values = state.fpsHistory,
                    emptyLabel = "Awaiting real processing telemetry"
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickActionTile("12-Module Core", "Control Center", XColors.AccentViolet, Modifier.weight(1f), onOpenEngine)
                    QuickActionTile("Run Benchmark", "${state.benchmarkHistory.size} saved", XColors.AccentCyan, Modifier.weight(1f), onOpenBenchmark)
                }
            }
        }

        // Recent Projects
        item {
            SectionHeader(
                title = "Recent Projects",
                subtitle = "${state.history.size} completed offline exports",
                trailing = {
                    Text(
                        "View All",
                        color = XColors.AccentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onOpenHistory).padding(6.dp)
                    )
                }
            )
        }

        if (state.history.isEmpty()) {
            item {
                GlassCard(onClick = onOpenProcess) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_empty_history),
                            contentDescription = null,
                            modifier = Modifier.size(56.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("No processed videos yet", color = XColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Select a video to run genuine frame interpolation and enhancement locally.", color = XColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            items(state.history.take(3), key = { it.id }) { entry ->
                GlassCard(onClick = { onOpenOutput(entry) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        VideoThumbnail(
                            uriString = entry.outputUri,
                            modifier = Modifier.width(86.dp).height(58.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.sourceName,
                                color = XColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${entry.outputResolution} · ${String.format(Locale.US, "%.1f", entry.measuredFps)} FPS",
                                color = XColors.AccentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                dateFmt.format(Date(entry.timestampMs)),
                                color = XColors.TextMuted,
                                fontSize = 10.sp
                            )
                        }
                        StatusBadge(
                            text = if (entry.status.contains("Pass", ignoreCase = true) || entry.status.contains("Comp", ignoreCase = true)) "OK" else entry.status.take(6),
                            accent = if (entry.errorMessage == null) XColors.StatusGreen else XColors.StatusAmber
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(XColors.GraphiteBg.copy(alpha = 0.72f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(subtitle, color = accent, fontSize = 10.sp, maxLines = 1)
    }
}
