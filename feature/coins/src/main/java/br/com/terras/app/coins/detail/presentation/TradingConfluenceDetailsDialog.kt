package br.com.terras.app.coins.detail.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ConfluencePillarReason
import br.com.terras.app.coins.detail.domain.ConfluencePillarResult
import br.com.terras.app.coins.detail.domain.ConfluencePillarType
import br.com.terras.app.coins.detail.domain.TradingConfluenceResult
import br.com.terras.app.coins.detail.domain.TradingHorizon
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradingConfluenceDetailsBottomSheet(
    result: TradingConfluenceResult,
    selectedHorizon: TradingHorizon,
    verdictColor: Color,
    buyColor: Color,
    sellColor: Color,
    onCreateAlertClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val horizonLabel = stringResource(
        when (selectedHorizon) {
            TradingHorizon.SHORT_TERM -> R.string.analysis_confluence_horizon_short
            TradingHorizon.SWING -> R.string.analysis_confluence_horizon_swing
        }
    )
    val activePillarsLabel = stringResource(
        R.string.analysis_confluence_active_pillars,
        result.activePillarCount,
        result.pillars.size
    )
    val noticeMessage = when {
        result.activePillarCount < 2 -> stringResource(R.string.analysis_confluence_insufficient_notice)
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
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.analysis_confluence_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = "$horizonLabel · $activePillarsLabel",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            VerdictSummaryRow(
                result = result,
                verdictColor = verdictColor
            )

            if (noticeMessage != null) {
                val dotTint = if (result.hasConflict) {
                    MaterialTheme.colorScheme.inversePrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confluence_status_notice"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotTint)
                    )
                    Text(
                        text = noticeMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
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
                        sellColor = sellColor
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

            Text(
                text = stringResource(R.string.analysis_confluence_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                lineHeight = 15.sp,
                modifier = Modifier.testTag("confluence_disclaimer_text")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onCreateAlertClick != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onCreateAlertClick()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("confluence_details_create_alert_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_notifications_active_24dp),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.scrim,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.alert_confluence_create_from_signal_cta),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("confluence_details_sheet_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.analysis_help_got_it),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfluencePillarRow(
    pillar: ConfluencePillarResult,
    buyColor: Color,
    sellColor: Color
) {
    val pillarTitle = when (pillar.type) {
        ConfluencePillarType.TECHNICAL -> stringResource(R.string.analysis_confluence_pillar_technical)
        ConfluencePillarType.ORDER_BOOK -> stringResource(R.string.analysis_confluence_pillar_order_book)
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
    val reasonText = formatConfluenceReason(pillar.reason)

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
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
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
                    overflow = TextOverflow.Ellipsis
                )
            }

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
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp)
        )
    }
}

@Composable
private fun formatConfluenceReason(reason: ConfluencePillarReason): String {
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
                br.com.terras.app.common.defaultContentLocale(),
                "%s%.1f%%",
                if (reason.dominantChangePercent >= 0.0) "+" else "-",
                abs(reason.dominantChangePercent)
            )
            val base = if (reason.bullishVotesPercent != null) {
                stringResource(
                    R.string.analysis_confluence_reason_sentiment_summary,
                    reason.dominantPeriodLabel,
                    formattedChange,
                    reason.bullishVotesPercent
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
