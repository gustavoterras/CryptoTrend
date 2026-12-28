package br.com.terras.app.coins.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.market.analysis.ConfluenceWaitReason
import br.com.terras.app.market.analysis.EntrySetupAnchor
import br.com.terras.app.market.analysis.EntrySetupDirection
import br.com.terras.app.market.analysis.EntrySetupStatus
import br.com.terras.app.market.analysis.EntrySetupStyle
import br.com.terras.app.market.analysis.TradingEntryPlan
import br.com.terras.app.market.analysis.TradingEntrySetup
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.abs

@Composable
internal fun ConfluenceIntelligenceAndSetupsBlock(
    entryPlan: TradingEntryPlan,
    buyColor: Color,
    sellColor: Color,
    priceFormatter: (Double) -> String
) {
    if (entryPlan.spotPrice <= 0.0 && entryPlan.waitReason == ConfluenceWaitReason.INSUFFICIENT_DATA) {
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_intelligence_block"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        val setups = entryPlan.setups
        if (setups.isEmpty()) {
            WaitStateNoticeCard(
                entryPlan = entryPlan,
                priceFormatter = priceFormatter
            )
        } else {
            val recommendedStyle = remember(setups) {
                setups.firstOrNull { it.isRecommended }?.style ?: setups.first().style
            }
            var selectedStyle by rememberSaveable { mutableStateOf(recommendedStyle) }
            LaunchedEffect(recommendedStyle) {
                if (setups.none { it.style == selectedStyle }) {
                    selectedStyle = recommendedStyle
                }
            }

            val selectedSetup = setups.firstOrNull { it.style == selectedStyle } ?: setups.first()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confluence_entry_setups_card"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.analysis_setup_section_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    if (selectedSetup.isRecommended) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("setup_recommended_badge")
                        ) {
                            Text(
                                text = stringResource(R.string.analysis_setup_recommended_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (setups.size > 1) {
                    val selectedIdx = setups.indexOfFirst { it.style == selectedSetup.style }.coerceAtLeast(0)
                    SegmentedControl(
                        items = setups.map { setup ->
                            when (setup.style) {
                                EntrySetupStyle.CONSERVATIVE_PULLBACK ->
                                    stringResource(R.string.analysis_setup_tab_conservative)
                                EntrySetupStyle.BREAKOUT_MOMENTUM ->
                                    stringResource(R.string.analysis_setup_tab_breakout)
                            }
                        },
                        defaultSelectedItemIndex = selectedIdx,
                        size = SegmentedControlSize.SMALL,
                        equalWidth = true,
                        itemTestTags = listOf("setup_tab_conservative", "setup_tab_breakout"),
                        modifier = Modifier.fillMaxWidth(),
                        onItemSelection = { idx ->
                            setups.getOrNull(idx)?.let { selectedStyle = it.style }
                        }
                    )
                }

                SetupDetailBody(
                    setup = selectedSetup,
                    atrPercent = entryPlan.atrPercent,
                    buyColor = buyColor,
                    sellColor = sellColor,
                    priceFormatter = priceFormatter
                )
            }
        }
    }
}

@Composable
private fun SetupDetailBody(
    setup: TradingEntrySetup,
    atrPercent: Double,
    buyColor: Color,
    sellColor: Color,
    priceFormatter: (Double) -> String
) {
    val isLong = setup.direction == EntrySetupDirection.LONG
    val dirAccent = if (isLong) buyColor else sellColor
    val dirTitle = when (setup.direction to setup.style) {
        EntrySetupDirection.LONG to EntrySetupStyle.CONSERVATIVE_PULLBACK ->
            stringResource(R.string.analysis_setup_dir_long_pullback)
        EntrySetupDirection.LONG to EntrySetupStyle.BREAKOUT_MOMENTUM ->
            stringResource(R.string.analysis_setup_dir_long_breakout)
        EntrySetupDirection.SHORT to EntrySetupStyle.CONSERVATIVE_PULLBACK ->
            stringResource(R.string.analysis_setup_dir_short_pullback)
        else ->
            stringResource(R.string.analysis_setup_dir_short_breakdown)
    }

    val rrFormatted = remember(setup.riskRewardRatio) {
        String.format(defaultContentLocale(), "%.1f", setup.riskRewardRatio)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dirTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = dirAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (setup.status == EntrySetupStatus.WAIT) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.analysis_setup_status_wait_pill),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.inversePrimary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(dirAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .testTag("setup_rr_badge")
                ) {
                    Text(
                        text = stringResource(R.string.analysis_setup_rr_badge, rrFormatted),
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = dirAccent
                    )
                }
            }
        }

        val entryLabel = stringResource(
            if (setup.isZoneRange) R.string.analysis_setup_label_entry_zone
            else R.string.analysis_setup_label_entry_trigger
        )
        val entryValueText = if (setup.isZoneRange) {
            "${priceFormatter(setup.entryLow)} – ${priceFormatter(setup.entryHigh)} (${formatSignedPct(setup.entryDistancePct)})"
        } else {
            "${priceFormatter(setup.entryTriggerPrice)} (${formatSignedPct(setup.entryDistancePct)})"
        }
        val stopValueText = "${priceFormatter(setup.stopLossPrice)} (${formatSignedPct(setup.stopDistancePct)})"
        val targetsValueText = "${priceFormatter(setup.target1Price)} (${formatSignedPct(setup.target1DistancePct)}) · ${priceFormatter(setup.target2Price)}"

        SetupLevelRow(
            label = entryLabel,
            value = entryValueText,
            valueColor = MaterialTheme.colorScheme.surface,
            testTag = "setup_entry_level"
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        SetupLevelRow(
            label = stringResource(R.string.analysis_setup_label_stop),
            value = stopValueText,
            valueColor = sellColor,
            testTag = "setup_stop_level"
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        SetupLevelRow(
            label = stringResource(R.string.analysis_setup_label_targets),
            value = targetsValueText,
            valueColor = buyColor,
            testTag = "setup_targets_level"
        )

        val anchorText = when (setup.anchor) {
            EntrySetupAnchor.ORDER_BOOK_WALL -> stringResource(R.string.analysis_setup_anchor_order_book)
            EntrySetupAnchor.VWAP -> stringResource(R.string.analysis_setup_anchor_vwap)
            EntrySetupAnchor.EMA_BAND -> stringResource(R.string.analysis_setup_anchor_ema)
            EntrySetupAnchor.EMA_FAST -> stringResource(R.string.analysis_setup_anchor_ema_fast)
            EntrySetupAnchor.KELTNER_CHANNEL -> stringResource(R.string.analysis_setup_anchor_keltner)
            EntrySetupAnchor.BOLLINGER_BAND -> stringResource(R.string.analysis_setup_anchor_bollinger)
            EntrySetupAnchor.ATR_VOLATILITY -> stringResource(
                R.string.analysis_setup_anchor_atr,
                String.format(defaultContentLocale(), "%.1f", atrPercent)
            )
        }
        val fullRationale = if (setup.requiresCvdConfirmation) {
            "$anchorText · ${stringResource(R.string.analysis_setup_confirm_cvd)}"
        } else {
            anchorText
        }
        Text(
            text = fullRationale,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun SetupLevelRow(
    label: String,
    value: String,
    valueColor: Color,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WaitStateNoticeCard(
    entryPlan: TradingEntryPlan,
    priceFormatter: (Double) -> String
) {
    val triggerPrice = entryPlan.waitPriceTrigger?.takeIf { it.isFinite() && it > 0.0 }
    val message = when (entryPlan.waitReason) {
        ConfluenceWaitReason.CONFLICT_DETECTED -> if (triggerPrice != null) {
            stringResource(R.string.analysis_setup_wait_conflict, priceFormatter(triggerPrice))
        } else {
            stringResource(R.string.analysis_setup_wait_conflict_generic)
        }
        ConfluenceWaitReason.OVEREXTENDED_PRICE -> if (triggerPrice != null) {
            stringResource(R.string.analysis_setup_wait_overextended, priceFormatter(triggerPrice))
        } else {
            stringResource(R.string.analysis_setup_wait_conflict_generic)
        }
        ConfluenceWaitReason.INSUFFICIENT_DATA ->
            stringResource(R.string.analysis_confluence_insufficient_notice)
        ConfluenceWaitReason.LOW_RISK_REWARD, null -> if (triggerPrice != null) {
            stringResource(R.string.analysis_setup_wait_rr, priceFormatter(triggerPrice))
        } else {
            stringResource(R.string.analysis_setup_wait_conflict_generic)
        }
    }

    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_wait_notice_card")
    )
}

private fun formatSignedPct(pct: Double): String {
    if (!pct.isFinite()) return "0.0%"
    val sign = if (pct >= 0.0) "+" else "-"
    return String.format(defaultContentLocale(), "%s%.1f%%", sign, abs(pct))
}
