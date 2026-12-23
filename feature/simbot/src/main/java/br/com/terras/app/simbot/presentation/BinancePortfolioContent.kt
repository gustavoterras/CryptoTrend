package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.toCompactDateTime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AppTabBar
import br.com.terras.app.dsm.ui.component.AppTabItem
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.binance.execution.BinanceAssetBalanceUi
import br.com.terras.app.simbot.binance.network.BinanceOcoResponse
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.domain.SimulatedTrade

@Composable
fun BinancePortfolioContent(
    topPadding: Dp,
    showControlSheet: Boolean,
    onDismissControlSheet: () -> Unit,
    onVaultRevoked: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BinanceLiveViewModel = hiltViewModel()
) {
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val healthStatus by viewModel.healthStatus.collectAsStateWithLifecycle()
    val snapshot by viewModel.accountSnapshot.collectAsStateWithLifecycle()
    val liveTrades by viewModel.liveTrades.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()

    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }

    val totalUsdt = snapshot?.totalUsdtBalance ?: 0.0
    val freeUsdt = snapshot?.freeUsdt ?: 0.0
    val lockedUsdt = snapshot?.lockedUsdt ?: 0.0

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .testTag("binance_portfolio_list"),
            contentPadding = PaddingValues(
                top = topPadding + AppTopSpacing.ContentTopPadding,
                bottom = AppBottomSpacing.BottomActionPadding + 88.dp,
                start = 18.dp,
                end = 18.dp
            )
        ) {
            item(key = "binance_hero") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_binance_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.inversePrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.binance_total_balance_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.binance_badge_spot_long),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    OdometerText(
                        text = formatUsd(totalUsdt, displayCurrency),
                        style = MaterialTheme.typography.headlineLarge.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.surface
                    )

                    HealthStatusLine(
                        healthStatus = healthStatus,
                        isLiveBotActive = vaultState.isLiveBotActive,
                        lastReconciledAtMillis = vaultState.lastReconciledAtMillis
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricMiniColumn(
                            label = stringResource(R.string.binance_free_label),
                            value = formatUsd(freeUsdt, displayCurrency)
                        )
                        MetricMiniColumn(
                            label = stringResource(R.string.binance_locked_label),
                            value = formatUsd(lockedUsdt, displayCurrency)
                        )
                        MetricMiniColumn(
                            label = stringResource(R.string.binance_cap_label),
                            value = formatUsd(vaultState.maxAllocatedCapitalUsd, displayCurrency)
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(6.dp))

                    AppTabBar(
                        tabs = listOf(
                            AppTabItem(
                                title = stringResource(R.string.binance_subtab_assets),
                                testTag = "binance_subtab_assets"
                            ),
                            AppTabItem(
                                title = stringResource(R.string.binance_subtab_orders),
                                testTag = "binance_subtab_orders"
                            ),
                            AppTabItem(
                                title = stringResource(R.string.binance_subtab_history),
                                testTag = "binance_subtab_history"
                            )
                        ),
                        selectedTabIndex = selectedSubTab,
                        onSelectTab = { selectedSubTab = it }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            when (selectedSubTab) {
                0 -> {
                    val balances = snapshot?.balances.orEmpty()
                    if (balances.isEmpty()) {
                        item(key = "empty_assets") {
                            EmptyHintRow(text = stringResource(R.string.binance_empty_assets))
                        }
                    } else {
                        itemsIndexed(balances, key = { _, b -> "bal_${b.asset}" }) { index, balance ->
                            BalanceFlatRow(balance = balance)
                            if (index < balances.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
                1 -> {
                    val ocos = snapshot?.openOrderLists.orEmpty()
                    val openOrders = snapshot?.openOrders.orEmpty()
                    if (ocos.isEmpty() && openOrders.isEmpty()) {
                        item(key = "empty_orders") {
                            EmptyHintRow(text = stringResource(R.string.binance_empty_orders))
                        }
                    } else {
                        itemsIndexed(ocos, key = { _, o -> "oco_${o.orderListId}" }) { index, oco ->
                            OcoFlatRow(
                                oco = oco,
                                onCancel = { sym, id -> viewModel.cancelOcoList(sym, id) }
                            )
                            if (index < ocos.lastIndex || openOrders.isNotEmpty()) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        itemsIndexed(openOrders, key = { _, o -> "ord_${o.clientOrderId}" }) { index, order ->
                            OpenOrderFlatRow(
                                order = order,
                                onCancel = { sym, cid -> viewModel.cancelOrder(sym, cid) }
                            )
                            if (index < openOrders.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
                else -> {
                    if (liveTrades.isEmpty()) {
                        item(key = "empty_history") {
                            EmptyHintRow(text = stringResource(R.string.binance_empty_history))
                        }
                    } else {
                        itemsIndexed(liveTrades, key = { _, t -> "live_${t.id}" }) { index, trade ->
                            LiveTradeHistoryRow(trade = trade, displayCurrency = displayCurrency)
                            if (index < liveTrades.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showControlSheet) {
        BinanceControlSheet(
            vaultState = vaultState,
            displayCurrency = displayCurrency,
            isBusy = isBusy,
            onReconcileNow = viewModel::reconcileNow,
            onToggleActive = viewModel::toggleLiveEntries,
            onUpdateMaxCapital = viewModel::updateMaxCapital,
            onEmergencyCloseAll = { viewModel.emergencyCloseAll() },
            onRevokeVault = { viewModel.revokeVault(onRevoked = onVaultRevoked) },
            onDismiss = onDismissControlSheet
        )
    }
}

@Composable
private fun HealthStatusLine(
    healthStatus: BinanceHealthStatus,
    isLiveBotActive: Boolean,
    lastReconciledAtMillis: Long?
) {
    val (dotColor, label) = when (healthStatus) {
        is BinanceHealthStatus.Online -> if (isLiveBotActive) {
            MaterialTheme.colorScheme.scrim to stringResource(R.string.binance_online_label)
        } else {
            MaterialTheme.colorScheme.inversePrimary to stringResource(R.string.binance_paused_label)
        }
        is BinanceHealthStatus.Reconnecting ->
            MaterialTheme.colorScheme.inversePrimary to stringResource(R.string.binance_reconnecting_label, healthStatus.attempt)
        is BinanceHealthStatus.RateLimited ->
            MaterialTheme.colorScheme.inversePrimary to stringResource(R.string.binance_rate_limited_label, healthStatus.retryAfterSeconds)
        is BinanceHealthStatus.Desynced ->
            MaterialTheme.colorScheme.error to stringResource(R.string.binance_desynced_label)
        is BinanceHealthStatus.KeyInvalid ->
            MaterialTheme.colorScheme.error to stringResource(R.string.binance_key_invalid_label)
        is BinanceHealthStatus.EmergencyCloseTriggered ->
            MaterialTheme.colorScheme.error to healthStatus.reason
        BinanceHealthStatus.Disconnected ->
            MaterialTheme.colorScheme.onSurfaceVariant to stringResource(R.string.binance_paused_label)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = dotColor
        )
        lastReconciledAtMillis?.let { ts ->
            Text(
                text = "· " + stringResource(R.string.binance_last_synced, ts.toCompactDateTime()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricMiniColumn(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun BalanceFlatRow(balance: BinanceAssetBalanceUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = balance.asset,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = balance.total.formatCryptoQuantity(),
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            if (balance.locked > 0.0) {
                Text(
                    text = "${stringResource(R.string.binance_locked_label)}: ${balance.locked.formatCryptoQuantity()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inversePrimary
                )
            }
        }
    }
}

@Composable
private fun OcoFlatRow(
    oco: BinanceOcoResponse,
    onCancel: (symbol: String, orderListId: Long) -> Unit
) {
    val pair = oco.orders.firstOrNull()?.symbol.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pair,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = stringResource(R.string.binance_oco_badge, oco.orderListId),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inversePrimary
            )
        }
        if (pair.isNotBlank()) {
            TextButton(
                onClick = { onCancel(pair, oco.orderListId) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("binance_cancel_oco_${oco.orderListId}")
            ) {
                Text(
                    text = stringResource(R.string.binance_cancel_order),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun OpenOrderFlatRow(
    order: BinanceOrderResponse,
    onCancel: (symbol: String, clientOrderId: String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${order.symbol} · ${order.side} ${order.type}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = "${order.origQty} @ ${order.price}",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = { onCancel(order.symbol, order.clientOrderId) },
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("binance_cancel_order_${order.clientOrderId}")
        ) {
            Text(
                text = stringResource(R.string.binance_cancel_order),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun LiveTradeHistoryRow(
    trade: SimulatedTrade,
    displayCurrency: SimDisplayCurrency
) {
    val pnlColor = when {
        trade.realizedPnlUsd > 0.0 -> MaterialTheme.colorScheme.scrim
        trade.realizedPnlUsd < 0.0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${trade.coinSymbol} · LONG",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = trade.createdAtMillis.toCompactDateTime(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = formatSignedUsd(trade.realizedPnlUsd, displayCurrency),
            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = pnlColor
        )
    }
}

@Composable
private fun EmptyHintRow(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
