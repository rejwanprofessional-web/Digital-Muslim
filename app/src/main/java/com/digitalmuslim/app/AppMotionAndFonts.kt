package com.digitalmuslim.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Process-wide cached [FontFamily] instances so screens, lists, and dialogs never
 * re-allocate or reload TTF descriptors during recomposition.
 */
internal object AppFonts {
    val Amiri: FontFamily by lazy { FontFamily(Font(R.font.amiri_regular)) }
    val IndoPak: FontFamily by lazy { FontFamily(Font(R.font.digitalkhatt_indopak)) }
    val Scheherazade: FontFamily by lazy { FontFamily(Font(R.font.scheherazade_new_regular)) }
    val ReemKufi: FontFamily by lazy { FontFamily(Font(R.font.reem_kufi_variable)) }
}

/**
 * Subtle tactile press-scale spring clickable modifier for cards and hub rows.
 */
internal fun Modifier.dmPressClickable(
    pressedScale: Float = 0.978f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "dm_press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick
        )
}

/**
 * Crisp 60fps fade + gentle slide-up entrance for full-screen reader dialogs (Tafsir / Translation).
 */
@Composable
internal fun DmSheetEntrance(
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 18 }
    ) {
        content()
    }
}

/**
 * Lightweight shimmering reading skeleton shown while Tafsir or Translation loads from network.
 */
@Composable
internal fun DmReadingShimmerSkeleton(
    baseColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "dm_shimmer")
    val progress by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dm_shimmer_x"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            baseColor.copy(alpha = 0.08f),
            baseColor.copy(alpha = 0.18f),
            baseColor.copy(alpha = 0.08f)
        ),
        start = Offset(progress, 0f),
        end = Offset(progress + 280f, 40f)
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ShimmerBar(brush = brush, widthFraction = 0.42f, height = 14.dp)
        Spacer(Modifier.height(2.dp))
        ShimmerBar(brush = brush, widthFraction = 1f, height = 13.dp)
        ShimmerBar(brush = brush, widthFraction = 0.96f, height = 13.dp)
        ShimmerBar(brush = brush, widthFraction = 0.92f, height = 13.dp)
        ShimmerBar(brush = brush, widthFraction = 0.72f, height = 13.dp)
        Spacer(Modifier.height(4.dp))
        ShimmerBar(brush = brush, widthFraction = 1f, height = 13.dp)
        ShimmerBar(brush = brush, widthFraction = 0.94f, height = 13.dp)
        ShimmerBar(brush = brush, widthFraction = 0.60f, height = 13.dp)
    }
}

@Composable
private fun ShimmerBar(
    brush: Brush,
    widthFraction: Float,
    height: Dp
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(7.dp))
            .background(brush)
    )
}
