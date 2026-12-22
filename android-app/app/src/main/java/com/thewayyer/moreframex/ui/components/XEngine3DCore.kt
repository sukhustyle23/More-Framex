package com.thewayyer.moreframex.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.domain.XEngineStatus
import com.thewayyer.moreframex.ui.theme.LocalReducedAnimations
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private object ThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 16L).toInt().coerceIn(2048, 8192)
    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }
    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) cache.put(key, bitmap)
    }
}

/**
 * Central 3D X-Engine centerpiece featuring the machined titanium X emblem
 * and real-state orbital telemetry rings. Idle stays calm; active spins gently.
 */
@Composable
fun XEngine3DCore(
    status: XEngineStatus,
    backendLabel: String,
    fpsValue: Double,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val reduced = LocalReducedAnimations.current
    val isActive = status == XEngineStatus.PROCESSING ||
        status == XEngineStatus.LIVE ||
        status == XEngineStatus.PROBING ||
        status == XEngineStatus.THROTTLED

    val accent = when (status) {
        XEngineStatus.PROCESSING -> XColors.AccentCyan
        XEngineStatus.LIVE -> XColors.StatusGreen
        XEngineStatus.THROTTLED -> XColors.StatusAmber
        XEngineStatus.ERROR -> XColors.StatusRed
        XEngineStatus.COMPLETED -> XColors.ElectricBlue
        else -> XColors.ElectricBlue
    }

    val angle = if (isActive && !reduced) {
        val transition = rememberInfiniteTransition(label = "xengine_orbit")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (status == XEngineStatus.THROTTLED) 5400 else 2800,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbit_angle"
        )
        a
    } else {
        0f
    }

    val boxHeight = if (compact) 156.dp else 208.dp
    val canvasSize = if (compact) 148.dp else 198.dp
    val emblemSize = if (compact) 68.dp else 90.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(boxHeight),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(canvasSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.45f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (isActive) 0.28f else 0.14f),
                        XColors.AccentViolet.copy(alpha = if (isActive) 0.14f else 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.56f
                ),
                radius = size.minDimension * 0.56f,
                center = center
            )

            drawCircle(
                color = XColors.BorderBright.copy(alpha = 0.45f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )

            rotate(degrees = angle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, accent, XColors.AccentViolet, Color.Transparent),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = if (isActive) 155f else 72f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val innerR = radius * 0.80f
            rotate(degrees = -angle * 0.6f, pivot = center) {
                drawArc(
                    color = XColors.AccentCyan.copy(alpha = if (isActive) 0.72f else 0.28f),
                    startAngle = 36f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerR, center.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(emblemSize)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.72f), XColors.AccentViolet.copy(alpha = 0.55f))
                        ),
                        shape = RoundedCornerShape(22.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.xengine_logo_3d),
                    contentDescription = "More FrameX X-Engine emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isActive && fpsValue > 0.0) {
                    "${String.format(Locale.US, "%.1f", fpsValue)} FPS"
                } else {
                    status.label
                },
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Text(
                text = backendLabel.substringBefore(" "),
                color = XColors.TextMuted,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp
            )
        }
    }
}

/** Real-time sparkline driven strictly by genuine measured FPS samples. */
@Composable
fun TelemetrySparkline(
    values: List<Float>,
    accent: Color = XColors.AccentCyan,
    modifier: Modifier = Modifier,
    emptyLabel: String = "No active processing samples"
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(XColors.GraphiteBg.copy(alpha = 0.72f))
            .border(1.dp, XColors.BorderGlass.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (values.size < 2) {
            Text(emptyLabel, color = XColors.TextMuted, fontSize = 11.sp)
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
                val linePath = Path()
                val fillPath = Path()
                values.forEachIndexed { i, v ->
                    val x = (i.toFloat() / (values.size - 1)) * size.width
                    val y = size.height - ((v / maxVal).coerceIn(0f, 1f) * size.height)
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.25f), Color.Transparent))
                )
                drawPath(
                    path = linePath,
                    color = accent,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

/** Genuine Before/After split slider comparing real source and processed frames. */
@Composable
fun BeforeAfterSlider(
    before: Bitmap,
    after: Bitmap,
    modifier: Modifier = Modifier
) {
    var split by remember { mutableFloatStateOf(0.5f) }
    val beforeImg = remember(before) { before.asImageBitmap() }
    val afterImg = remember(after) { after.asImageBitmap() }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(XColors.GraphiteBg)
                .border(1.dp, XColors.BorderBright.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Image(
                bitmap = afterImg,
                contentDescription = "Processed frame",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cutX = size.width * split
                clipRect(left = 0f, top = 0f, right = cutX, bottom = size.height) {
                    drawImage(
                        image = beforeImg,
                        dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())
                    )
                }
                drawLine(
                    color = XColors.AccentCyan,
                    start = Offset(cutX, 0f),
                    end = Offset(cutX, size.height),
                    strokeWidth = 2.2.dp.toPx()
                )
                drawCircle(
                    color = XColors.AccentCyan,
                    radius = 6.dp.toPx(),
                    center = Offset(cutX, size.height / 2f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "BEFORE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                Text(
                    "AFTER · X-ENGINE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = XColors.AccentCyan,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = split,
            onValueChange = { split = it },
            colors = SliderDefaults.colors(
                thumbColor = XColors.AccentCyan,
                activeTrackColor = XColors.ElectricBlue,
                inactiveTrackColor = XColors.BorderGlass
            )
        )
    }
}

/**
 * Interactive schematic visualizing actual original vs synthesized intermediate frame slots
 * and X-Flow block/radius configuration.
 */
@Composable
fun FrameInterpolationVisualizer(
    multiplier: Int,
    blockSize: Int,
    searchRadius: Int,
    motionActive: Boolean,
    modifier: Modifier = Modifier
) {
    val totalSlots = multiplier.coerceIn(1, 4) + 1
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(XColors.GraphiteBg.copy(alpha = 0.85f))
            .border(1.dp, XColors.BorderGlass, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Frame Synthesis Timeline", color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "${blockSize}×${blockSize} block · ${searchRadius}px search",
                color = XColors.AccentCyan,
                fontSize = 10.sp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (idx in 0 until totalSlots) {
                val isOriginal = idx == 0 || idx == totalSlots - 1
                val frameLabel = when {
                    idx == 0 -> "F0"
                    idx == totalSlots - 1 -> "F1"
                    else -> "GEN"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isOriginal) {
                                Brush.verticalGradient(listOf(XColors.SurfaceElevated, XColors.SurfaceCard))
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        XColors.AccentViolet.copy(alpha = if (motionActive) 0.42f else 0.22f),
                                        XColors.ElectricBlue.copy(alpha = 0.16f)
                                    )
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (isOriginal) XColors.BorderBright else XColors.AccentViolet.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            frameLabel,
                            color = if (isOriginal) XColors.TextPrimary else XColors.AccentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isOriginal) "Original" else "${String.format(Locale.US, "%.2f", idx.toFloat() / (totalSlots - 1))}t",
                            color = XColors.TextMuted,
                            fontSize = 9.sp
                        )
                    }
                }
            }
        }
        Text(
            if (motionActive) {
                "Intermediate frames (${totalSlots - 2} per pair) generated using bidirectional X-Flow vectors."
            } else {
                "Frame blending / filter-only mode active (motion compensation bypassed)."
            },
            color = XColors.TextSecondary,
            fontSize = 10.sp
        )
    }
}

/**
 * Safely loads a single low-resolution thumbnail frame from a local video URI or file path.
 * Uses bounded LRU caching and guarantees MediaMetadataRetriever.release().
 */
@Composable
fun VideoThumbnail(
    uriString: String?,
    modifier: Modifier = Modifier,
    @DrawableRes fallbackRes: Int = R.drawable.illust_interpolation
) {
    val context = LocalContext.current
    var bitmap by remember(uriString) {
        mutableStateOf(uriString?.let { ThumbnailCache.get(it) })
    }

    LaunchedEffect(uriString) {
        if (uriString.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        ThumbnailCache.get(uriString)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "content") {
                    retriever.setDataSource(context, parsed)
                } else {
                    val path = if (parsed.scheme == "file") parsed.path else uriString
                    if (path != null && File(path).exists()) {
                        retriever.setDataSource(path)
                    } else {
                        return@withContext null
                    }
                }
                val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@withContext null
                val targetW = 320
                val scale = targetW.toFloat() / raw.width.coerceAtLeast(1)
                val targetH = (raw.height * scale).toInt().coerceAtLeast(90)
                val scaled = if (raw.width > targetW) {
                    val s = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                    if (s != raw) raw.recycle()
                    s
                } else raw
                ThumbnailCache.put(uriString, scaled)
                scaled
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        bitmap = loaded
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(XColors.GraphiteBg)
            .border(1.dp, XColors.BorderGlass, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        val b = bitmap
        if (b != null && !b.isRecycled) {
            Image(
                bitmap = remember(b) { b.asImageBitmap() },
                contentDescription = "Video thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = fallbackRes),
                contentDescription = "Video preview placeholder",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.72f
            )
        }
    }
}

/** Commercial artwork banner card with dark readability scrim and action click. */
@Composable
fun AssetBannerCard(
    @DrawableRes imageRes: Int,
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    modifier: Modifier = Modifier,
    heightDp: Int = 132,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(shape)
            .border(1.dp, accent.copy(alpha = 0.36f), shape)
            .clickable(onClick = onClick)
    ) {
        Image(
            painter = painterResource(id = imageRes),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF06090F).copy(alpha = 0.32f),
                            Color(0xFF06090F).copy(alpha = 0.88f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            StatusBadge(badge, accent)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = XColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = XColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    accent: Color = XColors.TextPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(XColors.GraphiteBg.copy(alpha = 0.7f))
            .border(1.dp, XColors.BorderGlass.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label.uppercase(), color = XColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = XColors.AccentCyan
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.2f) else XColors.SurfaceInput)
            .border(1.dp, if (selected) accent else XColors.BorderGlass, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else XColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun FilterSlider(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    accent: Color = XColors.ElectricBlue
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = XColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                if (value > 0 && range.first < 0) "+$value" else "$value",
                color = if (value == 0) XColors.TextMuted else XColors.AccentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = XColors.AccentCyan,
                activeTrackColor = accent,
                inactiveTrackColor = XColors.BorderGlass
            )
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = XColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            if (subtitle != null) {
                Text(subtitle, color = XColors.TextSecondary, fontSize = 11.sp)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun NavVectorIcon(@DrawableRes iconRes: Int, contentDescription: String, selected: Boolean) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (selected) XColors.AccentCyan.copy(alpha = 0.16f) else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = if (selected) XColors.AccentCyan else XColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun AnimatedSectionEntrance(
    visible: Boolean = true,
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedAnimations.current
    if (reduced) {
        content()
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 12 }
        ) {
            content()
        }
    }
}
