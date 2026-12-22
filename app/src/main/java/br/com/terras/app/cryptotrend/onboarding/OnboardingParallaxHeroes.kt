package br.com.terras.app.cryptotrend.onboarding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Balanced, refined 4-layer theme-native parallax world spanning all 5 onboarding screens:
 * 1. Soft shifting radial atmosphere (Lime -> Cyan-Blue on AI -> Gold on SimBot -> Lime)
 * 2. Subtle hairline arc gliding gently in the far background (0.18x)
 * 3. Clean dot-matrix plane drifting smoothly at 0.30x
 * 4. Twin harmonic slender horizon ribbons sweeping at 0.42x and 0.68x
 */
@Composable
internal fun ParallaxAmbientBackdrop(
    pagerPositionProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val background = MaterialTheme.colorScheme.background
    val isLight = background.luminance() > 0.5f
    val lime = MaterialTheme.colorScheme.scrim
    val gold = MaterialTheme.colorScheme.inversePrimary
    val aiCyan = remember(isLight) { if (isLight) Color(0xFF0284C7) else Color(0xFF59CDF7) }
    val gridLine = MaterialTheme.colorScheme.outlineVariant

    val infiniteTransition = rememberInfiniteTransition(label = "AmbientParallax")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "AmbientDrift"
    )

    val haloAlpha = if (isLight) 0.085f else 0.14f
    val dotAlpha = if (isLight) 0.32f else 0.20f
    val ribbonBackAlpha = if (isLight) 0.09f else 0.14f
    val ribbonFrontAlpha = if (isLight) 0.14f else 0.22f

    Canvas(modifier = modifier.fillMaxSize().clipToBounds()) {
        val w = size.width
        val h = size.height
        val pos = pagerPositionProvider().coerceIn(0f, 4f)
        val norm = pos / 4f

        val aiBlend = (1f - abs(pos - 2.0f) / 1.15f).coerceIn(0f, 1f)
        val goldBlend = (1f - abs(pos - 3.1f) / 1.25f).coerceIn(0f, 1f)
        val haloBase = lerp(lime, aiCyan, aiBlend)
        val primaryTint = lerp(haloBase, gold, goldBlend)
        val haloCenter = Offset(
            x = w * (0.24f + norm * 0.52f) + sin(drift) * 14.dp.toPx(),
            y = h * (0.26f + sin(pos * PI.toFloat() * 0.5f) * 0.04f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryTint.copy(alpha = haloAlpha), Color.Transparent),
                center = haloCenter,
                radius = size.minDimension * 0.78f
            ),
            center = haloCenter,
            radius = size.minDimension * 0.78f
        )

        val arcCenter = Offset(w * (0.88f - pos * 0.18f), h * 0.14f)
        drawCircle(
            color = primaryTint.copy(alpha = if (isLight) 0.07f else 0.11f),
            radius = size.minDimension * 0.52f,
            center = arcCenter,
            style = Stroke(width = 1.dp.toPx())
        )

        val spacing = 44.dp.toPx()
        val shiftX = -(pos * w * 0.30f) % spacing
        var gx = shiftX - spacing
        while (gx < w + spacing) {
            var gy = spacing * 0.8f
            while (gy < h * 0.68f) {
                val fade = (1f - (gy / (h * 0.72f))).coerceIn(0f, 1f)
                drawCircle(
                    color = gridLine.copy(alpha = dotAlpha * fade),
                    radius = 1.3.dp.toPx(),
                    center = Offset(gx, gy)
                )
                gy += spacing
            }
            gx += spacing
        }

        val worldSpan = w * 3.8f
        val steps = 56
        val backPath = Path()
        val backOffsetX = -pos * w * 0.42f
        val backBaseY = h * 0.58f
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = backOffsetX + t * worldSpan - w * 0.15f
            val y = backBaseY + sin(t * PI.toFloat() * 3.2f + drift * 0.4f) * 24.dp.toPx()
            if (i == 0) backPath.moveTo(x, y) else backPath.lineTo(x, y)
        }
        drawPath(
            path = backPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    lime.copy(alpha = ribbonBackAlpha),
                    aiCyan.copy(alpha = ribbonBackAlpha),
                    gold.copy(alpha = ribbonBackAlpha),
                    Color.Transparent
                )
            ),
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val frontPath = Path()
        val frontOffsetX = -pos * w * 0.68f
        val frontBaseY = h * 0.53f
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = frontOffsetX + t * worldSpan - w * 0.10f
            val y = frontBaseY + cos(t * PI.toFloat() * 3.8f - drift * 0.35f) * 18.dp.toPx()
            if (i == 0) frontPath.moveTo(x, y) else frontPath.lineTo(x, y)
        }
        drawPath(
            path = frontPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    primaryTint.copy(alpha = ribbonFrontAlpha),
                    gold.copy(alpha = ribbonFrontAlpha),
                    Color.Transparent
                )
            ),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * SimBot Lottie character seated precisely inside the neon orbital ring drawn by
 * [ContinuousNeonStoryStage] on Page 3.
 */
@Composable
internal fun SimBotLottieCenter(
    pageOffsetProvider: () -> Float,
    robotSize: Dp,
    modifier: Modifier = Modifier
) {
    val heroCd = stringResource(R.string.onboarding_simbot_hero_cd)
    val goldColor = MaterialTheme.colorScheme.inversePrimary
    val baseColor = MaterialTheme.colorScheme.onSurfaceVariant

    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.simbot_empty_robot)
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(LottieProperty.COLOR, baseColor.toArgb(), keyPath = arrayOf("**", "BotBaseFill")),
        rememberLottieDynamicProperty(LottieProperty.COLOR, baseColor.toArgb(), keyPath = arrayOf("**", "BotSoftFill")),
        rememberLottieDynamicProperty(LottieProperty.COLOR, baseColor.toArgb(), keyPath = arrayOf("**", "BotBaseStroke")),
        rememberLottieDynamicProperty(LottieProperty.STROKE_COLOR, baseColor.toArgb(), keyPath = arrayOf("**", "BotBaseStroke")),
        rememberLottieDynamicProperty(LottieProperty.COLOR, goldColor.toArgb(), keyPath = arrayOf("**", "BotAccentFill")),
        rememberLottieDynamicProperty(LottieProperty.COLOR, goldColor.toArgb(), keyPath = arrayOf("**", "BotAccentStroke")),
        rememberLottieDynamicProperty(LottieProperty.STROKE_COLOR, goldColor.toArgb(), keyPath = arrayOf("**", "BotAccentStroke")),
        // Hide the circular watermark ring around the robot on onboarding
        rememberLottieDynamicProperty(LottieProperty.TRANSFORM_OPACITY, 0, keyPath = arrayOf("WatermarkRing")),
        rememberLottieDynamicProperty(LottieProperty.OPACITY, 0, keyPath = arrayOf("WatermarkRing", "Ring", "BotSoftFill")),
        rememberLottieDynamicProperty(LottieProperty.OPACITY, 0, keyPath = arrayOf("WatermarkRing", "Ring", "BotBaseStroke"))
    )

    val density = LocalDensity.current

    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        speed = 0.94f,
        dynamicProperties = dynamicProperties,
        modifier = modifier
            .size(robotSize)
            .semantics { contentDescription = heroCd }
            .graphicsLayer {
                val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                val absOffset = abs(offset)
                cameraDistance = 13f * density.density
                rotationY = -offset * 24f
                translationX = -offset * 22.dp.toPx()
                val s = 1f - absOffset * 0.14f
                scaleX = s
                scaleY = s
                alpha = (1f - absOffset * 0.9f).coerceIn(0f, 1f)
            }
    )
}
