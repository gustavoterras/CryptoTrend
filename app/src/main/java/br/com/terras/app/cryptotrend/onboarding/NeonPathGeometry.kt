package br.com.terras.app.cryptotrend.onboarding

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.abs

internal fun remapClamped(value: Float, inMin: Float, inMax: Float): Float {
    if (inMax <= inMin) return if (value >= inMax) 1f else 0f
    return ((value - inMin) / (inMax - inMin)).coerceIn(0f, 1f)
}

internal fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

internal fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

internal fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(lerpFloat(a.x, b.x, t), lerpFloat(a.y, b.y, t))

internal fun smoothPresence(pos: Float, center: Float, halfWidth: Float): Float {
    val d = (1f - abs(pos - center) / halfWidth).coerceIn(0f, 1f)
    return smootherStep(d)
}

internal data class NeonCandleSample(
    val open: Float,
    val close: Float,
    val high: Float,
    val low: Float,
    val volume: Float
)

internal fun defaultOnboardingCandles(): List<NeonCandleSample> = listOf(
    NeonCandleSample(0.20f, 0.29f, 0.33f, 0.16f, 0.32f),
    NeonCandleSample(0.29f, 0.24f, 0.32f, 0.20f, 0.24f),
    NeonCandleSample(0.24f, 0.36f, 0.40f, 0.22f, 0.44f),
    NeonCandleSample(0.36f, 0.43f, 0.47f, 0.33f, 0.54f),
    NeonCandleSample(0.43f, 0.38f, 0.46f, 0.34f, 0.34f),
    NeonCandleSample(0.38f, 0.51f, 0.56f, 0.36f, 0.70f),
    NeonCandleSample(0.51f, 0.60f, 0.65f, 0.49f, 0.84f),
    NeonCandleSample(0.60f, 0.55f, 0.63f, 0.52f, 0.40f),
    NeonCandleSample(0.55f, 0.67f, 0.72f, 0.53f, 0.76f),
    NeonCandleSample(0.67f, 0.74f, 0.79f, 0.64f, 0.66f),
    NeonCandleSample(0.74f, 0.69f, 0.77f, 0.66f, 0.38f),
    NeonCandleSample(0.69f, 0.84f, 0.90f, 0.67f, 0.94f)
)

/**
 * Single continuous neon monogram path used by the Onboarding Page 0 story thread:
 * orbital ring flowing seamlessly into the ascending zigzag up to the glowing peak dot.
 */
internal fun buildNeonLogoPath(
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

/**
 * Continuous neon Notification Bell silhouette, clapper arc, and granted checkmark paths.
 */
internal fun buildNeonBellPaths(
    center: Offset,
    radius: Float,
    outBodyPath: Path,
    outClapperPath: Path,
    outCheckPath: Path
) {
    val r = radius
    val cx = center.x
    val cy = center.y

    outBodyPath.reset()
    outBodyPath.moveTo(cx - r * 0.72f, cy + r * 0.42f)
    outBodyPath.cubicTo(
        cx - r * 0.56f, cy + r * 0.28f,
        cx - r * 0.54f, cy - r * 0.04f,
        cx - r * 0.50f, cy - r * 0.26f
    )
    outBodyPath.cubicTo(
        cx - r * 0.44f, cy - r * 0.62f,
        cx - r * 0.22f, cy - r * 0.74f,
        cx, cy - r * 0.74f
    )
    outBodyPath.cubicTo(
        cx - r * 0.14f, cy - r * 0.74f,
        cx - r * 0.14f, cy - r * 0.98f,
        cx, cy - r * 0.98f
    )
    outBodyPath.cubicTo(
        cx + r * 0.14f, cy - r * 0.98f,
        cx + r * 0.14f, cy - r * 0.74f,
        cx, cy - r * 0.74f
    )
    outBodyPath.cubicTo(
        cx + r * 0.22f, cy - r * 0.74f,
        cx + r * 0.44f, cy - r * 0.62f,
        cx + r * 0.50f, cy - r * 0.26f
    )
    outBodyPath.cubicTo(
        cx + r * 0.54f, cy - r * 0.04f,
        cx + r * 0.56f, cy + r * 0.28f,
        cx + r * 0.72f, cy + r * 0.42f
    )
    outBodyPath.quadraticTo(
        cx + r * 0.78f, cy + r * 0.52f,
        cx + r * 0.62f, cy + r * 0.52f
    )
    outBodyPath.lineTo(cx - r * 0.62f, cy + r * 0.52f)
    outBodyPath.quadraticTo(
        cx - r * 0.78f, cy + r * 0.52f,
        cx - r * 0.72f, cy + r * 0.42f
    )

    outClapperPath.reset()
    val clapperRect = Rect(
        left = cx - r * 0.21f,
        top = cy + r * 0.36f,
        right = cx + r * 0.21f,
        bottom = cy + r * 0.78f
    )
    outClapperPath.arcTo(
        rect = clapperRect,
        startAngleDegrees = 180f,
        sweepAngleDegrees = -180f,
        forceMoveTo = true
    )

    outCheckPath.reset()
    outCheckPath.moveTo(cx - r * 0.20f, cy + r * 0.02f)
    outCheckPath.lineTo(cx - r * 0.04f, cy + r * 0.18f)
    outCheckPath.lineTo(cx + r * 0.24f, cy - r * 0.14f)
}

/**
 * Single-stroke geometric neon glyphs for "BUY" (3 paths: B, U, Y).
 * Returns Pair(entryPoint, exitPoint) so the continuous neon thread attaches seamlessly.
 */
internal fun buildNeonBuyGlyphs(
    center: Offset,
    height: Float,
    outGlyphs: Array<Path>
): Pair<Offset, Offset> {
    val h = height
    val top = center.y - h * 0.5f
    val gap = h * 0.24f
    val wB = h * 0.68f
    val wU = h * 0.66f
    val wY = h * 0.66f
    val totalW = wB + gap + wU + gap + wY
    var x = center.x - totalW * 0.5f

    // B
    outGlyphs[0].reset()
    outGlyphs[0].moveTo(x, top + h)
    outGlyphs[0].lineTo(x, top)
    outGlyphs[0].lineTo(x + wB * 0.56f, top)
    outGlyphs[0].cubicTo(
        x + wB * 1.02f, top,
        x + wB * 1.02f, top + h * 0.47f,
        x + wB * 0.54f, top + h * 0.47f
    )
    outGlyphs[0].lineTo(x + wB * 0.06f, top + h * 0.47f)
    outGlyphs[0].lineTo(x + wB * 0.60f, top + h * 0.47f)
    outGlyphs[0].cubicTo(
        x + wB * 1.06f, top + h * 0.47f,
        x + wB * 1.06f, top + h,
        x + wB * 0.56f, top + h
    )
    outGlyphs[0].lineTo(x, top + h)
    val entry = Offset(x, top + h)
    x += wB + gap

    // U
    outGlyphs[1].reset()
    outGlyphs[1].moveTo(x, top)
    outGlyphs[1].lineTo(x, top + h * 0.62f)
    outGlyphs[1].cubicTo(
        x, top + h * 1.08f,
        x + wU, top + h * 1.08f,
        x + wU, top + h * 0.62f
    )
    outGlyphs[1].lineTo(x + wU, top)
    x += wU + gap

    // Y
    outGlyphs[2].reset()
    outGlyphs[2].moveTo(x, top)
    outGlyphs[2].lineTo(x + wY * 0.5f, top + h * 0.50f)
    outGlyphs[2].lineTo(x + wY, top)
    outGlyphs[2].lineTo(x + wY * 0.5f, top + h * 0.50f)
    outGlyphs[2].lineTo(x + wY * 0.5f, top + h)
    val exit = Offset(x + wY * 0.5f, top + h)

    return entry to exit
}

/**
 * Single-stroke geometric neon glyphs for "SELL" (4 paths: S, E, L, L).
 * Returns Pair(entryPoint, exitPoint) so the continuous neon thread attaches seamlessly.
 */
internal fun buildNeonSellGlyphs(
    center: Offset,
    height: Float,
    outGlyphs: Array<Path>
): Pair<Offset, Offset> {
    val h = height
    val top = center.y - h * 0.5f
    val gap = h * 0.22f
    val wS = h * 0.64f
    val wE = h * 0.58f
    val wL = h * 0.50f
    val totalW = wS + gap + wE + gap + wL + gap + wL
    var x = center.x - totalW * 0.5f

    // S
    outGlyphs[0].reset()
    val entry = Offset(x + wS * 0.94f, top + h * 0.16f)
    outGlyphs[0].moveTo(entry.x, entry.y)
    outGlyphs[0].cubicTo(
        x + wS * 0.78f, top - h * 0.06f,
        x + wS * 0.08f, top - h * 0.04f,
        x + wS * 0.08f, top + h * 0.24f
    )
    outGlyphs[0].cubicTo(
        x + wS * 0.08f, top + h * 0.48f,
        x + wS * 0.96f, top + h * 0.48f,
        x + wS * 0.96f, top + h * 0.75f
    )
    outGlyphs[0].cubicTo(
        x + wS * 0.96f, top + h * 1.04f,
        x + wS * 0.22f, top + h * 1.06f,
        x + wS * 0.05f, top + h * 0.84f
    )
    x += wS + gap

    // E
    outGlyphs[1].reset()
    outGlyphs[1].moveTo(x + wE, top)
    outGlyphs[1].lineTo(x, top)
    outGlyphs[1].lineTo(x, top + h * 0.49f)
    outGlyphs[1].lineTo(x + wE * 0.78f, top + h * 0.49f)
    outGlyphs[1].lineTo(x, top + h * 0.49f)
    outGlyphs[1].lineTo(x, top + h)
    outGlyphs[1].lineTo(x + wE, top + h)
    x += wE + gap

    // L
    outGlyphs[2].reset()
    outGlyphs[2].moveTo(x, top)
    outGlyphs[2].lineTo(x, top + h)
    outGlyphs[2].lineTo(x + wL, top + h)
    x += wL + gap

    // L
    outGlyphs[3].reset()
    outGlyphs[3].moveTo(x, top)
    outGlyphs[3].lineTo(x, top + h)
    outGlyphs[3].lineTo(x + wL, top + h)
    val exit = Offset(x + wL, top + h)

    return entry to exit
}

/**
 * Single-stroke geometric neon glyphs for the Dollar sign "$" (2 paths: S curve, vertical bar).
 * Returns Pair(entryPoint, exitPoint) so detached traveling neon threads attach cleanly.
 */
internal fun buildNeonDollarGlyphs(
    center: Offset,
    height: Float,
    outGlyphs: Array<Path>
): Pair<Offset, Offset> {
    val h = height
    val w = h * 0.62f
    val cx = center.x
    val top = center.y - h * 0.5f

    // S curve
    outGlyphs[0].reset()
    val entry = Offset(cx + w * 0.44f, top + h * 0.22f)
    outGlyphs[0].moveTo(entry.x, entry.y)
    outGlyphs[0].cubicTo(
        cx + w * 0.30f, top + h * 0.02f,
        cx - w * 0.44f, top + h * 0.02f,
        cx - w * 0.44f, top + h * 0.28f
    )
    outGlyphs[0].cubicTo(
        cx - w * 0.44f, top + h * 0.50f,
        cx + w * 0.46f, top + h * 0.50f,
        cx + w * 0.46f, top + h * 0.74f
    )
    outGlyphs[0].cubicTo(
        cx + w * 0.46f, top + h * 0.99f,
        cx - w * 0.30f, top + h * 1.00f,
        cx - w * 0.45f, top + h * 0.80f
    )

    // Vertical center bar slicing through the S
    outGlyphs[1].reset()
    outGlyphs[1].moveTo(cx, top - h * 0.12f)
    outGlyphs[1].lineTo(cx, top + h * 1.12f)
    val exit = Offset(cx, top + h * 1.12f)

    return entry to exit
}
