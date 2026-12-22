package br.com.terras.app.cryptotrend.splash

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import br.com.terras.app.cryptotrend.onboarding.buildNeonLogoPath
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import kotlinx.coroutines.delay

private val SpaceGroteskDisplayFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Bold)
)

private val SmoothDecelerateEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private const val AMBIENT_START_MS = 0f
private const val AMBIENT_DURATION_MS = 700f

private const val LIFT_START_MS = 140f
private const val LIFT_DURATION_MS = 560f
private const val LOGO_DRAW_START_MS = 0f
private const val LOGO_DRAW_DURATION_MS = 760f
private const val HALO_DURATION_MS = 720f

private const val CRYPTO_WORD_START_MS = 320f
private const val CRYPTO_STAGGER_MS = 36f

private const val TREND_WORD_START_MS = 500f
private const val TREND_STAGGER_MS = 42f

private const val LETTER_ALPHA_DURATION_MS = 260f
private const val LETTER_MOTION_DURATION_MS = 360f

private const val UNDERLINE_START_MS = 760f
private const val UNDERLINE_DURATION_MS = 460f

private const val TAGLINE_START_MS = 900f
private const val TAGLINE_DURATION_MS = 380f

private const val ENTRANCE_SETTLED_MS = 1_320f
private const val POST_SETTLE_HOLD_MS = 580L

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier,
    startEntrance: Boolean = true,
    onEntranceSettled: () -> Unit = {}
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.luminance() > 0.5f
    val limeAccent = MaterialTheme.colorScheme.scrim
    val trendWordAccent = if (isLight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.scrim
    val goldAccent = MaterialTheme.colorScheme.inversePrimary
    val primaryTextColor = MaterialTheme.colorScheme.surface
    val mutedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val logoCd = stringResource(DsmR.string.splash_logo_content_description)

    val latestOnSplashFinished by rememberUpdatedState(onSplashFinished)
    val latestOnEntranceSettled by rememberUpdatedState(onEntranceSettled)

    val timelineMs = remember { Animatable(0f) }
    val logoStartOffsetY = remember { FloatArray(1) }

    val density = LocalDensity.current
    val outerGlowBlurPx = with(density) { 14.dp.toPx() }
    val innerGlowBlurPx = with(density) { 5.dp.toPx() }
    val outerGlowPaint = remember(outerGlowBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(outerGlowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val innerGlowPaint = remember(innerGlowBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(innerGlowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }

    val fullLogoPath = remember { Path() }
    val partialLogoPath = remember { Path() }
    val logoMeasure = remember { PathMeasure() }

    val ambientGradientBrush = remember(limeAccent, goldAccent, isLight) {
        Brush.radialGradient(
            0.0f to limeAccent.copy(alpha = if (isLight) 0.09f else 0.15f),
            0.48f to goldAccent.copy(alpha = if (isLight) 0.04f else 0.06f),
            1.0f to Color.Transparent
        )
    }

    val underlineBrush = remember(trendWordAccent, limeAccent, goldAccent) {
        Brush.horizontalGradient(
            colors = listOf(
                trendWordAccent.copy(alpha = 0.25f),
                limeAccent,
                goldAccent
            )
        )
    }

    LaunchedEffect(startEntrance) {
        if (!startEntrance) return@LaunchedEffect
        timelineMs.animateTo(
            targetValue = ENTRANCE_SETTLED_MS,
            animationSpec = tween(
                durationMillis = ENTRANCE_SETTLED_MS.toInt(),
                easing = LinearEasing
            )
        )
        latestOnEntranceSettled()
        delay(POST_SETTLE_HOLD_MS)
        latestOnSplashFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("splash_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = normalizedProgress(timelineMs.value, AMBIENT_START_MS, AMBIENT_DURATION_MS)
                    alpha = FastOutSlowInEasing.transform(t)
                }
                .background(ambientGradientBrush)
        )

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            content = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(160.dp)
                        .graphicsLayer {
                            val raw = normalizedProgress(timelineMs.value, LIFT_START_MS, LIFT_DURATION_MS)
                            val eased = SmoothDecelerateEasing.transform(raw)
                            translationY = logoStartOffsetY[0] * (1f - eased)
                        }
                ) {
                    // Self-drawing neon glowing CryptoTrend monogram matching Onboarding Page 0
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = logoCd }
                            .testTag("splash_logo_image")
                    ) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension * 0.30f

                        val drawRaw = normalizedProgress(timelineMs.value, LOGO_DRAW_START_MS, LOGO_DRAW_DURATION_MS)
                        val drawT = SmoothDecelerateEasing.transform(drawRaw)

                        // Soft expanding halo pulse right as the peak draws in
                        val pulseRaw = normalizedProgress(timelineMs.value, LOGO_DRAW_DURATION_MS * 0.65f, HALO_DURATION_MS)
                        val pulse = SmoothDecelerateEasing.transform(pulseRaw)

                        val peakPt = buildNeonLogoPath(center, radius, fullLogoPath)
                        logoMeasure.setPath(fullLogoPath, false)
                        val totalLen = logoMeasure.length

                        // Very faint ghost guide underneath
                        drawPath(
                            path = fullLogoPath,
                            color = limeAccent.copy(alpha = if (isLight) 0.12f else 0.14f),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        if (totalLen > 1f && drawT > 0.01f) {
                            val stopD = totalLen * drawT
                            partialLogoPath.reset()
                            logoMeasure.getSegment(0f, stopD, partialLogoPath, true)
                            val tipPt = logoMeasure.getPosition(stopD)

                            val strokePx = 3.4.dp.toPx()
                            val neonBrush = Brush.linearGradient(
                                colors = listOf(trendWordAccent, limeAccent, goldAccent),
                                start = Offset(center.x - radius, center.y + radius * 0.6f),
                                end = peakPt
                            )

                            drawIntoCanvas { canvas ->
                                outerGlowPaint.strokeWidth = strokePx * 2.2f
                                outerGlowPaint.color = limeAccent.copy(alpha = if (isLight) 0.28f else 0.50f).toArgb()
                                canvas.nativeCanvas.drawPath(partialLogoPath.asAndroidPath(), outerGlowPaint)

                                innerGlowPaint.strokeWidth = strokePx * 1.15f
                                innerGlowPaint.color = goldAccent.copy(alpha = if (isLight) 0.22f else 0.42f).toArgb()
                                canvas.nativeCanvas.drawPath(partialLogoPath.asAndroidPath(), innerGlowPaint)
                            }

                            drawPath(
                                path = partialLogoPath,
                                brush = neonBrush,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            // Thin incandescent white inner core in dark mode
                            if (!isLight) {
                                drawPath(
                                    path = partialLogoPath,
                                    color = Color.White.copy(alpha = 0.62f),
                                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            // Glowing riding bead at the live drawing tip
                            if (pulse > 0.01f && pulse < 0.99f) {
                                drawCircle(
                                    color = goldAccent.copy(alpha = (1f - pulse) * 0.48f),
                                    radius = 7.dp.toPx() + pulse * 17.dp.toPx(),
                                    center = peakPt
                                )
                            }
                            drawCircle(
                                color = goldAccent.copy(alpha = if (isLight) 0.34f else 0.50f),
                                radius = 8.5.dp.toPx(),
                                center = tipPt
                            )
                            drawCircle(color = goldAccent, radius = 3.8.dp.toPx(), center = tipPt)
                            drawCircle(color = Color.White, radius = 1.6.dp.toPx(), center = tipPt)
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.testTag("splash_animated_title")
                    ) {
                        AnimatedBrandWord(
                            word = "Crypto",
                            timelineMs = { timelineMs.value },
                            wordStartMs = CRYPTO_WORD_START_MS,
                            color = primaryTextColor,
                            staggerMs = CRYPTO_STAGGER_MS
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        AnimatedBrandWord(
                            word = "Trend",
                            timelineMs = { timelineMs.value },
                            wordStartMs = TREND_WORD_START_MS,
                            color = trendWordAccent,
                            staggerMs = TREND_STAGGER_MS
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Canvas(
                        modifier = Modifier
                            .width(172.dp)
                            .height(8.dp)
                    ) {
                        val rawUnderline = normalizedProgress(
                            timelineMs.value,
                            UNDERLINE_START_MS,
                            UNDERLINE_DURATION_MS
                        )
                        val underlineProgress = FastOutSlowInEasing.transform(rawUnderline)
                        if (underlineProgress > 0.01f) {
                            val endX = size.width * underlineProgress
                            val centerY = size.height / 2f
                            drawLine(
                                brush = underlineBrush,
                                start = Offset(0f, centerY),
                                end = Offset(endX, centerY),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = goldAccent,
                                radius = 3.5.dp.toPx(),
                                center = Offset(endX, centerY)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(DsmR.string.splash_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = mutedTextColor,
                        modifier = Modifier
                            .graphicsLayer {
                                val raw = normalizedProgress(
                                    timelineMs.value,
                                    TAGLINE_START_MS,
                                    TAGLINE_DURATION_MS
                                )
                                alpha = FastOutSlowInEasing.transform(raw)
                                translationY = 16f * (1f - SmoothDecelerateEasing.transform(raw))
                            }
                            .testTag("splash_subtitle")
                    )
                }
            }
        ) { measurables, constraints ->
            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val logoBoxPlaceable = measurables[0].measure(looseConstraints)
            val textPlaceable = measurables[1].measure(looseConstraints)

            val logoVisualHeight = 122.dp.roundToPx()
            val insetPx = (logoBoxPlaceable.height - logoVisualHeight) / 2
            val gapPx = 18.dp.roundToPx()
            val groupHeight = logoVisualHeight + gapPx + textPlaceable.height

            val y0 = (constraints.maxHeight - logoBoxPlaceable.height) / 2
            val groupTopY = ((constraints.maxHeight - groupHeight) / 2)
                .coerceAtLeast(16.dp.roundToPx())
            val y1 = groupTopY - insetPx

            logoStartOffsetY[0] = (y0 - y1).toFloat()
            val textY = groupTopY + logoVisualHeight + gapPx

            layout(constraints.maxWidth, constraints.maxHeight) {
                val logoX = (constraints.maxWidth - logoBoxPlaceable.width) / 2
                val textX = (constraints.maxWidth - textPlaceable.width) / 2
                logoBoxPlaceable.placeRelative(logoX, y1)
                textPlaceable.placeRelative(textX, textY)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 28.dp)
                .graphicsLayer {
                    val raw = normalizedProgress(
                        timelineMs.value,
                        TAGLINE_START_MS,
                        TAGLINE_DURATION_MS
                    )
                    alpha = FastOutSlowInEasing.transform(raw)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(limeAccent)
            )
            Text(
                text = stringResource(DsmR.string.splash_live_badge),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
                color = mutedTextColor
            )
        }
    }
}

@Composable
private fun AnimatedBrandWord(
    word: String,
    timelineMs: () -> Float,
    wordStartMs: Float,
    color: Color,
    staggerMs: Float
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        word.forEachIndexed { index, letter ->
            val letterStart = wordStartMs + index * staggerMs
            Text(
                text = letter.toString(),
                fontFamily = SpaceGroteskDisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                letterSpacing = (-0.5).sp,
                color = color,
                modifier = Modifier.graphicsLayer {
                    val currentMs = timelineMs()
                    val alphaRaw = normalizedProgress(currentMs, letterStart, LETTER_ALPHA_DURATION_MS)
                    val motionRaw = normalizedProgress(currentMs, letterStart, LETTER_MOTION_DURATION_MS)
                    val easedMotion = easeOutBack(motionRaw)
                    alpha = FastOutSlowInEasing.transform(alphaRaw)
                    translationY = 28f * (1f - easedMotion)
                    val s = 0.78f + 0.22f * easedMotion
                    scaleX = s
                    scaleY = s
                }
            )
        }
    }
}

private fun normalizedProgress(currentMs: Float, startMs: Float, durationMs: Float): Float {
    if (durationMs <= 0f) return if (currentMs >= startMs) 1f else 0f
    return ((currentMs - startMs) / durationMs).coerceIn(0f, 1f)
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

@ThemePreviews
@Composable
private fun SplashScreenPreview() {
    DSMTheme {
        Surface {
            SplashScreen(onSplashFinished = {})
        }
    }
}
