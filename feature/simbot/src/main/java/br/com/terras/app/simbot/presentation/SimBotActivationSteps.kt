package br.com.terras.app.simbot.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TypewriterSearchPlaceholder
import br.com.terras.app.market.model.MarketCoinTarget
import java.util.Locale

internal enum class SimBotActivationStep(val stepNumber: Int) {
    SELECT_COINS(1),
    CONFIGURE_BOT(2);

    companion object {
        const val TOTAL_STEPS = 2
    }
}

@Composable
internal fun SimBotStepDragHandle(
    currentStep: Int,
    totalSteps: Int,
    modifier: Modifier = Modifier
) {
    val accentColor = MaterialTheme.colorScheme.scrim
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val stepCounterCd = stringResource(R.string.simbot_step_counter, currentStep, totalSteps)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = stepCounterCd }
            .testTag("simbot_step_indicator"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (stepIndex in 1..totalSteps) {
                val fillProgress by animateFloatAsState(
                    targetValue = if (stepIndex <= currentStep) 1f else 0f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "SimBotStepHandleSegment_$stepIndex"
                )
                Canvas(
                    modifier = Modifier
                        .width(24.dp)
                        .height(4.dp)
                ) {
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    if (fillProgress > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset.Zero,
                            size = Size(
                                width = size.width * fillProgress.coerceIn(0f, 1f),
                                height = size.height
                            ),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SimBotCoinPickerStepContent(
    selectedCoins: List<MarketCoinTarget>,
    maxSelection: Int,
    query: String,
    results: List<MarketCoinTarget>,
    isLoading: Boolean,
    confirmButtonLabel: String,
    confirmButtonTestTag: String,
    onQueryChange: (String) -> Unit,
    onToggleCoin: (MarketCoinTarget) -> Unit,
    onConfirm: () -> Unit,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    modifier: Modifier = Modifier,
    quoteOptions: List<String> = emptyList(),
    selectedQuote: String? = null,
    onQuoteSelect: ((String) -> Unit)? = null
) {
    val selectedIds = remember(selectedCoins) {
        selectedCoins.map { it.coinId.lowercase(Locale.US) }.toSet()
    }
    val safeMaxSelection = maxSelection.coerceAtLeast(1)
    val isOverLimit = selectedCoins.size > safeMaxSelection
    val isLimitReached = selectedCoins.size >= safeMaxSelection
    val showQuoteSelector = quoteOptions.isNotEmpty() && onQuoteSelect != null
    val activeQuote = selectedQuote?.takeIf { it.isNotBlank() } ?: quoteOptions.firstOrNull().orEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        RippleTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.testTag("simbot_coin_search_input"),
            placeholderContent = {
                TypewriterSearchPlaceholder(
                    text = stringResource(R.string.simbot_coin_picker_placeholder),
                    isSearchOpen = true,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.tx_picker_search_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.tx_picker_clear_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            size = RippleTextFieldSize.FILL,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )

        AnimatedVisibility(
            visible = selectedCoins.isNotEmpty(),
            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("simbot_selected_coins_strip"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(selectedCoins, key = { "sel_${it.coinId}" }) { coin ->
                    val removeCd = stringResource(
                        R.string.simbot_coin_remove_cd,
                        coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) }
                    )
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = removeCd,
                                onClick = { onToggleCoin(coin) }
                            )
                            .testTag("simbot_selected_chip_${coin.coinId}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                coinAvatar(coin.imageUrl, coin.symbol, 18)
                                Text(
                                    text = coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = removeCd,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (showQuoteSelector) 2.dp else 6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = when {
                    isOverLimit -> stringResource(
                        R.string.simbot_coin_limit_exceeded_settings,
                        safeMaxSelection,
                        selectedCoins.size
                    )
                    isLimitReached -> stringResource(
                        R.string.simbot_coin_limit_reached,
                        selectedCoins.size,
                        safeMaxSelection
                    )
                    else -> stringResource(
                        R.string.simbot_coin_limit_counter,
                        selectedCoins.size,
                        safeMaxSelection
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    isOverLimit -> MaterialTheme.colorScheme.error
                    isLimitReached -> MaterialTheme.colorScheme.inversePrimary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (showQuoteSelector) 8.dp else 0.dp)
                    .testTag("simbot_coin_limit_label")
            )

            if (showQuoteSelector) {
                MinimalQuotePairToggle(
                    options = quoteOptions,
                    selectedOption = activeQuote,
                    onSelect = onQuoteSelect
                )
            }
        }

        Spacer(modifier = Modifier.height(if (showQuoteSelector) 2.dp else 8.dp))

        when {
            isLoading && results.isEmpty() -> {
                SimBotCoinPickerSkeleton()
            }
            results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.simbot_coin_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .testTag("simbot_coin_picker_list"),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(results, key = { it.coinId }) { coin ->
                        val isSelected = coin.coinId.lowercase(Locale.US) in selectedIds
                        val canToggle = isSelected || !isLimitReached
                        SimBotPickerCoinRow(
                            coin = coin,
                            isSelected = isSelected,
                            enabled = canToggle,
                            coinAvatar = coinAvatar,
                            onClick = { if (canToggle) onToggleCoin(coin) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        RippleButton(
            text = confirmButtonLabel,
            size = RippleButtonSize.FILL,
            variant = RippleButtonVariant.PRIMARY,
            enabled = selectedCoins.isNotEmpty() && !isOverLimit,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(confirmButtonTestTag),
            onClick = onConfirm
        )
    }
}

@Composable
private fun MinimalQuotePairToggle(
    options: List<String>,
    selectedOption: String,
    onSelect: (String) -> Unit
) {
    val pairCd = stringResource(R.string.coin_picker_pair_cd, selectedOption)
    Row(
        modifier = Modifier
            .semantics { contentDescription = pairCd }
            .testTag("coin_picker_pair_selector"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { option ->
            val isSelected = option.equals(selectedOption, ignoreCase = true)
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                },
                animationSpec = tween(160),
                label = "CoinPickerQuoteBg_$option"
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(160),
                label = "CoinPickerQuoteBorder_$option"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(
                        role = Role.RadioButton,
                        onClick = { if (!isSelected) onSelect(option) }
                    )
                    .testTag("coin_picker_quote_${option.lowercase(Locale.US)}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.scrim
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SimBotPickerCoinRow(
    coin: MarketCoinTarget,
    isSelected: Boolean,
    enabled: Boolean,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    onClick: () -> Unit
) {
    val badgeFill by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.scrim else Color.Transparent,
        animationSpec = tween(180),
        label = "SimBotCoinCheckFill"
    )
    val badgeBorder by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(180),
        label = "SimBotCoinCheckBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("simbot_coin_option_${coin.coinId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            coinAvatar(coin.imageUrl, coin.symbol, 38)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = coin.name.ifBlank { coin.symbol },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = coin.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(badgeFill)
                .border(width = 1.5.dp, color = badgeBorder, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun SimBotCoinPickerSkeleton() {
    val shimmerBrush = ShimmerEffect()
    val nameWidthFractions = remember { listOf(0.56f, 0.44f, 0.62f, 0.48f, 0.54f, 0.40f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 280.dp)
            .testTag("simbot_coin_picker_skeleton")
    ) {
        nameWidthFractions.forEachIndexed { index, nameFraction ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(nameFraction)
                                .height(14.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.22f)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
            }
            if (index != nameWidthFractions.lastIndex) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}
