package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle

/**
 * Option model for [SelectionTileGroup] representing a rich two-line selectable card
 * (e.g. signal presets, execution modes, or risk tiers).
 */
@Immutable
data class SelectionTileItem<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
    val accentColor: Color? = null,
    val useMoneySubtitle: Boolean = false,
    val testTag: String? = null,
    val enabled: Boolean = true
)

/**
 * Multi-column grid of selectable cards with optional semantic accent colors and subtitles.
 * Designed as a rich companion to [SegmentedControl] for structured choice grids
 * (such as confluence signal thresholds or order presets).
 */
@Composable
fun <T> SelectionTileGroup(
    items: List<SelectionTileItem<T>>,
    selectedValue: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    enabled: Boolean = true
) {
    val safeColumns = columns.coerceAtLeast(1)
    val rows = remember(items, safeColumns) { items.chunked(safeColumns) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)
            ) {
                rowItems.forEach { item ->
                    SelectionTileCard(
                        item = item,
                        isSelected = item.value == selectedValue,
                        groupEnabled = enabled,
                        onClick = { onSelect(item.value) },
                        modifier = Modifier.weight(1f)
                    )
                }
                val emptySlots = safeColumns - rowItems.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun <T> SelectionTileCard(
    item: SelectionTileItem<T>,
    isSelected: Boolean,
    groupEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled = groupEnabled && item.enabled
    val accent = item.accentColor ?: MaterialTheme.colorScheme.scrim

    val targetContainerColor = if (isSelected) accent.copy(alpha = 0.14f) else Color.Transparent
    val targetBorderColor = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
    val targetTitleColor = if (isSelected) accent else MaterialTheme.colorScheme.surface
    val targetSubtitleColor = if (isSelected) accent.copy(alpha = 0.90f) else MaterialTheme.colorScheme.onSurfaceVariant

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 180),
        label = "selectionTileContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 180),
        label = "selectionTileBorder"
    )
    val titleColor by animateColorAsState(
        targetValue = targetTitleColor,
        animationSpec = tween(durationMillis = 180),
        label = "selectionTileTitle"
    )
    val subtitleColor by animateColorAsState(
        targetValue = targetSubtitleColor,
        animationSpec = tween(durationMillis = 180),
        label = "selectionTileSubtitle"
    )

    val subtitleStyle = if (item.useMoneySubtitle) {
        MaterialTheme.typography.labelSmall.asMoneyStyle()
    } else {
        MaterialTheme.typography.labelSmall
    }

    Surface(
        onClick = onClick,
        enabled = isEnabled,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .heightIn(min = 58.dp)
            .then(if (!isEnabled) Modifier.alpha(0.50f) else Modifier)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            }
            .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!item.subtitle.isNullOrBlank()) {
                    Text(
                        text = item.subtitle,
                        style = subtitleStyle,
                        fontWeight = FontWeight.Medium,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn(tween(150)) + scaleIn(tween(150)),
                exit = fadeOut(tween(120)) + scaleOut(tween(120))
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun SelectionTileGroupPreview() {
    var selected by remember { mutableStateOf("buy") }
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            Column(modifier = Modifier.padding(16.dp)) {
                SelectionTileGroup(
                    items = listOf(
                        SelectionTileItem("buy", "Buy", "≥ +18", TrendColor.UP.textColor, useMoneySubtitle = true),
                        SelectionTileItem("strong_buy", "Strong Buy", "≥ +50", TrendColor.UP.textColor, useMoneySubtitle = true),
                        SelectionTileItem("sell", "Sell", "≤ -18", TrendColor.DOWN.textColor, useMoneySubtitle = true),
                        SelectionTileItem("strong_sell", "Strong Sell", "≤ -50", TrendColor.DOWN.textColor, useMoneySubtitle = true)
                    ),
                    selectedValue = selected,
                    onSelect = { selected = it }
                )
            }
        }
    }
}
