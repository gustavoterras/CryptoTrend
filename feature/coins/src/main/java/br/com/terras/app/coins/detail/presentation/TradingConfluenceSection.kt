package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.coins.detail.domain.TradingConfluenceResult
import br.com.terras.app.coins.detail.domain.TradingHorizon
import br.com.terras.app.coins.detail.domain.TradingVerdict
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle

@Composable
internal fun TradingConfluenceSection(
    result: TradingConfluenceResult,
    selectedHorizon: TradingHorizon,
    onSelectHorizon: (TradingHorizon) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
    hasActiveConfluenceAlerts: Boolean = false,
    onCreateAlertClick: (() -> Unit)? = null
) {
    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant
    var showDetailsDialog by rememberSaveable { mutableStateOf(false) }

    val verdictAccentColor by animateColorAsState(
        targetValue = when (result.verdict) {
            TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> buyColor
            TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> sellColor
            TradingVerdict.NEUTRAL -> neutralColor
        },
        animationSpec = tween(durationMillis = 220),
        label = "confluenceVerdictColor"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .testTag("analysis_confluence_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnalysisSectionHeader(
            title = stringResource(R.string.analysis_confluence_title),
            helpTopic = AnalysisHelpTopic.CONFLUENCE_SIGNAL,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_show_chart_24dp,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.analysis_confluence_active_pillars,
                            result.activePillarCount,
                            result.pillars.size
                        ),
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("confluence_active_pillars_label")
                    )
                    if (onCreateAlertClick != null) {
                        IconButton(
                            onClick = onCreateAlertClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("confluence_create_alert_button")
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (hasActiveConfluenceAlerts) {
                                        R.drawable.ic_notifications_active_24dp
                                    } else {
                                        R.drawable.ic_notifications_24dp
                                    }
                                ),
                                contentDescription = stringResource(R.string.alert_confluence_create_from_signal_cd),
                                tint = if (hasActiveConfluenceAlerts) {
                                    MaterialTheme.colorScheme.scrim
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        )

        TradingHorizonSelector(
            selectedHorizon = selectedHorizon,
            onSelectHorizon = onSelectHorizon
        )

        if (result.isLoadingInitial) {
            TradingConfluenceSkeleton()
        } else {
            VerdictSummaryRow(
                result = result,
                verdictColor = verdictAccentColor
            )

            ConfluenceBipolarGauge(
                score = result.score,
                buyColor = buyColor,
                sellColor = sellColor,
                markerColor = verdictAccentColor,
                onClick = { showDetailsDialog = true }
            )
        }
    }

    if (showDetailsDialog && !result.isLoadingInitial) {
        TradingConfluenceDetailsBottomSheet(
            result = result,
            selectedHorizon = selectedHorizon,
            verdictColor = verdictAccentColor,
            buyColor = buyColor,
            sellColor = sellColor,
            onCreateAlertClick = onCreateAlertClick,
            onDismiss = { showDetailsDialog = false }
        )
    }
}

@Composable
private fun TradingHorizonSelector(
    selectedHorizon: TradingHorizon,
    onSelectHorizon: (TradingHorizon) -> Unit
) {
    val trackShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(MaterialTheme.colorScheme.tertiary)
            .padding(3.dp)
            .testTag("confluence_horizon_selector"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TradingHorizonOption(
            label = stringResource(R.string.analysis_confluence_horizon_short),
            isSelected = selectedHorizon == TradingHorizon.SHORT_TERM,
            onClick = { onSelectHorizon(TradingHorizon.SHORT_TERM) },
            modifier = Modifier
                .weight(1f)
                .testTag("confluence_horizon_short")
        )
        TradingHorizonOption(
            label = stringResource(R.string.analysis_confluence_horizon_swing),
            isSelected = selectedHorizon == TradingHorizon.SWING,
            onClick = { onSelectHorizon(TradingHorizon.SWING) },
            modifier = Modifier
                .weight(1f)
                .testTag("confluence_horizon_swing")
        )
    }
}

@Composable
private fun TradingHorizonOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBg = if (LocalIsDarkTheme.current) {
        MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.primary
    }
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) activeBg else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "horizonBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "horizonText"
    )
    val optionShape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(optionShape)
            .background(containerColor)
            .semantics { selected = isSelected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun VerdictSummaryRow(
    result: TradingConfluenceResult,
    verdictColor: Color
) {
    val verdictLabel = when (result.verdict) {
        TradingVerdict.STRONG_BUY -> stringResource(R.string.analysis_confluence_verdict_strong_buy)
        TradingVerdict.BUY -> stringResource(R.string.analysis_confluence_verdict_buy)
        TradingVerdict.NEUTRAL -> stringResource(R.string.analysis_confluence_verdict_neutral)
        TradingVerdict.SELL -> stringResource(R.string.analysis_confluence_verdict_sell)
        TradingVerdict.STRONG_SELL -> stringResource(R.string.analysis_confluence_verdict_strong_sell)
    }
    val pillBackground = when (result.verdict) {
        TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> MaterialTheme.colorScheme.secondaryContainer
        TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        TradingVerdict.NEUTRAL -> MaterialTheme.colorScheme.tertiary
    }
    val pillTextColor = when (result.verdict) {
        TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> MaterialTheme.colorScheme.onSecondaryContainer
        TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> TrendColor.DOWN.textColor
        TradingVerdict.NEUTRAL -> MaterialTheme.colorScheme.surface
    }
    val signedScore = if (result.score > 0) "+${result.score}" else result.score.toString()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_verdict_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(pillBackground)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("confluence_verdict_badge")
            ) {
                Text(
                    text = verdictLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = pillTextColor
                )
            }
            Text(
                text = stringResource(
                    R.string.analysis_confluence_agreement_label,
                    result.agreementPercent
                ),
                style = MaterialTheme.typography.labelSmall.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("confluence_agreement_text")
            )
        }

        Text(
            text = signedScore,
            style = MaterialTheme.typography.headlineSmall.asMoneyStyle(),
            fontWeight = FontWeight.ExtraBold,
            color = verdictColor,
            modifier = Modifier.testTag("confluence_net_score")
        )
    }
}

@Composable
private fun ConfluenceBipolarGauge(
    score: Int,
    buyColor: Color,
    sellColor: Color,
    markerColor: Color,
    onClick: () -> Unit
) {
    val targetFraction = ((score.coerceIn(-100, 100) + 100f) / 200f).coerceIn(0.02f, 0.98f)
    val animatedFractionState = animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 260),
        label = "confluenceGaugePosition"
    )
    val trackBackground = MaterialTheme.colorScheme.tertiary
    val centerTickColor = MaterialTheme.colorScheme.outline

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.analysis_confluence_bar_tap_cd),
                onClick = onClick
            )
            .padding(vertical = 8.dp)
            .testTag("confluence_bipolar_gauge_button"),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .testTag("confluence_bipolar_gauge")
        ) {
            val barHeight = 8.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

            drawRoundRect(
                color = trackBackground,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner
            )

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        sellColor.copy(alpha = 0.65f),
                        trackBackground,
                        buyColor.copy(alpha = 0.65f)
                    )
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner
            )

            val centerX = size.width / 2f
            drawLine(
                color = centerTickColor.copy(alpha = 0.65f),
                start = Offset(centerX, barTop - 2.dp.toPx()),
                end = Offset(centerX, barTop + barHeight + 2.dp.toPx()),
                strokeWidth = 1.5.dp.toPx()
            )

            val markerX = (size.width * animatedFractionState.value).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
            val markerRadius = 6.dp.toPx()
            drawCircle(
                color = Color.White,
                radius = markerRadius,
                center = Offset(markerX, size.height / 2f)
            )
            drawCircle(
                color = markerColor,
                radius = markerRadius - 2.dp.toPx(),
                center = Offset(markerX, size.height / 2f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.analysis_confluence_scale_sell),
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = sellColor.copy(alpha = 0.85f)
            )
            Text(
                text = stringResource(R.string.analysis_confluence_scale_neutral),
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.analysis_confluence_scale_buy),
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = buyColor.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun TradingConfluenceSkeleton() {
    val shimmerBrush = ShimmerEffect()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 116.dp, height = 28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerBrush)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(shimmerBrush)
                )
            }
        }
    }
}

