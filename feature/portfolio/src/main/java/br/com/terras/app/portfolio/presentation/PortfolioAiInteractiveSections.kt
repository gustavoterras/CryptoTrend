package br.com.terras.app.portfolio.presentation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiMetaPill
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.AiStatusBadge
import br.com.terras.app.dsm.ui.component.buildTypewriterAnnotatedString
import br.com.terras.app.dsm.ui.component.parseRichInlineMarkdown
import br.com.terras.app.dsm.ui.component.rememberCoinInlineContent
import br.com.terras.app.portfolio.domain.PortfolioAiInsightsEnricher
import br.com.terras.app.portfolio.domain.PortfolioDisplayScores
import br.com.terras.app.portfolio.domain.model.PortfolioHoldingVO
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import java.util.Locale
import kotlin.math.abs

internal enum class PortfolioAiTab {
    ANALYSIS,
    SIMULATOR
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PortfolioAiHeroCard(
    headline: String,
    scores: PortfolioDisplayScores,
    healthLabel: String,
    isStreaming: Boolean,
    savedDateLabel: String?,
    showHeadlineCursor: Boolean,
    cursorAlpha: Float,
    modifier: Modifier = Modifier,
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)? = null
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val bgColor = MaterialTheme.colorScheme.background
    val accentColor = MaterialTheme.colorScheme.secondaryContainer
    val scoreColor = scoreAccentColor(scores.healthScore)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, singleColor.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_ai_hero_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_ai_portfolio_hero),
                contentDescription = stringResource(R.string.ai_portfolio_hero_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 0.52f }
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                bgColor.copy(alpha = 0.58f),
                                bgColor.copy(alpha = 0.86f),
                                bgColor.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiStatusBadge(
                                label = AnnotatedString(healthLabel),
                                containerColor = scoreColor.copy(alpha = 0.22f),
                                contentColor = singleColor
                            )
                            if (isStreaming) {
                                AiMetaPill(
                                    label = stringResource(R.string.ai_streaming_badge),
                                    highlighted = true
                                )
                            } else if (savedDateLabel != null) {
                                AiMetaPill(label = savedDateLabel)
                            }
                        }

                        if (headline.isNotBlank()) {
                            val headlineInlineContent = rememberCoinInlineContent(
                                markdown = headline,
                                coinAvatarSlot = coinAvatarSlot
                            )
                            val codeBg = singleColor.copy(alpha = 0.11f)
                            val styledHeadline = remember(headline, codeBg, singleColor) {
                                parseRichInlineMarkdown(headline, codeBg, singleColor)
                            }
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = styledHeadline,
                                    showCursor = showHeadlineCursor,
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                inlineContent = headlineInlineContent,
                                style = AiSheetTextStyles.titleBold,
                                color = singleColor,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    HealthScoreRing(
                        score = scores.healthScore,
                        label = stringResource(R.string.ai_portfolio_score_label),
                        accentColor = scoreColor
                    )
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = singleColor.copy(alpha = 0.10f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ScoreMetricBar(
                        label = stringResource(R.string.ai_portfolio_score_diversification),
                        score = scores.diversificationScore,
                        accentColor = scoreAccentColor(scores.diversificationScore),
                        modifier = Modifier.weight(1f)
                    )
                    ScoreMetricBar(
                        label = stringResource(R.string.ai_portfolio_score_risk),
                        score = scores.riskScore,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthScoreRing(
    score: Int,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val animatedProgress by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f),
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "portfolio_health_ring"
    )

    Box(
        modifier = modifier
            .size(78.dp)
            .testTag("portfolio_ai_health_score_ring"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 6.dp.toPx()
            drawArc(
                color = singleColor.copy(alpha = 0.14f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = singleColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = singleColor.copy(alpha = 0.68f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScoreMetricBar(
    label: String,
    score: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val animatedFraction by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "metric_bar_$label"
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = singleColor.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$score/100",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = singleColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(singleColor.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceIn(0.04f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor)
            )
        }
    }
}

@Composable
internal fun PortfolioAiModeTabs(
    selectedTab: PortfolioAiTab,
    simulatorCount: Int,
    onSelectTab: (PortfolioAiTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer

    val tabs = listOf(
        PortfolioAiTab.ANALYSIS to stringResource(R.string.ai_portfolio_tab_overview),
        PortfolioAiTab.SIMULATOR to if (simulatorCount > 0) {
            "${stringResource(R.string.ai_portfolio_tab_simulator)} ($simulatorCount)"
        } else {
            stringResource(R.string.ai_portfolio_tab_simulator)
        }
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = singleColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, singleColor.copy(alpha = 0.12f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_ai_section_tabs")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEach { (tab, label) ->
                val selected = tab == selectedTab
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accentContainer else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) }
                        .semantics { role = Role.Tab }
                        .testTag("portfolio_ai_tab_${tab.name.lowercase(Locale.US)}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) onAccentContainer else singleColor.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PortfolioAiSimulatorSection(
    targets: List<AiMarkdownAction.SimulateRebalance>,
    enabledTargetKeys: Set<String>,
    onToggleTarget: (String) -> Unit,
    holdings: List<PortfolioHoldingVO>,
    onApplyTransaction: (SelectableCoinVO?) -> Unit,
    modifier: Modifier = Modifier,
    coinIconsBySymbol: Map<String, String> = emptyMap()
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val newReserveLabel = stringResource(R.string.ai_portfolio_sim_new_bucket)

    val activeTargets = remember(targets, enabledTargetKeys) {
        targets.filter { it.targetKey in enabledTargetKeys }
    }
    val simulation = remember(holdings, activeTargets, newReserveLabel) {
        PortfolioAiInsightsEnricher.simulateRebalance(
            holdings = holdings,
            activeTargets = activeTargets,
            newAssetReserveLabel = newReserveLabel
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_ai_simulator_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.ai_portfolio_sim_subtitle),
            style = AiSheetTextStyles.normal,
            color = singleColor.copy(alpha = 0.78f)
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = accentContainer.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accentContainer.copy(alpha = 0.34f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.ai_portfolio_sim_current_div),
                        style = MaterialTheme.typography.labelSmall,
                        color = singleColor.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "${simulation.currentDiversificationScore}/100",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = singleColor
                    )
                }

                val deltaText = when {
                    simulation.scoreDelta > 0 -> "+${simulation.scoreDelta} pts"
                    simulation.scoreDelta < 0 -> "${simulation.scoreDelta} pts"
                    else -> "0 pts"
                }
                val deltaColor = when {
                    simulation.scoreDelta > 0 -> MaterialTheme.colorScheme.secondary
                    simulation.scoreDelta < 0 -> MaterialTheme.colorScheme.error
                    else -> singleColor.copy(alpha = 0.72f)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = deltaColor.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = deltaColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_portfolio_sim_projected_div),
                        style = MaterialTheme.typography.labelSmall,
                        color = singleColor.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "${simulation.projectedDiversificationScore}/100",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scoreAccentColor(simulation.projectedDiversificationScore)
                    )
                }
            }
        }

        if (targets.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = singleColor.copy(alpha = 0.05f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.ai_portfolio_sim_no_targets),
                    style = AiSheetTextStyles.normal,
                    color = singleColor.copy(alpha = 0.72f),
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.ai_portfolio_sim_toggle_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = singleColor
                )
                targets.forEach { target ->
                    val checked = target.targetKey in enabledTargetKeys
                    val targetFormatted = String.format(Locale.US, "%.0f%%", target.targetPercent)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = singleColor.copy(alpha = if (checked) 0.08f else 0.04f),
                        border = BorderStroke(
                            1.dp,
                            if (checked) accentContainer.copy(alpha = 0.5f) else singleColor.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleTarget(target.targetKey) }
                            .testTag("portfolio_ai_sim_toggle_${target.targetKey}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.label,
                                    style = AiSheetTextStyles.normalBold,
                                    color = singleColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${target.symbol} → $targetFormatted",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = singleColor.copy(alpha = 0.7f)
                                )
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { onToggleTarget(target.targetKey) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = onAccentContainer,
                                    checkedTrackColor = accentContainer
                                )
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.ai_portfolio_sim_allocation_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = singleColor
            )
            simulation.assets.forEach { asset ->
                val animatedWidth by animateFloatAsState(
                    targetValue = (asset.projectedPercent / 100.0).toFloat().coerceIn(0.02f, 1f),
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "sim_bar_${asset.symbol}"
                )
                val delta = asset.deltaPercent
                val deltaBadgeColor = when {
                    delta > 0.5 -> MaterialTheme.colorScheme.secondary
                    delta < -0.5 -> MaterialTheme.colorScheme.error
                    else -> singleColor.copy(alpha = 0.62f)
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val resolvedAssetImage = asset.imageUrl.ifBlank {
                            coinIconsBySymbol[asset.symbol.trim().uppercase(Locale.US)].orEmpty()
                        }
                        CoinAvatar(
                            imageUrl = resolvedAssetImage,
                            symbol = asset.symbol,
                            sizeDp = 24
                        )
                        Text(
                            text = asset.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = singleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.0f%%", asset.currentPercent)} → ${String.format(Locale.US, "%.0f%%", asset.projectedPercent)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (abs(delta) >= 0.5) deltaBadgeColor else singleColor
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(singleColor.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (asset.symbol == "NEW") {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        accentContainer
                                    }
                                )
                        )
                    }
                }
            }
        }

        val firstTargetCoin = remember(activeTargets, holdings) {
            val firstSym = activeTargets.firstOrNull()?.symbol
            val matched = holdings.firstOrNull { h ->
                firstSym != null && h.symbol.equals(firstSym, ignoreCase = true)
            }
            matched?.let {
                SelectableCoinVO(
                    id = it.coinId,
                    symbol = it.symbol,
                    name = it.name,
                    imageUrl = it.imageUrl,
                    currentPrice = it.currentPrice
                )
            }
        }

        Button(
            onClick = { onApplyTransaction(firstTargetCoin) },
            colors = ButtonDefaults.buttonColors(
                containerColor = singleColor,
                contentColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("portfolio_ai_sim_apply_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.ai_portfolio_sim_apply_cta),
                style = AiSheetTextStyles.normalBold
            )
        }
    }
}

@Composable
private fun scoreAccentColor(score: Int): Color = when {
    score >= 75 -> MaterialTheme.colorScheme.secondary
    score >= 55 -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.error
}
