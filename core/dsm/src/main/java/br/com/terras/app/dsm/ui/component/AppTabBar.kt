package br.com.terras.app.dsm.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme

data class AppTabItem(
    val title: String,
    @DrawableRes val iconRes: Int? = null,
    val testTag: String? = null,
    val weight: Float = 1f
)

@Composable
fun AppTabBar(
    tabs: List<AppTabItem>,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    val tabBounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selectedTabIndex == index
                    Tab(
                        selected = isSelected,
                        onClick = { onSelectTab(index) },
                        selectedContentColor = MaterialTheme.colorScheme.scrim,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(tab.weight)
                            .onGloballyPositioned { coords ->
                                tabBounds[index] =
                                    coords.positionInParent().x.toInt() to coords.size.width
                            }
                            .then(if (tab.testTag != null) Modifier.testTag(tab.testTag) else Modifier)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val iconScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.16f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "appTabIconScale"
                            )
                            val labelScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.03f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "appTabLabelScale"
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.graphicsLayer {
                                    val s = labelScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                            ) {
                                if (tab.iconRes != null) {
                                    Icon(
                                        painter = painterResource(id = tab.iconRes),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .graphicsLayer {
                                                val s = iconScaleState.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                }
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            tabBounds[selectedTabIndex]?.let { (targetX, targetWidth) ->
                val indicatorOffsetPxState = animateFloatAsState(
                    targetValue = targetX.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "appTabIndicatorOffset"
                )
                val indicatorWidthPxState = animateFloatAsState(
                    targetValue = targetWidth.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "appTabIndicatorWidth"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .layout { measurable, constraints ->
                            val w = indicatorWidthPxState.value.toInt().coerceAtLeast(0)
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w)
                            )
                            layout(w, placeable.height) {
                                placeable.placeRelative(
                                    indicatorOffsetPxState.value.toInt(),
                                    0
                                )
                            }
                        }
                        .height(3.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(MaterialTheme.colorScheme.scrim)
                )
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
fun AppTabBarSkeleton(
    tabLabelWidths: List<Dp>,
    modifier: Modifier = Modifier,
    tabWeights: List<Float> = List(tabLabelWidths.size) { 1f },
    showIcons: Boolean = true,
    selectedTabIndex: Int = 0,
    brush: Brush = ShimmerEffect(),
    containerColor: Color = MaterialTheme.colorScheme.background
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabLabelWidths.forEachIndexed { index, labelWidth ->
                val weight = tabWeights.getOrElse(index) { 1f }
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (showIcons) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(brush)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(labelWidth)
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                    if (index == selectedTabIndex) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(brush)
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@ThemePreviews
@Composable
private fun AppTabBarPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            AppTabBar(
                tabs = listOf(
                    AppTabItem("Favorites", R.drawable.star_24dp, weight = 1.12f),
                    AppTabItem("Crypto", R.drawable.ic_show_chart_24dp, weight = 0.90f),
                    AppTabItem("Trending", R.drawable.ic_trending_up_24dp, weight = 1.16f),
                    AppTabItem("RWA", R.drawable.ic_rwa_24dp, weight = 0.82f)
                ),
                selectedTabIndex = 1,
                onSelectTab = {}
            )
        }
    }
}
