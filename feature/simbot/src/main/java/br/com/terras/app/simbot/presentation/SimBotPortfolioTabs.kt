package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AllocationDonutChart
import br.com.terras.app.dsm.ui.component.AllocationSlice
import br.com.terras.app.dsm.ui.component.portfolioChartPalette
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimCalibrationReport
import br.com.terras.app.simbot.domain.SimEquityPoint
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimulatedTrade
import java.util.Locale

private const val CASH_SLICE_ID = "__simbot_cash__"
private const val ORDERS_SLICE_ID = "__simbot_pending_orders__"

internal fun LazyListScope.simBotAssetsTabItems(
    account: SimBotAccount,
    openPositions: List<SimulatedTrade>,
    totalEquity: Double,
    selectedSliceId: String?,
    onSelectSlice: (String?) -> Unit,
    latestPriceFor: (String) -> Double?,
    onCoinClick: (String) -> Unit,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD,
    quoteSymbol: String = ""
) {
    item(key = "simbot_allocation_section", contentType = "simbot_allocation_section") {
        SimBotAllocationSection(
            account = account,
            openPositions = openPositions,
            totalEquity = totalEquity,
            selectedSliceId = selectedSliceId,
            onSelectSlice = onSelectSlice,
            latestPriceFor = latestPriceFor,
            displayCurrency = displayCurrency,
            quoteSymbol = quoteSymbol
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }

    if (openPositions.isEmpty()) {
        item(key = "simbot_assets_empty", contentType = "simbot_assets_empty") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.simbot_empty_assets_tab),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        itemsIndexed(
            items = openPositions,
            key = { _, trade -> "sim_asset_${trade.id}" },
            contentType = { _, _ -> "simbot_holding_row" }
        ) { index, trade ->
            val livePrice = latestPriceFor(trade.coinId) ?: trade.lastObservedPrice
            SimBotHoldingRow(
                trade = trade,
                currentPrice = livePrice,
                isHighlighted = selectedSliceId == trade.coinId,
                onClick = { onCoinClick(trade.coinId) },
                coinAvatar = coinAvatar,
                displayCurrency = displayCurrency,
                quoteSymbol = quoteSymbol
            )
            if (index != openPositions.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
private fun SimBotAllocationSection(
    account: SimBotAccount,
    openPositions: List<SimulatedTrade>,
    totalEquity: Double,
    selectedSliceId: String?,
    onSelectSlice: (String?) -> Unit,
    latestPriceFor: (String) -> Double?,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD,
    quoteSymbol: String = ""
) {
    val palette = portfolioChartPalette()
    val ordersSliceColor = MaterialTheme.colorScheme.inversePrimary
    val cashLabel = stringResource(R.string.simbot_allocation_cash_label)
    val cashSymbol = quoteSymbol.ifBlank { stringResource(R.string.simbot_allocation_cash_symbol) }
    val ordersLabel = stringResource(R.string.simbot_allocation_orders_label)
    val ordersSymbol = stringResource(R.string.simbot_allocation_orders_symbol)

    val slices = remember(
        account.cashAvailableUsd,
        account.reservedMarginUsd,
        openPositions,
        totalEquity,
        palette,
        ordersSliceColor,
        cashLabel,
        cashSymbol,
        ordersLabel,
        ordersSymbol,
        displayCurrency
    ) {
        if (palette.isEmpty()) return@remember emptyList<AllocationSlice>()
        val safeTotal = totalEquity.coerceAtLeast(0.01)
        val built = mutableListOf<AllocationSlice>()

        val grouped = openPositions
            .groupBy { it.coinId }
            .map { (coinId, trades) ->
                val sample = trades.first()
                val notional = trades.sumOf { t ->
                    val price = latestPriceFor(t.coinId) ?: t.lastObservedPrice
                    (t.remainingQuantity * price).coerceAtLeast(0.0)
                }
                Triple(coinId, sample, notional)
            }
            .filter { it.third > 0.0 }
            .sortedByDescending { it.third }

        val assetSum = grouped.sumOf { it.third }
        val openPositionsMargin = openPositions.sumOf { it.reservedMarginUsd.coerceAtLeast(0.0) }
        val pendingOrdersMargin = (account.reservedMarginUsd - openPositionsMargin).coerceAtLeast(0.0)
        val cashValue = account.cashAvailableUsd.coerceAtLeast(0.0)
        val denominator = (assetSum + pendingOrdersMargin + cashValue).coerceAtLeast(safeTotal)

        grouped.take(5).forEachIndexed { idx, (coinId, sample, value) ->
            val pct = (value / denominator) * 100.0
            built += AllocationSlice(
                id = coinId,
                symbol = sample.coinSymbol.uppercase(Locale.US),
                label = sample.coinName.ifBlank { sample.coinSymbol.uppercase(Locale.US) },
                valueText = formatUsd(value, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = palette[idx % palette.size],
                rawValue = displayCurrency.convertFromUsd(value)
            )
        }

        if (pendingOrdersMargin > 0.01) {
            val pct = (pendingOrdersMargin / denominator) * 100.0
            built += AllocationSlice(
                id = ORDERS_SLICE_ID,
                symbol = ordersSymbol,
                label = ordersLabel,
                valueText = formatUsd(pendingOrdersMargin, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = ordersSliceColor,
                rawValue = displayCurrency.convertFromUsd(pendingOrdersMargin)
            )
        }

        if (cashValue > 0.01) {
            val pct = (cashValue / denominator) * 100.0
            built += AllocationSlice(
                id = CASH_SLICE_ID,
                symbol = cashSymbol,
                label = cashLabel,
                valueText = formatUsd(cashValue, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = palette.last(),
                rawValue = displayCurrency.convertFromUsd(cashValue)
            )
        }
        built
    }

    if (slices.isEmpty()) return

    val assetCount = remember(openPositions) { openPositions.map { it.coinId }.distinct().size }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.portfolio_allocation_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        AllocationDonutChart(
            slices = slices,
            totalValueText = formatUsd(totalEquity, displayCurrency),
            totalValueRaw = displayCurrency.convertFromUsd(totalEquity),
            assetCountLabel = if (assetCount == 1) {
                stringResource(R.string.portfolio_asset_count_singular)
            } else {
                stringResource(R.string.portfolio_asset_count_plural, assetCount)
            },
            selectedSliceId = selectedSliceId,
            onSelectSlice = onSelectSlice
        )
    }
}

@Composable
internal fun SimBotHoldingRow(
    trade: SimulatedTrade,
    currentPrice: Double,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD,
    quoteSymbol: String = ""
) {
    val symbolUpper = trade.coinSymbol.uppercase(Locale.US)
    val pairLabel = if (quoteSymbol.isNotBlank()) "$symbolUpper/$quoteSymbol" else symbolUpper
    val notionalValue = (trade.remainingQuantity * currentPrice).coerceAtLeast(0.0)
    val unrealized = trade.unrealizedPnlUsd(currentPrice)
    val costBasis = (trade.remainingQuantity * trade.avgEntryPrice).coerceAtLeast(0.0)
    val unrealizedPct = if (costBasis > 0.0) (unrealized / costBasis) * 100.0 else 0.0
    val isPositive = unrealized >= 0.0
    val pnlColor = if (isPositive) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.error
    val directionColor = if (trade.direction == SimTradeDirection.LONG) {
        MaterialTheme.colorScheme.scrim
    } else {
        MaterialTheme.colorScheme.error
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isHighlighted) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("simbot_holding_row_${trade.coinId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.35f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            coinAvatar(trade.coinImageUrl, symbolUpper, 36)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = pairLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1
                    )
                    Text(
                        text = trade.direction.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = directionColor,
                        maxLines = 1
                    )
                }
                Text(
                    text = "${formatSimQty(trade.remainingQuantity)} • ${stringResource(R.string.portfolio_holding_avg_prefix)} ${formatSimPrice(trade.avgEntryPrice, displayCurrency)}",
                    style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = formatUsd(notionalValue, displayCurrency),
                style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
            Text(
                text = "${formatSignedUsd(unrealized, displayCurrency)} (${formatPct(unrealizedPct, signed = true)})",
                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = pnlColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
internal fun SimBotEvolutionTabContent(
    report: SimCalibrationReport,
    currentEquity: Double,
    initialEquity: Double,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val points = report.equityCurve
    val netReturnUsd = currentEquity - initialEquity
    val netReturnPct = if (initialEquity > 0.0) (netReturnUsd / initialEquity) * 100.0 else 0.0
    val isPositive = netReturnUsd >= 0.0
    val lineColor = if (isPositive) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val chartCd = stringResource(R.string.portfolio_evolution_chart_cd)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("simbot_evolution_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.portfolio_evolution_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = "${formatSignedUsd(netReturnUsd, displayCurrency)} (${formatPct(netReturnPct, signed = true)})",
                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = lineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.simbot_empty_evolution_tab),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            SimBotEquityCurveCanvas(
                points = points,
                lineColor = lineColor,
                gridColor = gridColor,
                contentDesc = chartCd
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatUsd(points.first().equityUsd, displayCurrency),
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatUsd(points.last().equityUsd, displayCurrency),
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SimEvolutionMetricColumn(
                label = stringResource(R.string.simbot_evolution_return),
                value = formatPct(report.totalReturnPct, signed = true),
                valueColor = if (report.totalReturnPct >= 0.0) {
                    MaterialTheme.colorScheme.scrim
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.weight(1f)
            )
            SimEvolutionMetricColumn(
                label = stringResource(R.string.simbot_evolution_drawdown),
                value = formatPct(-kotlin.math.abs(report.maxDrawdownPct), signed = true),
                valueColor = if (report.maxDrawdownPct > 0.0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.surface
                },
                modifier = Modifier.weight(1f)
            )
            SimEvolutionMetricColumn(
                label = stringResource(R.string.simbot_evolution_win_rate),
                value = formatPct(report.winRatePct),
                valueColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f)
            )
            SimEvolutionMetricColumn(
                label = stringResource(R.string.simbot_evolution_closed),
                value = report.totalClosedTrades.toString(),
                valueColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            )
        }
    }
}

@Composable
private fun SimBotEquityCurveCanvas(
    points: List<SimEquityPoint>,
    lineColor: Color,
    gridColor: Color,
    contentDesc: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .semantics { contentDescription = contentDesc }
            .drawWithCache {
                val minVal = points.minOf { it.equityUsd }
                val maxVal = points.maxOf { it.equityUsd }
                val span = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
                val verticalPad = size.height * 0.08f
                val drawHeight = (size.height - verticalPad * 2f).coerceAtLeast(1f)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = size.width * (idx.toFloat() / (points.size - 1))
                    val normY = ((pt.equityUsd - minVal) / span).toFloat()
                    val y = verticalPad + drawHeight * (1f - normY)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                val gradient = Brush.verticalGradient(
                    colors = listOf(
                        lineColor.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                )

                onDrawBehind {
                    listOf(0.15f, 0.5f, 0.85f).forEach { ratio ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, size.height * ratio),
                            end = Offset(size.width, size.height * ratio),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                    drawPath(path = fillPath, brush = gradient)
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
    )
}

@Composable
private fun SimEvolutionMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
