package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class AiButtonWaveLayer(
    val freqCycles: Float,
    val speedMultiplier: Int,
    val phaseOffset: Float,
    val amplitudeFraction: Float,
    val colors: List<Color>,
    val strokeDp: Float,
    val strokeAlpha: Float
)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun remapClamped(value: Float, inMin: Float, inMax: Float): Float {
    if (inMax <= inMin) return 1f
    return ((value - inMin) / (inMax - inMin)).coerceIn(0f, 1f)
}

// Quintic smootherstep: zero velocity and zero acceleration at 0 and 1 for silky transitions.
private fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

// C1-continuous bell curve for a soft, subtle blink without hard edges.
private fun subtleBlink(cycle: Float, start: Float, end: Float): Float {
    if (cycle <= start || cycle >= end) return 0f
    val u = ((cycle - start) / (end - start)).coerceIn(0f, 1f)
    val s = sin(u * PI).toFloat()
    return s * s
}

@Composable
fun AnimatedAiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "animated_ai_button"
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val infiniteTransition = rememberInfiniteTransition(label = "ai_wave_button")
    val progressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_wave_progress"
    )
    val cycleState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_button_cycle"
    )

    val skyCyanColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF59CDF7),
                Color(0xFF70D0EF),
                Color(0xFF38BDF8),
                Color(0xFF70D0EF)
            )
        } else {
            listOf(
                Color(0xFF0284C7),
                Color(0xFF0EA5E9),
                Color(0xFF0369A1),
                Color(0xFF0EA5E9)
            )
        }
    }

    val royalBlueToGoldColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF2563EB),
                Color(0xFF3B82F6),
                Color(0xFF70D0EF),
                Color(0xFFFFEA35)
            )
        } else {
            listOf(
                Color(0xFF1D4ED8),
                Color(0xFF2563EB),
                Color(0xFF0284C7),
                Color(0xFFD97706)
            )
        }
    }

    val goldAccentColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFFFFFC00),
                Color(0xFFFF9800),
                Color(0xFF70D0EF),
                Color(0xFF3B82F6)
            )
        } else {
            listOf(
                Color(0xFFD97706),
                Color(0xFFEA580C),
                Color(0xFF0284C7),
                Color(0xFF1D4ED8)
            )
        }
    }

    val accentGradientColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF70D0EF),
                Color(0xFF3B82F6),
                Color(0xFFFFEA35)
            )
        } else {
            listOf(
                Color(0xFF0284C7),
                Color(0xFF1D4ED8),
                Color(0xFFD97706)
            )
        }
    }

    val buttonContentDescription = stringResource(R.string.ai_button_cd)
    val aiLabel = stringResource(R.string.ai_button_label)
    // "Ai" (EN) or "iA" (PT) — always uppercase 'A' and lowercase 'i' with its dot
    val isAiOrder = remember(aiLabel) { aiLabel.equals("AI", ignoreCase = true) }

    val density = LocalDensity.current
    val letterFontSize = remember(density) { with(density) { 18.5.dp.toSp() } }
    val textMeasurer = rememberTextMeasurer()
    val measuredCapA = remember(letterFontSize) {
        textMeasurer.measure(
            text = "A",
            style = TextStyle(
                fontSize = letterFontSize,
                fontWeight = FontWeight.ExtraBold
            )
        )
    }

    val questionHookPath = remember { Path() }
    val questionSegmentPath = remember { Path() }
    val questionPathMeasure = remember { PathMeasure() }
    val wavePaths = remember { Array(3) { Path() } }
    val baseWaveConfigs = remember(skyCyanColors, royalBlueToGoldColors, goldAccentColors) {
        listOf(
            AiButtonWaveLayer(
                freqCycles = 2.0f,
                speedMultiplier = 3,
                phaseOffset = 0.0f,
                amplitudeFraction = 0.31f,
                colors = skyCyanColors,
                strokeDp = 2.15f,
                strokeAlpha = 0.98f
            ),
            AiButtonWaveLayer(
                freqCycles = 2.65f,
                speedMultiplier = -2,
                phaseOffset = 1.4f,
                amplitudeFraction = 0.23f,
                colors = royalBlueToGoldColors,
                strokeDp = 1.65f,
                strokeAlpha = 0.86f
            ),
            AiButtonWaveLayer(
                freqCycles = 3.25f,
                speedMultiplier = 4,
                phaseOffset = 2.7f,
                amplitudeFraction = 0.16f,
                colors = goldAccentColors,
                strokeDp = 1.25f,
                strokeAlpha = 0.68f
            )
        )
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = buttonContentDescription
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(34.dp)) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val progress = progressState.value
            val cycle = cycleState.value
            val twoPi = (2.0 * PI).toFloat()
            val tauProgress = progress * twoPi
            val speechMod = 0.72f + 0.28f * abs(
                sin(tauProgress * 3f) * 0.65f + cos(tauProgress * 2f) * 0.35f
            )

            // Layout metrics for "Ai" / "iA" (uppercase A + lowercase i) centered in 34.dp
            val letterFontPx = letterFontSize.toPx()
            val stemWidth = 3.1.dp.toPx()
            val stemHeight = letterFontPx * 0.51f
            val capHeightA = letterFontPx * 0.72f
            val letterGap = 1.8.dp.toPx()
            val aWidth = measuredCapA.size.width.toFloat()
            val wordDotRadius = 2.05.dp.toPx()
            val dotGapAboveStem = 3.1.dp.toPx()

            val totalWordWidth = aWidth + letterGap + stemWidth
            val wordLeft = (w - totalWordWidth) * 0.5f
            val wordRight = wordLeft + totalWordWidth

            val aLeft = if (isAiOrder) wordLeft else wordLeft + stemWidth + letterGap
            val stemLeft = if (isAiOrder) wordLeft + aWidth + letterGap else wordLeft

            val baselineY = (h + capHeightA) * 0.5f
            val aTopY = baselineY - measuredCapA.firstBaseline
            val stemTopY = baselineY - stemHeight
            val wordDotX = stemLeft + stemWidth * 0.5f
            val wordDotY = stemTopY - dotGapAboveStem

            // Question mark "?" geometry centered in 34.dp
            val qCenterX = w * 0.50f
            val qTopY = h * 0.19f
            val qDotX = qCenterX
            val qDotY = h * 0.77f
            val qDotRadius = 2.2.dp.toPx()
            val qStrokeWidth = 3.15.dp.toPx()

            val centerX = w * 0.50f
            val centerY = h * 0.50f
            val bridgeDotRadius = 2.55.dp.toPx()

            // Smooth dot-bridged choreography:
            // 0.00..0.24 -> Central AI waves
            // 0.24..0.385 -> Waves condense into luminous center dot -> dot glides to "i" spot & forms "Ai"
            // 0.385..0.54 -> "Ai" hold (with subtle arrival blink)
            // 0.54..0.685 -> "A" & stem fade -> dot swells as bridge & arcs down to "?" dot -> "?" hook draws
            // 0.685..0.84 -> "?" hold (with subtle arrival blink)
            // 0.84..0.99 -> "?" hook retracts -> dot lifts & swells at center (blink) -> blooms back to waves
            // 0.99..1.00 -> Settled central AI waves
            var waveOriginX = centerX
            var waveOriginY = centerY
            var waveSpread = 1f
            var primaryWaveAlpha = 1f
            var secondaryWaveAlpha = 1f
            var primaryStrokeFactor = 0f

            var wordAlpha = 0f
            var dotAlpha = 0f
            var dotX = centerX
            var dotY = centerY
            var dotRadius = bridgeDotRadius
            var dotBridgeEmphasis = 0f

            var questionDrawFraction = 0f
            var questionHookAlpha = 0f

            when {
                cycle < 0.24f -> {
                    // State 1: Full central AI waves
                }

                cycle < 0.385f -> {
                    // Bridge 1: Waves collapse to center dot -> dot bridges cleanly into "Ai"
                    val collapseT = smootherStep(remapClamped(cycle, 0.24f, 0.315f))
                    waveOriginX = centerX
                    waveOriginY = centerY
                    waveSpread = 1f - collapseT
                    primaryStrokeFactor = smootherStep(remapClamped(cycle, 0.26f, 0.315f))
                    primaryWaveAlpha = 1f - smootherStep(remapClamped(cycle, 0.295f, 0.320f))
                    secondaryWaveAlpha = 1f - smootherStep(remapClamped(cycle, 0.24f, 0.295f))

                    val dotAppear = smootherStep(remapClamped(cycle, 0.285f, 0.315f))
                    val glideT = smootherStep(remapClamped(cycle, 0.312f, 0.376f))
                    val arcLift = sin(glideT * PI).toFloat() * h * 0.05f

                    dotAlpha = dotAppear
                    dotX = lerpFloat(centerX, wordDotX, glideT)
                    dotY = lerpFloat(centerY, wordDotY, glideT) - arcLift
                    dotBridgeEmphasis = sin(
                        remapClamped(cycle, 0.295f, 0.376f) * PI
                    ).toFloat().coerceAtLeast(0f)
                    dotRadius = lerpFloat(bridgeDotRadius, wordDotRadius, glideT) +
                        0.45.dp.toPx() * dotBridgeEmphasis

                    wordAlpha = smootherStep(remapClamped(cycle, 0.338f, 0.385f))
                }

                cycle < 0.54f -> {
                    // State 2: Hold "Ai" / "iA"
                    waveSpread = 0f
                    primaryWaveAlpha = 0f
                    secondaryWaveAlpha = 0f
                    dotAlpha = 1f
                    dotX = wordDotX
                    dotY = wordDotY
                    dotRadius = wordDotRadius
                    wordAlpha = 1f
                }

                cycle < 0.685f -> {
                    // Bridge 2: "A" & stem dissolve -> glowing dot arcs smoothly into "?" dot -> "?" draws
                    waveSpread = 0f
                    primaryWaveAlpha = 0f
                    secondaryWaveAlpha = 0f

                    wordAlpha = 1f - smootherStep(remapClamped(cycle, 0.54f, 0.595f))

                    val travelT = smootherStep(remapClamped(cycle, 0.558f, 0.646f))
                    val arcCurve = sin(travelT * PI).toFloat() * w * 0.11f
                    dotAlpha = 1f
                    dotX = lerpFloat(wordDotX, qDotX, travelT) +
                        (if (isAiOrder) arcCurve else -arcCurve)
                    dotY = lerpFloat(wordDotY, qDotY, travelT)
                    dotBridgeEmphasis = sin(travelT * PI).toFloat()
                    dotRadius = lerpFloat(wordDotRadius, qDotRadius, travelT) +
                        0.55.dp.toPx() * dotBridgeEmphasis

                    questionDrawFraction = smootherStep(remapClamped(cycle, 0.605f, 0.678f))
                    questionHookAlpha = smootherStep(remapClamped(cycle, 0.605f, 0.642f))
                }

                cycle < 0.84f -> {
                    // State 3: Hold "?"
                    waveSpread = 0f
                    primaryWaveAlpha = 0f
                    secondaryWaveAlpha = 0f
                    dotAlpha = 1f
                    dotX = qDotX
                    dotY = qDotY
                    dotRadius = qDotRadius
                    questionDrawFraction = 1f
                    questionHookAlpha = 1f
                }

                cycle < 0.99f -> {
                    // Bridge 3: "?" hook retracts -> dot lifts to center as glowing anchor -> blooms into waves
                    questionDrawFraction = 1f - smootherStep(remapClamped(cycle, 0.84f, 0.896f))
                    questionHookAlpha = 1f - smootherStep(remapClamped(cycle, 0.865f, 0.90f))

                    val liftT = smootherStep(remapClamped(cycle, 0.862f, 0.928f))
                    dotX = lerpFloat(qDotX, centerX, liftT)
                    dotY = lerpFloat(qDotY, centerY, liftT)
                    dotBridgeEmphasis = sin(
                        remapClamped(cycle, 0.862f, 0.952f) * PI
                    ).toFloat().coerceAtLeast(0f)
                    dotRadius = lerpFloat(qDotRadius, bridgeDotRadius, liftT) +
                        0.45.dp.toPx() * dotBridgeEmphasis
                    dotAlpha = 1f - smootherStep(remapClamped(cycle, 0.942f, 0.962f))

                    val bloomT = smootherStep(remapClamped(cycle, 0.934f, 0.990f))
                    waveOriginX = centerX
                    waveOriginY = centerY
                    waveSpread = bloomT
                    primaryStrokeFactor = 1f - smootherStep(remapClamped(cycle, 0.934f, 0.972f))
                    primaryWaveAlpha = smootherStep(remapClamped(cycle, 0.930f, 0.950f))
                    secondaryWaveAlpha = smootherStep(remapClamped(cycle, 0.946f, 0.988f))
                }

                else -> {
                    // Settled central AI waves
                }
            }

            // Ambient radial glow tracks the focal center smoothly
            val auraCenter = Offset(
                x = if (dotAlpha > 0.05f) lerpFloat(centerX, dotX, 0.45f * dotAlpha) else centerX,
                y = if (dotAlpha > 0.05f) lerpFloat(centerY, dotY, 0.40f * dotAlpha) else centerY
            )
            val auraPulse = 1f + 0.07f * sin(tauProgress * 2f) + 0.14f * dotBridgeEmphasis
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        skyCyanColors.first().copy(
                            alpha = (if (isDark) 0.21f else 0.14f) * (1f + 0.35f * dotBridgeEmphasis)
                        ),
                        royalBlueToGoldColors[1].copy(alpha = if (isDark) 0.09f else 0.05f),
                        Color.Transparent
                    ),
                    center = auraCenter,
                    radius = w * 0.52f * auraPulse
                ),
                radius = w * 0.52f * auraPulse,
                center = auraCenter
            )

            // Step 1: Prominent central AI wave lines
            if (primaryWaveAlpha > 0.01f) {
                val baseStartX = w * 0.05f
                val baseEndX = w * 0.95f
                val waveStartX = lerpFloat(waveOriginX - bridgeDotRadius * 0.18f, baseStartX, waveSpread)
                val waveEndX = lerpFloat(waveOriginX + bridgeDotRadius * 0.18f, baseEndX, waveSpread)
                val waveSpan = (waveEndX - waveStartX).coerceAtLeast(0.5f)
                val waveCenterY = lerpFloat(waveOriginY, centerY, waveSpread)

                val primaryStrokeDp = lerpFloat(
                    2.15f,
                    (bridgeDotRadius * 1.95f) / density.density,
                    primaryStrokeFactor
                )

                val steps = 44
                for (layerIndex in baseWaveConfigs.indices) {
                    val layer = baseWaveConfigs[layerIndex]
                    val layerAlpha = layer.strokeAlpha * if (layerIndex == 0) primaryWaveAlpha else secondaryWaveAlpha
                    if (layerAlpha > 0.01f) {
                        val strokePath = wavePaths[layerIndex]
                        strokePath.reset()
                        val ampFactor = when (layerIndex) {
                            0 -> layer.amplitudeFraction * speechMod * waveSpread
                            1 -> layer.amplitudeFraction * (1.15f - speechMod * 0.30f) * waveSpread
                            else -> layer.amplitudeFraction * speechMod * waveSpread
                        }
                        val maxAmp = h * ampFactor
                        val strokeDp = if (layerIndex == 0) primaryStrokeDp else layer.strokeDp

                        for (i in 0..steps) {
                            val xNorm = i.toFloat() / steps.toFloat()
                            val x = waveStartX + xNorm * waveSpan
                            val envelope = sin(PI * xNorm).toFloat().pow(1.40f)
                            val carrier = sin(
                                xNorm * twoPi * layer.freqCycles +
                                    tauProgress * layer.speedMultiplier +
                                    layer.phaseOffset
                            )
                            val harmonic = cos(
                                xNorm * twoPi * (layer.freqCycles * 1.4f) -
                                    tauProgress * (layer.speedMultiplier / 2f).toInt()
                            ) * 0.22f
                            val y = waveCenterY + (carrier + harmonic) * maxAmp * envelope

                            if (i == 0) {
                                strokePath.moveTo(x, y)
                            } else {
                                strokePath.lineTo(x, y)
                            }
                        }

                        drawPath(
                            path = strokePath,
                            brush = Brush.horizontalGradient(
                                colors = layer.colors,
                                startX = (waveStartX - 1f),
                                endX = (waveEndX + 1f)
                            ),
                            alpha = layerAlpha,
                            style = Stroke(
                                width = strokeDp.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            // Shared living gradient for "Ai" / "iA" and "?"
            val gradientShift = sin(tauProgress * 2f) * (w * 0.14f)
            val accentBrush = Brush.linearGradient(
                colors = accentGradientColors,
                start = Offset(wordLeft - gradientShift, qTopY),
                end = Offset(wordRight + gradientShift, qDotY)
            )

            // Step 2: Uppercase "A" + stem of lowercase "i" ("Ai" / "iA")
            if (wordAlpha > 0.01f) {
                val letterScale = lerpFloat(0.84f, 1.0f, wordAlpha)
                val riseOffset = lerpFloat(1.6.dp.toPx(), 0f, wordAlpha)

                withTransform({
                    translate(top = riseOffset)
                    scale(
                        scaleX = letterScale,
                        scaleY = letterScale,
                        pivot = Offset(aLeft + aWidth * 0.5f, baselineY - capHeightA * 0.5f)
                    )
                }) {
                    drawText(
                        textLayoutResult = measuredCapA,
                        brush = accentBrush,
                        topLeft = Offset(aLeft, aTopY),
                        alpha = wordAlpha
                    )
                }

                withTransform({
                    translate(top = riseOffset)
                    scale(
                        scaleX = letterScale,
                        scaleY = lerpFloat(0.65f, 1.0f, wordAlpha),
                        pivot = Offset(wordDotX, stemTopY + stemHeight * 0.5f)
                    )
                }) {
                    drawRoundRect(
                        brush = accentBrush,
                        topLeft = Offset(stemLeft, stemTopY),
                        size = Size(stemWidth, stemHeight),
                        cornerRadius = CornerRadius(stemWidth * 0.30f, stemWidth * 0.30f),
                        alpha = wordAlpha
                    )
                }
            }

            // Step 3: Question mark "?" upper hook
            if (questionHookAlpha > 0.01f && questionDrawFraction > 0.01f) {
                questionHookPath.reset()
                questionHookPath.apply {
                    moveTo(qCenterX - w * 0.16f, qTopY + h * 0.13f)
                    cubicTo(
                        qCenterX - w * 0.15f,
                        qTopY + h * 0.02f,
                        qCenterX - w * 0.07f,
                        qTopY,
                        qCenterX + w * 0.01f,
                        qTopY
                    )
                    cubicTo(
                        qCenterX + w * 0.11f,
                        qTopY,
                        qCenterX + w * 0.17f,
                        qTopY + h * 0.06f,
                        qCenterX + w * 0.17f,
                        qTopY + h * 0.14f
                    )
                    cubicTo(
                        qCenterX + w * 0.17f,
                        qTopY + h * 0.23f,
                        qCenterX + w * 0.02f,
                        qTopY + h * 0.25f,
                        qCenterX,
                        qTopY + h * 0.35f
                    )
                    lineTo(qCenterX, qTopY + h * 0.39f)
                }

                questionSegmentPath.reset()
                questionPathMeasure.setPath(questionHookPath, forceClosed = false)
                val totalLength = questionPathMeasure.length
                if (totalLength > 0f &&
                    questionPathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = totalLength * questionDrawFraction,
                        destination = questionSegmentPath,
                        startWithMoveTo = true
                    )
                ) {
                    drawPath(
                        path = questionSegmentPath,
                        brush = Brush.linearGradient(
                            colors = accentGradientColors,
                            start = Offset(qCenterX - w * 0.20f - gradientShift, qTopY),
                            end = Offset(qCenterX + w * 0.20f + gradientShift, qDotY)
                        ),
                        alpha = questionHookAlpha,
                        style = Stroke(
                            width = qStrokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            // Protagonist glowing dot: links every state change smoothly and blinks gently upon arrival
            if (dotAlpha > 0.01f) {
                val dotBlink = maxOf(
                    subtleBlink(cycle, 0.376f, 0.418f),
                    subtleBlink(cycle, 0.672f, 0.714f),
                    subtleBlink(cycle, 0.916f, 0.946f)
                )
                val dotPulse = 1f + 0.05f * sin(tauProgress * 3f) * dotAlpha
                val effectiveRadius = dotRadius * dotPulse * (1f - 0.12f * dotBlink)
                val effectiveDotAlpha = dotAlpha * (1f - 0.46f * dotBlink)
                val haloScale = 2.75f + 0.95f * dotBridgeEmphasis + 0.65f * dotBlink
                val haloRadius = effectiveRadius * haloScale
                val baseHaloAlpha = (if (isDark) 0.48f else 0.30f) + 0.20f * dotBridgeEmphasis

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            skyCyanColors.first().copy(
                                alpha = (baseHaloAlpha + 0.16f * dotBlink)
                                    .coerceAtMost(0.82f) * dotAlpha
                            ),
                            Color.Transparent
                        ),
                        center = Offset(dotX, dotY),
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = Offset(dotX, dotY)
                )

                drawCircle(
                    brush = accentBrush,
                    radius = effectiveRadius,
                    center = Offset(dotX, dotY),
                    alpha = effectiveDotAlpha
                )
            }
        }
    }
}
