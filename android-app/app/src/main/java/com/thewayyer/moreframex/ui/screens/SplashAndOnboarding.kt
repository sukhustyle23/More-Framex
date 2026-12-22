package com.thewayyer.moreframex.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewayyer.moreframex.R
import com.thewayyer.moreframex.ui.theme.ElevatedActionButton
import com.thewayyer.moreframex.ui.theme.LocalReducedAnimations
import com.thewayyer.moreframex.ui.theme.StatusBadge
import com.thewayyer.moreframex.ui.theme.XColors

/** Screen 1: Animated Splash Screen with 3D X-Engine emblem and Thewayyer branding. */
@Composable
fun SplashScreen() {
    val reduced = LocalReducedAnimations.current
    val pulseScale = if (!reduced) {
        val transition = rememberInfiniteTransition(label = "splash_pulse")
        val s by transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "logo_scale"
        )
        s
    } else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(XColors.GraphiteBg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.hero_xengine_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.55f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(
                            XColors.ElectricBlue.copy(alpha = 0.14f),
                            XColors.GraphiteBg.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .scale(pulseScale)
                    .size(132.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            listOf(XColors.AccentCyan.copy(alpha = 0.8f), XColors.AccentViolet.copy(alpha = 0.7f))
                        ),
                        shape = RoundedCornerShape(32.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.xengine_logo_3d),
                    contentDescription = "More FrameX logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "MORE FRAMEX",
                color = XColors.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp
            )
            Text(
                "by Thewayyer · X-Engine Multimedia",
                color = XColors.AccentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "Initializing offline X-Engine modules...",
                color = XColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

private data class OnboardingPage(
    val imageRes: Int,
    val badge: String,
    val accent: Color,
    val title: String,
    val description: String,
    val highlights: List<String>
)

/** Screen 2: 3-page Onboarding showcasing real offline multimedia capabilities. */
@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val pages = remember {
        listOf(
            OnboardingPage(
                imageRes = R.drawable.illust_enhancement_split,
                badge = "X-ENHANCE STUDIO",
                accent = XColors.AccentCyan,
                title = "Crystal-Clear Video Enhancement",
                description = "Adjust brightness, contrast, saturation, sharpness, warmth, spatial and temporal denoise locally with live before-and-after inspection.",
                highlights = listOf("Zero cloud uploads", "Before / After slider", "Pooled memory pipeline")
            ),
            OnboardingPage(
                imageRes = R.drawable.illust_interpolation,
                badge = "X-FLOW · X-INTERPOLATE",
                accent = XColors.AccentViolet,
                title = "Genuine 2× / 3× / 4× Frame Generation",
                description = "Synthesize intermediate video frames using bidirectional block motion estimation, occlusion checks, and exact monotonic timestamps.",
                highlights = listOf("Up to 4K / 120 FPS capable", "H.264 & H.265 export", "Scene-cut safe fallback")
            ),
            OnboardingPage(
                imageRes = R.drawable.illust_gpu_cpu_core,
                badge = "12-MODULE X-ENGINE",
                accent = XColors.ElectricBlue,
                title = "Real Hardware Diagnostics & Control",
                description = "Inspect actual MediaCodec encoders, OpenGL ES GPU support, live capture latency, thermal states, and measured benchmarks.",
                highlights = listOf("No fabricated metrics", "Multi-core CPU + GLES", "100% offline processing")
            )
        )
    }

    var pageIndex by remember { mutableIntStateOf(0) }
    val current = pages[pageIndex]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(XColors.GraphiteBg)
    ) {
        Image(
            painter = painterResource(id = R.drawable.hero_xengine_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.25f
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.xengine_logo_3d),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Text("MORE FRAMEX", color = XColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 1.4.sp)
                }
                Text(
                    "Skip",
                    color = XColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onComplete)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(226.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(
                            1.2.dp,
                            Brush.linearGradient(listOf(current.accent.copy(alpha = 0.7f), XColors.BorderGlass)),
                            RoundedCornerShape(24.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = current.imageRes),
                        contentDescription = current.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                StatusBadge(current.badge, current.accent)

                Text(
                    text = current.title,
                    color = XColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    lineHeight = 30.sp
                )
                Text(
                    text = current.description,
                    color = XColors.TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    current.highlights.forEach { h ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(XColors.SurfaceCard.copy(alpha = 0.9f))
                                .border(1.dp, XColors.BorderGlass, RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                h,
                                color = XColors.TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    pages.forEachIndexed { idx, p ->
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(if (idx == pageIndex) 28.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (idx == pageIndex) p.accent else XColors.BorderGlass)
                        )
                    }
                }

                ElevatedActionButton(
                    text = if (pageIndex < pages.lastIndex) "Continue" else "Get Started",
                    accentStart = XColors.ElectricBlue,
                    accentEnd = current.accent,
                    onClick = {
                        if (pageIndex < pages.lastIndex) {
                            pageIndex++
                        } else {
                            onComplete()
                        }
                    }
                )
            }
        }
    }
}
