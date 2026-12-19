package br.com.terras.app.dsm.ui.component

import android.annotation.SuppressLint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme

private val TransparentShimmerBrush = Brush.linearGradient(
    colors = listOf(Color.Transparent, Color.Transparent),
    start = Offset.Zero,
    end = Offset.Zero
)

@SuppressLint("ComposableNaming")
@Composable
fun ShimmerEffect(showShimmer: Boolean = true, targetValue: Float = 1600f): Brush {
    return if (showShimmer) {
        val isDark = LocalIsDarkTheme.current
        val baseColor = MaterialTheme.colorScheme.surface
        val shimmerColors = remember(isDark, baseColor) {
            val baseAlpha = if (isDark) 0.07f else 0.065f
            val peakAlpha = if (isDark) 0.17f else 0.145f
            listOf(
                baseColor.copy(alpha = baseAlpha),
                baseColor.copy(alpha = baseAlpha),
                baseColor.copy(alpha = peakAlpha),
                baseColor.copy(alpha = baseAlpha),
                baseColor.copy(alpha = baseAlpha),
            )
        }

        val sweepWidth = 440f
        val sweepEnd = targetValue.coerceAtLeast(1500f)
        val transition = rememberInfiniteTransition(label = "dsmShimmerTransition")
        val translateAnimation = transition.animateFloat(
            initialValue = -sweepWidth,
            targetValue = sweepEnd + sweepWidth,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dsmShimmerTranslate"
        )
        Brush.linearGradient(
            colors = shimmerColors,
            start = Offset(x = translateAnimation.value - sweepWidth, y = 0f),
            end = Offset(x = translateAnimation.value, y = 180f)
        )
    } else {
        TransparentShimmerBrush
    }
}