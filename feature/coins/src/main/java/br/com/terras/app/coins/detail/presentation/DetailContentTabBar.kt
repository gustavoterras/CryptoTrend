package br.com.terras.app.coins.detail.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AppTabBar
import br.com.terras.app.dsm.ui.component.AppTabItem
import java.util.Locale

enum class DetailContentTab {
    NEWS,
    ANALYSIS,
    MARKET,
    ABOUT
}

/**
 * Unified DSM tab bar placed below Portfolio on the Coin Detail screen,
 * matching the Home market tab bar with icons and sliding emerald indicator.
 */
@Composable
internal fun DetailContentTabBar(
    selectedTab: DetailContentTab,
    onSelectTab: (DetailContentTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val newsLabel = stringResource(R.string.detail_tab_news)
    val analysisLabel = stringResource(R.string.detail_tab_analysis)
    val marketLabel = stringResource(R.string.detail_tab_market)
    val aboutLabel = stringResource(R.string.detail_tab_about)

    val tabs = remember(newsLabel, analysisLabel, marketLabel, aboutLabel) {
        DetailContentTab.entries.map { tab ->
            val (label, iconRes, weight) = when (tab) {
                DetailContentTab.NEWS -> Triple(newsLabel, R.drawable.newspaper_24dp, 1.05f)
                DetailContentTab.ANALYSIS -> Triple(analysisLabel, R.drawable.ic_bar_chart_24dp, 1.05f)
                DetailContentTab.MARKET -> Triple(marketLabel, R.drawable.storefront_24dp, 1.02f)
                DetailContentTab.ABOUT -> Triple(aboutLabel, R.drawable.ic_help_outline_24dp, 0.88f)
            }
            AppTabItem(
                title = label,
                iconRes = iconRes,
                testTag = "detail_tab_${tab.name.lowercase(Locale.US)}",
                weight = weight
            )
        }
    }

    val selectedIndex = DetailContentTab.entries.indexOf(selectedTab).coerceAtLeast(0)

    AppTabBar(
        tabs = tabs,
        selectedTabIndex = selectedIndex,
        onSelectTab = { index ->
            DetailContentTab.entries.getOrNull(index)?.let(onSelectTab)
        },
        modifier = modifier.testTag("detail_content_tab_bar")
    )
}
