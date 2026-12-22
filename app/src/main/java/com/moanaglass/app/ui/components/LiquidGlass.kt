package com.moanaglass.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Refractive Liquid Glass surface:
 *  - Multi-stop diagonal translucent gradient (21% -> 11% -> 7% white opacity)
 *  - Bright specular top-left rim border (~45% white fading to 12% bottom-right)
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.982f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassCardScale"
    )

    val topAlpha = if (elevated) 0.23f else 0.19f
    val midAlpha = if (elevated) 0.12f else 0.10f
    val botAlpha = if (elevated) 0.08f else 0.06f

    val bgBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = topAlpha),
            Color.White.copy(alpha = midAlpha),
            Color.White.copy(alpha = botAlpha),
        ),
        start = Offset(0f, 0f),
        end = Offset(900f, 900f),
    )

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.46f),
            Color.White.copy(alpha = 0.20f),
            Color.White.copy(alpha = 0.12f),
        ),
        start = Offset(0f, 0f),
        end = Offset(800f, 800f),
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Color(0x38050A14))
            .background(bgBrush)
            .border(width = 1.dp, brush = rimBrush, shape = shape)
            .then(clickMod),
        content = content
    )
}

/**
 * Full-pill Liquid Glass button / chip with spring press physics.
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color = Color(0xFF38BDF8),
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "pillScale"
    )

    val bgBrush = if (selected) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.34f),
                accentColor.copy(alpha = 0.16f),
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    }

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            if (selected) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.14f),
        )
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color(0x40050A14))
            .background(bgBrush)
            .border(1.dp, rimBrush, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Animated diagonal specular light sheen sweeping across the Hero card on open.
 */
@Composable
fun SpecularSheenSweep(
    triggerKey: Any,
    modifier: Modifier = Modifier,
) {
    val progress = remember(triggerKey) { Animatable(-0.6f) }
    LaunchedEffect(triggerKey) {
        progress.snapTo(-0.6f)
        delay(120)
        progress.animateTo(
            targetValue = 1.6f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                val p = progress.value
                if (p in -0.5f..1.5f) {
                    val x = size.width * p
                    val brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        start = Offset(x - size.width * 0.35f, 0f),
                        end = Offset(x + size.width * 0.15f, size.height),
                    )
                    drawRect(brush = brush)
                }
            }
    )
}

/**
 * Soft pulsing status dot for Next Up / Prime Bite Window.
 */
@Composable
fun PulsingStatusDot(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "pulseDot")
    val haloScale by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "haloScale"
    )
    val haloAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "haloAlpha"
    )

    Box(modifier = modifier.size(14.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/**
 * Spring-bouncing glass toggle switch for the frosted Settings sheet.
 */
@Composable
fun LiquidGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color = Color(0xFF38BDF8),
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toggleThumb"
    )

    Box(
        modifier = Modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(
                if (checked) accentColor.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.12f)
            )
            .border(
                1.dp,
                if (checked) accentColor.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.30f),
                CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.72f))
                    )
                )
        )
    }
}

/**
 * Staggered spring entrance: subtle upward lift + scale-in with damped spring physics.
 */
@Composable
fun StaggeredGlassEntrance(
    index: Int,
    content: @Composable () -> Unit,
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(8) * 45L))
        anim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val v = anim.value
            alpha = v.coerceIn(0f, 1f)
            translationY = (1f - v) * 28f
            val s = 0.96f + 0.04f * v
            scaleX = s
            scaleY = s
        }
    ) {
        content()
    }
}

/**
 * Quiet colored accent rail on the left edge of day cards (replaces cluttered text tags).
 */
@Composable
fun QuietAccentRail(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(3.5.dp)
            .fillMaxHeight()
            .padding(vertical = 14.dp)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        color.copy(alpha = 0.95f),
                        color.copy(alpha = 0.45f),
                    )
                )
            )
    )
}
