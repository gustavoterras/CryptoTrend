package br.com.terras.app.coins.detail.presentation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor

enum class AnalysisHelpTopic {
    CONFLUENCE_SIGNAL,
    PERFORMANCE,
    SENTIMENT,
    EXCHANGE_FLOW,
    ORDER_BOOK,
    LIQUIDITY_DEPTH,
    AGGRESSION_FLOW,
    WHALE_TRANSACTIONS,
    WHALE_WALLETS
}

private enum class BulletTone {
    POSITIVE,
    NEGATIVE,
    ACCENT
}

private data class AnalysisHelpBullet(
    @StringRes val textRes: Int,
    val tone: BulletTone
)

private data class AnalysisHelpSpec(
    @DrawableRes val iconRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val bullets: List<AnalysisHelpBullet>,
    @StringRes val tipRes: Int
)

private fun AnalysisHelpTopic.toSpec(): AnalysisHelpSpec = when (this) {
    AnalysisHelpTopic.CONFLUENCE_SIGNAL -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_show_chart_24dp,
        titleRes = R.string.analysis_help_confluence_title,
        summaryRes = R.string.analysis_help_confluence_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_confluence_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_confluence_bullet_2, BulletTone.NEGATIVE),
            AnalysisHelpBullet(R.string.analysis_help_confluence_bullet_3, BulletTone.ACCENT)
        ),
        tipRes = R.string.analysis_help_confluence_tip
    )
    AnalysisHelpTopic.PERFORMANCE -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_trending_up_24dp,
        titleRes = R.string.analysis_help_performance_title,
        summaryRes = R.string.analysis_help_performance_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_performance_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_performance_bullet_2, BulletTone.NEGATIVE)
        ),
        tipRes = R.string.analysis_help_performance_tip
    )
    AnalysisHelpTopic.SENTIMENT -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_sentiment_24dp,
        titleRes = R.string.analysis_help_sentiment_title,
        summaryRes = R.string.analysis_help_sentiment_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_sentiment_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_sentiment_bullet_2, BulletTone.NEGATIVE)
        ),
        tipRes = R.string.analysis_help_sentiment_tip
    )
    AnalysisHelpTopic.EXCHANGE_FLOW -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_whale_radar_24dp,
        titleRes = R.string.analysis_help_exchange_flow_title,
        summaryRes = R.string.analysis_help_exchange_flow_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_exchange_flow_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_exchange_flow_bullet_2, BulletTone.NEGATIVE),
            AnalysisHelpBullet(R.string.analysis_help_exchange_flow_bullet_3, BulletTone.ACCENT)
        ),
        tipRes = R.string.analysis_help_exchange_flow_tip
    )
    AnalysisHelpTopic.ORDER_BOOK -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_bar_chart_24dp,
        titleRes = R.string.analysis_help_order_book_title,
        summaryRes = R.string.analysis_help_order_book_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_order_book_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_order_book_bullet_2, BulletTone.ACCENT),
            AnalysisHelpBullet(R.string.analysis_help_order_book_bullet_3, BulletTone.ACCENT)
        ),
        tipRes = R.string.analysis_help_order_book_tip
    )
    AnalysisHelpTopic.LIQUIDITY_DEPTH -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_show_chart_24dp,
        titleRes = R.string.analysis_help_liquidity_title,
        summaryRes = R.string.analysis_help_liquidity_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_liquidity_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_liquidity_bullet_2, BulletTone.NEGATIVE),
            AnalysisHelpBullet(R.string.analysis_help_liquidity_bullet_3, BulletTone.ACCENT)
        ),
        tipRes = R.string.analysis_help_liquidity_tip
    )
    AnalysisHelpTopic.AGGRESSION_FLOW -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_whale_radar_24dp,
        titleRes = R.string.analysis_help_aggression_title,
        summaryRes = R.string.analysis_help_aggression_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_aggression_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_aggression_bullet_2, BulletTone.ACCENT),
            AnalysisHelpBullet(R.string.analysis_help_aggression_bullet_3, BulletTone.NEGATIVE)
        ),
        tipRes = R.string.analysis_help_aggression_tip
    )
    AnalysisHelpTopic.WHALE_TRANSACTIONS -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_swap_vert_24dp,
        titleRes = R.string.analysis_help_whale_txs_title,
        summaryRes = R.string.analysis_help_whale_txs_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_whale_txs_bullet_1, BulletTone.POSITIVE),
            AnalysisHelpBullet(R.string.analysis_help_whale_txs_bullet_2, BulletTone.NEGATIVE),
            AnalysisHelpBullet(R.string.analysis_help_whale_txs_bullet_3, BulletTone.ACCENT)
        ),
        tipRes = R.string.analysis_help_whale_txs_tip
    )
    AnalysisHelpTopic.WHALE_WALLETS -> AnalysisHelpSpec(
        iconRes = R.drawable.ic_portfolio_24dp,
        titleRes = R.string.analysis_help_whale_wallets_title,
        summaryRes = R.string.analysis_help_whale_wallets_summary,
        bullets = listOf(
            AnalysisHelpBullet(R.string.analysis_help_whale_wallets_bullet_1, BulletTone.ACCENT),
            AnalysisHelpBullet(R.string.analysis_help_whale_wallets_bullet_2, BulletTone.POSITIVE)
        ),
        tipRes = R.string.analysis_help_whale_wallets_tip
    )
}

@Composable
internal fun AnalysisHelpIconButton(
    topic: AnalysisHelpTopic,
    titleForAccessibility: String,
    onClick: (AnalysisHelpTopic) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.analysis_help_cd, titleForAccessibility),
                onClick = { onClick(topic) }
            )
            .padding(6.dp)
            .testTag("analysis_help_${topic.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_help_outline_24dp),
            contentDescription = stringResource(R.string.analysis_help_cd, titleForAccessibility),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
internal fun AnalysisSectionHeader(
    title: String,
    helpTopic: AnalysisHelpTopic,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            AnalysisHelpIconButton(
                topic = helpTopic,
                titleForAccessibility = title,
                onClick = onHelpClick
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
internal fun AnalysisHelpDialog(
    topic: AnalysisHelpTopic,
    onDismiss: () -> Unit
) {
    val spec = topic.toSpec()
    val positiveColor = TrendColor.UP.textColor
    val negativeColor = TrendColor.DOWN.textColor
    val accentColor = MaterialTheme.colorScheme.scrim

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.testTag("analysis_help_dialog_${topic.name.lowercase()}"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(id = spec.iconRes),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(spec.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(spec.summaryRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.surface,
                    lineHeight = 20.sp
                )

                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.analysis_help_section_how_to_read),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    spec.bullets.forEach { bullet ->
                        val dotColor: Color = when (bullet.tone) {
                            BulletTone.POSITIVE -> positiveColor
                            BulletTone.NEGATIVE -> negativeColor
                            BulletTone.ACCENT -> accentColor
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = stringResource(bullet.textRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.analysis_help_section_tip),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = stringResource(spec.tipRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("analysis_help_dialog_confirm")
            ) {
                Text(
                    text = stringResource(R.string.analysis_help_got_it),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }
    )
}
