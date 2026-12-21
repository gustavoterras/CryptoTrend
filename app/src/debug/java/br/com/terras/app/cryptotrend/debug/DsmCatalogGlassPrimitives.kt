package br.com.terras.app.cryptotrend.debug

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.liquidGlassBackdropSource
import br.com.terras.app.dsm.ui.component.liquidGlassSurface
import br.com.terras.app.dsm.ui.component.rememberLiquidGlassBackdropState
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.roundToInt

internal enum class GlassBackdropStyle(val labelRes: Int) {
    TWILIGHT(R.string.dsm_lg_bg_twilight),
    CARBON_GRID(R.string.dsm_lg_bg_carbon),
    AURORA(R.string.dsm_lg_bg_aurora),
    RIBBON(R.string.dsm_lg_bg_ribbon),
    SOLID(R.string.dsm_lg_bg_solid)
}

/**
 * Draws an authentic translucent Liquid Glass material directly on any component
 * (pill, button, input, chip, thumb, row, orb) rather than just an outer wrapper.
 */
internal fun Modifier.liquidGlassMaterial(
    cornerRadius: Dp,
    isDark: Boolean,
    tintColor: Color? = null,
    accentColor: Color = Color.Transparent,
    tintedFillAlpha: Float? = null,
    elevated: Boolean = false,
    recessed: Boolean = false,
    chromaticRim: Boolean = false,
    enableGlow: Boolean = true,
    strokeWidth: Dp = if (elevated) 1.35.dp else 1.05.dp,
    shadowElevation: Dp = if (recessed) 0.dp else if (elevated) 12.dp else 6.dp
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val shadowTint = if (isDark) Color.Black else Color(0xFF0F2540)
    val spotAlpha = when {
        recessed -> 0f
        isDark -> if (elevated) 0.50f else 0.34f
        else -> if (elevated) 0.19f else 0.11f
    }

    return this
        .then(
            if (shadowElevation > 0.dp && spotAlpha > 0f) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    clip = false,
                    ambientColor = shadowTint.copy(alpha = spotAlpha * 0.6f),
                    spotColor = shadowTint.copy(alpha = spotAlpha)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .drawWithCache {
            val r = cornerRadius.toPx().coerceIn(0f, size.minDimension * 0.5f)
            val cr = CornerRadius(r, r)

            val topFill: Color
            val botFill: Color
            if (tintColor != null) {
                val baseAlpha = tintedFillAlpha ?: if (isDark) 0.28f else 0.24f
                topFill = tintColor.copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.85f))
                botFill = tintColor.copy(alpha = (baseAlpha - 0.04f).coerceAtLeast(0.08f))
            } else if (recessed) {
                topFill = if (isDark) Color(0xFF080C12).copy(alpha = 0.42f) else Color(0xFFD5E0EC).copy(alpha = 0.46f)
                botFill = if (isDark) Color(0xFF141B24).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.52f)
            } else {
                topFill = if (isDark) {
                    Color(0xFF2B3544).copy(alpha = if (elevated) 0.62f else 0.48f)
                } else {
                    Color.White.copy(alpha = if (elevated) 0.80f else 0.66f)
                }
                botFill = if (isDark) {
                    Color(0xFF131922).copy(alpha = if (elevated) 0.46f else 0.34f)
                } else {
                    Color(0xFFE9F0F8).copy(alpha = if (elevated) 0.56f else 0.42f)
                }
            }

            val bodyBrush = Brush.linearGradient(
                colorStops = arrayOf(0.0f to topFill, 1.0f to botFill),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )

            // Curved upper lens specular reflection (skipped when recessed)
            val sheenBrush = if (recessed) {
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = if (isDark) 0.20f else 0.07f),
                    0.40f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = if (isDark) 0.08f else 0.42f)
                )
            } else {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = if (isDark) (if (elevated) 0.24f else 0.16f) else (if (elevated) 0.90f else 0.78f)),
                        0.38f to Color.White.copy(alpha = if (isDark) 0.05f else 0.20f),
                        0.76f to Color.Transparent,
                        1.0f to (if (enableGlow && accentColor != Color.Transparent) accentColor else Color.White)
                            .copy(alpha = if (enableGlow && accentColor != Color.Transparent) 0.14f else 0.04f)
                    )
                )
            }

            val causticBrush = if (enableGlow && !recessed && accentColor != Color.Transparent) {
                Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.90f),
                    radius = size.maxDimension * 0.65f
                )
            } else {
                null
            }

            val borderPx = strokeWidth.toPx()
            val half = borderPx / 2f
            val rimBrush = when {
                chromaticRim -> Brush.sweepGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.90f else 1f),
                        (if (accentColor != Color.Transparent) accentColor else Color(0xFF39FF9C)).copy(alpha = 0.85f),
                        Color(0xFFFFB020).copy(alpha = 0.85f),
                        Color(0xFF60A5FA).copy(alpha = 0.80f),
                        Color.White.copy(alpha = if (isDark) 0.90f else 1f)
                    )
                )
                recessed -> Brush.linearGradient(
                    0.0f to (if (isDark) Color.Black else Color(0xFF0F172A)).copy(alpha = if (isDark) 0.34f else 0.18f),
                    0.5f to (if (isDark) Color.White else Color(0xFF1E3A5F)).copy(alpha = 0.10f),
                    1.0f to Color.White.copy(alpha = if (isDark) 0.28f else 0.88f)
                )
                else -> Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = if (isDark) 0.68f else 1f),
                        0.34f to (if (isDark) Color.White else Color(0xFF1E3A5F)).copy(alpha = if (isDark) 0.16f else 0.16f),
                        0.70f to (if (enableGlow && accentColor != Color.Transparent) accentColor else Color.White)
                            .copy(alpha = if (enableGlow && accentColor != Color.Transparent) 0.56f else 0.18f),
                        1.0f to (if (isDark) Color.White else Color(0xFF0F172A)).copy(alpha = if (isDark) 0.26f else 0.22f)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            }

            val innerBevelPx = 0.8.dp.toPx()
            val innerInset = borderPx + innerBevelPx * 0.5f

            onDrawBehind {
                drawRoundRect(brush = bodyBrush, cornerRadius = cr)
                drawRoundRect(brush = sheenBrush, cornerRadius = cr)
                if (causticBrush != null) {
                    drawRoundRect(brush = causticBrush, cornerRadius = cr)
                }
                if (!recessed && size.width > innerInset * 2f && size.height > innerInset * 2f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = if (isDark) 0.22f else 0.82f),
                            0.50f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = if (isDark) 0.24f else 0.06f)
                        ),
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)),
                        style = Stroke(innerBevelPx)
                    )
                }
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(half, half),
                    size = Size(
                        (size.width - borderPx).coerceAtLeast(0f),
                        (size.height - borderPx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((r - half).coerceAtLeast(0f)),
                    style = Stroke(borderPx)
                )
            }
        }
}

@Composable
internal fun GlassBackdropCanvas(
    style: GlassBackdropStyle,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val baseBg = MaterialTheme.colorScheme.background
    val neonGreen = MaterialTheme.colorScheme.scrim
    val neonAmber = MaterialTheme.colorScheme.inversePrimary

    Box(
        modifier = modifier
            .drawWithCache {
                val w = size.width
                val h = size.height
                val maxDim = size.maxDimension.coerceAtLeast(1f)

                val linearBg = when (style) {
                    GlassBackdropStyle.TWILIGHT -> Brush.verticalGradient(
                        colorStops = if (isDark) {
                            arrayOf(
                                0.0f to Color(0xFF141822),
                                0.35f to Color(0xFF26232C),
                                0.68f to Color(0xFF472C1E),
                                1.0f to Color(0xFF1A161A)
                            )
                        } else {
                            arrayOf(
                                0.0f to Color(0xFFD5E0EC),
                                0.42f to Color(0xFFEDE2D6),
                                0.74f to Color(0xFFF3D4B3),
                                1.0f to Color(0xFFDCE7F2)
                            )
                        }
                    )
                    GlassBackdropStyle.CARBON_GRID -> Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF0A0E13), Color(0xFF121821), Color(0xFF0C1117))
                        } else {
                            listOf(Color(0xFFE3EAF3), Color(0xFFEDF2F8), Color(0xFFDDE6F0))
                        }
                    )
                    GlassBackdropStyle.AURORA -> Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF091017), Color(0xFF0C1D1B), Color(0xFF1A1410))
                        } else {
                            listOf(Color(0xFFDCEAF6), Color(0xFFD3ECE4), Color(0xFFF5E5CF))
                        },
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                    GlassBackdropStyle.RIBBON -> Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF0D121A), Color(0xFF171D28), Color(0xFF0D1419))
                        } else {
                            listOf(Color(0xFFE5ECF4), Color(0xFFD5E0EC), Color(0xFFECF0F5))
                        },
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                    GlassBackdropStyle.SOLID -> null
                }

                val greenOrb = Brush.radialGradient(
                    colors = listOf(neonGreen.copy(alpha = if (isDark) 0.40f else 0.28f), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.06f),
                    radius = w * 0.95f
                )
                val greenOrbMid = Brush.radialGradient(
                    colors = listOf(neonGreen.copy(alpha = if (isDark) 0.28f else 0.20f), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.50f),
                    radius = w * 0.90f
                )
                val amberOrb = Brush.radialGradient(
                    colors = listOf(neonAmber.copy(alpha = if (isDark) 0.38f else 0.28f), Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.22f),
                    radius = w * 0.92f
                )
                val amberOrbBot = Brush.radialGradient(
                    colors = listOf(neonAmber.copy(alpha = if (isDark) 0.32f else 0.24f), Color.Transparent),
                    center = Offset(w * 0.16f, h * 0.82f),
                    radius = w * 0.92f
                )
                val blueOrb = Brush.radialGradient(
                    colors = listOf(Color(0xFF3B82F6).copy(alpha = if (isDark) 0.34f else 0.22f), Color.Transparent),
                    center = Offset(w * 0.80f, h * 0.92f),
                    radius = maxDim.coerceAtMost(w * 1.15f)
                )

                val ribbonPath1 = Path().apply {
                    moveTo(0f, h * 0.05f)
                    cubicTo(w * 0.38f, h * 0.12f, w * 0.62f, h * 0.02f, w, h * 0.15f)
                    lineTo(w, h * 0.23f)
                    cubicTo(w * 0.60f, h * 0.11f, w * 0.32f, h * 0.21f, 0f, h * 0.14f)
                    close()
                }
                val ribbonPath2 = Path().apply {
                    moveTo(0f, h * 0.42f)
                    cubicTo(w * 0.42f, h * 0.32f, w * 0.68f, h * 0.52f, w, h * 0.38f)
                    lineTo(w, h * 0.47f)
                    cubicTo(w * 0.64f, h * 0.60f, w * 0.36f, h * 0.40f, 0f, h * 0.51f)
                    close()
                }
                val ribbonPath3 = Path().apply {
                    moveTo(0f, h * 0.74f)
                    cubicTo(w * 0.32f, h * 0.66f, w * 0.70f, h * 0.82f, w, h * 0.72f)
                    lineTo(w, h * 0.82f)
                    cubicTo(w * 0.66f, h * 0.91f, w * 0.32f, h * 0.76f, 0f, h * 0.84f)
                    close()
                }

                onDrawBehind {
                    if (linearBg != null) drawRect(brush = linearBg) else drawRect(color = baseBg)
                    when (style) {
                        GlassBackdropStyle.TWILIGHT -> {
                            drawRect(brush = amberOrb)
                            drawRect(brush = greenOrb)
                            drawRect(brush = amberOrbBot)
                            drawRect(brush = greenOrbMid)
                        }
                        GlassBackdropStyle.CARBON_GRID -> {
                            val step = 28.dp.toPx()
                            val lineColor = (if (isDark) Color.White else Color(0xFF0F172A))
                                .copy(alpha = if (isDark) 0.05f else 0.065f)
                            var x = 0f
                            while (x <= w) {
                                drawLine(lineColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                                x += step
                            }
                            var y = 0f
                            while (y <= h) {
                                drawLine(lineColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                                y += step
                            }
                            drawRect(brush = greenOrb)
                            drawRect(brush = amberOrb)
                            drawRect(brush = greenOrbMid)
                            drawRect(brush = amberOrbBot)
                        }
                        GlassBackdropStyle.AURORA -> {
                            drawRect(brush = greenOrb)
                            drawRect(brush = amberOrb)
                            drawRect(brush = greenOrbMid)
                            drawRect(brush = blueOrb)
                        }
                        GlassBackdropStyle.RIBBON -> {
                            drawPath(
                                path = ribbonPath1,
                                brush = Brush.horizontalGradient(
                                    listOf(neonGreen.copy(alpha = if (isDark) 0.42f else 0.28f), neonAmber.copy(alpha = if (isDark) 0.36f else 0.28f))
                                )
                            )
                            drawPath(
                                path = ribbonPath2,
                                brush = Brush.horizontalGradient(
                                    listOf(Color(0xFF3B82F6).copy(alpha = if (isDark) 0.38f else 0.26f), neonGreen.copy(alpha = if (isDark) 0.42f else 0.28f))
                                )
                            )
                            drawPath(
                                path = ribbonPath3,
                                brush = Brush.horizontalGradient(
                                    listOf(neonAmber.copy(alpha = if (isDark) 0.40f else 0.28f), Color(0xFF06B6D4).copy(alpha = if (isDark) 0.32f else 0.24f))
                                )
                            )
                        }
                        GlassBackdropStyle.SOLID -> Unit
                    }
                }
            },
        content = content
    )
}

@Composable
internal fun NeonBlurProgressRing(
    progress: Float,
    centerText: String,
    label: String,
    primaryColor: Color,
    secondaryColor: Color,
    useRealBlurGlow: Boolean,
    modifier: Modifier = Modifier,
    ringSize: Dp = 74.dp
) {
    val isDark = LocalIsDarkTheme.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(ringSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 7.dp.toPx()
                val glowInset = 10.dp.toPx()
                val arcSize = Size(size.width - glowInset * 2f, size.height - glowInset * 2f)
                val sweep = (progress.coerceIn(0f, 1f)) * 360f

                drawArc(
                    color = (if (isDark) Color.White else Color(0xFF0F172A)).copy(alpha = if (isDark) 0.14f else 0.10f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(glowInset, glowInset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                if (useRealBlurGlow && sweep > 0f) {
                    val haloStrokePx = strokeWidth * 1.45f
                    val haloColorArgb = primaryColor.copy(alpha = if (isDark) 0.72f else 0.42f).toArgb()
                    val haloBlurPx = 9.dp.toPx()
                    drawIntoCanvas { canvas ->
                        val glowPaint = Paint().apply {
                            isAntiAlias = true
                            style = Paint.Style.STROKE
                            this.strokeWidth = haloStrokePx
                            strokeCap = Paint.Cap.ROUND
                            color = haloColorArgb
                            maskFilter = BlurMaskFilter(haloBlurPx, BlurMaskFilter.Blur.NORMAL)
                        }
                        canvas.nativeCanvas.drawArc(
                            glowInset,
                            glowInset,
                            glowInset + arcSize.width,
                            glowInset + arcSize.height,
                            -90f,
                            sweep,
                            false,
                            glowPaint
                        )
                    }
                }

                if (sweep > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to primaryColor,
                            0.55f to secondaryColor,
                            1.0f to primaryColor
                        ),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(glowInset, glowInset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
            Text(
                text = centerText,
                style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
internal fun LiveAgslNeonDemoBlock(
    cornerRadius: Dp,
    enableGlow: Boolean,
    onToggleGlow: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val backdropState = rememberLiquidGlassBackdropState()
    val infiniteTransition = rememberInfiniteTransition(label = "liveAgslFloat")
    val drift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbDrift"
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_model_d_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.dsm_lg_model_d_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClick = onToggleGlow)
                .testTag("dsm_lg_live_shader_demo")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(state = backdropState, enabled = true)
            ) {
                val baseColor = if (isDark) Color(0xFF0E141B) else Color(0xFFE3ECF5)
                val emerald = MaterialTheme.colorScheme.scrim
                val amber = MaterialTheme.colorScheme.inversePrimary
                val danger = MaterialTheme.colorScheme.error

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = baseColor)
                    if (enableGlow) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(emerald.copy(alpha = if (isDark) 0.62f else 0.42f), Color.Transparent),
                                center = Offset(w * (0.28f + 0.14f * drift), h * 0.35f),
                                radius = w * 0.44f
                            ),
                            radius = w * 0.44f,
                            center = Offset(w * (0.28f + 0.14f * drift), h * 0.35f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(amber.copy(alpha = if (isDark) 0.56f else 0.40f), Color.Transparent),
                                center = Offset(w * (0.76f - 0.12f * drift), h * 0.62f),
                                radius = w * 0.42f
                            ),
                            radius = w * 0.42f,
                            center = Offset(w * (0.76f - 0.12f * drift), h * 0.62f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(danger.copy(alpha = if (isDark) 0.36f else 0.24f), Color.Transparent),
                                center = Offset(w * 0.52f, h * (0.20f + 0.18f * drift)),
                                radius = w * 0.30f
                            ),
                            radius = w * 0.30f,
                            center = Offset(w * 0.52f, h * (0.20f + 0.18f * drift))
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "BTC / USDT   $97,420.50",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    )
                    Text(
                        text = "ETH / USDT    $3,318.14",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = TrendColor.DOWN.textColor
                    )
                    Text(
                        text = "SOL / USDT      $218.76",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = TrendColor.UP.textColor
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .offset { IntOffset(x = (drift * 10.dp.toPx()).roundToInt(), y = 0) }
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        backdropState = backdropState,
                        shape = RoundedCornerShape(cornerRadius),
                        isDark = isDark,
                        baseTint = if (isDark) Color(0xFF141B22) else Color(0xFFF3F7FC),
                        accentTint = MaterialTheme.colorScheme.scrim,
                        blurRadius = 22.dp,
                        cornerRadius = cornerRadius
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.dsm_lg_hero_balance_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OdometerText(
                        text = "$48,920.34",
                        rawValue = 48920.34,
                        animateChanges = false,
                        style = MaterialTheme.typography.titleLarge.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = stringResource(R.string.dsm_lg_model_d_floating_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlassSectionHeader(
    title: String,
    subtitle: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
