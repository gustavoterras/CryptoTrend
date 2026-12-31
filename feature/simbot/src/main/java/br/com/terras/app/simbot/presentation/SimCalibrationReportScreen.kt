package br.com.terras.app.simbot.presentation

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.toCompactDateTime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.theme.TopBarTitleTextStyle
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.domain.SimBreakdownRow
import br.com.terras.app.simbot.domain.SimEquityPoint
import br.com.terras.app.simbot.domain.SimPillarEffectivenessRow
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import java.util.Locale

private enum class QuickReportFilter { ALL, CONTINUOUS, LONG, SHORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimCalibrationReportScreen(
    onBackPress: () -> Unit,
    viewModel: SimBotViewModel = hiltViewModel()
) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    val allTrades by viewModel.allTrades.collectAsStateWithLifecycle()
    val terminalEventByTradeId by viewModel.terminalEventByTradeId.collectAsStateWithLifecycle()
    val filter by viewModel.reportFilter.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.simbot_report_export_chooser)

    fun shareExport(content: String, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    val activeQuickFilter = when {
        filter.onlyContinuousSessions -> QuickReportFilter.CONTINUOUS
        filter.direction == SimTradeDirection.LONG -> QuickReportFilter.LONG
        filter.direction == SimTradeDirection.SHORT -> QuickReportFilter.SHORT
        else -> QuickReportFilter.ALL
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.surface,
                    navigationIconContentColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_report_title),
                            style = TopBarTitleTextStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackPress,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("simbot_report_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { shareExport(viewModel.exportCsv(), "text/csv") },
                        enabled = report.filteredTrades.isNotEmpty(),
                        modifier = Modifier.testTag("simbot_export_csv_button")
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_action_export_csv),
                            color = MaterialTheme.colorScheme.scrim,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = { shareExport(viewModel.exportJson(), "application/json") },
                        enabled = report.filteredTrades.isNotEmpty(),
                        modifier = Modifier.testTag("simbot_export_json_button")
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_action_export_json),
                            color = MaterialTheme.colorScheme.scrim,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .testTag("simbot_report_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = AppTopSpacing.ContentTopPadding,
                bottom = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "filters") {
                OptionChipGroup(
                    items = listOf(
                        OptionChipItem(QuickReportFilter.ALL, stringResource(R.string.simbot_report_filter_all), testTag = "simbot_filter_all"),
                        OptionChipItem(QuickReportFilter.CONTINUOUS, stringResource(R.string.simbot_report_filter_continuous), testTag = "simbot_filter_continuous"),
                        OptionChipItem(QuickReportFilter.LONG, stringResource(R.string.simbot_report_filter_long), testTag = "simbot_filter_long"),
                        OptionChipItem(QuickReportFilter.SHORT, stringResource(R.string.simbot_report_filter_short), testTag = "simbot_filter_short")
                    ),
                    selectedValue = activeQuickFilter,
                    onSelect = { selected ->
                        viewModel.updateFilter {
                            when (selected) {
                                QuickReportFilter.ALL -> it.copy(direction = null, onlyContinuousSessions = false)
                                QuickReportFilter.CONTINUOUS -> it.copy(direction = null, onlyContinuousSessions = true)
                                QuickReportFilter.LONG -> it.copy(direction = SimTradeDirection.LONG, onlyContinuousSessions = false)
                                QuickReportFilter.SHORT -> it.copy(direction = SimTradeDirection.SHORT, onlyContinuousSessions = false)
                            }
                        }
                    },
                    layout = OptionChipLayout.SCROLLABLE,
                    size = OptionChipSize.SMALL,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }

            item(key = "pnl_calendar") {
                SimReportPnlCalendar(
                    allTrades = allTrades,
                    filter = filter,
                    displayCurrency = displayCurrency,
                    onApplyDateRange = { start, end ->
                        viewModel.updateFilter {
                            it.copy(startTimeMillis = start, endTimeMillis = end)
                        }
                    },
                    testTagPrefix = "simbot",
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }

            if (report.totalClosedTrades == 0) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_report_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = stringResource(R.string.simbot_report_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "kpis") {
                    ReportKpiGrid(
                        items = listOf(
                            Triple(stringResource(R.string.simbot_kpi_win_rate), formatPct(report.winRatePct), null),
                            Triple(stringResource(R.string.simbot_kpi_profit_factor), String.format(Locale.US, "%.2f", report.profitFactor), null),
                            Triple(stringResource(R.string.simbot_kpi_expectancy), formatSignedUsd(report.expectancyUsd, displayCurrency), report.expectancyUsd >= 0.0),
                            Triple(stringResource(R.string.simbot_kpi_max_drawdown), formatPct(report.maxDrawdownPct), false),
                            Triple(stringResource(R.string.simbot_kpi_total_return), formatPct(report.totalReturnPct, signed = true), report.totalReturnPct >= 0.0),
                            Triple(stringResource(R.string.simbot_kpi_trades_count), "${report.totalClosedTrades}", null),
                            Triple(stringResource(R.string.simbot_kpi_tp1_rate), formatPct(report.tp1HitRatePct), null),
                            Triple(stringResource(R.string.simbot_kpi_tp2_rate), formatPct(report.tp2HitRatePct), null),
                            Triple(
                                stringResource(R.string.simbot_kpi_rr_comparison),
                                String.format(Locale.US, "%.2f / %.2fR", report.avgPlannedRr, report.avgRealizedR),
                                null
                            ),
                            Triple(
                                stringResource(R.string.simbot_kpi_mfe_mae),
                                "${formatPct(report.avgMfePct)} / ${formatPct(report.avgMaePct)}",
                                null
                            ),
                            Triple(
                                stringResource(R.string.simbot_kpi_avg_duration),
                                stringResource(R.string.simbot_duration_min, report.avgDurationMinutes.toInt()),
                                null
                            ),
                            Triple(stringResource(R.string.simbot_kpi_fees), formatUsd(report.totalFeesUsd, displayCurrency), null)
                        ),
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }

                item(key = "equity_curve") {
                    EquityCurveCard(
                        points = report.equityCurve,
                        displayCurrency = displayCurrency,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }

                if (report.byPillar.isNotEmpty()) {
                    item(key = "by_pillar") {
                        PillarEffectivenessCard(
                            rows = report.byPillar,
                            displayCurrency = displayCurrency,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                }

                val breakdownSections = listOf(
                    R.string.simbot_report_by_profile to report.byProfile,
                    R.string.simbot_report_by_score to report.byScoreBucket,
                    R.string.simbot_report_by_regime to report.byRegime,
                    R.string.simbot_report_by_style to report.bySetupStyle,
                    R.string.simbot_report_by_anchor to report.byAnchor,
                    R.string.simbot_report_by_direction to report.byDirection,
                    R.string.simbot_report_by_alert to report.bySmartAlert,
                    R.string.simbot_report_by_close_reason to report.byCloseReason,
                    R.string.simbot_report_by_integrity to report.bySessionIntegrity
                ).filter { it.second.isNotEmpty() }

                items(breakdownSections, key = { "section_${it.first}" }) { (titleRes, rows) ->
                    BreakdownCard(
                        title = stringResource(titleRes),
                        rows = rows,
                        displayCurrency = displayCurrency,
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }

                val closedTrades = report.filteredTrades
                    .filter { it.status == SimTradeStatus.CLOSED }
                    .sortedByDescending { it.closedAtMillis ?: it.createdAtMillis }
                if (closedTrades.isNotEmpty()) {
                    item(key = "trades_excursions_header") {
                        Text(
                            text = stringResource(R.string.simbot_report_trades_list),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp)
                                .padding(top = 4.dp)
                        )
                    }
                    items(closedTrades.take(40), key = { "rep_trade_${it.id}" }) { t ->
                        val openedLabel = stringResource(
                            R.string.simbot_order_opened_at,
                            t.createdAtMillis.toCompactDateTime()
                        )
                        val closedLabel = t.closedAtMillis?.let {
                            stringResource(R.string.simbot_order_closed_at, it.toCompactDateTime())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 840.dp)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${t.coinSymbol.uppercase(Locale.US)} · ${t.direction.name} · ${t.closeReason.shortLabel()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                Text(
                                    text = "Score ${t.entryScore} · MFE ${formatPct(t.mfePct)} · MAE ${formatPct(t.maePct)}",
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val terminalEvent = terminalEventByTradeId[t.id]
                                val eventPriceSummary = formatTerminalEventPriceSummary(t, terminalEvent, displayCurrency)
                                val terminalDetail = if (t.status == SimTradeStatus.CANCELLED || t.status == SimTradeStatus.EXPIRED) {
                                    terminalEvent?.detail?.takeIf { it.isNotBlank() }
                                } else {
                                    null
                                }
                                Text(
                                    text = if (closedLabel != null) "$openedLabel · $closedLabel" else openedLabel,
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (eventPriceSummary != null) {
                                    Text(
                                        text = "${formatSimPrice(t.avgEntryPrice, displayCurrency)} · $eventPriceSummary",
                                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (terminalDetail != null) {
                                    Text(
                                        text = terminalDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = formatSignedUsd(t.realizedPnlUsd, displayCurrency),
                                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                                fontWeight = FontWeight.Bold,
                                color = if (t.realizedPnlUsd >= 0.0) {
                                    MaterialTheme.colorScheme.scrim
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportKpiGrid(
    items: List<Triple<String, String, Boolean?>>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cols = when {
            maxWidth >= 680.dp -> 4
            maxWidth >= 460.dp -> 3
            else -> 2
        }
        val rows = items.chunked(cols)
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            rows.forEachIndexed { rowIdx, rowItems ->
                if (rowIdx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { (label, value, isPositive) ->
                        Column(
                            modifier = Modifier.weight(1f),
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
                                color = when (isPositive) {
                                    true -> MaterialTheme.colorScheme.scrim
                                    false -> MaterialTheme.colorScheme.error
                                    null -> MaterialTheme.colorScheme.surface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(cols - rowItems.size) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun EquityCurveCard(
    points: List<SimEquityPoint>,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val lineColor = MaterialTheme.colorScheme.scrim
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.simbot_report_equity_curve),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .drawWithCache {
                    val minVal = points.minOfOrNull { it.equityUsd } ?: 0.0
                    val maxVal = points.maxOfOrNull { it.equityUsd } ?: 1.0
                    val span = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
                    val path = Path()
                    if (points.size >= 2) {
                        points.forEachIndexed { idx, pt ->
                            val x = size.width * (idx.toFloat() / (points.size - 1))
                            val y = size.height * (1f - ((pt.equityUsd - minVal) / span).toFloat())
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                    }
                    onDrawBehind {
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, size.height * 0.5f),
                            end = Offset(size.width, size.height * 0.5f),
                            strokeWidth = 1f
                        )
                        if (points.size >= 2) {
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatUsd(points.firstOrNull()?.equityUsd ?: 0.0, displayCurrency),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatUsd(points.lastOrNull()?.equityUsd ?: 0.0, displayCurrency),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun PillarEffectivenessCard(
    rows: List<SimPillarEffectivenessRow>,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.simbot_report_by_pillar),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        rows.forEachIndexed { idx, row ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = row.pillarType.replace('_', ' '),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.simbot_report_pillar_aligned)} (${row.alignedCount}): ${formatPct(row.alignedWinRatePct)} · ${formatSignedUsd(row.alignedNetPnlUsd, displayCurrency)}",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.simbot_report_pillar_against)} (${row.againstOrNeutralCount}): ${formatPct(row.againstOrNeutralWinRatePct)} · ${formatSignedUsd(row.againstOrNeutralNetPnlUsd, displayCurrency)}",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun BreakdownCard(
    title: String,
    rows: List<SimBreakdownRow>,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        rows.forEachIndexed { idx, row ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.key.replace('_', ' '),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${row.tradeCount} trades · WR ${formatPct(row.winRatePct)} · PF ${String.format(Locale.US, "%.2f", row.profitFactor)}",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatSignedUsd(row.netPnlUsd, displayCurrency),
                    style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = if (row.netPnlUsd >= 0.0) {
                        MaterialTheme.colorScheme.scrim
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
