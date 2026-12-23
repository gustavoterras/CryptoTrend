package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.domain.SimBotChartMarker
import br.com.terras.app.simbot.domain.SimBotChartOverlay

/**
 * Lightweight chart overlay rendering the active simulation plan (Entry zone, SL, TP1, TP2)
 * and recent SIM execution markers aligned against the provided visible price range.
 */
@Composable
fun SimBotChartOverlay(
    overlay: SimBotChartOverlay,
    minChartPrice: Double,
    maxChartPrice: Double,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val trades = overlay.activeTrades.ifEmpty { listOfNotNull(overlay.activeTrade) }
    val markers = overlay.markers
    if (trades.isEmpty() && markers.isEmpty()) return

    val entryColor = MaterialTheme.colorScheme.inversePrimary
    val stopColor = MaterialTheme.colorScheme.error
    val targetColor = MaterialTheme.colorScheme.scrim

    Box(modifier = modifier.fillMaxSize()) {
        val safeMin = minChartPrice.takeIf { it.isFinite() && it > 0.0 } ?: return@Box
        val safeMax = maxChartPrice.takeIf { it.isFinite() && it > safeMin } ?: return@Box
        val range = safeMax - safeMin
        val showOrderIndex = trades.size > 1

        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            fun priceToY(p: Double): Float {
                val frac = ((p - safeMin) / range).toFloat().coerceIn(0f, 1f)
                return size.height * (1f - frac)
            }

            trades.forEach { active ->
                val isPositionOpen = active.status.isPositionOpen
                val showTp1 = isPositionOpen && !active.tp1Hit
                val displayEntryPrice = if (isPositionOpen && active.avgEntryPrice > 0.0) {
                    active.avgEntryPrice
                } else {
                    active.entryTriggerPrice
                }
                if (!displayEntryPrice.isFinite() || displayEntryPrice <= 0.0) return@forEach

                val yEntry = priceToY(displayEntryPrice)
                drawLine(
                    color = entryColor.copy(alpha = 0.85f),
                    start = Offset(0f, yEntry),
                    end = Offset(size.width, yEntry),
                    strokeWidth = 2.5f,
                    pathEffect = dash
                )

                if (isPositionOpen) {
                    val ySl = priceToY(active.currentStopLossPrice)
                    val yTp2 = priceToY(active.target2Price)

                    drawLine(
                        color = stopColor.copy(alpha = 0.85f),
                        start = Offset(0f, ySl),
                        end = Offset(size.width, ySl),
                        strokeWidth = 2.5f,
                        pathEffect = dash
                    )
                    if (showTp1) {
                        val yTp1 = priceToY(active.target1Price)
                        drawLine(
                            color = targetColor.copy(alpha = 0.85f),
                            start = Offset(0f, yTp1),
                            end = Offset(size.width, yTp1),
                            strokeWidth = 2.5f,
                            pathEffect = dash
                        )
                    }
                    drawLine(
                        color = targetColor.copy(alpha = 0.65f),
                        start = Offset(0f, yTp2),
                        end = Offset(size.width, yTp2),
                        strokeWidth = 2.0f,
                        pathEffect = dash
                    )
                }
            }
        }

        // Compact pill legend: only entry trigger while ARMED; SL/TP shown once position is executed
        if (trades.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                trades.forEachIndexed { index, active ->
                    val prefix = if (showOrderIndex) "#${index + 1} " else ""
                    val isPositionOpen = active.status.isPositionOpen
                    val showTp1 = isPositionOpen && !active.tp1Hit
                    val displayEntryPrice = if (isPositionOpen && active.avgEntryPrice > 0.0) {
                        active.avgEntryPrice
                    } else {
                        active.entryTriggerPrice
                    }
                    if (!displayEntryPrice.isFinite() || displayEntryPrice <= 0.0) return@forEachIndexed

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SimLevelTag(
                            label = "$prefix${active.direction.name} ${formatSimPrice(displayEntryPrice, displayCurrency)}",
                            color = entryColor
                        )
                        if (isPositionOpen) {
                            SimLevelTag(
                                label = "${prefix}SL ${formatSimPrice(active.currentStopLossPrice, displayCurrency)}",
                                color = stopColor
                            )
                            if (showTp1) {
                                SimLevelTag(
                                    label = "${prefix}TP1 ${formatSimPrice(active.target1Price, displayCurrency)}",
                                    color = targetColor
                                )
                            }
                            SimLevelTag(
                                label = "${prefix}TP2 ${formatSimPrice(active.target2Price, displayCurrency)}",
                                color = targetColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimLevelTag(
    label: String,
    color: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

/**
 * Compact strip below the chart showing recent SIM markers with tap-to-inspect details.
 */
@Composable
fun SimBotMarkersFooter(
    markers: List<SimBotChartMarker>,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    if (markers.isEmpty()) return
    var selected by remember(markers) { mutableStateOf<SimBotChartMarker?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
            markers.takeLast(4).forEach { marker ->
                val accent = when {
                    marker.isEntry -> MaterialTheme.colorScheme.inversePrimary
                    marker.isWin == true -> MaterialTheme.colorScheme.scrim
                    else -> MaterialTheme.colorScheme.error
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { selected = if (selected == marker) null else marker }
                        .testTag("simbot_marker_chip_${marker.tradeId}")
                ) {
                    Text(
                        text = marker.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        selected?.let { m ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.simbot_overlay_marker_title, "${m.label} · ${formatSimPrice(m.price, displayCurrency)}"),
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = stringResource(
                                R.string.simbot_overlay_marker_meta,
                                formatSimQty(m.quantity),
                                m.score,
                                formatSignedUsd(m.pnlUsd, displayCurrency)
                            ),
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onOpenReport,
                        modifier = Modifier.testTag("simbot_marker_report_button")
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_action_report),
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }
        }
    }
}
