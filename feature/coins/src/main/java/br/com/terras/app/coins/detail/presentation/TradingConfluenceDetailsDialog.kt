package br.com.terras.app.coins.detail.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.market.analysis.ConfluencePillarReason
import br.com.terras.app.market.analysis.ConfluencePillarResult
import br.com.terras.app.market.analysis.ConfluencePillarType
import br.com.terras.app.market.analysis.ConfluenceSmartAlert
import br.com.terras.app.market.analysis.MarketRegime
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingEntryPlan
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradingConfluenceDetailsBottomSheet(
    result: TradingConfluenceResult,
    verdictColor: Color,
    buyColor: Color,
    sellColor: Color,
    priceFormatter: (Double) -> String,
    fxRate: Double = 1.0,
    vsCurrency: String = "usd",
    eventTimestampMillis: Long? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val locale = defaultContentLocale()
    val activePillarsLabel = stringResource(
        R.string.analysis_confluence_active_pillars,
        result.activePillarCount,
        result.pillars.size
    )
    val recordedAtLabel = eventTimestampMillis?.let { millis ->
        val formattedTime = remember(millis, locale) {
            Instant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm:ss", locale))
        }
        stringResource(R.string.confluence_event_recorded_at, formattedTime)
    }
    val headerSubtitle = if (recordedAtLabel != null) {
        "$recordedAtLabel • $activePillarsLabel"
    } else {
        activePillarsLabel
    }

    val noticeMessage = when {
        result.activePillarCount < 2 -> stringResource(R.string.analysis_confluence_insufficient_notice)
        result.hasConflict -> stringResource(R.string.analysis_confluence_conflict_notice)
        result.isPartialData -> stringResource(
            R.string.analysis_confluence_partial_notice,
            result.activePillarCount
        )
        else -> null
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("confluence_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.analysis_confluence_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = headerSubtitle,
                    style = MaterialTheme.typography.bodySmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("confluence_details_subtitle")
                )
            }

            VerdictSummaryRow(
                result = result,
                verdictColor = verdictColor
            )

            if (noticeMessage != null) {
                Text(
                    text = noticeMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (result.hasConflict) {
                        MaterialTheme.colorScheme.inversePrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confluence_status_notice")
                )
            }

            if (result.activePillarCount >= 1) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                EventContextExplanationSection(
                    entryPlan = result.entryPlan,
                    buyColor = buyColor,
                    sellColor = sellColor
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                result.pillars.forEachIndexed { index, pillar ->
                    ConfluencePillarRow(
                        pillar = pillar,
                        buyColor = buyColor,
                        sellColor = sellColor,
                        fxRate = fxRate,
                        vsCurrency = vsCurrency
                    )
                    if (index != result.pillars.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            ConfluenceIntelligenceAndSetupsBlock(
                entryPlan = result.entryPlan,
                buyColor = buyColor,
                sellColor = sellColor,
                priceFormatter = priceFormatter
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = stringResource(R.string.analysis_confluence_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                lineHeight = 15.sp,
                modifier = Modifier.testTag("confluence_disclaimer_text")
            )
        }
    }
}

@Composable
private fun EventContextExplanationSection(
    entryPlan: TradingEntryPlan,
    buyColor: Color,
    sellColor: Color
) {
    val regimeTint = when (entryPlan.marketRegime) {
        MarketRegime.TRENDING_UP -> buyColor
        MarketRegime.TRENDING_DOWN -> sellColor
        MarketRegime.SQUEEZE_BREAKOUT -> MaterialTheme.colorScheme.scrim
        MarketRegime.RANGING -> MaterialTheme.colorScheme.surface
    }
    val regimeTitle = when (entryPlan.marketRegime) {
        MarketRegime.TRENDING_UP -> stringResource(R.string.analysis_confluence_regime_trending_up)
        MarketRegime.TRENDING_DOWN -> stringResource(R.string.analysis_confluence_regime_trending_down)
        MarketRegime.SQUEEZE_BREAKOUT -> stringResource(R.string.analysis_confluence_regime_squeeze)
        MarketRegime.RANGING -> stringResource(R.string.analysis_confluence_regime_ranging)
    }
    val regimeDescription = when (entryPlan.marketRegime) {
        MarketRegime.TRENDING_UP -> stringResource(R.string.confluence_regime_desc_trending_up)
        MarketRegime.TRENDING_DOWN -> stringResource(R.string.confluence_regime_desc_trending_down)
        MarketRegime.SQUEEZE_BREAKOUT -> stringResource(R.string.confluence_regime_desc_squeeze)
        MarketRegime.RANGING -> stringResource(R.string.confluence_regime_desc_ranging)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_event_context_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.confluence_event_context_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = regimeTitle,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = regimeTint
            )
            Text(
                text = regimeDescription,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }

        entryPlan.smartAlerts.forEach { alert ->
            val (labelRes, descRes, alertColor) = when (alert) {
                ConfluenceSmartAlert.SPOOFING_RISK -> Triple(
                    R.string.analysis_confluence_alert_spoofing,
                    R.string.confluence_alert_desc_spoofing,
                    sellColor
                )
                ConfluenceSmartAlert.SHORT_TRAP_RISK -> Triple(
                    R.string.analysis_confluence_alert_short_trap,
                    R.string.confluence_alert_desc_short_trap,
                    MaterialTheme.colorScheme.inversePrimary
                )
                ConfluenceSmartAlert.BUY_ABSORPTION -> Triple(
                    R.string.analysis_confluence_alert_buy_absorption,
                    R.string.confluence_alert_desc_buy_absorption,
                    buyColor
                )
                ConfluenceSmartAlert.SELL_ABSORPTION -> Triple(
                    R.string.analysis_confluence_alert_sell_absorption,
                    R.string.confluence_alert_desc_sell_absorption,
                    sellColor
                )
                ConfluenceSmartAlert.OVEREXTENDED_BUY -> Triple(
                    R.string.analysis_confluence_alert_overextended_buy,
                    R.string.confluence_alert_desc_overextended_buy,
                    MaterialTheme.colorScheme.inversePrimary
                )
                ConfluenceSmartAlert.OVEREXTENDED_SELL -> Triple(
                    R.string.analysis_confluence_alert_overextended_sell,
                    R.string.confluence_alert_desc_overextended_sell,
                    MaterialTheme.colorScheme.inversePrimary
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TimelineChip(text = stringResource(labelRes), accentColor = alertColor)
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun ConfluencePillarRow(
    pillar: ConfluencePillarResult,
    buyColor: Color,
    sellColor: Color,
    fxRate: Double,
    vsCurrency: String
) {
    val pillarTitle = when (pillar.type) {
        ConfluencePillarType.TECHNICAL -> stringResource(R.string.analysis_confluence_pillar_technical)
        ConfluencePillarType.ORDER_BOOK -> stringResource(R.string.analysis_confluence_pillar_order_book)
        ConfluencePillarType.EXECUTED_FLOW -> stringResource(R.string.analysis_confluence_pillar_executed_flow)
        ConfluencePillarType.WHALE_FLOW -> stringResource(R.string.analysis_confluence_pillar_whale_flow)
        ConfluencePillarType.SENTIMENT_MOMENTUM -> stringResource(R.string.analysis_confluence_pillar_sentiment)
    }

    val statusColor = when {
        !pillar.isAvailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        pillar.score >= 18 -> buyColor
        pillar.score <= -18 -> sellColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scoreText = when {
        !pillar.isAvailable -> "—"
        pillar.score > 0 -> "+${pillar.score}"
        else -> pillar.score.toString()
    }
    val weightBadge = if (pillar.isAvailable) {
        stringResource(R.string.analysis_confluence_weight_tag, pillar.effectiveWeightPercent)
    } else {
        stringResource(R.string.analysis_confluence_unavailable_tag)
    }
    val reasonText = formatConfluenceReason(
        reason = pillar.reason,
        fxRate = fxRate,
        vsCurrency = vsCurrency
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("confluence_pillar_${pillar.type.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pillarTitle,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (pillar.isAvailable) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = weightBadge,
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = scoreText,
                    style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }
        }

        Text(
            text = reasonText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun formatConfluenceReason(
    reason: ConfluencePillarReason,
    fxRate: Double,
    vsCurrency: String
): String {
    return when (reason) {
        ConfluencePillarReason.ChartLoading ->
            stringResource(R.string.analysis_confluence_reason_chart_loading)
        ConfluencePillarReason.ChartInsufficientData ->
            stringResource(R.string.analysis_confluence_reason_chart_insufficient)
        is ConfluencePillarReason.TechnicalSignal -> buildList {
            add(
                stringResource(
                    if (reason.emaBullish) R.string.analysis_confluence_reason_tech_ema_up
                    else R.string.analysis_confluence_reason_tech_ema_down
                )
            )
            add(stringResource(R.string.analysis_confluence_reason_tech_rsi, reason.rsiValue))
            if (reason.volumeConfirmed) {
                add(stringResource(R.string.analysis_confluence_reason_tech_vol))
            }
            if (reason.bollOverbought) {
                add(stringResource(R.string.analysis_confluence_reason_tech_boll_high))
            } else if (reason.bollOversold) {
                add(stringResource(R.string.analysis_confluence_reason_tech_boll_low))
            }
        }.joinToString(" · ")
        ConfluencePillarReason.OrderBookLoading ->
            stringResource(R.string.analysis_confluence_reason_ob_loading)
        ConfluencePillarReason.OrderBookUnavailable ->
            stringResource(R.string.analysis_confluence_reason_ob_unavailable)
        is ConfluencePillarReason.OrderBookImbalance -> buildList {
            add(
                stringResource(
                    R.string.analysis_confluence_reason_ob_imbalance,
                    reason.bidPercent,
                    reason.askPercent
                )
            )
            if (reason.hasNearbySupportWall) {
                add(stringResource(R.string.analysis_confluence_reason_ob_wall_support))
            }
            if (reason.hasNearbyResistanceWall) {
                add(stringResource(R.string.analysis_confluence_reason_ob_wall_resistance))
            }
        }.joinToString(" · ")
        ConfluencePillarReason.ExecutedFlowLoading ->
            stringResource(R.string.analysis_confluence_reason_cvd_loading)
        ConfluencePillarReason.ExecutedFlowUnavailable ->
            stringResource(R.string.analysis_confluence_reason_cvd_unavailable)
        is ConfluencePillarReason.ExecutedFlowSummary -> {
            val netSign = if (reason.cvdDeltaUsd >= 0.0) "+" else "-"
            val whaleSign = if (reason.whaleCvdUsd >= 0.0) "+" else "-"
            val netText = "$netSign${
                WhaleFlowCalculator.formatCompactCurrency(
                    amount = abs(reason.cvdDeltaUsd),
                    usdToLocalRate = fxRate,
                    vsCurrency = vsCurrency
                )
            }"
            val whaleText = "$whaleSign${
                WhaleFlowCalculator.formatCompactCurrency(
                    amount = abs(reason.whaleCvdUsd),
                    usdToLocalRate = fxRate,
                    vsCurrency = vsCurrency
                )
            }"
            val base = stringResource(
                R.string.analysis_confluence_reason_cvd_summary,
                netText,
                whaleText,
                reason.tradesPerMinute
            )
            if (reason.hasSweep) {
                val sweepLabel = stringResource(
                    if (reason.sweepIsBuy) R.string.analysis_confluence_reason_cvd_sweep_buy
                    else R.string.analysis_confluence_reason_cvd_sweep_sell
                )
                "$base · $sweepLabel"
            } else {
                base
            }
        }
        ConfluencePillarReason.WhaleFlowLoading ->
            stringResource(R.string.analysis_confluence_reason_whale_loading)
        ConfluencePillarReason.WhaleFlowUnavailable ->
            stringResource(R.string.analysis_confluence_reason_whale_unavailable)
        is ConfluencePillarReason.WhaleFlowImbalance ->
            stringResource(
                R.string.analysis_confluence_reason_whale_flow,
                reason.outflowPercent,
                reason.inflowPercent,
                reason.txCount
            )
        ConfluencePillarReason.SentimentUnavailable ->
            stringResource(R.string.analysis_confluence_reason_sentiment_unavailable)
        is ConfluencePillarReason.SentimentMomentumSummary -> {
            val formattedChange = String.format(
                defaultContentLocale(),
                "%s%.1f%%",
                if (reason.dominantChangePercent >= 0.0) "+" else "-",
                abs(reason.dominantChangePercent)
            )
            val bullishVotesPercent = reason.bullishVotesPercent
            val base = if (bullishVotesPercent != null) {
                stringResource(
                    R.string.analysis_confluence_reason_sentiment_summary,
                    reason.dominantPeriodLabel,
                    formattedChange,
                    bullishVotesPercent
                )
            } else {
                stringResource(
                    R.string.analysis_confluence_reason_sentiment_period_only,
                    reason.dominantPeriodLabel,
                    formattedChange
                )
            }
            if (reason.extremeCaution) {
                "$base · ${stringResource(R.string.analysis_confluence_reason_sentiment_extreme)}"
            } else {
                base
            }
        }
    }
}
