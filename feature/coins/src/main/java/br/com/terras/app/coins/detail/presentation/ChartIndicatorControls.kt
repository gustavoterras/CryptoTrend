package br.com.terras.app.coins.detail.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import br.com.terras.app.coins.detail.domain.ChartFibonacciOverlayData
import br.com.terras.app.coins.detail.domain.ChartIndicatorConfig
import br.com.terras.app.coins.detail.domain.ChartIndicatorOverlayData
import br.com.terras.app.coins.detail.domain.ChartIndicatorProfileUiModel
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.coins.detail.domain.ChartRsiOverlayData
import br.com.terras.app.coins.detail.domain.ChartVolumeOverlayData
import br.com.terras.app.coins.detail.domain.IndicatorLineRole
import br.com.terras.app.coins.detail.domain.IndicatorLineSeries
import br.com.terras.app.coins.detail.domain.IndicatorLineSpec
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatShortNumber
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

object ChartIndicatorPalette {
    fun lineColor(role: IndicatorLineRole, isDark: Boolean): Color {
        return when (role) {
            IndicatorLineRole.FAST -> if (isDark) Color(0xFFFFD028) else Color(0xFFF5B700)
            IndicatorLineRole.SLOW -> if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
            IndicatorLineRole.BOLL_UPPER -> if (isDark) Color(0xFFFFD028) else Color(0xFFF5B700)
            IndicatorLineRole.BOLL_MIDDLE -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
            IndicatorLineRole.BOLL_LOWER -> if (isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
            IndicatorLineRole.VWAP -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
            IndicatorLineRole.VWAP_UPPER,
            IndicatorLineRole.VWAP_LOWER -> if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
            IndicatorLineRole.KELTNER_UPPER,
            IndicatorLineRole.KELTNER_LOWER -> if (isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
            IndicatorLineRole.KELTNER_MIDDLE -> if (isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
        }
    }

    fun seriesColor(series: IndicatorLineSeries, isDark: Boolean): Color {
        return series.colorHex?.let { Color(it) } ?: lineColor(series.role, isDark)
    }

    fun bollFillColor(isDark: Boolean, bandColorHex: Long? = null): Color {
        val base = bandColorHex?.let { Color(it) }
            ?: if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        return base.copy(alpha = if (isDark) 0.085f else 0.075f)
    }

    fun keltnerFillColor(isDark: Boolean, bandColorHex: Long? = null): Color {
        val base = bandColorHex?.let { Color(it) }
            ?: if (isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
        return base.copy(alpha = if (isDark) 0.07f else 0.06f)
    }

    fun resolveColorHex(colorHex: Long, isDark: Boolean): Color {
        if (isDark) return Color(colorHex)
        return when (colorHex) {
            ChartIndicatorConfig.COLOR_AMBER -> Color(0xFFD97706)
            ChartIndicatorConfig.COLOR_TEAL -> Color(0xFF0D9488)
            ChartIndicatorConfig.COLOR_TEAL_MID -> Color(0xFF0F766E)
            ChartIndicatorConfig.COLOR_SKY -> Color(0xFF0284C7)
            ChartIndicatorConfig.COLOR_PURPLE -> Color(0xFF7C3AED)
            ChartIndicatorConfig.COLOR_ROSE -> Color(0xFFE11D48)
            ChartIndicatorConfig.COLOR_EMERALD -> Color(0xFF059669)
            ChartIndicatorConfig.COLOR_ORANGE -> Color(0xFFEA580C)
            ChartIndicatorConfig.COLOR_INDIGO -> Color(0xFF4F46E5)
            else -> Color(colorHex)
        }
    }
}

fun buildSmoothMonotonePath(points: List<Offset>): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    path.moveTo(points[0].x, points[0].y)
    if (n == 1) return path
    if (n == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    val dx = FloatArray(n - 1)
    val secant = FloatArray(n - 1)
    for (k in 0 until n - 1) {
        val deltaX = points[k + 1].x - points[k].x
        dx[k] = if (abs(deltaX) < 1e-4f) 1e-4f else deltaX
        secant[k] = (points[k + 1].y - points[k].y) / dx[k]
    }

    val m = FloatArray(n)
    m[0] = secant[0]
    m[n - 1] = secant[n - 2]
    for (k in 1 until n - 1) {
        val s0 = secant[k - 1]
        val s1 = secant[k]
        m[k] = if (s0 * s1 <= 0f) 0f else (s0 + s1) * 0.5f
    }

    for (k in 0 until n - 1) {
        val s = secant[k]
        if (abs(s) < 1e-6f) {
            m[k] = 0f
            m[k + 1] = 0f
        } else {
            val alpha = m[k] / s
            val beta = m[k + 1] / s
            val sumSq = alpha * alpha + beta * beta
            if (sumSq > 9f) {
                val tau = 3f / sqrt(sumSq)
                m[k] = tau * alpha * s
                m[k + 1] = tau * beta * s
            }
        }
    }

    for (k in 0 until n - 1) {
        val p0 = points[k]
        val p1 = points[k + 1]
        val thirdX = (p1.x - p0.x) / 3f
        path.cubicTo(
            p0.x + thirdX,
            p0.y + m[k] * thirdX,
            p1.x - thirdX,
            p1.y - m[k + 1] * thirdX,
            p1.x,
            p1.y
        )
    }
    return path
}

private fun buildSmoothBandFillPath(
    upperPoints: List<Offset>,
    lowerPoints: List<Offset>
): Path {
    if (upperPoints.size < 2 || lowerPoints.size != upperPoints.size) return Path()
    val upperPath = buildSmoothMonotonePath(upperPoints)
    val reversedLowerPath = buildSmoothMonotonePath(lowerPoints.asReversed())
    return Path().apply {
        addPath(upperPath)
        val lowerStart = lowerPoints.last()
        lineTo(lowerStart.x, lowerStart.y)
        addPath(reversedLowerPath)
        close()
    }
}

fun DrawScope.drawChartIndicatorOverlay(
    overlayData: ChartIndicatorOverlayData,
    startIndex: Int,
    endIndex: Int,
    indexToX: (Int) -> Float,
    priceToY: (Double) -> Float,
    isDark: Boolean,
    alpha: Float = 1f,
    revealProgress: Float = 1f,
    drawBandFill: Boolean = true,
    drawLines: Boolean = true
) {
    val progress = revealProgress.coerceIn(0f, 1f)
    val clampedAlpha = (alpha * progress).coerceIn(0f, 1f)
    if (clampedAlpha <= 0.01f || progress <= 0.01f || startIndex > endIndex) return

    val minX = indexToX(startIndex.coerceAtLeast(0))
    val maxX = indexToX(endIndex.coerceAtLeast(startIndex))
    val revealLeft = minOf(minX, maxX) - 4.dp.toPx()
    val revealSpan = abs(maxX - minX) + 8.dp.toPx()
    val revealRight = if (progress >= 0.995f) size.width else (revealLeft + revealSpan * progress)

    clipRect(
        left = 0f,
        top = 0f,
        right = revealRight.coerceIn(0f, size.width),
        bottom = size.height
    ) {
        if (drawBandFill && overlayData.bandUpper != null && overlayData.bandLower != null) {
            val upper = overlayData.bandUpper
            val lower = overlayData.bandLower
            val fillColor = (if (overlayData.indicator == ChartOverlayIndicator.KELTNER) {
                ChartIndicatorPalette.keltnerFillColor(isDark, overlayData.bandColorHex)
            } else {
                ChartIndicatorPalette.bollFillColor(isDark, overlayData.bandColorHex)
            }).let { it.copy(alpha = it.alpha * clampedAlpha) }

            val maxIdx = minOf(endIndex, upper.lastIndex, lower.lastIndex)
            var i = startIndex.coerceAtLeast(0)
            while (i <= maxIdx) {
                val uVal = upper[i]
                val lVal = lower[i]
                if (uVal == null || lVal == null || !uVal.isFinite() || !lVal.isFinite()) {
                    i++
                    continue
                }
                val runStart = i
                while (i <= maxIdx) {
                    val u = upper[i]
                    val l = lower[i]
                    if (u == null || l == null || !u.isFinite() || !l.isFinite()) break
                    i++
                }
                val runEnd = i - 1
                if (runEnd > runStart) {
                    val count = runEnd - runStart + 1
                    val upperPoints = ArrayList<Offset>(count)
                    val lowerPoints = ArrayList<Offset>(count)
                    for (idx in runStart..runEnd) {
                        val x = indexToX(idx)
                        val uY = priceToY(upper[idx]!!)
                        val lY = priceToY(lower[idx]!!)
                        val midY = (uY + lY) * 0.5f
                        upperPoints.add(Offset(x, midY + (uY - midY) * progress))
                        lowerPoints.add(Offset(x, midY + (lY - midY) * progress))
                    }
                    val bandPath = buildSmoothBandFillPath(upperPoints, lowerPoints)
                    drawPath(path = bandPath, color = fillColor)
                }
            }
        }

        if (drawLines) {
            val defaultStrokePx = 1.85.dp.toPx()
            val kcBandStrokePx = 1.2.dp.toPx()
            val kcMidStrokePx = 1.4.dp.toPx()
            val kcDashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
            overlayData.lines.forEach { series ->
                val values = series.values
                if (values.isEmpty()) return@forEach
                val isKcBand = series.role == IndicatorLineRole.KELTNER_UPPER ||
                    series.role == IndicatorLineRole.KELTNER_LOWER
                val isKcMid = series.role == IndicatorLineRole.KELTNER_MIDDLE
                val strokePx = when {
                    isKcBand -> kcBandStrokePx
                    isKcMid -> kcMidStrokePx
                    else -> defaultStrokePx
                }
                val lineColor = ChartIndicatorPalette.seriesColor(series, isDark)
                    .copy(alpha = (if (isKcBand) 0.88f else 0.96f) * clampedAlpha)
                val maxIdx = minOf(endIndex, values.lastIndex)
                var i = startIndex.coerceAtLeast(0)

                while (i <= maxIdx) {
                    val vStart = values[i]
                    if (vStart == null || !vStart.isFinite()) {
                        i++
                        continue
                    }
                    val runStart = i
                    while (i <= maxIdx) {
                        val v = values[i]
                        if (v == null || !v.isFinite()) break
                        i++
                    }
                    val runEnd = i - 1
                    if (runEnd > runStart) {
                        val points = ArrayList<Offset>(runEnd - runStart + 1)
                        for (idx in runStart..runEnd) {
                            points.add(
                                Offset(
                                    x = indexToX(idx),
                                    y = priceToY(values[idx]!!)
                                )
                            )
                        }
                        val path = buildSmoothMonotonePath(points)
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(
                                width = strokePx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = if (isKcBand) kcDashEffect else null
                            )
                        )
                    }
                }
            }
        }
    }
}

fun DrawScope.drawFibonacciOverlay(
    fibData: br.com.terras.app.coins.detail.domain.ChartFibonacciOverlayData,
    indexToX: (Int) -> Float,
    priceToY: (Double) -> Float,
    chartLeftPx: Float,
    chartRightPx: Float,
    chartTopPx: Float,
    chartBottomPx: Float,
    isDark: Boolean,
    textMeasurer: TextMeasurer,
    priceFormatter: (Double) -> String,
    drawFill: Boolean = true,
    drawLines: Boolean = true,
    drawLabels: Boolean = true,
    alpha: Float = 1f
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0.01f || fibData.levels.isEmpty()) return

    val baseAccent = Color(fibData.baseColorHex)
    val mutedBase = if (isDark) Color(0xFFB8C0CC) else Color(0xFF4B5563)

    clipRect(
        left = chartLeftPx,
        top = chartTopPx,
        right = chartRightPx,
        bottom = chartBottomPx
    ) {
        if (drawFill && fibData.showGoldenZone) {
            val l382 = fibData.levels.firstOrNull { abs(it.ratio - 0.382) < 0.01 }
            val l618 = fibData.levels.firstOrNull { abs(it.ratio - 0.618) < 0.01 }
            if (l382 != null && l618 != null) {
                val yA = priceToY(l382.price)
                val yB = priceToY(l618.price)
                val topY = minOf(yA, yB)
                val bandH = abs(yB - yA)
                if (bandH > 1f) {
                    val zoneAlpha = (if (isDark) 0.065f else 0.055f) * clampedAlpha
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseAccent.copy(alpha = zoneAlpha * 1.1f),
                                baseAccent.copy(alpha = zoneAlpha * 0.65f),
                                baseAccent.copy(alpha = zoneAlpha * 1.1f)
                            ),
                            startY = topY,
                            endY = topY + bandH
                        ),
                        topLeft = Offset(chartLeftPx, topY),
                        size = Size((chartRightPx - chartLeftPx).coerceAtLeast(0f), bandH)
                    )
                }
            }
        }

        if (drawLines) {
            if (fibData.showGuideLine) {
                val startX = indexToX(fibData.anchorLowIndex)
                val startY = priceToY(fibData.anchorLowPrice)
                val endX = indexToX(fibData.anchorHighIndex)
                val endY = priceToY(fibData.anchorHighPrice)
                drawLine(
                    color = mutedBase.copy(alpha = (if (isDark) 0.25f else 0.22f) * clampedAlpha),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f)
                )
            }

            val dottedEffect = PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 4.dp.toPx()), 0f)
            val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
            fibData.levels.forEach { level ->
                val y = priceToY(level.price)
                if (y < chartTopPx - 2f || y > chartBottomPx + 2f) return@forEach
                val isExtreme = abs(level.ratio) < 0.001 || abs(level.ratio - 1.0) < 0.001
                val isMid = abs(level.ratio - 0.5) < 0.01
                val isMinor = abs(level.ratio - 0.236) < 0.01 || abs(level.ratio - 0.786) < 0.01
                val lineColor = when {
                    isExtreme -> mutedBase.copy(alpha = (if (isDark) 0.65f else 0.60f) * clampedAlpha)
                    isMinor -> baseAccent.copy(alpha = (if (isDark) 0.45f else 0.50f) * clampedAlpha)
                    isMid -> baseAccent.copy(alpha = 0.85f * clampedAlpha)
                    else -> baseAccent.copy(alpha = 0.95f * clampedAlpha)
                }
                val strokePx = if (isExtreme || isMinor) 1.dp.toPx() else 1.2.dp.toPx()
                val effect = when {
                    isMinor -> dottedEffect
                    isMid -> dashedEffect
                    else -> null
                }
                drawLine(
                    color = lineColor,
                    start = Offset(chartLeftPx, y),
                    end = Offset(chartRightPx, y),
                    strokeWidth = strokePx,
                    pathEffect = effect
                )
            }
        }
    }

    if (drawLabels && fibData.showLabels) {
        val labelStyle = TextStyle(
            fontFamily = MoneyFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum"
        )
        val badgeBg = (if (isDark) Color(0xFF0E1117) else Color(0xFFFFFFFF)).copy(alpha = 0.78f * clampedAlpha)
        val minSpacingPx = 13.dp.toPx()
        val placedYs = mutableListOf<Float>()

        // Higher-priority levels keep labels when vertical space is tight on 360dp phones
        val prioritized = fibData.levels.sortedBy { level ->
            when {
                abs(level.ratio) < 0.001 || abs(level.ratio - 1.0) < 0.001 -> 0
                abs(level.ratio - 0.382) < 0.01 || abs(level.ratio - 0.618) < 0.01 -> 1
                abs(level.ratio - 0.5) < 0.01 -> 2
                else -> 3
            }
        }
        prioritized.forEach { level ->
            val y = priceToY(level.price)
            if (y < chartTopPx + 4f || y > chartBottomPx - 4f) return@forEach
            if (placedYs.any { abs(it - y) < minSpacingPx }) return@forEach
            placedYs += y

            val pctText = String.format(Locale.US, "%.1f%%", level.ratio * 100.0)
            val labelText = "$pctText ${priceFormatter(level.price)}"
            val isExtreme = abs(level.ratio) < 0.001 || abs(level.ratio - 1.0) < 0.001
            val textColor = if (isExtreme) {
                mutedBase.copy(alpha = 0.92f * clampedAlpha)
            } else {
                baseAccent.copy(alpha = 0.96f * clampedAlpha)
            }
            val measured = textMeasurer.measure(
                text = labelText,
                style = labelStyle.copy(color = textColor)
            )
            val padH = 4.dp.toPx()
            val padV = 1.5.dp.toPx()
            val pillW = measured.size.width + padH * 2f
            val pillH = measured.size.height + padV * 2f
            val leftX = (chartRightPx - pillW - 4.dp.toPx()).coerceAtLeast(chartLeftPx)
            val topY = (y - pillH * 0.5f).coerceIn(chartTopPx, (chartBottomPx - pillH).coerceAtLeast(chartTopPx))
            drawRoundRect(
                color = badgeBg,
                topLeft = Offset(leftX, topY),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(leftX + padH, topY + padV)
            )
        }
    }
}

fun DrawScope.drawChartVolumeSubPane(
    volumeData: ChartVolumeOverlayData,
    startIndex: Int,
    endIndex: Int,
    indexToX: (Int) -> Float,
    barWidthPx: Float,
    volTopY: Float,
    volBottomY: Float,
    chartLeftPx: Float,
    chartRightPx: Float,
    upColor: Color,
    downColor: Color,
    dividerColor: Color,
    isDark: Boolean,
    selectedIndex: Int? = null,
    alpha: Float = 1f,
    revealProgress: Float = 1f
) {
    val progress = revealProgress.coerceIn(0f, 1f)
    val clampedAlpha = (alpha * progress).coerceIn(0f, 1f)
    val volHeight = (volBottomY - volTopY).coerceAtLeast(1f)
    if (clampedAlpha <= 0.01f || progress <= 0.01f || startIndex > endIndex || volumeData.volumes.isEmpty()) return

    // Top separator line between price pane and volume sub-pane
    drawLine(
        color = dividerColor.copy(alpha = (dividerColor.alpha * clampedAlpha).coerceIn(0f, 1f)),
        start = Offset(chartLeftPx, volTopY - 2.dp.toPx()),
        end = Offset(chartRightPx, volTopY - 2.dp.toPx()),
        strokeWidth = 1.dp.toPx()
    )

    // Subtle mid-level reference guide inside volume sub-pane
    val midGuideY = volTopY + (volHeight * 0.52f)
    drawLine(
        color = dividerColor.copy(alpha = (dividerColor.alpha * 0.65f * clampedAlpha).coerceIn(0f, 1f)),
        start = Offset(chartLeftPx, midGuideY),
        end = Offset(chartRightPx, midGuideY),
        strokeWidth = 0.8.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f)
    )

    val safeStart = startIndex.coerceIn(0, volumeData.volumes.lastIndex)
    val safeEnd = endIndex.coerceIn(safeStart, volumeData.volumes.lastIndex)
    val (minVol, maxVol) = volumeData.minMaxVolumeInRange(safeStart, safeEnd)
    val meanVol = volumeData.averageVolumeInRange(safeStart, safeEnd)
    val volSpan = (maxVol - minVol).coerceAtLeast(0.0)
    val minMaxRatio = if (maxVol > 0.0) (minVol / maxVol).coerceIn(0.0, 1.0) else 0.0
    val contrastBlend = ((minMaxRatio - 0.10) / 0.35).toFloat().coerceIn(0f, 1f)

    fun volumeRatio(v: Double): Float {
        if (!v.isFinite() || v <= 0.0 || maxVol <= 0.0) return 0f
        if (volSpan <= maxVol * 1e-6) return 0.35f
        val proportional = ((v / maxVol).toFloat().coerceIn(0.04f, 1f)) * 0.90f
        if (contrastBlend <= 0f) return proportional
        val t = ((v - minVol) / volSpan).toFloat().coerceIn(0f, 1f)
        val curved = kotlin.math.exp(1.25f * kotlin.math.ln(t.coerceAtLeast(1e-4f))).coerceIn(0f, 1f)
        val contrasted = 0.10f + (0.80f * curved)
        return proportional + ((contrasted - proportional) * contrastBlend)
    }

    fun volumeToY(v: Double): Float {
        return volBottomY - (volHeight * volumeRatio(v))
    }

    // Prevent overcrowded solid blocks when data has hundreds of points (e.g. LineChartCompose)
    val stepPx = if (safeEnd > safeStart) {
        abs(indexToX(safeEnd) - indexToX(safeStart)) / (safeEnd - safeStart).toFloat()
    } else {
        barWidthPx * 1.8f
    }
    val minSlotPx = 6.2.dp.toPx()
    val bucketStride = if (stepPx > 0.1f && stepPx < minSlotPx) {
        kotlin.math.ceil(minSlotPx / stepPx).toInt().coerceAtLeast(1)
    } else {
        1
    }

    val effectiveBarWidth = if (bucketStride > 1) {
        (stepPx * bucketStride * 0.56f).coerceIn(2.2.dp.toPx(), 7.5.dp.toPx())
    } else {
        (barWidthPx * 0.66f).coerceIn(2.0.dp.toPx(), 8.5.dp.toPx())
    }
    val cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx())
    val minBarHeight = 2.5.dp.toPx()

    val alignedStart = (safeStart / bucketStride) * bucketStride
    var idx = alignedStart
    while (idx <= safeEnd) {
        val bucketEnd = minOf(idx + bucketStride - 1, volumeData.volumes.lastIndex)
        val bucketStart = idx.coerceAtLeast(0)
        val midIdx = (bucketStart + bucketEnd) / 2
        val centerX = indexToX(midIdx)
        if (centerX + effectiveBarWidth >= chartLeftPx && centerX - effectiveBarWidth <= chartRightPx) {
            var bucketMaxVol = 0.0
            var bucketVolSum = 0.0
            var bucketVolCount = 0
            var upVolSum = 0.0
            var downVolSum = 0.0
            var upVotes = 0
            var downVotes = 0
            var isBucketSelected = false
            for (b in bucketStart..bucketEnd) {
                val v = volumeData.volumes[b]
                val isBarUp = volumeData.isUpFlags.getOrElse(b) { true }
                if (v.isFinite() && v > 0.0) {
                    if (v > bucketMaxVol) bucketMaxVol = v
                    bucketVolSum += v
                    bucketVolCount++
                    if (isBarUp) upVolSum += v else downVolSum += v
                }
                if (isBarUp) upVotes++ else downVotes++
                if (selectedIndex == b) isBucketSelected = true
            }

            if (bucketMaxVol > 0.0) {
                val isUp = when {
                    bucketStride == 1 -> volumeData.isUpFlags.getOrElse(bucketStart) { true }
                    upVolSum != downVolSum -> upVolSum > downVolSum
                    else -> upVotes >= downVotes
                }
                val bucketAvgVol = if (bucketVolCount > 0) bucketVolSum / bucketVolCount else bucketMaxVol
                val isSpike = bucketAvgVol >= meanVol
                val baseColor = if (isUp) upColor else downColor
                val barAlpha = when {
                    isBucketSelected -> 0.95f
                    isSpike -> 0.76f
                    else -> 0.34f
                } * clampedAlpha
                val topY = volumeToY(bucketMaxVol)
                val fullBarHeight = (volBottomY - topY).coerceAtLeast(minBarHeight)
                val rawHeight = (fullBarHeight * progress).coerceAtLeast(minBarHeight * progress)

                drawRoundRect(
                    color = baseColor.copy(alpha = barAlpha),
                    topLeft = Offset(centerX - (effectiveBarWidth / 2f), volBottomY - rawHeight),
                    size = Size(effectiveBarWidth, rawHeight),
                    cornerRadius = cornerRadius
                )
            }
        }
        idx += bucketStride
    }

    val strokeWidthPx = 1.55.dp.toPx()
    volumeData.maLines.forEach { series ->
        val values = series.values
        if (values.isEmpty()) return@forEach
        val lineColor = ChartIndicatorPalette.seriesColor(series, isDark)
            .copy(alpha = 0.96f * clampedAlpha)
        val maxIdx = minOf(safeEnd, values.lastIndex)
        var i = safeStart

        while (i <= maxIdx) {
            val vStart = values[i]
            if (vStart == null || !vStart.isFinite()) {
                i++
                continue
            }
            val runStart = i
            while (i <= maxIdx) {
                val v = values[i]
                if (v == null || !v.isFinite()) break
                i++
            }
            val runEnd = i - 1
            if (runEnd > runStart) {
                val points = ArrayList<Offset>(runEnd - runStart + 1)
                for (ptIdx in runStart..runEnd) {
                    val targetY = volumeToY(values[ptIdx]!!)
                    val animatedY = volBottomY - (volBottomY - targetY) * progress
                    points.add(
                        Offset(
                            x = indexToX(ptIdx),
                            y = animatedY
                        )
                    )
                }
                val path = buildSmoothMonotonePath(points)
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(
                        width = strokeWidthPx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

fun DrawScope.drawChartRsiSubPane(
    rsiData: ChartRsiOverlayData,
    startIndex: Int,
    endIndex: Int,
    indexToX: (Int) -> Float,
    rsiTopY: Float,
    rsiBottomY: Float,
    chartLeftPx: Float,
    chartRightPx: Float,
    dividerColor: Color,
    isDark: Boolean,
    alpha: Float = 1f,
    revealProgress: Float = 1f,
    textMeasurer: TextMeasurer? = null,
    axisLabelColor: Color = Color.Unspecified,
    backdropColor: Color = Color.Transparent,
    yLabelEndInsetPx: Float = 0f
) {
    val progress = revealProgress.coerceIn(0f, 1f)
    val clampedAlpha = (alpha * progress).coerceIn(0f, 1f)
    val rsiHeight = (rsiBottomY - rsiTopY).coerceAtLeast(1f)
    if (clampedAlpha <= 0.01f || progress <= 0.01f || startIndex > endIndex || rsiData.lines.isEmpty()) return

    // Top separator line above RSI sub-pane
    drawLine(
        color = dividerColor.copy(alpha = (dividerColor.alpha * clampedAlpha).coerceIn(0f, 1f)),
        start = Offset(chartLeftPx, rsiTopY - 2.dp.toPx()),
        end = Offset(chartRightPx, rsiTopY - 2.dp.toPx()),
        strokeWidth = 1.dp.toPx()
    )

    fun rsiValueToY(rsiVal: Double): Float {
        val clamped = rsiVal.coerceIn(0.0, 100.0)
        val ratio = (clamped / 100.0).toFloat()
        val inset = 2.dp.toPx()
        val usable = (rsiHeight - inset * 2f).coerceAtLeast(1f)
        return (rsiBottomY - inset) - (usable * ratio)
    }

    val y70 = rsiValueToY(rsiData.overboughtLevel)
    val y30 = rsiValueToY(rsiData.oversoldLevel)
    val y50 = rsiValueToY(50.0)

    // Subtle 30..70 channel band fill
    val bandFillColor = if (isDark) {
        Color(0xFFA78BFA).copy(alpha = 0.08f * clampedAlpha)
    } else {
        Color(0xFF7C3AED).copy(alpha = 0.06f * clampedAlpha)
    }
    drawRect(
        color = bandFillColor,
        topLeft = Offset(chartLeftPx, y70),
        size = Size((chartRightPx - chartLeftPx).coerceAtLeast(0f), (y30 - y70).coerceAtLeast(1f))
    )

    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    val guideColor = dividerColor.copy(alpha = (dividerColor.alpha * 1.15f * clampedAlpha).coerceIn(0f, 1f))
    drawLine(
        color = guideColor,
        start = Offset(chartLeftPx, y70),
        end = Offset(chartRightPx, y70),
        strokeWidth = 0.9.dp.toPx(),
        pathEffect = dashEffect
    )
    drawLine(
        color = guideColor.copy(alpha = guideColor.alpha * 0.55f),
        start = Offset(chartLeftPx, y50),
        end = Offset(chartRightPx, y50),
        strokeWidth = 0.75.dp.toPx(),
        pathEffect = dashEffect
    )
    drawLine(
        color = guideColor,
        start = Offset(chartLeftPx, y30),
        end = Offset(chartRightPx, y30),
        strokeWidth = 0.9.dp.toPx(),
        pathEffect = dashEffect
    )

    val strokeWidthPx = 1.65.dp.toPx()
    val minX = indexToX(startIndex.coerceAtLeast(0))
    val maxX = indexToX(endIndex.coerceAtLeast(startIndex))
    val revealLeft = minOf(minX, maxX) - 4.dp.toPx()
    val revealSpan = abs(maxX - minX) + 8.dp.toPx()
    val revealRight = if (progress >= 0.995f) chartRightPx else (revealLeft + revealSpan * progress)

    clipRect(
        left = chartLeftPx,
        top = rsiTopY,
        right = revealRight.coerceIn(chartLeftPx, chartRightPx),
        bottom = rsiBottomY
    ) {
        rsiData.lines.forEach { series ->
            val values = series.values
            if (values.isEmpty()) return@forEach
            val lineColor = ChartIndicatorPalette.seriesColor(series, isDark)
                .copy(alpha = 0.96f * clampedAlpha)
            val safeStart = startIndex.coerceIn(0, values.lastIndex)
            val safeEnd = endIndex.coerceIn(safeStart, values.lastIndex)
            var i = safeStart

            while (i <= safeEnd) {
                val vStart = values[i]
                if (vStart == null || !vStart.isFinite()) {
                    i++
                    continue
                }
                val runStart = i
                while (i <= safeEnd) {
                    val v = values[i]
                    if (v == null || !v.isFinite()) break
                    i++
                }
                val runEnd = i - 1
                if (runEnd > runStart) {
                    val points = ArrayList<Offset>(runEnd - runStart + 1)
                    for (ptIdx in runStart..runEnd) {
                        val targetY = rsiValueToY(values[ptIdx]!!)
                        val animatedY = y50 + (targetY - y50) * progress
                        points.add(
                            Offset(
                                x = indexToX(ptIdx),
                                y = animatedY
                            )
                        )
                    }
                    val path = buildSmoothMonotonePath(points)
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(
                            width = strokeWidthPx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }

    // Right Y-axis ruler values for RSI (70, 50, 30)
    if (textMeasurer != null) {
        val resolvedLabelColor = if (axisLabelColor != Color.Unspecified) {
            axisLabelColor.copy(alpha = (axisLabelColor.alpha * clampedAlpha).coerceIn(0f, 1f))
        } else {
            (if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)).copy(alpha = clampedAlpha)
        }
        val rulerTextStyle = TextStyle(
            color = resolvedLabelColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = MoneyFontFamily,
            fontFeatureSettings = "tnum"
        )
        val label70 = rsiData.overboughtLevel.toInt().toString()
        val label50 = "50"
        val label30 = rsiData.oversoldLevel.toInt().toString()

        val layout70 = textMeasurer.measure(text = label70, style = rulerTextStyle)
        val layout50 = textMeasurer.measure(text = label50, style = rulerTextStyle)
        val layout30 = textMeasurer.measure(text = label30, style = rulerTextStyle)
        val maxRulerLabelWidth = maxOf(
            layout70.size.width,
            layout50.size.width,
            layout30.size.width
        ).toFloat()
        val endInset = if (yLabelEndInsetPx > 0f) yLabelEndInsetPx else 8.dp.toPx()

        if (backdropColor != Color.Transparent && backdropColor != Color.Unspecified) {
            val backdropWidth = maxRulerLabelWidth + endInset + 12.dp.toPx()
            val backdropStart = (chartRightPx - backdropWidth).coerceAtLeast(chartLeftPx)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        backdropColor.copy(alpha = 0.62f * clampedAlpha),
                        backdropColor.copy(alpha = 0.88f * clampedAlpha)
                    ),
                    startX = backdropStart,
                    endX = chartRightPx
                ),
                topLeft = Offset(backdropStart, rsiTopY),
                size = Size((chartRightPx - backdropStart).coerceAtLeast(0f), rsiHeight)
            )
        }

        val showMid50 = (y50 - y70) >= (layout70.size.height * 0.92f) &&
            (y30 - y50) >= (layout30.size.height * 0.92f)
        val rulerEntries = buildList {
            add(y70 to layout70)
            if (showMid50) {
                add(y50 to layout50)
            }
            add(y30 to layout30)
        }

        rulerEntries.forEach { (yPos, layout) ->
            val labelX = (chartRightPx - layout.size.width - endInset).coerceAtLeast(chartLeftPx)
            val labelY = (yPos - layout.size.height / 2f).coerceIn(
                rsiTopY,
                (rsiBottomY - layout.size.height).coerceAtLeast(rsiTopY)
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(labelX, labelY)
            )
        }
    }
}

@Composable
fun ChartIndicatorControlRow(
    activeIndicator: ChartOverlayIndicator,
    config: ChartIndicatorConfig,
    onToggleIndicator: (ChartOverlayIndicator) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    isVwapEnabled: Boolean = false,
    isKeltnerEnabled: Boolean = false,
    isFibonacciEnabled: Boolean = false,
    isVolumeEnabled: Boolean = false,
    isRsiEnabled: Boolean = false,
    isWallsEnabled: Boolean = false,
    isWallsAvailable: Boolean = false
) {
    val activePeriodSummary = remember(
        activeIndicator,
        isVwapEnabled,
        isKeltnerEnabled,
        isFibonacciEnabled,
        isVolumeEnabled,
        isRsiEnabled,
        isWallsEnabled,
        config
    ) {
        val overlayPart = when (activeIndicator) {
            ChartOverlayIndicator.NONE,
            ChartOverlayIndicator.VWAP,
            ChartOverlayIndicator.KELTNER,
            ChartOverlayIndicator.FIBONACCI,
            ChartOverlayIndicator.VOL,
            ChartOverlayIndicator.RSI,
            ChartOverlayIndicator.WALLS -> null
            ChartOverlayIndicator.MA -> {
                val specs = config.maLines.ifEmpty {
                    ChartIndicatorConfig.defaultMaLines(config.maShortPeriod, config.maLongPeriod)
                }
                specs.joinToString("/") { it.period.toString() }
            }
            ChartOverlayIndicator.EMA -> {
                val specs = config.emaLines.ifEmpty {
                    ChartIndicatorConfig.defaultEmaLines(config.emaShortPeriod, config.emaLongPeriod)
                }
                specs.joinToString("/") { it.period.toString() }
            }
            ChartOverlayIndicator.BOLL -> {
                val stdText = formatStdDevCompact(config.bollStdDevMultiplier)
                "${config.bollPeriod}, ${stdText}σ"
            }
        }
        val vwapPart = if (isVwapEnabled || activeIndicator == ChartOverlayIndicator.VWAP) {
            if (config.vwapShowBands) {
                "${config.vwapDays}d, ±${formatStdDevCompact(config.vwapStdDevMultiplier)}σ"
            } else {
                "${config.vwapDays}d"
            }
        } else {
            null
        }
        val kcPart = if (isKeltnerEnabled || activeIndicator == ChartOverlayIndicator.KELTNER) {
            "${config.keltnerEmaPeriod}, ${formatStdDevCompact(config.keltnerMultiplier)}×"
        } else {
            null
        }
        val fibPart = if (isFibonacciEnabled || activeIndicator == ChartOverlayIndicator.FIBONACCI) {
            if (config.fibAutoRange) "FIB" else "FIB(${config.fibLookbackCandles})"
        } else {
            null
        }
        val volPart = if (isVolumeEnabled || activeIndicator == ChartOverlayIndicator.VOL) {
            val specs = config.volMaLines.ifEmpty { ChartIndicatorConfig.defaultVolMaLines() }
            specs.joinToString("/") { it.period.toString() }
        } else {
            null
        }
        val rsiPart = if (isRsiEnabled || activeIndicator == ChartOverlayIndicator.RSI) {
            val specs = config.rsiLines.ifEmpty { ChartIndicatorConfig.defaultRsiLines() }
            specs.joinToString("/") { it.period.toString() }
        } else {
            null
        }
        val wallsPart = if (isWallsEnabled || activeIndicator == ChartOverlayIndicator.WALLS) {
            val zones = config.wallZonePercents.ifEmpty { ChartIndicatorConfig.DEFAULT_WALL_PERCENTS }
            "${zones.joinToString("/") { formatStdDevCompact(it) }}%"
        } else {
            null
        }
        listOfNotNull(overlayPart, vwapPart, kcPart, fibPart, volPart, rsiPart, wallsPart)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" • ")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_ma),
                selected = activeIndicator == ChartOverlayIndicator.MA,
                onClick = { onToggleIndicator(ChartOverlayIndicator.MA) },
                modifier = Modifier.testTag("chart_indicator_ma")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_ema),
                selected = activeIndicator == ChartOverlayIndicator.EMA,
                onClick = { onToggleIndicator(ChartOverlayIndicator.EMA) },
                modifier = Modifier.testTag("chart_indicator_ema")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_boll),
                selected = activeIndicator == ChartOverlayIndicator.BOLL,
                onClick = { onToggleIndicator(ChartOverlayIndicator.BOLL) },
                modifier = Modifier.testTag("chart_indicator_boll")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_vwap),
                selected = isVwapEnabled || activeIndicator == ChartOverlayIndicator.VWAP,
                onClick = { onToggleIndicator(ChartOverlayIndicator.VWAP) },
                modifier = Modifier.testTag("chart_indicator_vwap")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_kc),
                selected = isKeltnerEnabled || activeIndicator == ChartOverlayIndicator.KELTNER,
                onClick = { onToggleIndicator(ChartOverlayIndicator.KELTNER) },
                modifier = Modifier.testTag("chart_indicator_kc")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_fib),
                selected = isFibonacciEnabled || activeIndicator == ChartOverlayIndicator.FIBONACCI,
                onClick = { onToggleIndicator(ChartOverlayIndicator.FIBONACCI) },
                modifier = Modifier.testTag("chart_indicator_fib")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_vol),
                selected = isVolumeEnabled || activeIndicator == ChartOverlayIndicator.VOL,
                onClick = { onToggleIndicator(ChartOverlayIndicator.VOL) },
                modifier = Modifier.testTag("chart_indicator_vol")
            )
            IndicatorToggleChip(
                label = stringResource(R.string.chart_indicator_rsi),
                selected = isRsiEnabled || activeIndicator == ChartOverlayIndicator.RSI,
                onClick = { onToggleIndicator(ChartOverlayIndicator.RSI) },
                modifier = Modifier.testTag("chart_indicator_rsi")
            )
            if (isWallsAvailable) {
                IndicatorToggleChip(
                    label = stringResource(R.string.chart_indicator_walls),
                    selected = isWallsEnabled || activeIndicator == ChartOverlayIndicator.WALLS,
                    onClick = { onToggleIndicator(ChartOverlayIndicator.WALLS) },
                    modifier = Modifier.testTag("chart_indicator_walls")
                )
            }
        }

        val settingsShape = RoundedCornerShape(6.dp)
        Row(
            modifier = Modifier
                .clip(settingsShape)
                .clickable(onClick = onOpenSettings)
                .testTag("chart_indicator_settings_button")
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = activePeriodSummary,
                transitionSpec = {
                    (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                        expandHorizontally(tween(200, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                shrinkHorizontally(tween(160, easing = FastOutSlowInEasing))
                        )
                },
                label = "activePeriodSummaryTransition"
            ) { summary ->
                if (summary != null) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.chart_indicator_settings_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun IndicatorToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.scrim
    val selectedTextColor = if (accent.luminance() > 0.4f) Color(0xFF052E16) else Color.White
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent else MaterialTheme.colorScheme.tertiary,
        animationSpec = tween(durationMillis = 160),
        label = "indicatorChipBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 160),
        label = "indicatorChipText"
    )
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun ChartIndicatorReadoutStrip(
    overlayData: ChartIndicatorOverlayData?,
    inspectedIndex: Int?,
    modifier: Modifier = Modifier,
    vwapData: ChartIndicatorOverlayData? = null,
    keltnerData: ChartIndicatorOverlayData? = null,
    fibonacciData: ChartFibonacciOverlayData? = null,
    volumeData: ChartVolumeOverlayData? = null,
    rsiData: ChartRsiOverlayData? = null,
    wallsData: ChartLiquidityWallsOverlay? = null,
    fxRate: Double = 1.0,
    priceLocale: Locale = Locale.US,
    vsCurrency: String = "usd"
) {
    val isDark = LocalIsDarkTheme.current
    val unavailableLabel = stringResource(R.string.chart_indicator_unavailable_value)
    val upVolColor = if (isDark) Color(0xFF4BFF7A) else Color(0xFF00C853)
    val downVolColor = if (isDark) Color(0xFFFF5A52) else Color(0xFFE04838)

    var lastOverlayData by remember { mutableStateOf(overlayData) }
    if (overlayData != null) lastOverlayData = overlayData
    var lastVwapData by remember { mutableStateOf(vwapData) }
    if (vwapData != null) lastVwapData = vwapData
    var lastKeltnerData by remember { mutableStateOf(keltnerData) }
    if (keltnerData != null) lastKeltnerData = keltnerData
    var lastFibonacciData by remember { mutableStateOf(fibonacciData) }
    if (fibonacciData != null) lastFibonacciData = fibonacciData
    var lastVolumeData by remember { mutableStateOf(volumeData) }
    if (volumeData != null) lastVolumeData = volumeData
    var lastRsiData by remember { mutableStateOf(rsiData) }
    if (rsiData != null) lastRsiData = rsiData
    var lastWallsData by remember { mutableStateOf(wallsData) }
    if (wallsData != null) lastWallsData = wallsData

    AnimatedVisibility(
        visible = overlayData != null ||
            vwapData != null ||
            keltnerData != null ||
            fibonacciData != null ||
            volumeData != null ||
            rsiData != null ||
            wallsData != null,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            expandVertically(tween(240, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
            shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .testTag("chart_indicator_readout_strip"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = overlayData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeOverlay = overlayData ?: lastOverlayData
                AnimatedContent(
                    targetState = activeOverlay,
                    contentKey = { it?.indicator },
                    transitionSpec = {
                        fadeIn(tween(200, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(140, easing = FastOutSlowInEasing)))
                    },
                    label = "overlayReadoutTransition"
                ) { currentOverlay ->
                    OverlaySeriesReadoutGroup(
                        overlay = currentOverlay,
                        inspectedIndex = inspectedIndex,
                        isDark = isDark,
                        unavailableLabel = unavailableLabel,
                        fxRate = fxRate,
                        priceLocale = priceLocale
                    )
                }
            }

            AnimatedVisibility(
                visible = vwapData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeVwap = vwapData ?: lastVwapData
                OverlaySeriesReadoutGroup(
                    overlay = activeVwap,
                    inspectedIndex = inspectedIndex,
                    isDark = isDark,
                    unavailableLabel = unavailableLabel,
                    fxRate = fxRate,
                    priceLocale = priceLocale
                )
            }

            AnimatedVisibility(
                visible = keltnerData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeKeltner = keltnerData ?: lastKeltnerData
                OverlaySeriesReadoutGroup(
                    overlay = activeKeltner,
                    inspectedIndex = inspectedIndex,
                    isDark = isDark,
                    unavailableLabel = unavailableLabel,
                    fxRate = fxRate,
                    priceLocale = priceLocale
                )
            }

            AnimatedVisibility(
                visible = fibonacciData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeFib = fibonacciData ?: lastFibonacciData
                if (activeFib != null) {
                    FibonacciReadoutGroup(
                        fib = activeFib,
                        isDark = isDark,
                        fxRate = fxRate,
                        priceLocale = priceLocale
                    )
                }
            }

            AnimatedVisibility(
                visible = volumeData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeVolume = volumeData ?: lastVolumeData
                if (activeVolume != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val volValue = activeVolume.volumeAtOrLatest(inspectedIndex)
                        val isUp = activeVolume.isUpAtOrLatest(inspectedIndex)
                        val volColor = if (isUp) upVolColor else downVolColor
                        val formattedVol = remember(volValue, unavailableLabel) {
                            volValue?.takeIf { it.isFinite() && it > 0.0 }?.formatReadoutVolume()
                                ?: unavailableLabel
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(volColor)
                            )
                            Text(
                                text = "${stringResource(R.string.chart_indicator_vol)}:",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = volColor,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = formattedVol,
                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        activeVolume.maLines.forEach { series ->
                            val dotColor = ChartIndicatorPalette.seriesColor(series, isDark)
                            val maVal = series.valueAtOrLatest(inspectedIndex)
                            val formattedMa = remember(maVal, unavailableLabel) {
                                maVal?.takeIf { it.isFinite() && it > 0.0 }?.formatReadoutVolume()
                                    ?: unavailableLabel
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = "${series.label}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dotColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formattedMa,
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = rsiData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeRsi = rsiData ?: lastRsiData
                if (activeRsi != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        activeRsi.lines.forEach { series ->
                            val dotColor = ChartIndicatorPalette.seriesColor(series, isDark)
                            val rsiVal = series.valueAtOrLatest(inspectedIndex)
                            val formattedRsi = remember(rsiVal, unavailableLabel) {
                                rsiVal?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.1f", it) }
                                    ?: unavailableLabel
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = "${series.label}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dotColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formattedRsi,
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = wallsData != null,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    shrinkHorizontally(tween(170, easing = FastOutSlowInEasing))
            ) {
                val activeWalls = wallsData ?: lastWallsData
                if (activeWalls != null) {
                    WallsReadoutGroup(
                        walls = activeWalls,
                        bidColor = upVolColor,
                        askColor = downVolColor,
                        fxRate = fxRate,
                        priceLocale = priceLocale,
                        vsCurrency = vsCurrency
                    )
                }
            }
        }
    }
}

@Composable
private fun FibonacciReadoutGroup(
    fib: ChartFibonacciOverlayData,
    isDark: Boolean,
    fxRate: Double,
    priceLocale: Locale
) {
    val baseColor = ChartIndicatorPalette.resolveColorHex(fib.baseColorHex, isDark)
    val fibLabel = stringResource(R.string.chart_indicator_fib)
    val trendArrow = stringResource(
        if (fib.isUptrend) R.string.chart_indicator_fib_uptrend_tag
        else R.string.chart_indicator_fib_downtrend_tag
    )
    val keyLevels = remember(fib.levels) {
        val preferred = fib.levels.filter { it.ratio in listOf(0.382, 0.5, 0.618) }
        if (preferred.isNotEmpty()) preferred else fib.levels.take(3)
    }

    Row(
        modifier = Modifier.testTag("chart_indicator_fib_readout"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(baseColor)
            )
            Text(
                text = "$fibLabel $trendArrow",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = baseColor,
                maxLines = 1,
                softWrap = false
            )
        }
        keyLevels.forEach { level ->
            val pctText = String.format(Locale.US, "%.1f%%", level.ratio * 100.0)
            val priceText = (level.price * fxRate).formatLivePrice(priceLocale)
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$pctText:",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (level.isGoldenZone) baseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = priceText,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun WallsReadoutGroup(
    walls: ChartLiquidityWallsOverlay,
    bidColor: Color,
    askColor: Color,
    fxRate: Double,
    priceLocale: Locale,
    vsCurrency: String
) {
    val label = stringResource(R.string.chart_indicator_walls_readout_label)
    Row(
        modifier = Modifier.testTag("chart_indicator_walls_readout"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )

        if (walls.isLoading) {
            Text(
                text = stringResource(R.string.chart_indicator_walls_connecting),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        } else if (!walls.hasWalls) {
            Text(
                text = stringResource(R.string.chart_indicator_walls_empty),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        } else {
            walls.strongestBid?.let { bid ->
                val distSuffix = bid.distanceFormatted.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                val priceFormatted = (bid.price * fxRate).formatLivePrice(priceLocale)
                val notionalFormatted = WhaleFlowCalculator.formatCompactCurrency(
                    amount = bid.notionalUsd,
                    usdToLocalRate = fxRate,
                    vsCurrency = vsCurrency
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "▲",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = bidColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "$priceFormatted ($notionalFormatted$distSuffix)",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            walls.strongestAsk?.let { ask ->
                val distSuffix = ask.distanceFormatted.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                val priceFormatted = (ask.price * fxRate).formatLivePrice(priceLocale)
                val notionalFormatted = WhaleFlowCalculator.formatCompactCurrency(
                    amount = ask.notionalUsd,
                    usdToLocalRate = fxRate,
                    vsCurrency = vsCurrency
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "▼",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = askColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "$priceFormatted ($notionalFormatted$distSuffix)",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlaySeriesReadoutGroup(
    overlay: ChartIndicatorOverlayData?,
    inspectedIndex: Int?,
    isDark: Boolean,
    unavailableLabel: String,
    fxRate: Double,
    priceLocale: Locale
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        overlay?.lines?.forEach { series ->
            val dotColor = ChartIndicatorPalette.seriesColor(series, isDark)
            val value = series.valueAtOrLatest(inspectedIndex)
            val formattedValue = remember(value, unavailableLabel, fxRate, priceLocale) {
                value?.takeIf { it.isFinite() }?.let { (it * fxRate).formatLivePrice(priceLocale) }
                    ?: unavailableLabel
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = "${series.label}:",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = dotColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = formattedValue,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun Double.formatReadoutVolume(): String {
    if (!isFinite() || this <= 0.0) return "0"
    return if (this < 1.0) formatCryptoQuantity() else formatShortNumber()
}

private data class EditableIndicatorLine(
    val periodText: String,
    val colorHex: Long
)

@Composable
private fun indicatorColorLabel(colorHex: Long): String {
    return when (colorHex) {
        ChartIndicatorConfig.COLOR_AMBER -> stringResource(R.string.chart_indicator_color_amber)
        ChartIndicatorConfig.COLOR_PURPLE -> stringResource(R.string.chart_indicator_color_purple)
        ChartIndicatorConfig.COLOR_SKY -> stringResource(R.string.chart_indicator_color_sky)
        ChartIndicatorConfig.COLOR_ROSE -> stringResource(R.string.chart_indicator_color_rose)
        ChartIndicatorConfig.COLOR_EMERALD -> stringResource(R.string.chart_indicator_color_emerald)
        ChartIndicatorConfig.COLOR_ORANGE -> stringResource(R.string.chart_indicator_color_orange)
        ChartIndicatorConfig.COLOR_INDIGO -> stringResource(R.string.chart_indicator_color_indigo)
        ChartIndicatorConfig.COLOR_TEAL -> stringResource(R.string.chart_indicator_color_teal)
        else -> stringResource(R.string.chart_indicator_color_amber)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChartIndicatorSettingsSheet(
    config: ChartIndicatorConfig,
    onApply: (ChartIndicatorConfig) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit,
    activeIndicator: ChartOverlayIndicator = ChartOverlayIndicator.NONE,
    isVwapEnabled: Boolean = false,
    isKeltnerEnabled: Boolean = false,
    isFibonacciEnabled: Boolean = false,
    isVolumeEnabled: Boolean = false,
    isRsiEnabled: Boolean = false,
    isWallsEnabled: Boolean = false,
    isWallsAvailable: Boolean = true,
    onToggleIndicator: (ChartOverlayIndicator) -> Unit = {},
    profiles: List<ChartIndicatorProfileUiModel> = emptyList(),
    activeProfileId: Long? = null,
    isActiveProfileModified: Boolean = false,
    onSelectProfile: (Long) -> Unit = {},
    onSaveProfile: (name: String, configOverride: ChartIndicatorConfig?) -> Unit = { _, _ -> },
    onUpdateActiveProfile: (profileId: Long, configOverride: ChartIndicatorConfig?) -> Unit = { _, _ -> },
    onDeleteProfile: (Long) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIndicator by remember { mutableStateOf<ChartOverlayIndicator?>(null) }
    var showSaveProfileDialog by remember { mutableStateOf(false) }
    var dismissAfterSaveProfile by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedIndicator != null) {
        selectedIndicator = null
    }

    val maDraftLines = remember(config) {
        val initial = config.maLines.ifEmpty {
            ChartIndicatorConfig.defaultMaLines(config.maShortPeriod, config.maLongPeriod)
        }
        mutableStateListOf<EditableIndicatorLine>().apply {
            addAll(initial.map { EditableIndicatorLine(it.period.toString(), it.colorHex) })
        }
    }

    val emaDraftLines = remember(config) {
        val initial = config.emaLines.ifEmpty {
            ChartIndicatorConfig.defaultEmaLines(config.emaShortPeriod, config.emaLongPeriod)
        }
        mutableStateListOf<EditableIndicatorLine>().apply {
            addAll(initial.map { EditableIndicatorLine(it.period.toString(), it.colorHex) })
        }
    }

    val volDraftLines = remember(config) {
        val initial = config.volMaLines.ifEmpty {
            ChartIndicatorConfig.defaultVolMaLines()
        }
        mutableStateListOf<EditableIndicatorLine>().apply {
            addAll(initial.map { EditableIndicatorLine(it.period.toString(), it.colorHex) })
        }
    }

    val rsiDraftLines = remember(config) {
        val initial = config.rsiLines.ifEmpty {
            ChartIndicatorConfig.defaultRsiLines()
        }
        mutableStateListOf<EditableIndicatorLine>().apply {
            addAll(initial.map { EditableIndicatorLine(it.period.toString(), it.colorHex) })
        }
    }

    var bollPeriodText by remember(config) { mutableStateOf(config.bollPeriod.toString()) }
    var bollStdDevText by remember(config) {
        mutableStateOf(formatStdDevCompact(config.bollStdDevMultiplier))
    }
    var bollUpperColorHex by remember(config) { mutableLongStateOf(config.bollUpperColorHex) }
    var bollMiddleColorHex by remember(config) { mutableLongStateOf(config.bollMiddleColorHex) }
    var bollLowerColorHex by remember(config) { mutableLongStateOf(config.bollLowerColorHex) }

    var vwapDaysText by remember(config) { mutableStateOf(config.vwapDays.toString()) }
    var vwapLineColorHex by remember(config) { mutableLongStateOf(config.vwapLineColorHex) }
    var vwapShowBands by remember(config) { mutableStateOf(config.vwapShowBands) }
    var vwapStdDevText by remember(config) {
        mutableStateOf(formatStdDevCompact(config.vwapStdDevMultiplier))
    }
    var vwapBandColorHex by remember(config) { mutableLongStateOf(config.vwapBandColorHex) }

    var keltnerEmaPeriodText by remember(config) { mutableStateOf(config.keltnerEmaPeriod.toString()) }
    var keltnerAtrPeriodText by remember(config) { mutableStateOf(config.keltnerAtrPeriod.toString()) }
    var keltnerMultiplierText by remember(config) {
        mutableStateOf(formatStdDevCompact(config.keltnerMultiplier))
    }
    var keltnerShowFill by remember(config) { mutableStateOf(config.keltnerShowFill) }
    var keltnerUpperColorHex by remember(config) { mutableLongStateOf(config.keltnerUpperColorHex) }
    var keltnerMiddleColorHex by remember(config) { mutableLongStateOf(config.keltnerMiddleColorHex) }
    var keltnerLowerColorHex by remember(config) { mutableLongStateOf(config.keltnerLowerColorHex) }

    var fibAutoRange by remember(config) { mutableStateOf(config.fibAutoRange) }
    var fibLookbackText by remember(config) { mutableStateOf(config.fibLookbackCandles.toString()) }
    var fibShowGoldenZone by remember(config) { mutableStateOf(config.fibShowGoldenZone) }
    var fibShowLabels by remember(config) { mutableStateOf(config.fibShowLabels) }
    var fibShowGuideLine by remember(config) { mutableStateOf(config.fibShowGuideLine) }
    var fibColorHex by remember(config) { mutableLongStateOf(config.fibColorHex) }
    val fibSelectedLevels = remember(config) {
        mutableStateListOf<Double>().apply {
            addAll(config.fibLevels.ifEmpty { ChartIndicatorConfig.DEFAULT_FIB_LEVELS })
        }
    }

    val wallDraftPercents = remember(config) {
        val initial = config.wallZonePercents.ifEmpty {
            ChartIndicatorConfig.DEFAULT_WALL_PERCENTS
        }
        mutableStateListOf<String>().apply {
            addAll(initial.map { formatStdDevCompact(it) })
        }
    }

    val rangeErrorText = stringResource(R.string.chart_indicator_period_range_error)
    val duplicateErrorText = stringResource(R.string.chart_indicator_duplicate_period_error)

    val parsedMaPeriods = maDraftLines.map { it.periodText.trim().toIntOrNull() }
    val maLineErrors = parsedMaPeriods.mapIndexed { index, period ->
        when {
            period == null || period !in ChartIndicatorConfig.MIN_SHORT_PERIOD..ChartIndicatorConfig.MAX_LONG_PERIOD ->
                rangeErrorText
            parsedMaPeriods.take(index).any { it == period } ->
                duplicateErrorText
            else -> null
        }
    }

    val parsedEmaPeriods = emaDraftLines.map { it.periodText.trim().toIntOrNull() }
    val emaLineErrors = parsedEmaPeriods.mapIndexed { index, period ->
        when {
            period == null || period !in ChartIndicatorConfig.MIN_SHORT_PERIOD..ChartIndicatorConfig.MAX_LONG_PERIOD ->
                rangeErrorText
            parsedEmaPeriods.take(index).any { it == period } ->
                duplicateErrorText
            else -> null
        }
    }

    val parsedVolPeriods = volDraftLines.map { it.periodText.trim().toIntOrNull() }
    val volLineErrors = parsedVolPeriods.mapIndexed { index, period ->
        when {
            period == null || period !in ChartIndicatorConfig.MIN_SHORT_PERIOD..ChartIndicatorConfig.MAX_LONG_PERIOD ->
                rangeErrorText
            parsedVolPeriods.take(index).any { it == period } ->
                duplicateErrorText
            else -> null
        }
    }

    val parsedRsiPeriods = rsiDraftLines.map { it.periodText.trim().toIntOrNull() }
    val rsiLineErrors = parsedRsiPeriods.mapIndexed { index, period ->
        when {
            period == null || period !in ChartIndicatorConfig.MIN_SHORT_PERIOD..ChartIndicatorConfig.MAX_LONG_PERIOD ->
                rangeErrorText
            parsedRsiPeriods.take(index).any { it == period } ->
                duplicateErrorText
            else -> null
        }
    }

    val parsedBollPeriod = bollPeriodText.trim().toIntOrNull()
    val parsedBollStdDev = bollStdDevText.trim().replace(',', '.').toDoubleOrNull()
    val parsedVwapDays = vwapDaysText.trim().toIntOrNull()
    val parsedVwapStdDev = vwapStdDevText.trim().replace(',', '.').toDoubleOrNull()
    val parsedKeltnerEma = keltnerEmaPeriodText.trim().toIntOrNull()
    val parsedKeltnerAtr = keltnerAtrPeriodText.trim().toIntOrNull()
    val parsedKeltnerMultiplier = keltnerMultiplierText.trim().replace(',', '.').toDoubleOrNull()
    val parsedFibLookback = fibLookbackText.trim().toIntOrNull()
    val parsedWallPercents = wallDraftPercents.map { it.trim().replace(',', '.').toDoubleOrNull() }

    val bollPeriodError = when {
        parsedBollPeriod == null || parsedBollPeriod !in ChartIndicatorConfig.MIN_BOLL_PERIOD..ChartIndicatorConfig.MAX_BOLL_PERIOD ->
            stringResource(R.string.chart_indicator_error_boll_period)
        else -> null
    }
    val bollStdDevError = when {
        parsedBollStdDev == null || !parsedBollStdDev.isFinite() ||
            parsedBollStdDev !in ChartIndicatorConfig.MIN_BOLL_STD_DEV..ChartIndicatorConfig.MAX_BOLL_STD_DEV ->
            stringResource(R.string.chart_indicator_error_boll_stddev)
        else -> null
    }
    val vwapDaysError = when {
        parsedVwapDays == null || parsedVwapDays !in ChartIndicatorConfig.MIN_VWAP_DAYS..ChartIndicatorConfig.MAX_VWAP_DAYS ->
            stringResource(R.string.chart_indicator_vwap_error_days)
        else -> null
    }
    val vwapStdDevError = when {
        !vwapShowBands -> null
        parsedVwapStdDev == null || !parsedVwapStdDev.isFinite() ||
            parsedVwapStdDev !in ChartIndicatorConfig.MIN_VWAP_STD_DEV..ChartIndicatorConfig.MAX_VWAP_STD_DEV ->
            stringResource(R.string.chart_indicator_error_boll_stddev)
        else -> null
    }
    val keltnerEmaError = when {
        parsedKeltnerEma == null || parsedKeltnerEma !in ChartIndicatorConfig.MIN_KELTNER_EMA_PERIOD..ChartIndicatorConfig.MAX_KELTNER_EMA_PERIOD ->
            stringResource(R.string.chart_indicator_kc_error_ema)
        else -> null
    }
    val keltnerAtrError = when {
        parsedKeltnerAtr == null || parsedKeltnerAtr !in ChartIndicatorConfig.MIN_KELTNER_ATR_PERIOD..ChartIndicatorConfig.MAX_KELTNER_ATR_PERIOD ->
            stringResource(R.string.chart_indicator_kc_error_atr)
        else -> null
    }
    val keltnerMultiplierError = when {
        parsedKeltnerMultiplier == null || !parsedKeltnerMultiplier.isFinite() ||
            parsedKeltnerMultiplier !in ChartIndicatorConfig.MIN_KELTNER_MULTIPLIER..ChartIndicatorConfig.MAX_KELTNER_MULTIPLIER ->
            stringResource(R.string.chart_indicator_kc_error_multiplier)
        else -> null
    }
    val fibLookbackError = when {
        fibAutoRange -> null
        parsedFibLookback == null || parsedFibLookback !in ChartIndicatorConfig.MIN_FIB_LOOKBACK..ChartIndicatorConfig.MAX_FIB_LOOKBACK ->
            stringResource(R.string.chart_indicator_fib_error_lookback)
        else -> null
    }
    val fibLevelsError = if (fibSelectedLevels.isEmpty()) {
        stringResource(R.string.chart_indicator_fib_error_levels)
    } else {
        null
    }
    val wallRangeErrorText = stringResource(R.string.chart_indicator_walls_error_range)
    val wallDuplicateErrorText = stringResource(R.string.chart_indicator_walls_error_duplicate)
    val wallZoneErrors = parsedWallPercents.mapIndexed { index, pct ->
        when {
            pct == null || !pct.isFinite() ||
                pct !in ChartIndicatorConfig.MIN_WALL_PERCENT..ChartIndicatorConfig.MAX_WALL_PERCENT ->
                wallRangeErrorText
            parsedWallPercents.take(index).any { prev -> prev != null && abs(prev - pct) < 0.0001 } ->
                wallDuplicateErrorText
            else -> null
        }
    }

    val resolvedVwapStdDev = if (vwapShowBands) {
        parsedVwapStdDev
    } else {
        parsedVwapStdDev?.takeIf {
            it.isFinite() && it in ChartIndicatorConfig.MIN_VWAP_STD_DEV..ChartIndicatorConfig.MAX_VWAP_STD_DEV
        } ?: config.vwapStdDevMultiplier
    }
    val resolvedFibLookback = if (!fibAutoRange) {
        parsedFibLookback
    } else {
        parsedFibLookback?.takeIf {
            it in ChartIndicatorConfig.MIN_FIB_LOOKBACK..ChartIndicatorConfig.MAX_FIB_LOOKBACK
        } ?: config.fibLookbackCandles
    }

    val draftConfig = if (
        maLineErrors.all { it == null } &&
        emaLineErrors.all { it == null } &&
        volLineErrors.all { it == null } &&
        rsiLineErrors.all { it == null } &&
        bollPeriodError == null &&
        bollStdDevError == null &&
        vwapDaysError == null &&
        vwapStdDevError == null &&
        keltnerEmaError == null &&
        keltnerAtrError == null &&
        keltnerMultiplierError == null &&
        fibLookbackError == null &&
        fibLevelsError == null &&
        wallZoneErrors.all { it == null } &&
        parsedBollPeriod != null &&
        parsedBollStdDev != null &&
        parsedVwapDays != null &&
        resolvedVwapStdDev != null &&
        parsedKeltnerEma != null &&
        parsedKeltnerAtr != null &&
        parsedKeltnerMultiplier != null &&
        resolvedFibLookback != null &&
        maDraftLines.isNotEmpty() &&
        emaDraftLines.isNotEmpty() &&
        volDraftLines.isNotEmpty() &&
        rsiDraftLines.isNotEmpty() &&
        wallDraftPercents.size in 1..ChartIndicatorConfig.MAX_WALL_ZONES
    ) {
        val maSpecs = maDraftLines.mapIndexedNotNull { idx, item ->
            val p = parsedMaPeriods[idx] ?: return@mapIndexedNotNull null
            IndicatorLineSpec(period = p, colorHex = item.colorHex)
        }
        val emaSpecs = emaDraftLines.mapIndexedNotNull { idx, item ->
            val p = parsedEmaPeriods[idx] ?: return@mapIndexedNotNull null
            IndicatorLineSpec(period = p, colorHex = item.colorHex)
        }
        val volSpecs = volDraftLines.mapIndexedNotNull { idx, item ->
            val p = parsedVolPeriods[idx] ?: return@mapIndexedNotNull null
            IndicatorLineSpec(period = p, colorHex = item.colorHex)
        }
        val rsiSpecs = rsiDraftLines.mapIndexedNotNull { idx, item ->
            val p = parsedRsiPeriods[idx] ?: return@mapIndexedNotNull null
            IndicatorLineSpec(period = p, colorHex = item.colorHex)
        }
        val wallSpecs = parsedWallPercents.filterNotNull().sorted()
        ChartIndicatorConfig.fromCustomLines(
            maLines = maSpecs,
            emaLines = emaSpecs,
            bollPeriod = parsedBollPeriod,
            bollStdDevMultiplier = parsedBollStdDev,
            bollUpperColorHex = bollUpperColorHex,
            bollMiddleColorHex = bollMiddleColorHex,
            bollLowerColorHex = bollLowerColorHex,
            volMaLines = volSpecs,
            rsiLines = rsiSpecs,
            vwapDays = parsedVwapDays,
            vwapLineColorHex = vwapLineColorHex,
            vwapShowBands = vwapShowBands,
            vwapStdDevMultiplier = resolvedVwapStdDev,
            vwapBandColorHex = vwapBandColorHex,
            keltnerEmaPeriod = parsedKeltnerEma,
            keltnerAtrPeriod = parsedKeltnerAtr,
            keltnerMultiplier = parsedKeltnerMultiplier,
            keltnerShowFill = keltnerShowFill,
            keltnerUpperColorHex = keltnerUpperColorHex,
            keltnerMiddleColorHex = keltnerMiddleColorHex,
            keltnerLowerColorHex = keltnerLowerColorHex,
            fibAutoRange = fibAutoRange,
            fibLookbackCandles = resolvedFibLookback,
            fibShowGoldenZone = fibShowGoldenZone,
            fibShowLabels = fibShowLabels,
            fibShowGuideLine = fibShowGuideLine,
            fibLevels = fibSelectedLevels.sorted(),
            fibColorHex = fibColorHex,
            wallZonePercents = wallSpecs
        ).takeIf { it.isValid() }
    } else {
        null
    }

    val activeAccentTextColor = if (MaterialTheme.colorScheme.scrim.luminance() > 0.4f) {
        Color(0xFF052E16)
    } else {
        Color.White
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bodyScrollState = rememberScrollState()
    LaunchedEffect(selectedIndicator) {
        bodyScrollState.scrollTo(0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("chart_indicator_settings_sheet")
    ) {
        val currentStepIndicator = selectedIndicator

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pinned Header
            if (currentStepIndicator == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.chart_indicator_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = stringResource(R.string.chart_indicator_select_step_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val stepTitle = when (currentStepIndicator) {
                    ChartOverlayIndicator.MA -> stringResource(R.string.chart_indicator_section_ma)
                    ChartOverlayIndicator.EMA -> stringResource(R.string.chart_indicator_section_ema)
                    ChartOverlayIndicator.BOLL -> stringResource(R.string.chart_indicator_section_boll)
                    ChartOverlayIndicator.VWAP -> stringResource(R.string.chart_indicator_section_vwap)
                    ChartOverlayIndicator.KELTNER -> stringResource(R.string.chart_indicator_section_kc)
                    ChartOverlayIndicator.FIBONACCI -> stringResource(R.string.chart_indicator_section_fib)
                    ChartOverlayIndicator.VOL -> stringResource(R.string.chart_indicator_section_vol)
                    ChartOverlayIndicator.RSI -> stringResource(R.string.chart_indicator_section_rsi)
                    ChartOverlayIndicator.WALLS -> stringResource(R.string.chart_indicator_section_walls)
                    ChartOverlayIndicator.NONE -> stringResource(R.string.chart_indicator_settings_title)
                }

                val isCurrentStepEnabled = when (currentStepIndicator) {
                    ChartOverlayIndicator.MA -> activeIndicator == ChartOverlayIndicator.MA
                    ChartOverlayIndicator.EMA -> activeIndicator == ChartOverlayIndicator.EMA
                    ChartOverlayIndicator.BOLL -> activeIndicator == ChartOverlayIndicator.BOLL
                    ChartOverlayIndicator.VWAP -> isVwapEnabled
                    ChartOverlayIndicator.KELTNER -> isKeltnerEnabled
                    ChartOverlayIndicator.FIBONACCI -> isFibonacciEnabled
                    ChartOverlayIndicator.VOL -> isVolumeEnabled
                    ChartOverlayIndicator.RSI -> isRsiEnabled
                    ChartOverlayIndicator.WALLS -> isWallsEnabled
                    ChartOverlayIndicator.NONE -> false
                }
                val stepToggleCd = stringResource(R.string.chart_indicator_toggle_cd, stepTitle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { selectedIndicator = null },
                        modifier = Modifier.testTag("indicator_step_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.chart_indicator_step_back_cd),
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = stepTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentStepIndicator != ChartOverlayIndicator.NONE) {
                        Switch(
                            checked = isCurrentStepEnabled,
                            onCheckedChange = { onToggleIndicator(currentStepIndicator) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = activeAccentTextColor,
                                checkedTrackColor = MaterialTheme.colorScheme.scrim
                            ),
                            modifier = Modifier
                                .semantics { contentDescription = stepToggleCd }
                                .testTag("indicator_step_toggle_switch")
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Bounded Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(bodyScrollState)
            ) {
                if (currentStepIndicator == null) {
                    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }
                    val hasPendingDraftChanges = draftConfig != null && draftConfig != config
                    val effectiveProfileModified = isActiveProfileModified || hasPendingDraftChanges
                    // STEP 1: Saved Profiles + Indicator Selection & Activation List
                    Column(modifier = Modifier.fillMaxWidth()) {
                        IndicatorProfilesSection(
                            profiles = profiles,
                            activeProfileId = activeProfileId,
                            isActiveProfileModified = effectiveProfileModified,
                            onSelectProfile = onSelectProfile,
                            onOpenSaveDialog = {
                                dismissAfterSaveProfile = false
                                showSaveProfileDialog = true
                            },
                            onDeleteProfile = onDeleteProfile
                        )

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_ma),
                        title = stringResource(R.string.chart_indicator_section_ma),
                        summary = maDraftLines.joinToString(" / ") { it.periodText.ifBlank { "—" } },
                        colorHexes = maDraftLines.map { it.colorHex },
                        isEnabled = activeIndicator == ChartOverlayIndicator.MA,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.MA) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.MA },
                        testTag = "indicator_select_ma",
                        toggleTestTag = "indicator_toggle_ma"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_ema),
                        title = stringResource(R.string.chart_indicator_section_ema),
                        summary = emaDraftLines.joinToString(" / ") { it.periodText.ifBlank { "—" } },
                        colorHexes = emaDraftLines.map { it.colorHex },
                        isEnabled = activeIndicator == ChartOverlayIndicator.EMA,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.EMA) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.EMA },
                        testTag = "indicator_select_ema",
                        toggleTestTag = "indicator_toggle_ema"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_boll),
                        title = stringResource(R.string.chart_indicator_section_boll),
                        summary = "${bollPeriodText.ifBlank { "—" }}, ${bollStdDevText.ifBlank { "—" }}σ",
                        colorHexes = listOf(bollUpperColorHex, bollMiddleColorHex, bollLowerColorHex),
                        isEnabled = activeIndicator == ChartOverlayIndicator.BOLL,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.BOLL) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.BOLL },
                        testTag = "indicator_select_boll",
                        toggleTestTag = "indicator_toggle_boll"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    val vwapDaysLabel = "${vwapDaysText.ifBlank { "—" }}d"
                    val vwapSummary = if (vwapShowBands) {
                        "$vwapDaysLabel • ±${vwapStdDevText.ifBlank { "—" }}σ"
                    } else {
                        vwapDaysLabel
                    }
                    val vwapPreviewColors = if (vwapShowBands) {
                        listOf(vwapLineColorHex, vwapBandColorHex)
                    } else {
                        listOf(vwapLineColorHex)
                    }
                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_vwap),
                        title = stringResource(R.string.chart_indicator_section_vwap),
                        summary = vwapSummary,
                        colorHexes = vwapPreviewColors,
                        isEnabled = isVwapEnabled,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.VWAP) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.VWAP },
                        testTag = "indicator_select_vwap",
                        toggleTestTag = "indicator_toggle_vwap"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_kc),
                        title = stringResource(R.string.chart_indicator_section_kc),
                        summary = "${keltnerEmaPeriodText.ifBlank { "—" }}, ${keltnerAtrPeriodText.ifBlank { "—" }}, ${keltnerMultiplierText.ifBlank { "—" }}×",
                        colorHexes = listOf(keltnerUpperColorHex, keltnerMiddleColorHex, keltnerLowerColorHex),
                        isEnabled = isKeltnerEnabled,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.KELTNER) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.KELTNER },
                        testTag = "indicator_select_kc",
                        toggleTestTag = "indicator_toggle_kc"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    val fibSummary = if (fibAutoRange) {
                        "${fibSelectedLevels.size} lvls"
                    } else {
                        "${fibLookbackText.ifBlank { "—" }}c • ${fibSelectedLevels.size} lvls"
                    }
                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_fib),
                        title = stringResource(R.string.chart_indicator_section_fib),
                        summary = fibSummary,
                        colorHexes = listOf(fibColorHex),
                        isEnabled = isFibonacciEnabled,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.FIBONACCI) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.FIBONACCI },
                        testTag = "indicator_select_fib",
                        toggleTestTag = "indicator_toggle_fib"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_vol),
                        title = stringResource(R.string.chart_indicator_section_vol),
                        summary = volDraftLines.joinToString(" / ") { it.periodText.ifBlank { "—" } },
                        colorHexes = volDraftLines.map { it.colorHex },
                        isEnabled = isVolumeEnabled,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.VOL) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.VOL },
                        testTag = "indicator_select_vol",
                        toggleTestTag = "indicator_toggle_vol"
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    IndicatorSelectorRow(
                        code = stringResource(R.string.chart_indicator_rsi),
                        title = stringResource(R.string.chart_indicator_section_rsi),
                        summary = rsiDraftLines.joinToString(" / ") { it.periodText.ifBlank { "—" } },
                        colorHexes = rsiDraftLines.map { it.colorHex },
                        isEnabled = isRsiEnabled,
                        activeThumbColor = activeAccentTextColor,
                        onToggle = { onToggleIndicator(ChartOverlayIndicator.RSI) },
                        onClick = { selectedIndicator = ChartOverlayIndicator.RSI },
                        testTag = "indicator_select_rsi",
                        toggleTestTag = "indicator_toggle_rsi"
                    )

                    if (isWallsAvailable) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        val wallsSummary = wallDraftPercents.joinToString(" / ") {
                            "${it.ifBlank { "—" }}%"
                        }
                        IndicatorSelectorRow(
                            code = stringResource(R.string.chart_indicator_walls),
                            title = stringResource(R.string.chart_indicator_section_walls),
                            summary = wallsSummary,
                            colorHexes = listOf(
                                ChartIndicatorConfig.COLOR_EMERALD,
                                ChartIndicatorConfig.COLOR_ROSE
                            ),
                            isEnabled = isWallsEnabled,
                            activeThumbColor = activeAccentTextColor,
                            onToggle = { onToggleIndicator(ChartOverlayIndicator.WALLS) },
                            onClick = { selectedIndicator = ChartOverlayIndicator.WALLS },
                            testTag = "indicator_select_walls",
                            toggleTestTag = "indicator_toggle_walls"
                        )
                    }
                }
                } else {
                    // STEP 2: Configuration of the Selected Indicator (Flat, cardless, dropdown for colors)
                    when (currentStepIndicator) {
                    ChartOverlayIndicator.MA -> {
                        IndicatorFlatLineListSection(
                            sectionPrefixTag = "indicator_ma",
                            lines = maDraftLines,
                            errors = maLineErrors,
                            onAddLine = {
                                if (maDraftLines.size < ChartIndicatorConfig.MAX_INDICATOR_LINES) {
                                    val existingPeriods = maDraftLines.mapNotNull { it.periodText.toIntOrNull() }.toSet()
                                    val nextPeriod = ChartIndicatorConfig.SUGGESTED_EXTRA_PERIODS
                                        .firstOrNull { it !in existingPeriods }
                                        ?: ((existingPeriods.maxOrNull() ?: 25) + 25).coerceAtMost(ChartIndicatorConfig.MAX_LONG_PERIOD)
                                    val usedColors = maDraftLines.map { it.colorHex }.toSet()
                                    val nextColor = ChartIndicatorConfig.PRESET_COLOR_HEXES
                                        .firstOrNull { it !in usedColors }
                                        ?: ChartIndicatorConfig.PRESET_COLOR_HEXES[maDraftLines.size % ChartIndicatorConfig.PRESET_COLOR_HEXES.size]
                                    maDraftLines.add(EditableIndicatorLine(nextPeriod.toString(), nextColor))
                                }
                            },
                            onUpdatePeriod = { index, newText ->
                                maDraftLines[index] = maDraftLines[index].copy(
                                    periodText = newText.filter { it.isDigit() }.take(3)
                                )
                            },
                            onUpdateColor = { index, newColorHex ->
                                maDraftLines[index] = maDraftLines[index].copy(colorHex = newColorHex)
                            },
                            onRemoveLine = { index ->
                                if (maDraftLines.size > 1 && index in maDraftLines.indices) {
                                    maDraftLines.removeAt(index)
                                }
                            }
                        )
                    }

                    ChartOverlayIndicator.EMA -> {
                        IndicatorFlatLineListSection(
                            sectionPrefixTag = "indicator_ema",
                            lines = emaDraftLines,
                            errors = emaLineErrors,
                            onAddLine = {
                                if (emaDraftLines.size < ChartIndicatorConfig.MAX_INDICATOR_LINES) {
                                    val existingPeriods = emaDraftLines.mapNotNull { it.periodText.toIntOrNull() }.toSet()
                                    val nextPeriod = ChartIndicatorConfig.SUGGESTED_EXTRA_PERIODS
                                        .firstOrNull { it !in existingPeriods }
                                        ?: ((existingPeriods.maxOrNull() ?: 25) + 25).coerceAtMost(ChartIndicatorConfig.MAX_LONG_PERIOD)
                                    val usedColors = emaDraftLines.map { it.colorHex }.toSet()
                                    val nextColor = ChartIndicatorConfig.PRESET_COLOR_HEXES
                                        .firstOrNull { it !in usedColors }
                                        ?: ChartIndicatorConfig.PRESET_COLOR_HEXES[emaDraftLines.size % ChartIndicatorConfig.PRESET_COLOR_HEXES.size]
                                    emaDraftLines.add(EditableIndicatorLine(nextPeriod.toString(), nextColor))
                                }
                            },
                            onUpdatePeriod = { index, newText ->
                                emaDraftLines[index] = emaDraftLines[index].copy(
                                    periodText = newText.filter { it.isDigit() }.take(3)
                                )
                            },
                            onUpdateColor = { index, newColorHex ->
                                emaDraftLines[index] = emaDraftLines[index].copy(colorHex = newColorHex)
                            },
                            onRemoveLine = { index ->
                                if (emaDraftLines.size > 1 && index in emaDraftLines.indices) {
                                    emaDraftLines.removeAt(index)
                                }
                            }
                        )
                    }

                    ChartOverlayIndicator.BOLL -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IndicatorNumericField(
                                    value = bollPeriodText,
                                    onValueChange = { input ->
                                        bollPeriodText = input.filter { it.isDigit() }.take(3)
                                    },
                                    label = stringResource(R.string.chart_indicator_boll_period_label),
                                    errorMessage = bollPeriodError,
                                    dotColor = Color(bollMiddleColorHex),
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("indicator_boll_period_input")
                                )
                                IndicatorNumericField(
                                    value = bollStdDevText,
                                    onValueChange = { input ->
                                        val filtered = input.filter { it.isDigit() || it == '.' || it == ',' }
                                        val sepCount = filtered.count { it == '.' || it == ',' }
                                        if (sepCount <= 1 && filtered.length <= 4) {
                                            bollStdDevText = filtered
                                        }
                                    },
                                    label = stringResource(R.string.chart_indicator_boll_stddev_label),
                                    errorMessage = bollStdDevError,
                                    dotColor = Color(bollUpperColorHex),
                                    keyboardType = KeyboardType.Decimal,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("indicator_boll_stddev_input")
                                )
                            }

                            Text(
                                text = stringResource(R.string.chart_indicator_boll_colors_header),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface
                            )

                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_boll_upper_color),
                                selectedColorHex = bollUpperColorHex,
                                onSelectColor = { bollUpperColorHex = it },
                                tagPrefix = "indicator_boll_upper_color"
                            )
                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_boll_middle_color),
                                selectedColorHex = bollMiddleColorHex,
                                onSelectColor = { bollMiddleColorHex = it },
                                tagPrefix = "indicator_boll_middle_color"
                            )
                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_boll_lower_color),
                                selectedColorHex = bollLowerColorHex,
                                onSelectColor = { bollLowerColorHex = it },
                                tagPrefix = "indicator_boll_lower_color"
                            )
                        }
                    }

                    ChartOverlayIndicator.VOL -> {
                        IndicatorFlatLineListSection(
                            sectionPrefixTag = "indicator_vol",
                            lines = volDraftLines,
                            errors = volLineErrors,
                            headerTitle = stringResource(R.string.chart_indicator_vol_ma_header),
                            onAddLine = {
                                if (volDraftLines.size < ChartIndicatorConfig.MAX_INDICATOR_LINES) {
                                    val existingPeriods = volDraftLines.mapNotNull { it.periodText.toIntOrNull() }.toSet()
                                    val nextPeriod = ChartIndicatorConfig.SUGGESTED_VOL_PERIODS
                                        .firstOrNull { it !in existingPeriods }
                                        ?: ((existingPeriods.maxOrNull() ?: 10) + 10).coerceAtMost(ChartIndicatorConfig.MAX_LONG_PERIOD)
                                    val usedColors = volDraftLines.map { it.colorHex }.toSet()
                                    val nextColor = ChartIndicatorConfig.PRESET_COLOR_HEXES
                                        .firstOrNull { it !in usedColors }
                                        ?: ChartIndicatorConfig.PRESET_COLOR_HEXES[volDraftLines.size % ChartIndicatorConfig.PRESET_COLOR_HEXES.size]
                                    volDraftLines.add(EditableIndicatorLine(nextPeriod.toString(), nextColor))
                                }
                            },
                            onUpdatePeriod = { index, newText ->
                                volDraftLines[index] = volDraftLines[index].copy(
                                    periodText = newText.filter { it.isDigit() }.take(3)
                                )
                            },
                            onUpdateColor = { index, newColorHex ->
                                volDraftLines[index] = volDraftLines[index].copy(colorHex = newColorHex)
                            },
                            onRemoveLine = { index ->
                                if (volDraftLines.size > 1 && index in volDraftLines.indices) {
                                    volDraftLines.removeAt(index)
                                }
                            }
                        )
                    }

                    ChartOverlayIndicator.RSI -> {
                        IndicatorFlatLineListSection(
                            sectionPrefixTag = "indicator_rsi",
                            lines = rsiDraftLines,
                            errors = rsiLineErrors,
                            headerTitle = stringResource(
                                R.string.chart_indicator_rsi_header,
                                rsiDraftLines.size,
                                ChartIndicatorConfig.MAX_INDICATOR_LINES
                            ),
                            onAddLine = {
                                if (rsiDraftLines.size < ChartIndicatorConfig.MAX_INDICATOR_LINES) {
                                    val existingPeriods = rsiDraftLines.mapNotNull { it.periodText.toIntOrNull() }.toSet()
                                    val nextPeriod = ChartIndicatorConfig.SUGGESTED_RSI_PERIODS
                                        .firstOrNull { it !in existingPeriods }
                                        ?: ((existingPeriods.maxOrNull() ?: 14) + 10).coerceAtMost(ChartIndicatorConfig.MAX_LONG_PERIOD)
                                    val usedColors = rsiDraftLines.map { it.colorHex }.toSet()
                                    val nextColor = ChartIndicatorConfig.PRESET_COLOR_HEXES
                                        .firstOrNull { it !in usedColors }
                                        ?: ChartIndicatorConfig.PRESET_COLOR_HEXES[rsiDraftLines.size % ChartIndicatorConfig.PRESET_COLOR_HEXES.size]
                                    rsiDraftLines.add(EditableIndicatorLine(nextPeriod.toString(), nextColor))
                                }
                            },
                            onUpdatePeriod = { index, newText ->
                                rsiDraftLines[index] = rsiDraftLines[index].copy(
                                    periodText = newText.filter { it.isDigit() }.take(3)
                                )
                            },
                            onUpdateColor = { index, newColorHex ->
                                rsiDraftLines[index] = rsiDraftLines[index].copy(colorHex = newColorHex)
                            },
                            onRemoveLine = { index ->
                                if (rsiDraftLines.size > 1 && index in rsiDraftLines.indices) {
                                    rsiDraftLines.removeAt(index)
                                }
                            }
                        )
                    }

                    ChartOverlayIndicator.VWAP -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chart_indicator_vwap_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                IndicatorNumericField(
                                    value = vwapDaysText,
                                    onValueChange = { input ->
                                        vwapDaysText = input.filter { it.isDigit() }.take(3)
                                    },
                                    label = stringResource(R.string.chart_indicator_vwap_line_days_label),
                                    errorMessage = vwapDaysError,
                                    dotColor = Color(vwapLineColorHex),
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("indicator_vwap_days_input")
                                )

                                IndicatorColorDropdown(
                                    selectedColorHex = vwapLineColorHex,
                                    onSelectColor = { vwapLineColorHex = it },
                                    tagPrefix = "indicator_vwap_line_color",
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 8.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_vwap_bands_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = vwapShowBands,
                                    onCheckedChange = { vwapShowBands = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_vwap_bands_switch")
                                )
                            }

                            AnimatedVisibility(visible = vwapShowBands) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    IndicatorNumericField(
                                        value = vwapStdDevText,
                                        onValueChange = { input ->
                                            val filtered = input.filter { it.isDigit() || it == '.' || it == ',' }
                                            val sepCount = filtered.count { it == '.' || it == ',' }
                                            if (sepCount <= 1 && filtered.length <= 4) {
                                                vwapStdDevText = filtered
                                            }
                                        },
                                        label = stringResource(R.string.chart_indicator_vwap_stddev_label),
                                        errorMessage = vwapStdDevError,
                                        dotColor = Color(vwapBandColorHex),
                                        keyboardType = KeyboardType.Decimal,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("indicator_vwap_stddev_input")
                                    )

                                    BollBandColorRow(
                                        label = stringResource(R.string.chart_indicator_vwap_band_color),
                                        selectedColorHex = vwapBandColorHex,
                                        onSelectColor = { vwapBandColorHex = it },
                                        tagPrefix = "indicator_vwap_band_color"
                                    )
                                }
                            }
                        }
                    }

                    ChartOverlayIndicator.KELTNER -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chart_indicator_kc_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                IndicatorNumericField(
                                    value = keltnerEmaPeriodText,
                                    onValueChange = { input ->
                                        keltnerEmaPeriodText = input.filter { it.isDigit() }.take(3)
                                    },
                                    label = stringResource(R.string.chart_indicator_kc_ema_label),
                                    errorMessage = keltnerEmaError,
                                    dotColor = Color(keltnerMiddleColorHex),
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("indicator_kc_ema_input")
                                )
                                IndicatorNumericField(
                                    value = keltnerAtrPeriodText,
                                    onValueChange = { input ->
                                        keltnerAtrPeriodText = input.filter { it.isDigit() }.take(2)
                                    },
                                    label = stringResource(R.string.chart_indicator_kc_atr_label),
                                    errorMessage = keltnerAtrError,
                                    dotColor = null,
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("indicator_kc_atr_input")
                                )
                            }

                            IndicatorNumericField(
                                value = keltnerMultiplierText,
                                onValueChange = { input ->
                                    val filtered = input.filter { it.isDigit() || it == '.' || it == ',' }
                                    val sepCount = filtered.count { it == '.' || it == ',' }
                                    if (sepCount <= 1 && filtered.length <= 4) {
                                        keltnerMultiplierText = filtered
                                    }
                                },
                                label = stringResource(R.string.chart_indicator_kc_multiplier_label),
                                errorMessage = keltnerMultiplierError,
                                dotColor = Color(keltnerUpperColorHex),
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("indicator_kc_multiplier_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_kc_fill_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = keltnerShowFill,
                                    onCheckedChange = { keltnerShowFill = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_kc_fill_switch")
                                )
                            }

                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_kc_upper_color),
                                selectedColorHex = keltnerUpperColorHex,
                                onSelectColor = { keltnerUpperColorHex = it },
                                tagPrefix = "indicator_kc_upper_color"
                            )
                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_kc_middle_color),
                                selectedColorHex = keltnerMiddleColorHex,
                                onSelectColor = { keltnerMiddleColorHex = it },
                                tagPrefix = "indicator_kc_middle_color"
                            )
                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_kc_lower_color),
                                selectedColorHex = keltnerLowerColorHex,
                                onSelectColor = { keltnerLowerColorHex = it },
                                tagPrefix = "indicator_kc_lower_color"
                            )
                        }
                    }

                    ChartOverlayIndicator.FIBONACCI -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chart_indicator_fib_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_fib_auto_range_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = fibAutoRange,
                                    onCheckedChange = { fibAutoRange = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_fib_auto_range_switch")
                                )
                            }

                            AnimatedVisibility(visible = !fibAutoRange) {
                                IndicatorNumericField(
                                    value = fibLookbackText,
                                    onValueChange = { input ->
                                        fibLookbackText = input.filter { it.isDigit() }.take(3)
                                    },
                                    label = stringResource(R.string.chart_indicator_fib_lookback_label),
                                    errorMessage = fibLookbackError,
                                    dotColor = null,
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("indicator_fib_lookback_input")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_fib_golden_zone_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = fibShowGoldenZone,
                                    onCheckedChange = { fibShowGoldenZone = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_fib_golden_zone_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_fib_labels_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = fibShowLabels,
                                    onCheckedChange = { fibShowLabels = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_fib_labels_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_fib_guide_line_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = fibShowGuideLine,
                                    onCheckedChange = { fibShowGuideLine = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccentTextColor,
                                        checkedTrackColor = MaterialTheme.colorScheme.scrim
                                    ),
                                    modifier = Modifier.testTag("indicator_fib_guide_line_switch")
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.chart_indicator_fib_levels_header),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ChartIndicatorConfig.DEFAULT_FIB_LEVELS.forEach { level ->
                                        val isSelected = fibSelectedLevels.any { abs(it - level) < 0.0001 }
                                        val chipLabel = if (level == 0.0 || level == 0.5 || level == 1.0) {
                                            String.format(Locale.US, "%.0f%%", level * 100.0)
                                        } else {
                                            String.format(Locale.US, "%.1f%%", level * 100.0)
                                        }
                                        val chipBg = if (isSelected) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.tertiary
                                        val chipText = if (isSelected) activeAccentTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(chipBg)
                                                .clickable {
                                                    if (isSelected) {
                                                        fibSelectedLevels.removeAll { abs(it - level) < 0.0001 }
                                                    } else {
                                                        fibSelectedLevels.add(level)
                                                    }
                                                }
                                                .padding(horizontal = 12.dp)
                                                .testTag("indicator_fib_level_$chipLabel"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = chipText,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                if (fibLevelsError != null) {
                                    Text(
                                        text = fibLevelsError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            BollBandColorRow(
                                label = stringResource(R.string.chart_indicator_fib_color_label),
                                selectedColorHex = fibColorHex,
                                onSelectColor = { fibColorHex = it },
                                tagPrefix = "indicator_fib_base_color"
                            )
                        }
                    }

                    ChartOverlayIndicator.WALLS -> {
                        WallsZoneListSection(
                            zonePercents = wallDraftPercents,
                            errors = wallZoneErrors,
                            onAddZone = {
                                if (wallDraftPercents.size < ChartIndicatorConfig.MAX_WALL_ZONES) {
                                    val existing = wallDraftPercents.mapNotNull {
                                        it.trim().replace(',', '.').toDoubleOrNull()
                                    }
                                    val maxExisting = existing.maxOrNull() ?: 0.0
                                    val nextPercent = ChartIndicatorConfig.SUGGESTED_WALL_PERCENTS
                                        .firstOrNull { candidate ->
                                            candidate > maxExisting &&
                                                existing.none { abs(it - candidate) < 0.0001 }
                                        }
                                        ?: ChartIndicatorConfig.SUGGESTED_WALL_PERCENTS
                                            .firstOrNull { candidate ->
                                                existing.none { abs(it - candidate) < 0.0001 }
                                            }
                                        ?: (maxExisting + 5.0).coerceAtMost(ChartIndicatorConfig.MAX_WALL_PERCENT)
                                    wallDraftPercents.add(formatStdDevCompact(nextPercent))
                                }
                            },
                            onUpdateZone = { index, newText ->
                                val filtered = newText.filter { it.isDigit() || it == '.' || it == ',' }
                                val sepCount = filtered.count { it == '.' || it == ',' }
                                if (sepCount <= 1 && filtered.length <= 5 && index in wallDraftPercents.indices) {
                                    wallDraftPercents[index] = filtered
                                }
                            },
                            onRemoveZone = { index ->
                                if (wallDraftPercents.size > 1 && index in wallDraftPercents.indices) {
                                    wallDraftPercents.removeAt(index)
                                }
                            }
                        )
                    }

                    ChartOverlayIndicator.NONE -> Unit
                }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RippleButton(
                    text = stringResource(R.string.chart_indicator_reset_defaults),
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.SECONDARY,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("chart_indicator_reset_button"),
                    onClick = {
                        val defaults = ChartIndicatorConfig()
                        when (selectedIndicator) {
                            ChartOverlayIndicator.MA -> {
                                maDraftLines.clear()
                                maDraftLines.addAll(
                                    defaults.maLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                            }
                            ChartOverlayIndicator.EMA -> {
                                emaDraftLines.clear()
                                emaDraftLines.addAll(
                                    defaults.emaLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                            }
                            ChartOverlayIndicator.BOLL -> {
                                bollPeriodText = defaults.bollPeriod.toString()
                                bollStdDevText = formatStdDevCompact(defaults.bollStdDevMultiplier)
                                bollUpperColorHex = defaults.bollUpperColorHex
                                bollMiddleColorHex = defaults.bollMiddleColorHex
                                bollLowerColorHex = defaults.bollLowerColorHex
                            }
                            ChartOverlayIndicator.VWAP -> {
                                vwapDaysText = defaults.vwapDays.toString()
                                vwapLineColorHex = defaults.vwapLineColorHex
                                vwapShowBands = defaults.vwapShowBands
                                vwapStdDevText = formatStdDevCompact(defaults.vwapStdDevMultiplier)
                                vwapBandColorHex = defaults.vwapBandColorHex
                            }
                            ChartOverlayIndicator.KELTNER -> {
                                keltnerEmaPeriodText = defaults.keltnerEmaPeriod.toString()
                                keltnerAtrPeriodText = defaults.keltnerAtrPeriod.toString()
                                keltnerMultiplierText = formatStdDevCompact(defaults.keltnerMultiplier)
                                keltnerShowFill = defaults.keltnerShowFill
                                keltnerUpperColorHex = defaults.keltnerUpperColorHex
                                keltnerMiddleColorHex = defaults.keltnerMiddleColorHex
                                keltnerLowerColorHex = defaults.keltnerLowerColorHex
                            }
                            ChartOverlayIndicator.FIBONACCI -> {
                                fibAutoRange = defaults.fibAutoRange
                                fibLookbackText = defaults.fibLookbackCandles.toString()
                                fibShowGoldenZone = defaults.fibShowGoldenZone
                                fibShowLabels = defaults.fibShowLabels
                                fibShowGuideLine = defaults.fibShowGuideLine
                                fibColorHex = defaults.fibColorHex
                                fibSelectedLevels.clear()
                                fibSelectedLevels.addAll(defaults.fibLevels)
                            }
                            ChartOverlayIndicator.VOL -> {
                                volDraftLines.clear()
                                volDraftLines.addAll(
                                    defaults.volMaLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                            }
                            ChartOverlayIndicator.RSI -> {
                                rsiDraftLines.clear()
                                rsiDraftLines.addAll(
                                    defaults.rsiLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                            }
                            ChartOverlayIndicator.WALLS -> {
                                wallDraftPercents.clear()
                                wallDraftPercents.addAll(
                                    defaults.wallZonePercents.map { formatStdDevCompact(it) }
                                )
                            }
                            else -> {
                                maDraftLines.clear()
                                maDraftLines.addAll(
                                    defaults.maLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                                emaDraftLines.clear()
                                emaDraftLines.addAll(
                                    defaults.emaLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                                volDraftLines.clear()
                                volDraftLines.addAll(
                                    defaults.volMaLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                                rsiDraftLines.clear()
                                rsiDraftLines.addAll(
                                    defaults.rsiLines.map { EditableIndicatorLine(it.period.toString(), it.colorHex) }
                                )
                                bollPeriodText = defaults.bollPeriod.toString()
                                bollStdDevText = formatStdDevCompact(defaults.bollStdDevMultiplier)
                                bollUpperColorHex = defaults.bollUpperColorHex
                                bollMiddleColorHex = defaults.bollMiddleColorHex
                                bollLowerColorHex = defaults.bollLowerColorHex
                                vwapDaysText = defaults.vwapDays.toString()
                                vwapLineColorHex = defaults.vwapLineColorHex
                                vwapShowBands = defaults.vwapShowBands
                                vwapStdDevText = formatStdDevCompact(defaults.vwapStdDevMultiplier)
                                vwapBandColorHex = defaults.vwapBandColorHex
                                keltnerEmaPeriodText = defaults.keltnerEmaPeriod.toString()
                                keltnerAtrPeriodText = defaults.keltnerAtrPeriod.toString()
                                keltnerMultiplierText = formatStdDevCompact(defaults.keltnerMultiplier)
                                keltnerShowFill = defaults.keltnerShowFill
                                keltnerUpperColorHex = defaults.keltnerUpperColorHex
                                keltnerMiddleColorHex = defaults.keltnerMiddleColorHex
                                keltnerLowerColorHex = defaults.keltnerLowerColorHex
                                fibAutoRange = defaults.fibAutoRange
                                fibLookbackText = defaults.fibLookbackCandles.toString()
                                fibShowGoldenZone = defaults.fibShowGoldenZone
                                fibShowLabels = defaults.fibShowLabels
                                fibShowGuideLine = defaults.fibShowGuideLine
                                fibColorHex = defaults.fibColorHex
                                fibSelectedLevels.clear()
                                fibSelectedLevels.addAll(defaults.fibLevels)
                                wallDraftPercents.clear()
                                wallDraftPercents.addAll(
                                    defaults.wallZonePercents.map { formatStdDevCompact(it) }
                                )
                                onResetDefaults()
                            }
                        }
                    }
                )

                val activeProfileForFooter = profiles.firstOrNull { it.id == activeProfileId }

                RippleButton(
                    text = stringResource(
                        if (activeProfileForFooter != null) {
                            R.string.chart_indicator_update_profile
                        } else {
                            R.string.chart_indicator_save
                        }
                    ),
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.PRIMARY,
                    enabled = draftConfig != null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("chart_indicator_save_button"),
                    onClick = {
                        if (draftConfig != null) {
                            if (activeProfileForFooter != null) {
                                onUpdateActiveProfile(activeProfileForFooter.id, draftConfig)
                                onDismiss()
                            } else {
                                dismissAfterSaveProfile = true
                                showSaveProfileDialog = true
                            }
                        }
                    }
                )
            }
        }
    }

    if (showSaveProfileDialog) {
        val currentSummary = buildCurrentSetupSummary(
            activeIndicator = activeIndicator,
            isVwapEnabled = isVwapEnabled,
            isKeltnerEnabled = isKeltnerEnabled,
            isFibonacciEnabled = isFibonacciEnabled,
            isVolumeEnabled = isVolumeEnabled,
            isRsiEnabled = isRsiEnabled,
            isWallsEnabled = isWallsEnabled,
            config = draftConfig ?: config
        )
        SaveIndicatorProfileDialog(
            existingProfileNames = profiles.map { it.name },
            activeIndicatorsSummary = currentSummary,
            activeAccentTextColor = activeAccentTextColor,
            onDismiss = {
                showSaveProfileDialog = false
                dismissAfterSaveProfile = false
            },
            onConfirmSave = { profileName ->
                onSaveProfile(profileName, draftConfig)
                val shouldDismissSheet = dismissAfterSaveProfile
                showSaveProfileDialog = false
                dismissAfterSaveProfile = false
                if (shouldDismissSheet) {
                    onDismiss()
                }
            }
        )
    }
}

@Composable
private fun IndicatorProfilesSection(
    profiles: List<ChartIndicatorProfileUiModel>,
    activeProfileId: Long?,
    isActiveProfileModified: Boolean,
    onSelectProfile: (Long) -> Unit,
    onOpenSaveDialog: () -> Unit,
    onDeleteProfile: (Long) -> Unit
) {
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("chart_indicator_profiles_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chart_indicator_profiles_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (activeProfile != null && isActiveProfileModified) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = stringResource(R.string.chart_indicator_profile_modified_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.scrim,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("chart_indicator_profile_modified_badge")
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenSaveDialog,
                shape = RoundedCornerShape(8.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("chart_indicator_profile_save_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chart_indicator_profile_save_cta),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.scrim,
                        maxLines = 1
                    )
                }
            }
        }

        if (profiles.isEmpty()) {
            Text(
                text = stringResource(R.string.chart_indicator_profiles_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("chart_indicator_profiles_empty_hint")
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                profiles.forEach { profile ->
                    val isSelected = profile.id == activeProfileId
                    val deleteCd = stringResource(R.string.chart_indicator_profile_delete_cd, profile.name)
                    Surface(
                        onClick = { onSelectProfile(profile.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.scrim.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.scrim
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chart_indicator_profile_chip_${profile.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.scrim,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.scrim
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp)
                                    )
                                    profile.colorHexes.forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                        )
                                    }
                                }

                                Text(
                                    text = profile.activeIndicatorsSummary.ifBlank {
                                        stringResource(R.string.chart_indicator_profile_none_active)
                                    },
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 190.dp)
                                )
                            }

                            IconButton(
                                onClick = { onDeleteProfile(profile.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chart_indicator_profile_delete_${profile.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = deleteCd,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveIndicatorProfileDialog(
    existingProfileNames: List<String>,
    activeIndicatorsSummary: String,
    activeAccentTextColor: Color,
    onDismiss: () -> Unit,
    onConfirmSave: (String) -> Unit
) {
    var nameText by remember { mutableStateOf("") }
    var hasAttemptedSubmit by remember { mutableStateOf(false) }

    val trimmedName = nameText.trim()
    val duplicateExists = existingProfileNames.any { it.trim().equals(trimmedName, ignoreCase = true) }
    val errorText = when {
        trimmedName.isEmpty() && hasAttemptedSubmit ->
            stringResource(R.string.chart_indicator_profile_error_empty)
        duplicateExists ->
            stringResource(R.string.chart_indicator_profile_error_duplicate)
        else -> null
    }
    val suggestions = listOf(
        stringResource(R.string.chart_indicator_profile_suggestion_daytrade),
        stringResource(R.string.chart_indicator_profile_suggestion_swing),
        stringResource(R.string.chart_indicator_profile_suggestion_scalp)
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("save_indicator_profile_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.chart_indicator_profile_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = activeIndicatorsSummary.ifBlank {
                            stringResource(R.string.chart_indicator_profile_none_active)
                        },
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                RippleTextField(
                    value = nameText,
                    onValueChange = { input -> nameText = input.take(32) },
                    label = stringResource(R.string.chart_indicator_profile_dialog_name_label),
                    placeholder = stringResource(R.string.chart_indicator_profile_dialog_name_placeholder),
                    isError = errorText != null,
                    errorMessage = errorText,
                    size = RippleTextFieldSize.FILL,
                    modifier = Modifier.testTag("save_indicator_profile_name_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        Surface(
                            onClick = { nameText = suggestion },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RippleButton(
                        text = stringResource(R.string.chart_indicator_profile_dialog_cancel),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.SECONDARY,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("save_indicator_profile_cancel_button"),
                        onClick = onDismiss
                    )

                    RippleButton(
                        text = stringResource(R.string.chart_indicator_profile_dialog_save),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.PRIMARY,
                        enabled = trimmedName.isNotEmpty() && !duplicateExists,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("save_indicator_profile_confirm_button"),
                        onClick = {
                            hasAttemptedSubmit = true
                            if (trimmedName.isNotEmpty() && !duplicateExists) {
                                onConfirmSave(trimmedName)
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun buildCurrentSetupSummary(
    activeIndicator: ChartOverlayIndicator,
    isVwapEnabled: Boolean,
    isKeltnerEnabled: Boolean = false,
    isFibonacciEnabled: Boolean = false,
    isVolumeEnabled: Boolean,
    isRsiEnabled: Boolean,
    isWallsEnabled: Boolean,
    config: ChartIndicatorConfig
): String {
    val parts = mutableListOf<String>()
    when (activeIndicator) {
        ChartOverlayIndicator.MA ->
            parts += "MA(${config.maLines.joinToString("/") { it.period.toString() }})"
        ChartOverlayIndicator.EMA ->
            parts += "EMA(${config.emaLines.joinToString("/") { it.period.toString() }})"
        ChartOverlayIndicator.BOLL ->
            parts += "BOLL(${config.bollPeriod})"
        else -> Unit
    }
    if (isVwapEnabled) {
        parts += "VWAP(${config.vwapDays}d)"
    }
    if (isKeltnerEnabled) {
        parts += "KC(${config.keltnerEmaPeriod})"
    }
    if (isFibonacciEnabled) {
        parts += "FIB"
    }
    if (isVolumeEnabled) {
        parts += "VOL"
    }
    if (isRsiEnabled) {
        parts += "RSI(${config.rsiLines.joinToString("/") { it.period.toString() }})"
    }
    if (isWallsEnabled) {
        parts += "WALLS"
    }
    return parts.joinToString(" • ")
}

@Composable
private fun IndicatorSelectorRow(
    code: String,
    title: String,
    summary: String,
    colorHexes: List<Long>,
    isEnabled: Boolean,
    activeThumbColor: Color,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    testTag: String,
    toggleTestTag: String
) {
    val toggleCd = stringResource(R.string.chart_indicator_toggle_cd, title)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isEnabled) {
                                MaterialTheme.colorScheme.scrim
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isEnabled) FontWeight.SemiBold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        colorHexes.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                            )
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Switch(
            checked = isEnabled,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = activeThumbColor,
                checkedTrackColor = MaterialTheme.colorScheme.scrim
            ),
            modifier = Modifier
                .semantics { contentDescription = toggleCd }
                .testTag(toggleTestTag)
        )
    }
}

@Composable
private fun IndicatorFlatLineListSection(
    sectionPrefixTag: String,
    lines: List<EditableIndicatorLine>,
    errors: List<String?>,
    onAddLine: () -> Unit,
    onUpdatePeriod: (index: Int, newText: String) -> Unit,
    onUpdateColor: (index: Int, newColorHex: Long) -> Unit,
    onRemoveLine: (index: Int) -> Unit,
    headerTitle: String = stringResource(R.string.chart_indicator_lines_header)
) {
    val canAddMore = lines.size < ChartIndicatorConfig.MAX_INDICATOR_LINES

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )

            if (canAddMore) {
                Surface(
                    onClick = onAddLine,
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${sectionPrefixTag}_add_line_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chart_indicator_add_line),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }
        }

        lines.forEachIndexed { index, item ->
            val inputTag = when {
                index == 0 -> "${sectionPrefixTag}_short_input"
                index == 1 -> "${sectionPrefixTag}_long_input"
                else -> "${sectionPrefixTag}_line_${index + 1}_input"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                IndicatorNumericField(
                    value = item.periodText,
                    onValueChange = { onUpdatePeriod(index, it) },
                    label = stringResource(R.string.chart_indicator_line_label, index + 1),
                    errorMessage = errors.getOrNull(index),
                    dotColor = Color(item.colorHex),
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(inputTag)
                )

                IndicatorColorDropdown(
                    selectedColorHex = item.colorHex,
                    onSelectColor = { onUpdateColor(index, it) },
                    tagPrefix = "${sectionPrefixTag}_line_${index + 1}_color",
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp)
                )

                if (lines.size > 1) {
                    IconButton(
                        onClick = { onRemoveLine(index) },
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .testTag("${sectionPrefixTag}_remove_line_${index + 1}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.chart_indicator_remove_line_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallsZoneListSection(
    zonePercents: List<String>,
    errors: List<String?>,
    onAddZone: () -> Unit,
    onUpdateZone: (index: Int, newText: String) -> Unit,
    onRemoveZone: (index: Int) -> Unit
) {
    val canAddMore = zonePercents.size < ChartIndicatorConfig.MAX_WALL_ZONES

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.chart_indicator_walls_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    R.string.chart_indicator_walls_header,
                    zonePercents.size,
                    ChartIndicatorConfig.MAX_WALL_ZONES
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )

            if (canAddMore) {
                Surface(
                    onClick = onAddZone,
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("indicator_walls_add_zone_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chart_indicator_walls_add_zone),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }
        }

        zonePercents.forEachIndexed { index, percentText ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                IndicatorNumericField(
                    value = percentText,
                    onValueChange = { onUpdateZone(index, it) },
                    label = stringResource(R.string.chart_indicator_walls_zone_label, index + 1),
                    errorMessage = errors.getOrNull(index),
                    dotColor = null,
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("indicator_walls_zone_${index + 1}_input")
                )

                if (zonePercents.size > 1) {
                    IconButton(
                        onClick = { onRemoveZone(index) },
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .testTag("indicator_walls_remove_zone_${index + 1}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.chart_indicator_walls_remove_zone_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BollBandColorRow(
    label: String,
    selectedColorHex: Long,
    onSelectColor: (Long) -> Unit,
    tagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(selectedColorHex))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IndicatorColorDropdown(
            selectedColorHex = selectedColorHex,
            onSelectColor = onSelectColor,
            tagPrefix = tagPrefix,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun IndicatorColorDropdown(
    selectedColorHex: Long,
    onSelectColor: (Long) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedColor = Color(selectedColorHex)
    val selectedLabel = indicatorColorLabel(selectedColorHex)
    val shape = RoundedCornerShape(10.dp)

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(
                width = 1.dp,
                color = if (expanded) {
                    MaterialTheme.colorScheme.scrim
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("${tagPrefix}_dropdown")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(selectedColor)
                    )
                    Text(
                        text = selectedLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = stringResource(R.string.chart_indicator_color_label),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (expanded) {
            Dialog(onDismissRequest = { expanded = false }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chart_indicator_color_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        ChartIndicatorConfig.PRESET_COLOR_HEXES.forEachIndexed { idx, colorHex ->
                            val optionColor = Color(colorHex)
                            val optionLabel = indicatorColorLabel(colorHex)
                            val isSelected = colorHex == selectedColorHex
                            Surface(
                                onClick = {
                                    onSelectColor(colorHex)
                                    expanded = false
                                },
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.08f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("${tagPrefix}_$idx")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(optionColor)
                                    )
                                    Text(
                                        text = optionLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.scrim
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.scrim,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IndicatorNumericField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    errorMessage: String?,
    dotColor: Color?,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier
) {
    RippleTextField(
        value = value,
        onValueChange = onValueChange,
        isError = errorMessage != null,
        errorMessage = errorMessage,
        labelContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        textStyle = MaterialTheme.typography.bodyMedium.asMoneyStyle().copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(10.dp),
        size = RippleTextFieldSize.FILL,
        modifier = modifier
    )
}

private fun formatStdDevCompact(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}
