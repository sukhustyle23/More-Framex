package com.thewayyer.moreframex.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * THEWAYYER / MORE FRAMEX X-ENGINE 3D Design Tokens.
 * Deep obsidian/graphite foundations, dark navy glass panels,
 * restrained electric blue, cyan, and soft violet rim highlights.
 */
object XColors {
    val GraphiteBg = Color(0xFF06090F)
    val DeepNavy = Color(0xFF0B1220)
    val NavBarBg = Color(0xFF090E1A)
    val SurfaceCard = Color(0xFF101829)
    val SurfaceElevated = Color(0xFF162138)
    val SurfaceInput = Color(0xFF0B111E)
    val BorderGlass = Color(0xFF253554)
    val BorderBright = Color(0xFF3E5B91)

    val ElectricBlue = Color(0xFF2979FF)
    val AccentCyan = Color(0xFF00E5FF)
    val AccentViolet = Color(0xFF7C4DFF)
    val AccentPurple = Color(0xFF8B5CF6)

    val StatusGreen = Color(0xFF10B981)
    val StatusAmber = Color(0xFFF59E0B)
    val StatusRed = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFF3F6FC)
    val TextSecondary = Color(0xFF9AA9C2)
    val TextMuted = Color(0xFF647593)
}

/** Provides reduced-animation preference throughout the Compose tree. */
val LocalReducedAnimations = compositionLocalOf { false }

private val XDarkColorScheme = darkColorScheme(
    primary = XColors.ElectricBlue,
    onPrimary = Color.White,
    secondary = XColors.AccentViolet,
    onSecondary = Color.White,
    tertiary = XColors.AccentCyan,
    onTertiary = Color(0xFF03131A),
    background = XColors.GraphiteBg,
    onBackground = XColors.TextPrimary,
    surface = XColors.DeepNavy,
    onSurface = XColors.TextPrimary,
    surfaceVariant = XColors.SurfaceCard,
    onSurfaceVariant = XColors.TextSecondary,
    error = XColors.StatusRed,
    outline = XColors.BorderGlass
)

@Composable
fun XEngineTheme(
    reducedAnimations: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalReducedAnimations provides reducedAnimations) {
        MaterialTheme(
            colorScheme = XDarkColorScheme,
            content = content
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlightColor: Color = XColors.BorderGlass,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedAnimations.current
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && !reduced) 0.985f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 110),
        label = "glass_press"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        XColors.SurfaceElevated.copy(alpha = 0.86f),
                        XColors.SurfaceCard.copy(alpha = 0.94f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = 0.68f),
                        XColors.BorderGlass.copy(alpha = 0.28f)
                    )
                ),
                shape = shape
            )
            .let { mod ->
                if (onClick != null) {
                    mod.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else mod
            }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

/**
 * 3D-inspired primary action button with layered bevel gradient and subtle press compression.
 */
@Composable
fun ElevatedActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentStart: Color = XColors.ElectricBlue,
    accentEnd: Color = XColors.AccentViolet
) {
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedAnimations.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 100),
        label = "btn_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(accentStart, accentEnd))
                } else {
                    Brush.horizontalGradient(listOf(XColors.SurfaceElevated, XColors.SurfaceCard))
                }
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled) 0.36f else 0.08f),
                        Color.Transparent
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                color = if (enabled) Color.White else XColors.TextMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = 0.4.sp
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Text(
        text = text.uppercase(),
        color = accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.44f), shape)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}
