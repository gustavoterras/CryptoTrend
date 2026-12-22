package br.com.terras.app.cryptotrend.onboarding

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class AiWaveLayerSpec(
    val freqCycles: Float,
    val speedMultiplier: Int,
    val phaseOffset: Float,
    val amplitudeFraction: Float,
    val colors: List<Color>,
    val strokeDp: Float,
    val baseAlpha: Float
)

/**
 * Single continuous, full-stage neon thread that spans ALL 5 onboarding pages without breaking:
 *  - Page 0: Neon line draws the sleek CryptoTrend logo; swipe un-draws it cleanly.
 *  - 0 -> 1: Exact same neon thread glides via parallax into the Market chart.
 *  - Page 1: Guide line climbs to the peak, evolving candles & volume bars as its tip passes.
 *  - 1 -> 2: Line detaches, centers horizontally, and explodes into 5 colorful chat-AI wave ribbons.
 *  - 2 -> 3: Waves condense back into the thread, sweeping into the SimBot orbital ring.
 *  - 3 -> 4: Orbit unwinds, glides right, and traces/assembles the neon Notification Bell.
 */
@Composable
internal fun ContinuousNeonStoryStage(
    pagerPositionProvider: () -> Float,
    notificationsGranted: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lime = MaterialTheme.colorScheme.scrim
    val strongGreen = MaterialTheme.colorScheme.secondary
    val gold = MaterialTheme.colorScheme.inversePrimary
    val bearRed = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val bgColor = MaterialTheme.colorScheme.background

    val cyan = remember(isDark) { if (isDark) Color(0xFF59CDF7) else Color(0xFF0284C7) }
    val skyBlue = remember(isDark) { if (isDark) Color(0xFF70D0EF) else Color(0xFF0EA5E9) }
    val royalBlue = remember(isDark) { if (isDark) Color(0xFF3B82F6) else Color(0xFF1D4ED8) }

    val bellAccent by animateColorAsState(
        targetValue = if (notificationsGranted) lime else gold,
        animationSpec = tween(360),
        label = "NeonBellAccent"
    )

    // Intro draw animation for Page 0 logo on first mount
    val logoIntro = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        logoIntro.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "NeonStoryStage")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "BeaconPulse"
    )

    val density = LocalDensity.current
    val outerGlowBlurPx = with(density) { 13.dp.toPx() }
    val midGlowBlurPx = with(density) { 5.dp.toPx() }
    val outerGlowPaint = remember(outerGlowBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(outerGlowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val midGlowPaint = remember(midGlowBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(midGlowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }

    val candles = remember { defaultOnboardingCandles() }
    val aiWaveLayers = remember(isDark, cyan, skyBlue, royalBlue, lime, gold) {
        listOf(
            AiWaveLayerSpec(1.85f, 2, 0.0f, 0.30f, listOf(cyan, skyBlue, royalBlue, skyBlue), 3.0f, 0.96f),
            AiWaveLayerSpec(2.40f, -2, 1.3f, 0.23f, listOf(royalBlue, cyan, gold, royalBlue), 2.3f, 0.88f),
            AiWaveLayerSpec(3.00f, 3, 2.5f, 0.17f, listOf(gold, lime, skyBlue, royalBlue), 1.9f, 0.80f),
            AiWaveLayerSpec(2.10f, -3, 0.7f, 0.13f, listOf(lime, cyan, gold, lime), 1.5f, 0.74f),
            AiWaveLayerSpec(3.55f, 4, 3.8f, 0.10f, listOf(gold, skyBlue, cyan, gold), 1.25f, 0.68f)
        )
    }

    // Reusable paths & measures (zero per-frame allocations)
    val fullLogoPath = remember { Path() }
    val logoSegPath = remember { Path() }
    val logoMeasure = remember { PathMeasure() }
    val bridgePath = remember { Path() }
    val chartCurvePath = remember { Path() }
    val chartSegPath = remember { Path() }
    val chartFillPath = remember { Path() }
    val chartMeasure = remember { PathMeasure() }
    val wavePaths = remember { Array(5) { Path() } }
    val buyGlyphs = remember { Array(3) { Path() } }
    val sellGlyphs = remember { Array(4) { Path() } }
    val dollarGlyphs = remember { Array(2) { Path() } }
    val arrowPath = remember { Path() }
    val glyphSeg = remember { Path() }
    val glyphMeasure = remember { PathMeasure() }
    val bellBodyPath = remember { Path() }
    val bellSegPath = remember { Path() }
    val bellClapperPath = remember { Path() }
    val bellClapperSeg = remember { Path() }
    val bellCheckPath = remember { Path() }
    val bellCheckSeg = remember { Path() }
    val bellMeasure = remember { PathMeasure() }
    val clapperMeasure = remember { PathMeasure() }
    val checkMeasure = remember { PathMeasure() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f) }

    val mainGreen = if (isDark) lime else strongGreen
    val glowStrength = if (isDark) 0.50f else 0.28f

    Canvas(modifier = modifier.fillMaxSize().clipToBounds()) {
        val w = size.width
        val h = size.height
        val pos = pagerPositionProvider().coerceIn(0f, 4f)
        val cx = w / 2f

        // Smooth hero center Y so Pages 2 & 4 (with benefit rows below) sit cleanly above copy
        val compactHeroBlend = maxOf(
            smoothPresence(pos, 2f, 0.72f),
            smoothPresence(pos, 4f, 0.72f)
        )
        val cy = lerpFloat(h * 0.36f, h * 0.255f, compactHeroBlend)
        val heroMin = minOf(w, lerpFloat(h * 0.56f, h * 0.40f, compactHeroBlend))

        // Shared chart geometry (needed by both Stage 0->1 bridge and Stage 1->2 collapse)
        val chartShiftX = (1f - pos) * w * 0.40f
        val chartPadX = w * 0.10f
        val chartLeft = chartPadX + chartShiftX
        val chartRight = w - chartPadX + chartShiftX
        val chartTop = cy - heroMin * 0.38f
        val chartBottom = cy + heroMin * 0.20f
        val volBottom = cy + heroMin * 0.42f
        val chartH = (chartBottom - chartTop).coerceAtLeast(1f)
        val volBandH = (volBottom - chartBottom - heroMin * 0.05f).coerceAtLeast(8f)
        val stepX = (chartRight - chartLeft) / (candles.size - 1).coerceAtLeast(1)

        // Precompute EMA points & top peak anchor
        val emaPoints = ArrayList<Offset>(candles.size)
        var ema = candles.first().close
        // Damp live tip ticking smoothly as the chart begins its exit alignment
        val tickDamp = 1f - smootherStep(remapClamped(pos, 1.00f, 1.18f))
        val tickDelta = sin(wavePhase * 2f) * 0.018f * tickDamp
        candles.forEachIndexed { idx, c ->
            val closeVal = if (idx == candles.lastIndex) (c.close + tickDelta).coerceIn(0.74f, 0.90f) else c.close
            ema = ema * 0.46f + closeVal * 0.54f
            emaPoints.add(Offset(chartLeft + stepX * idx, chartTop + chartH * (1f - ema)))
        }
        val chartStartPt = emaPoints.first()
        val chartPeakPt = emaPoints.last()

        // Shared AI horizontal frame; once exiting Page 2 (pos > 2), slide naturally left with the pager
        val aiExitExtra = if (pos > 2f) (2f - pos) * w * 0.72f else 0f
        val aiShiftX = (2f - pos) * w * 0.12f + aiExitExtra
        val waveStartX = w * 0.04f + aiShiftX
        val waveEndX = w * 0.96f + aiShiftX
        val waveCenterX = cx + aiShiftX

        // ─── STATE 0: NEON LINE DRAWS LOGO (pos = 0f), UN-DRAWS FROM FINAL POINT ON SWIPE ───
        val logoRadius = heroMin * 0.33f
        val logoCenter = Offset(cx - pos * w * 0.34f, cy)
        val logoPeakPt = buildNeonLogoPath(logoCenter, logoRadius, fullLogoPath)
        logoMeasure.setPath(fullLogoPath, false)
        val logoLen = logoMeasure.length
        val undrawT = smootherStep(remapClamped(pos, 0.0f, 0.54f))
        val logoDrawEnd = logoLen * logoIntro.value * (1f - undrawT)
        val logoRetractTip = if (logoLen > 1f) logoMeasure.getPosition(logoDrawEnd) else logoPeakPt
        val logoVisible = (pos < 0.62f) && (logoLen > 1f)
        if (logoVisible) {
            val ghostFade = 1f - smootherStep(remapClamped(pos, 0.02f, 0.22f))
            if (ghostFade > 0.02f) {
                drawPath(
                    path = fullLogoPath,
                    color = mainGreen.copy(alpha = (if (isDark) 0.14f else 0.10f) * ghostFade),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            if (logoDrawEnd > 1f) {
                logoSegPath.reset()
                logoMeasure.getSegment(0f, logoDrawEnd, logoSegPath, true)
                val logoFade = 1f - smootherStep(remapClamped(pos, 0.48f, 0.60f))

                drawNeonStroke(
                    path = logoSegPath,
                    brush = Brush.linearGradient(
                        colors = listOf(mainGreen, lime, gold),
                        start = Offset(logoCenter.x - logoRadius, logoCenter.y + logoRadius * 0.6f),
                        end = logoPeakPt
                    ),
                    glowColor = lime,
                    secondaryGlow = gold,
                    strokeWidthPx = 4.6.dp.toPx(),
                    alpha = logoFade,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )

                // Soft pulse at logo peak when settled on Page 0
                if (logoIntro.value > 0.75f && pos < 0.08f) {
                    drawCircle(
                        color = gold.copy(alpha = (1f - pulse) * 0.46f * logoFade),
                        radius = 8.dp.toPx() + pulse * 18.dp.toPx(),
                        center = logoPeakPt
                    )
                }
                // Live glowing bead stays pinned right on the final / retracting tip
                drawNeonBead(logoRetractTip, gold, 4.8.dp.toPx(), logoFade)
            }
        }

        // ─── BRIDGE 0 -> 1: PARALLAX NEON THREAD STARTING AT THE LIVE FINAL / RETRACTING POINT ───
        if (pos in 0.01f..0.90f) {
            val bridgeReveal = easeOutCubic(remapClamped(pos, 0.01f, 0.42f))
            val bridgeFade = 1f - smootherStep(remapClamped(pos, 0.64f, 0.88f))
            val p0 = logoRetractTip
            val p3 = chartStartPt
            bridgePath.reset()
            bridgePath.moveTo(p0.x, p0.y)
            val ctrlX = (p0.x + p3.x) * 0.5f
            bridgePath.cubicTo(ctrlX, p0.y - 18.dp.toPx(), ctrlX, p3.y + 18.dp.toPx(), p3.x, p3.y)

            chartMeasure.setPath(bridgePath, false)
            val bLen = chartMeasure.length
            if (bLen > 1f) {
                val bStart = bLen * smootherStep(remapClamped(pos, 0.48f, 0.88f))
                val bEnd = bLen * bridgeReveal
                if (bEnd > bStart + 1f) {
                    chartSegPath.reset()
                    chartMeasure.getSegment(bStart, bEnd, chartSegPath, true)
                    drawNeonStroke(
                        path = chartSegPath,
                        brush = Brush.horizontalGradient(listOf(gold, lime), p0.x, p3.x),
                        glowColor = lime,
                        secondaryGlow = gold,
                        strokeWidthPx = 3.2.dp.toPx(),
                        alpha = bridgeFade,
                        glowAlpha = glowStrength,
                        isDark = isDark,
                        outerGlowPaint = outerGlowPaint,
                        midGlowPaint = midGlowPaint
                    )
                    if (pos < 0.40f) {
                        drawNeonBead(chartMeasure.getPosition(bEnd), lime, 4.0.dp.toPx(), bridgeFade)
                    }
                }
            }
        }

        // ─── STATE 1 -> 2: SILKY TRAVELING-WAVE MORPH -> HORIZON LASER -> MICRO-PARTICLE SPLIT ───
        val explodeBaseT = easeOutCubic(remapClamped(pos, 1.54f, 1.98f))
        val condenseT = smootherStep(remapClamped(pos, 2.08f, 2.58f))
        val spread = (explodeBaseT * (1f - condenseT)).coerceIn(0f, 1f)
        val aiPresence = 1f - smootherStep(remapClamped(pos, 2.52f, 2.76f))
        val guideDraw = easeOutCubic(remapClamped(pos, 0.34f, 0.96f))
        val lastIdx = (emaPoints.size - 1).coerceAtLeast(1)

        // 1A. Candles, volume bars, grid hairlines & area fill (Chart stage)
        if (pos in 0.30f..1.34f) {
            val candleLeaveFade = 1f - smootherStep(remapClamped(pos, 1.00f, 1.28f))

            chartCurvePath.reset()
            chartFillPath.reset()
            emaPoints.forEachIndexed { idx, pt ->
                if (idx == 0) {
                    chartCurvePath.moveTo(pt.x, pt.y)
                    chartFillPath.moveTo(pt.x, chartBottom)
                    chartFillPath.lineTo(pt.x, pt.y)
                } else {
                    val prev = emaPoints[idx - 1]
                    val midX = (prev.x + pt.x) / 2f
                    chartCurvePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                    chartFillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                }
            }
            chartFillPath.lineTo(chartPeakPt.x, chartBottom)
            chartFillPath.close()

            chartMeasure.setPath(chartCurvePath, false)
            val cLen = chartMeasure.length
            val tipPt = if (cLen > 1f) chartMeasure.getPosition(cLen * guideDraw) else chartStartPt

            // Subtle dashed support/resistance hairlines
            val gridAlpha = 0.42f * guideDraw * candleLeaveFade
            if (gridAlpha > 0.02f) {
                listOf(0.32f, 0.72f).forEach { lvl ->
                    val gy = chartTop + chartH * (1f - lvl)
                    drawLine(
                        color = gridColor.copy(alpha = gridAlpha),
                        start = Offset(chartLeft, gy),
                        end = Offset(chartRight, gy),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }
            }

            // Candles & volume bars evolve directly as the neon guide tip passes each bar
            val bodyW = (stepX * 0.50f).coerceIn(5.dp.toPx(), 11.dp.toPx())
            candles.forEachIndexed { idx, c ->
                val x = chartLeft + stepX * idx
                val passT = easeOutCubic(remapClamped(tipPt.x, x - stepX * 0.9f, x + stepX * 0.4f))
                val barT = passT * candleLeaveFade
                if (barT > 0.01f) {
                    val isLast = idx == candles.lastIndex
                    val dynClose = if (isLast) (c.close + tickDelta).coerceIn(0.74f, 0.90f) else c.close
                    val dynHigh = if (isLast) maxOf(c.high, dynClose + 0.02f) else c.high
                    val isBull = dynClose >= c.open
                    val barColor = if (isBull) lime else bearRed

                    val fullVolH = (c.volume * volBandH).coerceAtLeast(3.dp.toPx())
                    val curVolH = fullVolH * barT
                    drawRoundRect(
                        color = barColor.copy(alpha = (if (isDark) 0.28f else 0.20f) * barT),
                        topLeft = Offset(x - bodyW * 0.42f, volBottom - curVolH),
                        size = Size(bodyW * 0.84f, curVolH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )

                    val yOpen = chartTop + chartH * (1f - c.open)
                    val yClose = yOpen + ((chartTop + chartH * (1f - dynClose)) - yOpen) * barT
                    val yHigh = yOpen + ((chartTop + chartH * (1f - dynHigh)) - yOpen) * barT
                    val yLow = yOpen + ((chartTop + chartH * (1f - c.low)) - yOpen) * barT
                    val cAlpha = (if (isLast) 0.94f else 0.60f) * barT

                    drawLine(
                        color = barColor.copy(alpha = cAlpha * 0.88f),
                        start = Offset(x, yHigh),
                        end = Offset(x, yLow),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawRoundRect(
                        color = barColor.copy(alpha = cAlpha),
                        topLeft = Offset(x - bodyW / 2f, minOf(yOpen, yClose)),
                        size = Size(bodyW, abs(yClose - yOpen).coerceAtLeast(3.dp.toPx() * barT)),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }

            // Soft area fill clipped smoothly beneath the guide tip
            if (cLen > 1f && guideDraw > 0.01f && candleLeaveFade > 0.02f) {
                clipRect(
                    left = 0f,
                    top = 0f,
                    right = tipPt.x.coerceAtLeast(0f),
                    bottom = chartBottom + 2f
                ) {
                    drawPath(
                        path = chartFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lime.copy(alpha = (if (isDark) 0.18f else 0.12f) * candleLeaveFade), Color.Transparent),
                            startY = chartTop,
                            endY = chartBottom
                        )
                    )
                }
            }
        }

        // 1B. ONE SINGLE C1-SMOOTH CONTINUOUS NEON LINE from Page 0->1 handoff all the way into the AI split!
        if (pos in 0.30f..1.98f) {
            val beamAlpha = (1f - smootherStep(remapClamped(spread, 0.12f, 0.56f))) * aiPresence
            if (guideDraw > 0.01f && beamAlpha > 0.01f) {
                val settleLeftT = smootherStep(remapClamped(pos, 1.06f, 1.50f))
                val extendRightT = easeOutCubic(remapClamped(pos, 1.00f, 1.46f))
                val leftAnchorX = lerpFloat(chartLeft, waveStartX, settleLeftT)
                val rightAnchorX = lerpFloat(chartPeakPt.x, waveEndX, extendRightT)

                // Build a single smooth spline whose waves relax gracefully left->right onto y = cy
                chartCurvePath.reset()
                var prevX = 0f
                var prevY = 0f
                var lastY = cy
                emaPoints.forEachIndexed { idx, pt ->
                    val u = idx.toFloat() / lastIdx
                    val localRelax = smootherStep(remapClamped(pos, 1.02f + u * 0.16f, 1.32f + u * 0.16f))
                    val px = lerpFloat(leftAnchorX, rightAnchorX, u)
                    val py = lerpFloat(pt.y, cy, localRelax)
                    if (idx == 0) {
                        chartCurvePath.moveTo(px, py)
                    } else {
                        val midX = (prevX + px) * 0.5f
                        chartCurvePath.cubicTo(midX, prevY, midX, py, px, py)
                    }
                    prevX = px
                    prevY = py
                    lastY = py
                }

                // While entering Page 1 (pos <= 1.00), progressively trace the curve; once exiting, draw the whole flowing ribbon
                val drawPathRef: Path
                val tipPt: Offset
                if (pos < 0.999f) {
                    chartMeasure.setPath(chartCurvePath, false)
                    val totalLen = chartMeasure.length
                    if (totalLen > 1f) {
                        chartSegPath.reset()
                        chartMeasure.getSegment(0f, totalLen * guideDraw, chartSegPath, true)
                        drawPathRef = chartSegPath
                        tipPt = chartMeasure.getPosition(totalLen * guideDraw)
                    } else {
                        drawPathRef = chartCurvePath
                        tipPt = Offset(rightAnchorX, lastY)
                    }
                } else {
                    drawPathRef = chartCurvePath
                    tipPt = Offset(rightAnchorX, lastY)
                }

                val tintT = smootherStep(remapClamped(pos, 1.06f, 1.50f))
                val leadColor = lerp(gold, cyan, tintT)
                val coreColor = lerp(lime, cyan, tintT)
                drawNeonStroke(
                    path = drawPathRef,
                    brush = Brush.horizontalGradient(
                        colors = listOf(lerp(mainGreen, lime, tintT), coreColor, lerp(gold, cyan, tintT * 0.45f)),
                        startX = leftAnchorX,
                        endX = maxOf(leftAnchorX + 1f, rightAnchorX)
                    ),
                    glowColor = coreColor,
                    secondaryGlow = gold,
                    strokeWidthPx = 3.2.dp.toPx(),
                    alpha = beamAlpha,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )

                // Soft pulse beacon when settled on Page 1
                if (pos <= 1.02f && guideDraw > 0.90f) {
                    drawCircle(
                        color = gold.copy(alpha = (1f - pulse) * 0.44f),
                        radius = 7.dp.toPx() + pulse * 16.dp.toPx(),
                        center = tipPt
                    )
                }

                // Forward leading tip bead softly dissolves once the ribbon spans the horizon
                val tipBeadAlpha = beamAlpha * (1f - smootherStep(remapClamped(pos, 1.34f, 1.48f)))
                if (tipBeadAlpha > 0.02f) {
                    drawNeonBead(tipPt, leadColor, 4.2.dp.toPx(), tipBeadAlpha)
                }

                // Subtle center ignition node sparks smoothly at (waveCenterX, cy) right before the particle burst
                val coreFadeIn = smootherStep(remapClamped(pos, 1.42f, 1.54f))
                val coreFadeOut = 1f - smootherStep(remapClamped(pos, 1.54f, 1.62f))
                val coreAlpha = beamAlpha * coreFadeIn * coreFadeOut
                if (coreAlpha > 0.02f) {
                    drawNeonBead(Offset(waveCenterX, cy), cyan, 3.8.dp.toPx(), coreAlpha)
                }
            }
        }

        // ─── BRIDGE 1 -> 2: MICRO-PARTICLE DUST BURST -> 5 COLORFUL AI WAVE RIBBONS ───
        if (pos in 1.52f..2.76f) {

            // Rich, ultra-fine micro-particle dust burst (NO shockwave rings/circles!)
            if (pos in 1.54f..2.04f) {
                val burstP = remapClamped(pos, 1.54f, 2.04f)
                val easedBurst = easeOutCubic(burstP)
                val burstCenter = Offset(waveCenterX, cy)
                val particleCount = 96
                val twoPi = 2.0 * PI

                repeat(particleCount) { i ->
                    // Deterministic pseudo-random distribution so particles form organic dust, never rings
                    val h1 = ((i * 73856093) xor (i * 19349663) xor 0x5A3D) and 0x7FFF
                    val h2 = ((i * 83492791) xor (i * 2971215073L.toInt())) and 0x7FFF
                    val h3 = ((i * 49979687) xor (i * 67867967)) and 0x7FFF
                    val u1 = h1 / 32767f
                    val u2 = h2 / 32767f
                    val u3 = h3 / 32767f

                    val ang = u1 * twoPi
                    // Non-uniform radial velocity concentrated in mid-core + fine outer mist along horizontal wave axis
                    val speedFactor = 0.14f + u2.pow(0.75f) * 0.96f
                    val spreadX = heroMin * easedBurst * 0.62f * speedFactor
                    val spreadY = heroMin * easedBurst * 0.36f * speedFactor
                    val driftY = (u3 - 0.5f) * heroMin * 0.08f * easedBurst
                    val px = burstCenter.x + spreadX * cos(ang).toFloat()
                    val py = burstCenter.y + spreadY * sin(ang).toFloat() + driftY

                    val twinkle = 0.60f + 0.40f * sin(burstP * 18f + i * 1.7f)
                    val fadeIn = smootherStep(remapClamped(burstP, 0.0f, 0.10f))
                    val fadeOut = 1f - smootherStep(remapClamped(burstP, 0.25f, 1.0f))
                    val pAlpha = fadeIn * fadeOut * twinkle * (0.55f + u3 * 0.42f)

                    if (pAlpha > 0.02f) {
                        // Ultra-small dust specks: 0.45.dp to 1.15.dp radius
                        val pRadius = (0.45f + u3 * 0.70f).dp.toPx() * (1f - burstP * 0.30f)
                        val pColor = when {
                            isDark && i % 7 == 0 -> Color.White
                            i % 5 == 0 -> gold
                            i % 5 == 1 -> cyan
                            i % 5 == 2 -> lime
                            i % 5 == 3 -> skyBlue
                            else -> royalBlue
                        }
                        drawCircle(
                            color = pColor.copy(alpha = pAlpha),
                            radius = pRadius,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // 5 undulating colorful sinusoidal wave ribbons physically splitting apart from y = cy
            if (spread > 0.01f) {
                val waveSpan = (waveEndX - waveStartX).coerceAtLeast(1f)
                val twoPi = (2.0 * PI).toFloat()
                val speechMod = 0.78f + 0.22f * abs(sin(wavePhase * 3f) * 0.65f + cos(wavePhase * 2f) * 0.35f)
                val steps = 54

                // Soft diffuse ambient glow behind ribbons (no sharp circular edge)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cyan.copy(alpha = (if (isDark) 0.12f else 0.07f) * spread),
                            royalBlue.copy(alpha = (if (isDark) 0.06f else 0.03f) * spread),
                            Color.Transparent
                        ),
                        center = Offset(waveCenterX, cy),
                        radius = heroMin * 0.62f
                    ),
                    radius = heroMin * 0.62f,
                    center = Offset(waveCenterX, cy)
                )

                aiWaveLayers.forEachIndexed { rIdx, layer ->
                    val layerSplit = easeOutCubic(
                        remapClamped(pos, 1.54f + rIdx * 0.030f, 1.94f + rIdx * 0.010f)
                    )
                    val layerSpread = (layerSplit * (1f - condenseT)).coerceIn(0f, 1f)
                    if (layerSpread > 0.005f) {
                        val p = wavePaths[rIdx]
                        p.reset()
                        val maxAmp = heroMin * layer.amplitudeFraction * speechMod * layerSpread
                        // Momentary vertical fan-out visibly splits the single center line into 5 ribbons
                        val splitOffsetY = sin(layerSpread * PI.toFloat()) * (rIdx - 2) * 7.dp.toPx()
                        for (i in 0..steps) {
                            val xNorm = i.toFloat() / steps
                            val x = waveStartX + xNorm * waveSpan
                            val env = sin(PI * xNorm).toFloat().pow(1.40f)
                            val carrier = sin(
                                xNorm * twoPi * layer.freqCycles +
                                    wavePhase * layer.speedMultiplier +
                                    layer.phaseOffset
                            )
                            val harm = cos(
                                xNorm * twoPi * (layer.freqCycles * 1.4f) -
                                    wavePhase * (layer.speedMultiplier / 2f).toInt()
                            ) * 0.22f
                            val y = cy + (carrier + harm) * maxAmp * env + splitOffsetY * env
                            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                        }
                        val waveAlpha = layer.baseAlpha * (0.45f + 0.55f * layerSpread) * (1f - smootherStep(remapClamped(pos, 2.38f, 2.60f)))
                        val brush = Brush.horizontalGradient(layer.colors, waveStartX, waveEndX)
                        if (rIdx <= 1) {
                            drawNeonStroke(
                                path = p,
                                brush = brush,
                                glowColor = layer.colors.first(),
                                secondaryGlow = layer.colors.last(),
                                strokeWidthPx = layer.strokeDp.dp.toPx(),
                                alpha = waveAlpha,
                                glowAlpha = glowStrength * 0.72f,
                                isDark = isDark,
                                outerGlowPaint = outerGlowPaint,
                                midGlowPaint = midGlowPaint
                            )
                        } else {
                            drawPath(
                                path = p,
                                brush = brush,
                                alpha = waveAlpha,
                                style = Stroke(width = layer.strokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
            }
        }

        // ─── BRIDGE 2 -> 3 & STATE 3: AI ENDPOINT -> DETACHED COMETS -> "BUY", "SELL", YELLOW "$" ───
        val botCenter = Offset(cx + (3f - pos) * w * 0.36f, cy)
        val wordH = (w * 0.068f).coerceIn(22.dp.toPx(), 30.dp.toPx())
        val dollarH = wordH * 1.48f
        val buyCenter = Offset(botCenter.x - w * 0.305f, cy - heroMin * 0.19f)
        val sellCenter = Offset(botCenter.x + w * 0.300f, cy + heroMin * 0.15f)
        val dollarCenter = Offset(botCenter.x + w * 0.300f, cy - heroMin * 0.19f)
        val (buyEntry, buyExit) = buildNeonBuyGlyphs(buyCenter, wordH, buyGlyphs)
        val (sellEntry, sellExit) = buildNeonSellGlyphs(sellCenter, wordH, sellGlyphs)
        val (dollarEntry, dollarExit) = buildNeonDollarGlyphs(dollarCenter, dollarH, dollarGlyphs)

        // Unified glowing AI line condenses & un-draws left->right into its exact final endpoint (aiEndPt)
        val aiEndPt = Offset(waveEndX, cy)
        if (pos in 2.26f..2.62f) {
            val unifyIn = smootherStep(remapClamped(pos, 2.26f, 2.46f))
            val unifyOut = 1f - smootherStep(remapClamped(pos, 2.52f, 2.62f))
            val unifyAlpha = unifyIn * unifyOut
            val uTailT = smootherStep(remapClamped(pos, 2.34f, 2.56f))
            val uStartX = lerpFloat(waveStartX, waveEndX, uTailT)
            if (unifyAlpha > 0.01f && waveEndX > uStartX + 2f) {
                bridgePath.reset()
                bridgePath.moveTo(uStartX, cy)
                bridgePath.lineTo(waveEndX, cy)
                drawNeonStroke(
                    path = bridgePath,
                    brush = Brush.horizontalGradient(listOf(cyan, lime, gold), uStartX, waveEndX),
                    glowColor = lime,
                    secondaryGlow = cyan,
                    strokeWidthPx = 3.4.dp.toPx(),
                    alpha = unifyAlpha,
                    glowAlpha = glowStrength * 1.15f,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                drawNeonBead(aiEndPt, gold, 4.0.dp.toPx(), unifyAlpha)
            }
        }

        if (pos in 2.44f..3.52f) {
            val settledFade = smoothPresence(pos, 3f, 0.22f)
            val buyBreath = 0.88f + 0.12f * sin(wavePhase * 2f) * settledFade
            val sellBreath = 0.88f + 0.12f * sin(wavePhase * 2f + 2.1f) * settledFade
            val dollarBreath = 0.90f + 0.10f * sin(wavePhase * 2f + 4.2f) * settledFade

            // 1) Detached traveling comet launches STRICTLY from AI's final endpoint -> start of "BUY"
            val c1Head = easeOutCubic(remapClamped(pos, 2.44f, 2.58f))
            val c1Tail = smootherStep(remapClamped(pos, 2.49f, 2.64f))
            if (c1Head > 0.01f && c1Tail < 0.99f) {
                val ctrl1 = Offset(lerpFloat(aiEndPt.x, buyEntry.x, 0.35f), cy - heroMin * 0.18f)
                val ctrl2 = Offset(lerpFloat(aiEndPt.x, buyEntry.x, 0.72f), buyEntry.y + 12.dp.toPx())
                bridgePath.reset()
                bridgePath.moveTo(aiEndPt.x, aiEndPt.y)
                bridgePath.cubicTo(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, buyEntry.x, buyEntry.y)
                drawTravelingNeonComet(
                    path = bridgePath,
                    segPath = glyphSeg,
                    measure = glyphMeasure,
                    headT = c1Head,
                    tailT = c1Tail,
                    brush = Brush.horizontalGradient(listOf(gold, lime), minOf(aiEndPt.x, buyEntry.x), maxOf(aiEndPt.x, buyEntry.x) + 1f),
                    glowColor = lime,
                    secondaryGlow = gold,
                    beadColor = lime,
                    strokeWidthPx = 3.0.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }

            // 2) Self-drawing neon word: "BUY" (green / lime, left upper flank)
            val buyDrawT = easeOutCubic(remapClamped(pos, 2.56f, 2.74f))
            val buyExitT = smootherStep(remapClamped(pos, 3.04f, 3.24f))
            drawNeonWord(
                glyphs = buyGlyphs,
                segPath = glyphSeg,
                measure = glyphMeasure,
                drawT = buyDrawT,
                undrawT = buyExitT,
                brush = Brush.horizontalGradient(listOf(mainGreen, lime), buyCenter.x - wordH * 1.4f, buyCenter.x + wordH * 1.4f),
                glowColor = lime,
                secondaryGlow = mainGreen,
                strokeWidthPx = 3.0.dp.toPx(),
                alpha = buyBreath,
                glowAlpha = glowStrength * 1.05f,
                isDark = isDark,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint,
                beadColor = lime
            )

            // 3) Detached traveling comet sweeps cleanly below SimBot from "BUY" -> "SELL" (disconnects completely!)
            val c2Head = easeOutCubic(remapClamped(pos, 2.72f, 2.82f))
            val c2Tail = smootherStep(remapClamped(pos, 2.76f, 2.86f))
            if (c2Head > 0.01f && c2Tail < 0.99f) {
                bridgePath.reset()
                bridgePath.moveTo(buyExit.x, buyExit.y)
                bridgePath.cubicTo(
                    buyExit.x + 14.dp.toPx(), cy + heroMin * 0.42f,
                    sellEntry.x - 16.dp.toPx(), cy + heroMin * 0.42f,
                    sellEntry.x, sellEntry.y
                )
                drawTravelingNeonComet(
                    path = bridgePath,
                    segPath = glyphSeg,
                    measure = glyphMeasure,
                    headT = c2Head,
                    tailT = c2Tail,
                    brush = Brush.horizontalGradient(listOf(lime, bearRed), minOf(buyExit.x, sellEntry.x), maxOf(buyExit.x, sellEntry.x) + 1f),
                    glowColor = bearRed,
                    secondaryGlow = lime,
                    beadColor = bearRed,
                    strokeWidthPx = 2.8.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }

            // 4) Self-drawing neon word: "SELL" (bear red / coral neon, right lower flank)
            val sellDrawT = easeOutCubic(remapClamped(pos, 2.79f, 2.91f))
            val sellExitT = smootherStep(remapClamped(pos, 3.08f, 3.28f))
            drawNeonWord(
                glyphs = sellGlyphs,
                segPath = glyphSeg,
                measure = glyphMeasure,
                drawT = sellDrawT,
                undrawT = sellExitT,
                brush = Brush.horizontalGradient(listOf(bearRed, lerp(bearRed, gold, 0.22f)), sellCenter.x - wordH * 1.6f, sellCenter.x + wordH * 1.6f),
                glowColor = bearRed,
                secondaryGlow = gold,
                strokeWidthPx = 3.0.dp.toPx(),
                alpha = sellBreath,
                glowAlpha = glowStrength * 1.05f,
                isDark = isDark,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint,
                beadColor = bearRed
            )

            // 5) Detached traveling comet arcs up cleanly from "SELL" -> yellow "$" (disconnects completely!)
            val c3Head = easeOutCubic(remapClamped(pos, 2.88f, 2.94f))
            val c3Tail = smootherStep(remapClamped(pos, 2.91f, 2.97f))
            if (c3Head > 0.01f && c3Tail < 0.99f) {
                bridgePath.reset()
                bridgePath.moveTo(sellExit.x, sellExit.y)
                bridgePath.cubicTo(
                    sellExit.x + 18.dp.toPx(), lerpFloat(sellExit.y, dollarEntry.y, 0.35f),
                    dollarEntry.x + 18.dp.toPx(), lerpFloat(sellExit.y, dollarEntry.y, 0.72f),
                    dollarEntry.x, dollarEntry.y
                )
                drawTravelingNeonComet(
                    path = bridgePath,
                    segPath = glyphSeg,
                    measure = glyphMeasure,
                    headT = c3Head,
                    tailT = c3Tail,
                    brush = Brush.verticalGradient(listOf(bearRed, gold), minOf(sellExit.y, dollarEntry.y), maxOf(sellExit.y, dollarEntry.y) + 1f),
                    glowColor = gold,
                    secondaryGlow = bearRed,
                    beadColor = gold,
                    strokeWidthPx = 2.8.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }

            // 6) Self-drawing neon Dollar sign "$" (yellow / gold trigger symbol, right upper flank)
            val dollarDrawT = easeOutCubic(remapClamped(pos, 2.91f, 2.995f))
            val dollarExitT = smootherStep(remapClamped(pos, 3.16f, 3.44f))
            drawNeonWord(
                glyphs = dollarGlyphs,
                segPath = glyphSeg,
                measure = glyphMeasure,
                drawT = dollarDrawT,
                undrawT = dollarExitT,
                brush = Brush.verticalGradient(listOf(gold, lerp(gold, Color.White, if (isDark) 0.25f else 0.0f), gold), dollarCenter.y - dollarH * 0.6f, dollarCenter.y + dollarH * 0.6f),
                glowColor = gold,
                secondaryGlow = gold,
                strokeWidthPx = 3.2.dp.toPx(),
                alpha = dollarBreath,
                glowAlpha = glowStrength * 1.15f,
                isDark = isDark,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint,
                beadColor = gold
            )

            // 7) Floating animated neon Arrow Up (green) & Arrow Down (red) elements around SimBot
            val arrowsVis = smoothPresence(pos, 3.0f, 0.36f)
            if (arrowsVis > 0.02f) {
                val upBob1 = sin(wavePhase * 2f) * 7.dp.toPx()
                val upBob2 = sin(wavePhase * 2f + 1.8f) * 5.dp.toPx()
                val downBob1 = -sin(wavePhase * 2f + 0.9f) * 7.dp.toPx()
                val downBob2 = -sin(wavePhase * 2f + 2.7f) * 5.dp.toPx()

                drawNeonArrow(
                    center = Offset(botCenter.x - w * 0.33f, cy + heroMin * 0.06f + upBob1),
                    sizePx = 18.dp.toPx(),
                    pointingUp = true,
                    color = lime,
                    secondaryColor = mainGreen,
                    strokeWidthPx = 2.6.dp.toPx(),
                    alpha = arrowsVis * (0.72f + 0.26f * sin(wavePhase * 2f)),
                    glowAlpha = glowStrength * 0.85f,
                    isDark = isDark,
                    path = arrowPath,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                drawNeonArrow(
                    center = Offset(botCenter.x - w * 0.22f, cy + heroMin * 0.22f + upBob2),
                    sizePx = 12.dp.toPx(),
                    pointingUp = true,
                    color = mainGreen,
                    secondaryColor = lime,
                    strokeWidthPx = 2.1.dp.toPx(),
                    alpha = arrowsVis * (0.48f + 0.22f * sin(wavePhase * 2f + 1.8f)),
                    glowAlpha = glowStrength * 0.65f,
                    isDark = isDark,
                    path = arrowPath,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                drawNeonArrow(
                    center = Offset(botCenter.x + w * 0.33f, cy - heroMin * 0.02f + downBob1),
                    sizePx = 18.dp.toPx(),
                    pointingUp = false,
                    color = bearRed,
                    secondaryColor = gold,
                    strokeWidthPx = 2.6.dp.toPx(),
                    alpha = arrowsVis * (0.72f + 0.26f * cos(wavePhase * 2f)),
                    glowAlpha = glowStrength * 0.85f,
                    isDark = isDark,
                    path = arrowPath,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                drawNeonArrow(
                    center = Offset(botCenter.x + w * 0.22f, cy + heroMin * 0.27f + downBob2),
                    sizePx = 12.dp.toPx(),
                    pointingUp = false,
                    color = bearRed,
                    secondaryColor = bearRed,
                    strokeWidthPx = 2.1.dp.toPx(),
                    alpha = arrowsVis * (0.48f + 0.22f * cos(wavePhase * 2f + 1.6f)),
                    glowAlpha = glowStrength * 0.65f,
                    isDark = isDark,
                    path = arrowPath,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }
        }

        // ─── BRIDGE 3 -> 4 & STATE 4: YELLOW "$" TRIGGERS DETACHED COMET -> ASSEMBLES NOTIFICATION BELL ───
        if (pos >= 3.12f) {
            val bellCenter = Offset(cx + (4f - pos) * w * 0.34f, cy)
            val bellRadius = heroMin * 0.36f
            buildNeonBellPaths(bellCenter, bellRadius, bellBodyPath, bellClapperPath, bellCheckPath)

            bellMeasure.setPath(bellBodyPath, false)
            val bodyLen = bellMeasure.length
            val bellDrawT = easeOutCubic(remapClamped(pos, 3.36f, 3.98f))
            val clapperT = easeOutCubic(remapClamped(pos, 3.68f, 3.98f))
            val sonarT = easeOutCubic(remapClamped(pos, 3.74f, 4.0f))

            // Detached gold-to-bellAccent comet shoots strictly from "$" exit -> Notification Bell left flared rim
            val c4Head = easeOutCubic(remapClamped(pos, 3.14f, 3.44f))
            val c4Tail = smootherStep(remapClamped(pos, 3.30f, 3.62f))
            if (c4Head > 0.01f && c4Tail < 0.99f) {
                val rimStart = if (bodyLen > 1f) bellMeasure.getPosition(0f) else bellCenter
                val ctrl1X = lerpFloat(dollarExit.x, rimStart.x, 0.38f)
                val ctrl2X = lerpFloat(dollarExit.x, rimStart.x, 0.72f)
                bridgePath.reset()
                bridgePath.moveTo(dollarExit.x, dollarExit.y)
                bridgePath.cubicTo(
                    ctrl1X, dollarExit.y + 18.dp.toPx(),
                    ctrl2X, rimStart.y - 12.dp.toPx(),
                    rimStart.x, rimStart.y
                )
                drawTravelingNeonComet(
                    path = bridgePath,
                    segPath = glyphSeg,
                    measure = glyphMeasure,
                    headT = c4Head,
                    tailT = c4Tail,
                    brush = Brush.horizontalGradient(
                        listOf(gold, bellAccent),
                        minOf(dollarExit.x, rimStart.x),
                        maxOf(dollarExit.x, rimStart.x) + 1f
                    ),
                    glowColor = bellAccent,
                    secondaryGlow = gold,
                    beadColor = bellAccent,
                    strokeWidthPx = 3.0.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }

            // Soft radial ambient glow behind bell
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(bellAccent.copy(alpha = (if (isDark) 0.16f else 0.10f) * bellDrawT), Color.Transparent),
                    center = bellCenter,
                    radius = bellRadius * 1.85f
                ),
                radius = bellRadius * 1.85f,
                center = bellCenter
            )

            // Twin pulsing neon sonar wave arcs on both sides of the bell
            if (sonarT > 0.02f) {
                repeat(2) { i ->
                    val phase = (pulse + i * 0.5f) % 1f
                    val arcR = bellRadius * (0.92f + phase * 0.55f)
                    val arcRect = Rect(bellCenter.x - arcR, bellCenter.y - arcR, bellCenter.x + arcR, bellCenter.y + arcR)
                    val arcAlpha = (1f - phase) * 0.52f * sonarT
                    drawArc(bellAccent.copy(alpha = arcAlpha), -38f, 76f, false, arcRect.topLeft, arcRect.size, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    drawArc(bellAccent.copy(alpha = arcAlpha), 142f, 76f, false, arcRect.topLeft, arcRect.size, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }

            // Self-drawing neon Notification Bell silhouette
            if (bodyLen > 1f && bellDrawT > 0.01f) {
                val stopD = bodyLen * bellDrawT
                bellSegPath.reset()
                bellMeasure.getSegment(0f, stopD, bellSegPath, true)
                val tipPt = bellMeasure.getPosition(stopD)

                drawNeonStroke(
                    path = bellSegPath,
                    brush = Brush.linearGradient(
                        colors = listOf(bellAccent, if (notificationsGranted) gold else lime, bellAccent),
                        start = Offset(bellCenter.x - bellRadius, bellCenter.y - bellRadius),
                        end = Offset(bellCenter.x + bellRadius, bellCenter.y + bellRadius)
                    ),
                    glowColor = bellAccent,
                    secondaryGlow = lime,
                    strokeWidthPx = 4.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                if (bellDrawT < 0.99f) {
                    drawNeonBead(tipPt, bellAccent, 4.4.dp.toPx(), 1f)
                }
            }

            // Bell clapper arc
            clapperMeasure.setPath(bellClapperPath, false)
            if (clapperMeasure.length > 1f && clapperT > 0.02f) {
                bellClapperSeg.reset()
                clapperMeasure.getSegment(0f, clapperMeasure.length * clapperT, bellClapperSeg, true)
                drawNeonStroke(
                    path = bellClapperSeg,
                    brush = Brush.horizontalGradient(listOf(bellAccent, bellAccent)),
                    glowColor = bellAccent,
                    secondaryGlow = bellAccent,
                    strokeWidthPx = 3.6.dp.toPx(),
                    alpha = 1f,
                    glowAlpha = glowStrength * 0.8f,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
            }

            // Neon checkmark draws cleanly inside the bell when notifications are enabled
            if (notificationsGranted && bellDrawT > 0.8f) {
                checkMeasure.setPath(bellCheckPath, false)
                if (checkMeasure.length > 1f) {
                    bellCheckSeg.reset()
                    checkMeasure.getSegment(0f, checkMeasure.length, bellCheckSeg, true)
                    drawNeonStroke(
                        path = bellCheckSeg,
                        brush = Brush.linearGradient(listOf(lime, gold)),
                        glowColor = lime,
                        secondaryGlow = gold,
                        strokeWidthPx = 4.dp.toPx(),
                        alpha = 1f,
                        glowAlpha = glowStrength,
                        isDark = isDark,
                        outerGlowPaint = outerGlowPaint,
                        midGlowPaint = midGlowPaint
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawNeonStroke(
    path: Path,
    brush: Brush,
    glowColor: Color,
    secondaryGlow: Color,
    strokeWidthPx: Float,
    alpha: Float,
    glowAlpha: Float,
    isDark: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    if (alpha <= 0.01f) return
    val androidPath = path.asAndroidPath()
    drawIntoCanvas { canvas ->
        outerGlowPaint.strokeWidth = strokeWidthPx * 2.4f
        outerGlowPaint.color = glowColor.copy(alpha = glowAlpha * alpha).toArgb()
        canvas.nativeCanvas.drawPath(androidPath, outerGlowPaint)

        midGlowPaint.strokeWidth = strokeWidthPx * 1.25f
        midGlowPaint.color = secondaryGlow.copy(alpha = glowAlpha * 0.72f * alpha).toArgb()
        canvas.nativeCanvas.drawPath(androidPath, midGlowPaint)
    }
    drawPath(
        path = path,
        brush = brush,
        alpha = alpha,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    if (isDark) {
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.56f * alpha),
            style = Stroke(width = strokeWidthPx * 0.34f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawNeonBead(
    center: Offset,
    color: Color,
    coreRadiusPx: Float,
    alpha: Float
) {
    if (alpha <= 0.01f) return
    drawCircle(color = color.copy(alpha = 0.34f * alpha), radius = coreRadiusPx * 2.5f, center = center)
    drawCircle(color = color.copy(alpha = alpha), radius = coreRadiusPx, center = center)
    drawCircle(color = Color.White.copy(alpha = 0.90f * alpha), radius = coreRadiusPx * 0.44f, center = center)
}

/**
 * Sequentially self-draws / un-draws an array of single-stroke neon glyph paths with a glowing laser tip bead.
 */
private fun DrawScope.drawNeonWord(
    glyphs: Array<Path>,
    segPath: Path,
    measure: PathMeasure,
    drawT: Float,
    undrawT: Float,
    brush: Brush,
    glowColor: Color,
    secondaryGlow: Color,
    strokeWidthPx: Float,
    alpha: Float,
    glowAlpha: Float,
    isDark: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint,
    beadColor: Color
) {
    if (alpha <= 0.01f || drawT <= 0.005f || undrawT >= 0.995f) return
    val count = glyphs.size
    val drawScaled = drawT.coerceIn(0f, 1f) * count
    val undrawScaled = undrawT.coerceIn(0f, 1f) * count
    for (i in 0 until count) {
        val localEnd = (drawScaled - i).coerceIn(0f, 1f)
        val localStart = (undrawScaled - i).coerceIn(0f, 1f)
        if (localEnd > localStart + 0.005f) {
            measure.setPath(glyphs[i], false)
            val len = measure.length
            if (len > 1f) {
                segPath.reset()
                measure.getSegment(len * localStart, len * localEnd, segPath, true)
                drawNeonStroke(
                    path = segPath,
                    brush = brush,
                    glowColor = glowColor,
                    secondaryGlow = secondaryGlow,
                    strokeWidthPx = strokeWidthPx,
                    alpha = alpha,
                    glowAlpha = glowAlpha,
                    isDark = isDark,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )
                if (localEnd in 0.02f..0.98f && localStart < 0.02f) {
                    drawNeonBead(measure.getPosition(len * localEnd), beadColor, 3.4.dp.toPx(), alpha)
                }
            }
        }
    }
}

/**
 * Draws a detached traveling neon comet streak whose tail fully retracts off the previous glyph
 * so words float cleanly without permanent connecting wires.
 */
private fun DrawScope.drawTravelingNeonComet(
    path: Path,
    segPath: Path,
    measure: PathMeasure,
    headT: Float,
    tailT: Float,
    brush: Brush,
    glowColor: Color,
    secondaryGlow: Color,
    beadColor: Color,
    strokeWidthPx: Float,
    alpha: Float,
    glowAlpha: Float,
    isDark: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    if (alpha <= 0.01f || headT <= tailT + 0.005f) return
    measure.setPath(path, false)
    val len = measure.length
    if (len <= 1f) return
    segPath.reset()
    measure.getSegment(len * tailT.coerceIn(0f, 1f), len * headT.coerceIn(0f, 1f), segPath, true)
    drawNeonStroke(
        path = segPath,
        brush = brush,
        glowColor = glowColor,
        secondaryGlow = secondaryGlow,
        strokeWidthPx = strokeWidthPx,
        alpha = alpha,
        glowAlpha = glowAlpha,
        isDark = isDark,
        outerGlowPaint = outerGlowPaint,
        midGlowPaint = midGlowPaint
    )
    if (headT < 0.99f) {
        drawNeonBead(measure.getPosition(len * headT.coerceIn(0f, 1f)), beadColor, 3.6.dp.toPx(), alpha)
    }
}

/**
 * Draws a sleek glowing neon directional arrow (up or down) using a reusable Path.
 */
private fun DrawScope.drawNeonArrow(
    center: Offset,
    sizePx: Float,
    pointingUp: Boolean,
    color: Color,
    secondaryColor: Color,
    strokeWidthPx: Float,
    alpha: Float,
    glowAlpha: Float,
    isDark: Boolean,
    path: Path,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    if (alpha <= 0.02f) return
    val half = sizePx * 0.5f
    val headW = sizePx * 0.44f
    val tipY = if (pointingUp) center.y - half else center.y + half
    val tailY = if (pointingUp) center.y + half else center.y - half
    val headBaseY = if (pointingUp) center.y - half * 0.10f else center.y + half * 0.10f

    path.reset()
    // Vertical stem
    path.moveTo(center.x, tailY)
    path.lineTo(center.x, tipY)
    // Chevron arrowhead
    path.moveTo(center.x - headW, headBaseY)
    path.lineTo(center.x, tipY)
    path.lineTo(center.x + headW, headBaseY)

    drawNeonStroke(
        path = path,
        brush = Brush.verticalGradient(
            colors = if (pointingUp) listOf(color, secondaryColor) else listOf(secondaryColor, color),
            startY = minOf(tipY, tailY),
            endY = maxOf(tipY, tailY)
        ),
        glowColor = color,
        secondaryGlow = secondaryColor,
        strokeWidthPx = strokeWidthPx,
        alpha = alpha.coerceIn(0f, 1f),
        glowAlpha = glowAlpha,
        isDark = isDark,
        outerGlowPaint = outerGlowPaint,
        midGlowPaint = midGlowPaint
    )
}
