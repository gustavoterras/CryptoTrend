package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import java.util.Locale

enum class DetailContentTab {
    NEWS,
    ANALYSIS,
    MARKET,
    ABOUT
}

/**
 * Flat, cardless underline tab bar placed below Portfolio on the Coin Detail screen.
 * Keeps all 4 tabs visible side-by-side without horizontal scrolling on compact screens.
 */
@Composable
internal fun DetailContentTabBar(
    selectedTab: DetailContentTab,
    onSelectTab: (DetailContentTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_content_tab_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DetailContentTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val label = when (tab) {
                    DetailContentTab.MARKET -> stringResource(R.string.detail_tab_market)
                    DetailContentTab.ANALYSIS -> stringResource(R.string.detail_tab_analysis)
                    DetailContentTab.NEWS -> stringResource(R.string.detail_tab_news)
                    DetailContentTab.ABOUT -> stringResource(R.string.detail_tab_about)
                }
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "detailTabTextColor"
                )
                val indicatorScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = tween(durationMillis = 200),
                    label = "detailTabIndicatorScale"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Tab) { onSelectTab(tab) }
                        .testTag("detail_tab_${tab.name.lowercase(Locale.US)}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.76f)
                            .height(2.dp)
                            .graphicsLayer {
                                scaleX = indicatorScale
                                alpha = indicatorScale
                            }
                            .background(MaterialTheme.colorScheme.scrim)
                    )
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}
