package br.com.terras.app.cryptotrend.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import kotlinx.coroutines.delay

private val SpaceGroteskDisplayFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Bold)
)

private val SmoothDecelerateEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

// Choreographed splash timeline in milliseconds (single Animatable clock = zero per-frame recompositions)
private const val AMBIENT_START_MS = 0f
private const val AMBIENT_DURATION_MS = 700f

private const val LIFT_START_MS = 80f
private const val LIFT_DURATION_MS = 520f
private const val HALO_DURATION_MS = 600f

private const val CRYPTO_WORD_START_MS = 220f
private const val CRYPTO_STAGGER_MS = 38f

private const val TREND_WORD_START_MS = 400f
private const val TREND_STAGGER_MS = 44f

private const val LETTER_ALPHA_DURATION_MS = 260f
private const val LETTER_MOTION_DURATION_MS = 360f

private const val UNDERLINE_START_MS = 700f
private const val UNDERLINE_DURATION_MS = 480f

private const val TAGLINE_START_MS = 860f
private const val TAGLINE_DURATION_MS = 420f

private const val ENTRANCE_SETTLED_MS = 1_280f
private const val POST_SETTLE_HOLD_MS = 600L

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier,
    startEntrance: Boolean = true,
    onEntranceSettled: () -> Unit = {}
) {
    // Matches exact icon asset background (#0C7D52) for a zero-seam OS splash handoff
    val iconBrandGreen = Color(0xFF0C7D52)
    val deepEdgeEmerald = Color(0xFF074B32)
    val emeraldRingAccent = Color(0xFF4BFF7A)
    val brightMintWordAccent = Color(0xFF7BFF9C)
    val goldAccent = Color(0xFFFFD028)
    val primaryTextColor = Color.White
    val mutedTextColor = Color.White.copy(alpha = 0.86f)

    val latestOnSplashFinished by rememberUpdatedState(onSplashFinished)
    val latestOnEntranceSettled by rememberUpdatedState(onEntranceSettled)

    // Single timeline driver in milliseconds; read exclusively inside graphicsLayer/Canvas draw lambdas.
    val timelineMs = remember { Animatable(0f) }
    // Distance (in px) from dead-center OS splash position to final resting position; computed once on layout.
    val logoStartOffsetY = remember { FloatArray(1) }

    val ambientGradientBrush = remember(iconBrandGreen, deepEdgeEmerald) {
        Brush.radialGradient(
            0.0f to iconBrandGreen,
            0.45f to iconBrandGreen,
            1.0f to deepEdgeEmerald.copy(alpha = 0.85f)
        )
    }

    val underlineBrush = remember(brightMintWordAccent, emeraldRingAccent, goldAccent) {
        Brush.horizontalGradient(
            colors = listOf(
                brightMintWordAccent.copy(alpha = 0.25f),
                emeraldRingAccent,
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
        // Signal the host to warm up the main UI during the calm static hold window.
        latestOnEntranceSettled()
        delay(POST_SETTLE_HOLD_MS)
        latestOnSplashFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(iconBrandGreen)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("splash_screen")
    ) {
        // Soft peripheral depth vignette keeping the center 100% matched to #0C7D52
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = normalizedProgress(timelineMs.value, AMBIENT_START_MS, AMBIENT_DURATION_MS)
                    alpha = FastOutSlowInEasing.transform(t)
                }
                .background(ambientGradientBrush)
        )

        // Static layout: items are placed ONCE at their final positions and moved solely via GPU graphicsLayer.
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            content = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(144.dp)
                        .graphicsLayer {
                            val raw = normalizedProgress(timelineMs.value, LIFT_START_MS, LIFT_DURATION_MS)
                            val eased = SmoothDecelerateEasing.transform(raw)
                            translationY = logoStartOffsetY[0] * (1f - eased)
                        }
                ) {
                    // Subtle expanding orbital pulse matching the emblem's mint ring
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rawPulse = normalizedProgress(timelineMs.value, LIFT_START_MS, HALO_DURATION_MS)
                        val pulse = SmoothDecelerateEasing.transform(rawPulse)
                        if (pulse > 0.01f && pulse < 0.99f) {
                            val ringAlpha = (1f - pulse) * 0.35f
                            val ringRadius = (size.minDimension * 0.27f) * (1f + 0.42f * pulse)
                            drawCircle(
                                color = emeraldRingAccent.copy(alpha = ringAlpha),
                                radius = ringRadius,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    Image(
                        painter = painterResource(id = R.drawable.splash_logo_icon),
                        contentDescription = stringResource(DsmR.string.splash_logo_content_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(112.dp)
                            .clip(CircleShape)
                            .testTag("splash_logo_image")
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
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
                            color = brightMintWordAccent,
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

            val logoVisualHeight = 112.dp.roundToPx()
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
                    .background(emeraldRingAccent)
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
