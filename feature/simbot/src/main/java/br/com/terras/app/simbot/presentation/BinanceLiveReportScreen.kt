package br.com.terras.app.simbot.presentation

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import br.com.terras.app.simbot.binance.execution.BinanceAssetFilter
import br.com.terras.app.simbot.binance.execution.BinanceLiveAccountSnapshot
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.domain.SimTradeStatus
import java.util.Locale

private enum class BinanceReportQuickFilter { ALL, CONTINUOUS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinanceLiveReportScreen(
    onBackPress: () -> Unit,
    viewModel: BinanceLiveViewModel = hiltViewModel()
) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    val filter by viewModel.reportFilter.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val healthStatus by viewModel.healthStatus.collectAsStateWithLifecycle()
    val snapshot by viewModel.accountSnapshot.collectAsStateWithLifecycle()
    val liveTrades by viewModel.liveTrades.collectAsStateWithLifecycle()
    val terminalEventByTradeId by viewModel.terminalEventByTradeId.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.binance_report_export_chooser)

    fun shareExport(content: String, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    val activeQuickFilter = if (filter.onlyContinuousSessions) {
        BinanceReportQuickFilter.CONTINUOUS
    } else {
        BinanceReportQuickFilter.ALL
    }

    val relevantSymbols = remember(vaultState.trackedCoins, liveTrades) {
        BinanceAssetFilter.filterRelevantSymbols(vaultState.trackedCoins, liveTrades)
    }
    val openPositionsCount = remember(liveTrades) {
        liveTrades.count { it.status.isPositionOpen }
    }
    val filteredOrdersCount = remember(snapshot?.openOrders, relevantSymbols) {
        BinanceAssetFilter.filterOrdersBySymbols(snapshot?.openOrders.orEmpty(), relevantSymbols).size
    }
    val filteredOcosCount = remember(snapshot?.openOrderLists, relevantSymbols) {
        BinanceAssetFilter.filterOcoListsBySymbols(snapshot?.openOrderLists.orEmpty(), relevantSymbols).size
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
                        SimBadgePill(text = stringResource(R.string.binance_badge_spot_long))
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackPress,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("binance_report_back_button")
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
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("binance_export_csv_button")
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_action_export_csv),
                            color = MaterialTheme.colorScheme.scrim,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = { shareExport(viewModel.exportJson(), "application/json") },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("binance_export_json_button")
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
                .testTag("binance_report_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = AppTopSpacing.ContentTopPadding,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "integration_monitoring") {
                BinanceIntegrationMonitoringSection(
                    vaultState = vaultState,
                    healthStatus = healthStatus,
                    snapshot = snapshot,
                    openPositionsCount = openPositionsCount,
                    openOrdersCount = filteredOrdersCount,
                    openOcosCount = filteredOcosCount,
                    isBusy = isBusy,
                    displayCurrency = displayCurrency,
                    onSyncNow = viewModel::reconcileNow,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }

            item(key = "filters") {
                OptionChipGroup(
                    items = listOf(
                        OptionChipItem(
                            BinanceReportQuickFilter.ALL,
                            stringResource(R.string.simbot_report_filter_all),
                            testTag = "binance_filter_all"
                        ),
                        OptionChipItem(
                            BinanceReportQuickFilter.CONTINUOUS,
                            stringResource(R.string.simbot_report_filter_continuous),
                            testTag = "binance_filter_continuous"
                        )
                    ),
                    selectedValue = activeQuickFilter,
                    onSelect = { selected ->
                        viewModel.updateReportFilter {
                            when (selected) {
                                BinanceReportQuickFilter.ALL -> it.copy(onlyContinuousSessions = false)
                                BinanceReportQuickFilter.CONTINUOUS -> it.copy(onlyContinuousSessions = true)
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
                    allTrades = liveTrades,
                    filter = filter,
                    displayCurrency = displayCurrency,
                    onApplyDateRange = { start, end ->
                        viewModel.updateReportFilter {
                            it.copy(startTimeMillis = start, endTimeMillis = end)
                        }
                    },
                    testTagPrefix = "binance",
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }

            if (report.totalClosedTrades == 0) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.binance_report_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.binance_report_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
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

                items(breakdownSections, key = { "bin_section_${it.first}" }) { (titleRes, rows) ->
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
                    items(closedTrades.take(40), key = { "bin_rep_trade_${it.id}" }) { t ->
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
private fun BinanceIntegrationMonitoringSection(
    vaultState: BinanceVaultState,
    healthStatus: BinanceHealthStatus,
    snapshot: BinanceLiveAccountSnapshot?,
    openPositionsCount: Int,
    openOrdersCount: Int,
    openOcosCount: Int,
    isBusy: Boolean,
    displayCurrency: SimDisplayCurrency,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connectionPair: Pair<String, Boolean?> = when (healthStatus) {
        is BinanceHealthStatus.Online -> stringResource(R.string.binance_online_label) to true
        is BinanceHealthStatus.Reconnecting -> stringResource(R.string.binance_reconnecting_label, healthStatus.attempt) to null
        is BinanceHealthStatus.RateLimited -> stringResource(R.string.binance_rate_limited_label, healthStatus.retryAfterSeconds) to null
        is BinanceHealthStatus.Desynced -> stringResource(R.string.binance_desynced_label) to false
        is BinanceHealthStatus.KeyInvalid -> stringResource(R.string.binance_key_invalid_label) to false
        is BinanceHealthStatus.EmergencyCloseTriggered -> healthStatus.reason to false
        BinanceHealthStatus.Disconnected -> stringResource(R.string.binance_paused_label) to null
    }
    val syncedMillis = snapshot?.syncedAtMillis?.takeIf { it > 0L } ?: vaultState.lastReconciledAtMillis
    val lastSyncLabel = syncedMillis?.toCompactDateTime()
        ?: stringResource(R.string.binance_report_never_synced)
    val monitoredSymbols = remember(vaultState.trackedCoins) {
        vaultState.trackedCoins
            .map { it.symbol.ifBlank { it.coinId }.uppercase(Locale.US) }
            .distinct()
            .joinToString(", ")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("binance_report_integration_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.binance_report_integration_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            TextButton(
                onClick = onSyncNow,
                enabled = !isBusy,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("binance_report_sync_button")
            ) {
                Text(
                    text = stringResource(R.string.binance_report_sync_now),
                    color = MaterialTheme.colorScheme.scrim,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        ReportKpiGrid(
            items = listOf(
                Triple(stringResource(R.string.binance_report_connection_label), connectionPair.first, connectionPair.second),
                Triple(
                    stringResource(R.string.binance_report_bot_status_label),
                    if (vaultState.isLiveBotActive) {
                        "${stringResource(R.string.binance_report_bot_active)} · ${vaultState.profile.displayLabel()}"
                    } else {
                        "${stringResource(R.string.binance_report_bot_paused)} · ${vaultState.profile.displayLabel()}"
                    },
                    if (vaultState.isLiveBotActive) true else null
                ),
                Triple(
                    stringResource(R.string.binance_report_signature_label),
                    "${vaultState.signatureType.displayLabel} (****${vaultState.keyFingerprint.takeLast(4).ifBlank { "----" }})",
                    null
                ),
                Triple(stringResource(R.string.binance_report_last_sync_label), lastSyncLabel, null),
                Triple(
                    stringResource(R.string.binance_report_free_usdt_label, vaultState.resolvedQuoteAsset.symbol),
                    formatUsd(snapshot?.activeFreeQuote ?: 0.0, displayCurrency),
                    null
                ),
                Triple(
                    stringResource(R.string.binance_report_locked_usdt_label, vaultState.resolvedQuoteAsset.symbol),
                    formatUsd(snapshot?.activeLockedQuote ?: 0.0, displayCurrency),
                    null
                ),
                Triple(
                    stringResource(R.string.binance_cap_label),
                    formatUsd(vaultState.maxAllocatedCapitalUsd, displayCurrency),
                    null
                ),
                Triple(
                    stringResource(R.string.binance_report_active_orders_label),
                    stringResource(
                        R.string.binance_report_active_orders_value,
                        openPositionsCount,
                        openOrdersCount,
                        openOcosCount
                    ),
                    null
                )
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.binance_report_monitored_coins_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = monitoredSymbols.ifBlank { stringResource(R.string.simbot_no_coin_selected) },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (monitoredSymbols.isNotBlank()) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.error
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
        }

        Text(
            text = stringResource(R.string.binance_report_usd_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
