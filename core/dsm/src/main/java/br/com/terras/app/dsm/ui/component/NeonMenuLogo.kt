package br.com.terras.app.dsm.ui.component

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val NeonMenuEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val NeonMenuEaseInOut = CubicBezierEasing(0.45f, 0f, 0.25f, 1f)

/**
 * Pure Compose Canvas animated icon performing a 3-step glowing neon sequence:
 *   1. Logo (draw in -> brief hold -> retract into bridge spark)
 *   2. Menu (draw 3 hamburger bars -> brief hold -> retract into bridge spark)
 *   3. Logo (draw in -> golden peak halo pulse -> settled logo)
 *
 * Uses zero per-frame allocations (reusable Path, PathMeasure, Paint, and BlurMaskFilter)
 * and reads all accent colors directly from MaterialTheme.colorScheme.
 */
@Composable
fun NeonMenuToLogoIcon(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 1.65.dp
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.luminance() > 0.5f
    val strongGreen = MaterialTheme.colorScheme.secondary
    val lime = MaterialTheme.colorScheme.scrim
    val gold = MaterialTheme.colorScheme.inversePrimary

    val density = LocalDensity.current
    val strokePx = with(density) { strokeWidth.toPx() }
    val outerBlurPx = (strokePx * 1.65f).coerceAtLeast(1f)
    val midBlurPx = (strokePx * 0.72f).coerceAtLeast(1f)

    val outerGlowPaint = remember(outerBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(outerBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val midGlowPaint = remember(midBlurPx) {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(midBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }

    val fullLogoPath = remember { Path() }
    val partialLogoPath = remember { Path() }
    val barPath = remember { Path() }
    val bridgePath = remember { Path() }
    val bridgePartialPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Canvas(modifier = modifier) {
        val t = progress().coerceIn(0f, 1f)
        if (t <= 0.002f) return@Canvas

        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.34f
        val center = Offset(cx, cy)

        val peakPt = buildCryptoTrendEmblemPath(center, radius, fullLogoPath)
        val gradientStart = Offset(cx - radius, cy + radius * 0.6f)
        val neonBrush = Brush.linearGradient(
            colors = listOf(strongGreen, lime, gold),
            start = gradientStart,
            end = peakPt
        )
        val outerGlowAlpha = if (isLight) 0.28f else 0.56f
        val midGlowAlpha = if (isLight) 0.24f else 0.46f

        val barLeft = cx - radius * 0.78f
        val barRight = cx + radius * 0.78f
        val barMidRight = cx + radius * 0.56f
        val barYs = floatArrayOf(cy - radius * 0.52f, cy, cy + radius * 0.52f)
        val barRights = floatArrayOf(barRight, barMidRight, barRight)

        val arcStartRad = 114.0 * (PI / 180.0)
        val arcStartPt = Offset(
            cx + (radius * cos(arcStartRad)).toFloat(),
            cy + (radius * sin(arcStartRad)).toFloat()
        )

        // ─── STEP 1: Draw Logo (0.00..0.24), hold (0.24..0.29), retract (0.29..0.38) ───
        if (t < 0.39f) {
            val drawIn = NeonMenuEaseOut.transform(remapUnit(t, 0.00f, 0.24f))
            val retractOut = NeonMenuEaseInOut.transform(remapUnit(t, 0.29f, 0.38f))
            val logoStep1End = drawIn * (1f - retractOut)
            val logoStep1Alpha = 1f - remapUnit(t, 0.34f, 0.38f)

            drawMeasuredLogo(
                fullLogoPath = fullLogoPath,
                partialLogoPath = partialLogoPath,
                pathMeasure = pathMeasure,
                fraction = logoStep1End,
                brush = neonBrush,
                lime = lime,
                gold = gold,
                strokePx = strokePx,
                alpha = logoStep1Alpha,
                outerGlowAlpha = outerGlowAlpha,
                midGlowAlpha = midGlowAlpha,
                isLight = isLight,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint
            )
        }

        // ─── BRIDGE 1->2: Traveling spark from logo start up-left to top menu bar ───
        if (t in 0.33f..0.43f) {
            drawBridgeSpark(
                start = arcStartPt,
                control = Offset(cx - radius * 1.05f, cy + radius * 0.25f),
                end = Offset(barLeft, barYs[0]),
                headT = NeonMenuEaseInOut.transform(remapUnit(t, 0.33f, 0.40f)),
                tailT = NeonMenuEaseInOut.transform(remapUnit(t, 0.37f, 0.43f)),
                alpha = 1f - remapUnit(t, 0.40f, 0.43f),
                bridgePath = bridgePath,
                partialPath = bridgePartialPath,
                pathMeasure = pathMeasure,
                brush = neonBrush,
                lime = lime,
                gold = gold,
                strokePx = strokePx,
                outerGlowAlpha = outerGlowAlpha,
                midGlowAlpha = midGlowAlpha,
                isLight = isLight,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint
            )
        }

        // ─── STEP 2: Draw 3-bar Hamburger Menu (0.38..0.57), hold (0.57..0.62), retract (0.62..0.70) ───
        if (t in 0.37f..0.71f) {
            val barDrawStarts = floatArrayOf(0.38f, 0.43f, 0.48f)
            val barDrawEnds = floatArrayOf(0.46f, 0.51f, 0.57f)
            val retractT = NeonMenuEaseInOut.transform(remapUnit(t, 0.62f, 0.70f))
            val barsFade = 1f - retractT
            var activeBarTip: Offset? = null

            for (i in 0..2) {
                val drawIn = NeonMenuEaseOut.transform(remapUnit(t, barDrawStarts[i], barDrawEnds[i]))
                if (drawIn <= 0.01f) continue
                val startX = barLeft + (barRights[i] - barLeft) * retractT * 0.72f
                val endX = barLeft + (barRights[i] - barLeft) * drawIn
                if (endX <= startX + 0.5f) continue

                barPath.reset()
                barPath.moveTo(startX, barYs[i])
                barPath.lineTo(endX, barYs[i])

                drawNeonIconStroke(
                    path = barPath,
                    brush = neonBrush,
                    outerGlowColor = lime,
                    midGlowColor = gold,
                    strokePx = strokePx,
                    alpha = barsFade,
                    outerGlowAlpha = outerGlowAlpha,
                    midGlowAlpha = midGlowAlpha,
                    isLight = isLight,
                    outerGlowPaint = outerGlowPaint,
                    midGlowPaint = midGlowPaint
                )

                if (t in barDrawStarts[i]..barDrawEnds[i] && drawIn < 0.99f) {
                    activeBarTip = Offset(endX, barYs[i])
                }
            }
            if (activeBarTip != null && barsFade > 0.1f) {
                drawNeonTipBead(activeBarTip, gold, lime, strokePx, barsFade, isLight)
            }
        }

        // ─── BRIDGE 2->3: Traveling spark from bottom menu bar down to logo start ───
        if (t in 0.63f..0.73f) {
            drawBridgeSpark(
                start = Offset(barRight * 0.85f + barLeft * 0.15f, barYs[2]),
                control = Offset(cx + radius * 0.1f, cy + radius * 1.08f),
                end = arcStartPt,
                headT = NeonMenuEaseInOut.transform(remapUnit(t, 0.63f, 0.70f)),
                tailT = NeonMenuEaseInOut.transform(remapUnit(t, 0.67f, 0.73f)),
                alpha = 1f - remapUnit(t, 0.70f, 0.73f),
                bridgePath = bridgePath,
                partialPath = bridgePartialPath,
                pathMeasure = pathMeasure,
                brush = neonBrush,
                lime = lime,
                gold = gold,
                strokePx = strokePx,
                outerGlowAlpha = outerGlowAlpha,
                midGlowAlpha = midGlowAlpha,
                isLight = isLight,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint
            )
        }

        // ─── STEP 3: Draw Logo back in (0.68..0.94) + golden peak halo pulse (0.90..1.00) ───
        if (t >= 0.68f) {
            val logoDrawT = NeonMenuEaseOut.transform(remapUnit(t, 0.68f, 0.94f))
            drawMeasuredLogo(
                fullLogoPath = fullLogoPath,
                partialLogoPath = partialLogoPath,
                pathMeasure = pathMeasure,
                fraction = logoDrawT,
                brush = neonBrush,
                lime = lime,
                gold = gold,
                strokePx = strokePx,
                alpha = 1f,
                outerGlowAlpha = outerGlowAlpha,
                midGlowAlpha = midGlowAlpha,
                isLight = isLight,
                outerGlowPaint = outerGlowPaint,
                midGlowPaint = midGlowPaint
            )

            val pulseT = NeonMenuEaseOut.transform(remapUnit(t, 0.90f, 1.00f))
            if (pulseT > 0.01f && pulseT < 0.99f) {
                drawCircle(
                    color = gold.copy(alpha = (1f - pulseT) * 0.52f),
                    radius = strokePx * 1.4f + pulseT * radius * 0.56f,
                    center = peakPt
                )
            }
        }
    }
}

private fun DrawScope.drawMeasuredLogo(
    fullLogoPath: Path,
    partialLogoPath: Path,
    pathMeasure: PathMeasure,
    fraction: Float,
    brush: Brush,
    lime: Color,
    gold: Color,
    strokePx: Float,
    alpha: Float,
    outerGlowAlpha: Float,
    midGlowAlpha: Float,
    isLight: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    if (fraction <= 0.01f || alpha <= 0.01f) return
    pathMeasure.setPath(fullLogoPath, false)
    val totalLen = pathMeasure.length
    if (totalLen <= 1f) return
    val stopD = totalLen * fraction.coerceIn(0f, 1f)
    partialLogoPath.reset()
    pathMeasure.getSegment(0f, stopD, partialLogoPath, true)
    val tipPt = pathMeasure.getPosition(stopD)

    drawNeonIconStroke(
        path = partialLogoPath,
        brush = brush,
        outerGlowColor = lime,
        midGlowColor = gold,
        strokePx = strokePx,
        alpha = alpha,
        outerGlowAlpha = outerGlowAlpha,
        midGlowAlpha = midGlowAlpha,
        isLight = isLight,
        outerGlowPaint = outerGlowPaint,
        midGlowPaint = midGlowPaint
    )
    drawNeonTipBead(
        center = tipPt,
        gold = gold,
        lime = lime,
        strokePx = strokePx,
        alpha = alpha,
        isLight = isLight
    )
}

private fun DrawScope.drawBridgeSpark(
    start: Offset,
    control: Offset,
    end: Offset,
    headT: Float,
    tailT: Float,
    alpha: Float,
    bridgePath: Path,
    partialPath: Path,
    pathMeasure: PathMeasure,
    brush: Brush,
    lime: Color,
    gold: Color,
    strokePx: Float,
    outerGlowAlpha: Float,
    midGlowAlpha: Float,
    isLight: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    if (headT <= tailT + 0.01f || alpha <= 0.01f) return
    bridgePath.reset()
    bridgePath.moveTo(start.x, start.y)
    bridgePath.quadraticTo(control.x, control.y, end.x, end.y)
    pathMeasure.setPath(bridgePath, false)
    val bLen = pathMeasure.length
    if (bLen <= 1f) return
    partialPath.reset()
    pathMeasure.getSegment(bLen * tailT, bLen * headT, partialPath, true)
    drawNeonIconStroke(
        path = partialPath,
        brush = brush,
        outerGlowColor = lime,
        midGlowColor = gold,
        strokePx = strokePx * 0.95f,
        alpha = alpha,
        outerGlowAlpha = outerGlowAlpha,
        midGlowAlpha = midGlowAlpha,
        isLight = isLight,
        outerGlowPaint = outerGlowPaint,
        midGlowPaint = midGlowPaint
    )
    if (headT < 0.98f) {
        drawNeonTipBead(
            center = pathMeasure.getPosition(bLen * headT),
            gold = gold,
            lime = lime,
            strokePx = strokePx,
            alpha = alpha,
            isLight = isLight
        )
    }
}

private fun DrawScope.drawNeonIconStroke(
    path: Path,
    brush: Brush,
    outerGlowColor: Color,
    midGlowColor: Color,
    strokePx: Float,
    alpha: Float,
    outerGlowAlpha: Float,
    midGlowAlpha: Float,
    isLight: Boolean,
    outerGlowPaint: Paint,
    midGlowPaint: Paint
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return

    drawIntoCanvas { canvas ->
        outerGlowPaint.strokeWidth = strokePx * 2.15f
        outerGlowPaint.color = outerGlowColor.copy(alpha = outerGlowAlpha * a).toArgb()
        canvas.nativeCanvas.drawPath(path.asAndroidPath(), outerGlowPaint)

        midGlowPaint.strokeWidth = strokePx * 1.15f
        midGlowPaint.color = midGlowColor.copy(alpha = midGlowAlpha * a).toArgb()
        canvas.nativeCanvas.drawPath(path.asAndroidPath(), midGlowPaint)
    }

    drawPath(
        path = path,
        brush = brush,
        alpha = a,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (!isLight) {
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.60f * a),
            style = Stroke(width = strokePx * 0.34f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawNeonTipBead(
    center: Offset,
    gold: Color,
    lime: Color,
    strokePx: Float,
    alpha: Float,
    isLight: Boolean
) {
    val a = alpha.coerceIn(0f, 1f)
    drawCircle(
        color = gold.copy(alpha = (if (isLight) 0.34f else 0.52f) * a),
        radius = strokePx * 2.0f,
        center = center
    )
    drawCircle(
        color = lime.copy(alpha = (if (isLight) 0.14f else 0.22f) * a),
        radius = strokePx * 1.45f,
        center = center
    )
    drawCircle(
        color = gold.copy(alpha = a),
        radius = strokePx * 0.98f,
        center = center
    )
    drawCircle(
        color = Color.White.copy(alpha = a),
        radius = strokePx * 0.42f,
        center = center
    )
}

/**
 * Exact mathematical twin of the Onboarding Page 0 & SplashScreen continuous neon logo.
 */
private fun buildCryptoTrendEmblemPath(
    center: Offset,
    radius: Float,
    outPath: Path
): Offset {
    val oval = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    val p0 = Offset(center.x - radius * 0.72f, center.y + radius * 0.56f)
    val p1 = Offset(center.x - radius * 0.34f, center.y - radius * 0.02f)
    val p2 = Offset(center.x - radius * 0.14f, center.y + radius * 0.20f)
    val p3 = Offset(center.x + radius * 0.18f, center.y - radius * 0.22f)
    val p4 = Offset(center.x + radius * 0.40f, center.y + radius * 0.02f)
    val peak = Offset(center.x + radius * 0.78f, center.y - radius * 0.52f)

    outPath.reset()
    outPath.arcTo(
        rect = oval,
        startAngleDegrees = 114f,
        sweepAngleDegrees = -332f,
        forceMoveTo = true
    )
    outPath.lineTo(p0.x, p0.y)
    outPath.lineTo(p1.x, p1.y)
    outPath.lineTo(p2.x, p2.y)
    outPath.lineTo(p3.x, p3.y)
    outPath.lineTo(p4.x, p4.y)
    outPath.lineTo(peak.x, peak.y)
    return peak
}

private fun remapUnit(value: Float, inMin: Float, inMax: Float): Float {
    if (inMax <= inMin) return if (value >= inMax) 1f else 0f
    return ((value - inMin) / (inMax - inMin)).coerceIn(0f, 1f)
}
