package br.com.terras.app.coins.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ConfluenceSmartAlert
import br.com.terras.app.coins.detail.domain.ConfluenceTimelineEvent
import br.com.terras.app.coins.detail.domain.MarketRegime
import br.com.terras.app.coins.detail.domain.TradingVerdict
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val MAX_VISIBLE_TIMELINE_EVENTS = 5

@Composable
internal fun ConfluenceTimelineCard(
    events: List<ConfluenceTimelineEvent>,
    buyColor: Color,
    sellColor: Color,
    priceFormatter: (Double) -> String,
    fxRate: Double = 1.0,
    vsCurrency: String = "usd",
    modifier: Modifier = Modifier
) {
    val visibleEvents = remember(events) {
        events.filter { it.verdict != TradingVerdict.NEUTRAL }
    }
    var selectedEventId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedEventForDetails = remember(visibleEvents, selectedEventId) {
        selectedEventId?.let { id -> visibleEvents.firstOrNull { it.id == id } }
    }
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val railColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.80f)
    val locale = defaultContentLocale()
    val timeFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("HH:mm:ss", locale)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("confluence_timeline_section")
    ) {
        if (visibleEvents.isEmpty()) {
            Text(
                text = stringResource(R.string.confluence_timeline_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("confluence_timeline_empty")
            )
        } else {
            val tapDetailsLabel = stringResource(R.string.confluence_timeline_tap_details)
            val displayedEvents = remember(visibleEvents) {
                visibleEvents.take(MAX_VISIBLE_TIMELINE_EVENTS)
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = dividerColor,
                modifier = Modifier.padding(bottom = 2.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confluence_timeline_list")
            ) {
                displayedEvents.forEachIndexed { index, event ->
                    val isFirst = index == 0
                    val isLast = index == displayedEvents.lastIndex
                    val eventColor = when (event.verdict) {
                        TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> buyColor
                        TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> sellColor
                        TradingVerdict.NEUTRAL -> neutralColor
                    }
                    val verdictLabel = when (event.verdict) {
                        TradingVerdict.STRONG_BUY -> stringResource(R.string.analysis_confluence_verdict_strong_buy)
                        TradingVerdict.BUY -> stringResource(R.string.analysis_confluence_verdict_buy)
                        TradingVerdict.NEUTRAL -> stringResource(R.string.analysis_confluence_verdict_neutral)
                        TradingVerdict.SELL -> stringResource(R.string.analysis_confluence_verdict_sell)
                        TradingVerdict.STRONG_SELL -> stringResource(R.string.analysis_confluence_verdict_strong_sell)
                    }
                    val formattedTime = remember(event.timestampMillis, timeFormatter) {
                        Instant.ofEpochMilli(event.timestampMillis)
                            .atZone(ZoneId.systemDefault())
                            .format(timeFormatter)
                    }
                    val signedScore = if (event.score > 0) "+${event.score}" else event.score.toString()

                    val regimeLabel = when (event.entryPlan.marketRegime) {
                        MarketRegime.TRENDING_UP -> stringResource(R.string.analysis_confluence_regime_trending_up)
                        MarketRegime.TRENDING_DOWN -> stringResource(R.string.analysis_confluence_regime_trending_down)
                        MarketRegime.SQUEEZE_BREAKOUT -> stringResource(R.string.analysis_confluence_regime_squeeze)
                        MarketRegime.RANGING -> stringResource(R.string.analysis_confluence_regime_ranging)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .heightIn(min = 48.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = tapDetailsLabel,
                                onClick = { selectedEventId = event.id }
                            )
                            .testTag("confluence_timeline_item_${event.id}"),
                        verticalAlignment = Alignment.Top
                    ) {
                        // 1. Compact timestamp first
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall.merge(
                                TextStyle(fontFeatureSettings = "tnum")
                            ),
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (isFirst) 0.90f else 0.72f
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .widthIn(min = 48.dp)
                                .padding(top = 11.5.dp)
                        )

                        // 2. Minimal vertical timeline rail with a single crisp indicator
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .fillMaxHeight()
                                .drawBehind {
                                    if (displayedEvents.size > 1) {
                                        val centerX = size.width / 2f
                                        val nodeCenterY = 18.dp.toPx()
                                        val lineStartY = if (isFirst) nodeCenterY else 0f
                                        val lineEndY = if (isLast) nodeCenterY else size.height
                                        if (lineEndY > lineStartY) {
                                            drawLine(
                                                color = railColor,
                                                start = Offset(centerX, lineStartY),
                                                end = Offset(centerX, lineEndY),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }
                                    }
                                },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 15.5.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(eventColor)
                            )
                        }

                        // 3. Clean Title (Verdict + Score) -> Subtitle (Regime) -> Dot-free Alert Chips
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = verdictLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = eventColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = signedScore,
                                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                                            fontWeight = FontWeight.Bold,
                                            color = eventColor
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = regimeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (event.entryPlan.smartAlerts.isNotEmpty()) {
                                    @OptIn(ExperimentalLayoutApi::class)
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        event.entryPlan.smartAlerts.forEach { alert ->
                                            val (labelRes, alertColor) = when (alert) {
                                                ConfluenceSmartAlert.SPOOFING_RISK ->
                                                    R.string.analysis_confluence_alert_spoofing to sellColor
                                                ConfluenceSmartAlert.SHORT_TRAP_RISK ->
                                                    R.string.analysis_confluence_alert_short_trap to MaterialTheme.colorScheme.inversePrimary
                                                ConfluenceSmartAlert.BUY_ABSORPTION ->
                                                    R.string.analysis_confluence_alert_buy_absorption to buyColor
                                                ConfluenceSmartAlert.SELL_ABSORPTION ->
                                                    R.string.analysis_confluence_alert_sell_absorption to sellColor
                                                ConfluenceSmartAlert.OVEREXTENDED_BUY ->
                                                    R.string.analysis_confluence_alert_overextended_buy to MaterialTheme.colorScheme.inversePrimary
                                                ConfluenceSmartAlert.OVEREXTENDED_SELL ->
                                                    R.string.analysis_confluence_alert_overextended_sell to MaterialTheme.colorScheme.inversePrimary
                                            }
                                            TimelineChip(text = stringResource(labelRes), accentColor = alertColor)
                                        }
                                    }
                                }
                            }

                            if (!isLast) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = dividerColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEventForDetails?.let { event ->
        val eventAccentColor = when (event.verdict) {
            TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> buyColor
            TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> sellColor
            TradingVerdict.NEUTRAL -> neutralColor
        }
        TradingConfluenceDetailsBottomSheet(
            result = event.result,
            verdictColor = eventAccentColor,
            buyColor = buyColor,
            sellColor = sellColor,
            priceFormatter = priceFormatter,
            fxRate = fxRate,
            vsCurrency = vsCurrency,
            eventTimestampMillis = event.timestampMillis,
            onDismiss = { selectedEventId = null }
        )
    }
}

@Composable
internal fun TimelineChip(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accentColor.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
