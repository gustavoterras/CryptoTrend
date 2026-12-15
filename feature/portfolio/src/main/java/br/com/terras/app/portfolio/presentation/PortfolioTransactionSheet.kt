package br.com.terras.app.portfolio.presentation

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.currentCurrencyCode
import br.com.terras.app.common.currentCurrencySymbol
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatAxisMoney
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.common.toChartHour
import br.com.terras.app.common.toFormatDate
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.TypewriterSearchPlaceholder
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.CoinPickerState
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioIntent
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionAmountMode
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionEditorState
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionEditorStep
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioTransactionSheet(
    editorState: TransactionEditorState,
    pickerState: CoinPickerState,
    onIntent: (PortfolioIntent) -> Unit
) {
    if (!editorState.isOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(editorState.step) {
        if (editorState.step == TransactionEditorStep.SUCCESS) {
            showDatePicker = false
            showTimePicker = false
            keyboardController?.hide()
            delay(PortfolioViewModel.SUCCESS_UI_DISPLAY_MS)
            runCatching { sheetState.hide() }
            onIntent(PortfolioIntent.DismissEditor)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { onIntent(PortfolioIntent.DismissEditor) },
        sheetState = sheetState,
        dragHandle = { TransactionStepDragHandle(currentStep = editorState.step) },
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.padding(top = statusBarTopPadding)
    ) {
        val selectedCoin = editorState.selectedCoin

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = maxOf(navigationBarBottomPadding, 24.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (editorState.step) {
                    TransactionEditorStep.SELECT_COIN -> {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tx_sheet_choose_coin),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Text(
                                text = stringResource(R.string.tx_sheet_choose_coin_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    TransactionEditorStep.AMOUNT_DETAILS -> {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!editorState.isCoinLocked) {
                                IconButton(
                                    onClick = { onIntent(PortfolioIntent.ClearSelectedEditorCoin) },
                                    modifier = Modifier.testTag("tx_change_coin_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.tx_step_back_cd),
                                        tint = MaterialTheme.colorScheme.surface
                                    )
                                }
                            }
                            if (selectedCoin != null) {
                                CoinAvatar(
                                    imageUrl = selectedCoin.imageUrl,
                                    symbol = selectedCoin.symbol,
                                    sizeDp = 36
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (editorState.editingTransactionId != null) {
                                            stringResource(R.string.tx_sheet_edit_title)
                                        } else {
                                            stringResource(R.string.tx_sheet_new_title)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.surface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val formattedPrice = selectedCoin.currentPrice?.formatAxisMoney()
                                    val subtitleText = if (formattedPrice != null) {
                                        "${selectedCoin.name} (${selectedCoin.symbol}) • $formattedPrice"
                                    } else {
                                        "${selectedCoin.name} (${selectedCoin.symbol})"
                                    }
                                    val subtitleAnnotated = remember(subtitleText, formattedPrice) {
                                        buildAnnotatedString {
                                            append(subtitleText)
                                            if (formattedPrice != null) {
                                                val idx = subtitleText.lastIndexOf(formattedPrice)
                                                if (idx >= 0) {
                                                    addStyle(
                                                        SpanStyle(
                                                            fontFamily = MoneyFontFamily,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        idx,
                                                        idx + formattedPrice.length
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = subtitleAnnotated,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    TransactionEditorStep.SUCCESS -> {
                        Text(
                            text = if (editorState.savedSummary?.isEdit == true) {
                                stringResource(R.string.tx_sheet_edit_title)
                            } else {
                                stringResource(R.string.tx_sheet_new_title)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                IconButton(
                    onClick = { onIntent(PortfolioIntent.DismissEditor) },
                    modifier = Modifier.testTag("tx_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.tx_sheet_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (editorState.step == TransactionEditorStep.AMOUNT_DETAILS) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val cachedCoin = remember { mutableStateOf(selectedCoin) }
            if (selectedCoin != null) {
                cachedCoin.value = selectedCoin
            }

            AnimatedContent(
                targetState = editorState.step,
                transitionSpec = {
                    val forward = targetState.stepNumber >= initialState.stepNumber
                    val enterSlide = slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 4 else -fullWidth / 4 }
                    ) + fadeIn(tween(240))
                    val exitSlide = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 }
                    ) + fadeOut(tween(180))
                    enterSlide togetherWith exitSlide
                },
                label = "TransactionStepContent"
            ) { step ->
                when (step) {
                    TransactionEditorStep.SELECT_COIN -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            CoinPickerContent(
                                pickerState = pickerState,
                                onQueryChange = { onIntent(PortfolioIntent.UpdateCoinSearchQuery(it)) },
                                onSelectCoin = { onIntent(PortfolioIntent.SelectEditorCoin(it)) }
                            )
                        }
                    }

                    TransactionEditorStep.AMOUNT_DETAILS -> {
                        val coin = selectedCoin ?: cachedCoin.value
                        if (coin != null) {
                            TransactionFormContent(
                                editorState = editorState,
                                coin = coin,
                                onIntent = onIntent,
                                onOpenDatePicker = { showDatePicker = true },
                                onOpenTimePicker = { showTimePicker = true }
                            )
                        }
                    }

                    TransactionEditorStep.SUCCESS -> {
                        TransactionSuccessStepContent(
                            summary = editorState.savedSummary,
                            autoDismissDurationMs = PortfolioViewModel.SUCCESS_UI_DISPLAY_MS
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val zoneId = ZoneId.systemDefault()
        val initialUtcDateMillis = remember(editorState.timestamp) {
            Instant.ofEpochMilli(editorState.timestamp)
                .atZone(zoneId)
                .toLocalDate()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialUtcDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMidnightMillis ->
                            val selectedLocalDate = Instant.ofEpochMilli(utcMidnightMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val currentLocalTime = Instant.ofEpochMilli(editorState.timestamp)
                                .atZone(zoneId)
                                .toLocalTime()
                            val updatedMillis = selectedLocalDate
                                .atTime(currentLocalTime)
                                .atZone(zoneId)
                                .toInstant()
                                .toEpochMilli()
                            onIntent(PortfolioIntent.UpdateTimestamp(updatedMillis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_confirm), color = MaterialTheme.colorScheme.scrim)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val zoneId = ZoneId.systemDefault()
        val currentLocalTime = remember(editorState.timestamp) {
            Instant.ofEpochMilli(editorState.timestamp)
                .atZone(zoneId)
                .toLocalTime()
        }
        val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
        val timePickerState = rememberTimePickerState(
            initialHour = currentLocalTime.hour,
            initialMinute = currentLocalTime.minute,
            is24Hour = is24Hour
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = MaterialTheme.colorScheme.background,
            title = {
                Text(
                    text = stringResource(R.string.tx_time_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = MaterialTheme.colorScheme.tertiary,
                            clockDialSelectedContentColor = Color.White,
                            clockDialUnselectedContentColor = MaterialTheme.colorScheme.surface,
                            selectorColor = MaterialTheme.colorScheme.scrim,
                            periodSelectorBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f),
                            periodSelectorUnselectedContainerColor = MaterialTheme.colorScheme.tertiary,
                            periodSelectorSelectedContentColor = MaterialTheme.colorScheme.scrim,
                            periodSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f),
                            timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.tertiary,
                            timeSelectorSelectedContentColor = MaterialTheme.colorScheme.scrim,
                            timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val currentLocalDate = Instant.ofEpochMilli(editorState.timestamp)
                            .atZone(zoneId)
                            .toLocalDate()
                        val updatedMillis = currentLocalDate
                            .atTime(timePickerState.hour, timePickerState.minute)
                            .atZone(zoneId)
                            .toInstant()
                            .toEpochMilli()
                        onIntent(PortfolioIntent.UpdateTimestamp(updatedMillis))
                        showTimePicker = false
                    },
                    modifier = Modifier.testTag("tx_time_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_confirm), color = MaterialTheme.colorScheme.scrim)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun CoinPickerContent(
    pickerState: CoinPickerState,
    onQueryChange: (String) -> Unit,
    onSelectCoin: (SelectableCoinVO) -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.scrim,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedTextColor = MaterialTheme.colorScheme.surface,
        unfocusedTextColor = MaterialTheme.colorScheme.surface,
        cursorColor = MaterialTheme.colorScheme.scrim
    )

    OutlinedTextField(
        value = pickerState.query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_coin_search_input"),
        placeholder = {
            TypewriterSearchPlaceholder(
                text = stringResource(R.string.tx_picker_placeholder),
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
            if (pickerState.query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.tx_picker_clear_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )

    Spacer(modifier = Modifier.height(12.dp))

    when {
        pickerState.isLoading -> {
            CoinPickerSkeleton()
        }
        pickerState.errorMessage != null && pickerState.displayedCoins.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pickerState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        pickerState.displayedCoins.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.tx_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(pickerState.displayedCoins, key = { it.id }) { coin ->
                    PickerCoinRow(
                        coin = coin,
                        onClick = { onSelectCoin(coin) }
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CoinPickerSkeleton() {
    val shimmerBrush = ShimmerEffect()
    val nameWidthFractions = remember { listOf(0.56f, 0.44f, 0.62f, 0.48f, 0.54f, 0.40f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp)
            .testTag("tx_coin_picker_skeleton")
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
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.22f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 14.dp)
                        .clip(RoundedCornerShape(4.dp))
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

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PickerCoinRow(
    coin: SelectableCoinVO,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("tx_picker_coin_${coin.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CoinAvatar(imageUrl = coin.imageUrl, symbol = coin.symbol)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = coin.name,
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
        if (coin.currentPrice != null) {
            Text(
                text = coin.currentPrice.formatAxisMoney(),
                style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun TransactionFormContent(
    editorState: TransactionEditorState,
    coin: SelectableCoinVO,
    onIntent: (PortfolioIntent) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.scrim,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedTextColor = MaterialTheme.colorScheme.surface,
        unfocusedTextColor = MaterialTheme.colorScheme.surface,
        focusedLabelColor = MaterialTheme.colorScheme.scrim,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = MaterialTheme.colorScheme.scrim
    )

    val parsedQty = PortfolioViewModel.parseFlexibleDouble(editorState.quantityInput) ?: 0.0
    val parsedTotal = PortfolioViewModel.parseFlexibleDouble(editorState.totalAmountInput) ?: 0.0
    val parsedPrice = PortfolioViewModel.parseFlexibleDouble(editorState.unitPriceInput) ?: 0.0
    val activeQuoteCurrency = LocalActiveQuoteCurrency.current
    val contentLocale = defaultContentLocale()
    val moneyLocale = remember(activeQuoteCurrency, contentLocale) {
        localeForVsCurrency(activeQuoteCurrency.lowercase(Locale.US), contentLocale)
    }
    val currencySymbol = remember(moneyLocale) { currentCurrencySymbol(moneyLocale) }
    val currencyCode = remember(moneyLocale) { currentCurrencyCode(moneyLocale) }
    val isTotalMode = editorState.amountInputMode == TransactionAmountMode.TOTAL
    val activeInputValue = if (isTotalMode) editorState.totalAmountInput else editorState.quantityInput
    val heroFocusRequester = remember { FocusRequester() }
    val heroInteractionSource = remember { MutableInteractionSource() }

    val conversionPreviewText = if (!isTotalMode) {
        val estimatedTotal = if (parsedQty > 0.0 && parsedPrice > 0.0) parsedQty * parsedPrice else 0.0
        "≈ ${estimatedTotal.formatMoney()}"
    } else {
        val estimatedQty = if (parsedTotal > 0.0 && parsedPrice > 0.0) parsedTotal / parsedPrice else 0.0
        "≈ ${estimatedQty.formatCryptoQuantity()} ${coin.symbol}"
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

        // BUY / SELL / TRANSFER segmented toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OperationTypeChip(
                label = stringResource(R.string.tx_type_buy),
                selected = editorState.type == PortfolioTransactionType.BUY,
                selectedContainer = TrendColor.UP.color,
                selectedContent = TrendColor.UP.onColor,
                onClick = { onIntent(PortfolioIntent.UpdateEditorType(PortfolioTransactionType.BUY)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tx_type_buy")
            )
            OperationTypeChip(
                label = stringResource(R.string.tx_type_sell),
                selected = editorState.type == PortfolioTransactionType.SELL,
                selectedContainer = TrendColor.DOWN.color,
                selectedContent = TrendColor.DOWN.onColor,
                onClick = { onIntent(PortfolioIntent.UpdateEditorType(PortfolioTransactionType.SELL)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tx_type_sell")
            )
            OperationTypeChip(
                label = stringResource(R.string.tx_type_transfer),
                selected = editorState.type.isTransfer,
                selectedContainer = MaterialTheme.colorScheme.scrim,
                selectedContent = Color.White,
                onClick = {
                    val targetType = if (editorState.type.isTransfer) {
                        editorState.type
                    } else {
                        PortfolioTransactionType.TRANSFER_IN
                    }
                    onIntent(PortfolioIntent.UpdateEditorType(targetType))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tx_type_transfer")
            )
        }

        AnimatedVisibility(
            visible = editorState.type.isTransfer,
            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransferSubtypeChip(
                    label = stringResource(R.string.tx_transfer_in),
                    selected = editorState.type == PortfolioTransactionType.TRANSFER_IN,
                    selectedAccent = MaterialTheme.colorScheme.scrim,
                    onClick = {
                        onIntent(PortfolioIntent.UpdateEditorType(PortfolioTransactionType.TRANSFER_IN))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_transfer_in")
                )
                TransferSubtypeChip(
                    label = stringResource(R.string.tx_transfer_out),
                    selected = editorState.type == PortfolioTransactionType.TRANSFER_OUT,
                    selectedAccent = MaterialTheme.colorScheme.scrim,
                    onClick = {
                        onIntent(PortfolioIntent.UpdateEditorType(PortfolioTransactionType.TRANSFER_OUT))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_transfer_out")
                )
            }
        }

        if (editorState.type.isOutflow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.tx_available_balance,
                        editorState.availableSellQuantity.formatCryptoQuantity(),
                        coin.symbol
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (editorState.availableSellQuantity > 0.0) {
                    TextButton(
                        onClick = { onIntent(PortfolioIntent.ApplyMaxSellQuantity) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("tx_sell_max_btn")
                    ) {
                        Text(
                            text = if (editorState.type == PortfolioTransactionType.TRANSFER_OUT) {
                                stringResource(R.string.tx_transfer_all)
                            } else {
                                stringResource(R.string.tx_sell_all)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isTotalMode) {
                    stringResource(R.string.tx_mode_total_label, currencyCode)
                } else {
                    stringResource(R.string.tx_mode_quantity_label, coin.symbol)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            val heroFontSize = when {
                activeInputValue.length <= 6 -> 38.sp
                activeInputValue.length <= 9 -> 30.sp
                else -> 24.sp
            }
            val heroTextStyle = TextStyle(
                fontFamily = MoneyFontFamily,
                fontSize = heroFontSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum"
            )

            val switchModeCd = stringResource(R.string.tx_switch_mode_cd)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 52.dp)
                        .defaultMinSize(minHeight = 56.dp)
                        .clickable(
                            interactionSource = heroInteractionSource,
                            indication = null,
                            onClick = { heroFocusRequester.requestFocus() }
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTotalMode) {
                        Text(
                            text = currencySymbol,
                            style = MaterialTheme.typography.titleLarge.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = if (activeInputValue.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.scrim
                            },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }

                    Box(
                        modifier = Modifier.weight(1f, fill = false),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeInputValue.ifEmpty { "0" },
                            style = heroTextStyle,
                            color = if (activeInputValue.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            } else {
                                Color.Transparent
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .clearAndSetSemantics {}
                        )

                        BasicTextField(
                            value = activeInputValue,
                            onValueChange = { updated ->
                                if (isTotalMode) {
                                    onIntent(PortfolioIntent.UpdateTotalAmountInput(updated))
                                } else {
                                    onIntent(PortfolioIntent.UpdateQuantityInput(updated))
                                }
                            },
                            singleLine = true,
                            textStyle = heroTextStyle,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.scrim),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .matchParentSize()
                                .focusRequester(heroFocusRequester)
                                .testTag(if (isTotalMode) "tx_total_amount_input" else "tx_quantity_input"),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.Center) {
                                    innerTextField()
                                }
                            }
                        )
                    }

                    if (!isTotalMode) {
                        Text(
                            text = coin.symbol,
                            style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = if (activeInputValue.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.scrim
                            },
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onIntent(PortfolioIntent.ToggleAmountInputMode) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(48.dp)
                        .testTag("tx_toggle_amount_mode_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_swap_vert_24dp),
                            contentDescription = switchModeCd,
                            tint = MaterialTheme.colorScheme.scrim,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            AnimatedContent(
                targetState = conversionPreviewText,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                contentAlignment = Alignment.Center,
                label = "TransactionHeroConversion",
                modifier = Modifier.fillMaxWidth()
            ) { preview ->
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        OutlinedTextField(
            value = editorState.unitPriceInput,
            onValueChange = { onIntent(PortfolioIntent.UpdateUnitPriceInput(it)) },
            label = { Text(stringResource(R.string.tx_unit_price_label)) },
            placeholder = { Text(stringResource(R.string.tx_unit_price_placeholder)) },
            trailingIcon = {
                IconButton(
                    onClick = { onIntent(PortfolioIntent.UseCurrentMarketPrice) },
                    enabled = !editorState.isFetchingPrice,
                    modifier = Modifier.testTag("tx_use_current_price_btn")
                ) {
                    if (editorState.isFetchingPrice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.tx_use_current_price_cd),
                            tint = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tx_unit_price_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1.2f)) {
                val selectDateCd = stringResource(R.string.tx_date_select_cd)
                OutlinedTextField(
                    value = editorState.timestamp.toFormatDate(),
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text(
                            text = stringResource(R.string.tx_date_label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.DateRange,
                            contentDescription = selectDateCd,
                            tint = MaterialTheme.colorScheme.scrim
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = selectDateCd,
                            onClick = onOpenDatePicker
                        )
                        .testTag("tx_date_picker_btn")
                )
            }

            Box(modifier = Modifier.weight(0.8f)) {
                val selectTimeCd = stringResource(R.string.tx_time_select_cd)
                OutlinedTextField(
                    value = editorState.timestamp.toChartHour(),
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text(
                            text = stringResource(R.string.tx_time_label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_schedule_24dp),
                            contentDescription = selectTimeCd,
                            tint = MaterialTheme.colorScheme.scrim,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = selectTimeCd,
                            onClick = onOpenTimePicker
                        )
                        .testTag("tx_time_picker_btn")
                )
            }
        }

        OutlinedTextField(
            value = editorState.noteInput,
            onValueChange = { onIntent(PortfolioIntent.UpdateNoteInput(it)) },
            label = { Text(stringResource(R.string.tx_note_label)) },
            placeholder = { Text(stringResource(R.string.tx_note_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tx_note_input")
        )

        editorState.validationError?.let { errorMsg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TrendColor.DOWN.color,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_validation_error")
            ) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TrendColor.DOWN.onColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

            Spacer(modifier = Modifier.height(4.dp))
        }

        val activeAmountValue = if (isTotalMode) parsedTotal else parsedQty
        val canConfirm = !editorState.isSaving && activeAmountValue > 0.0

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { onIntent(PortfolioIntent.SaveTransaction) },
            enabled = canConfirm,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.scrim,
                contentColor = Color.White,
                disabledContainerColor = MaterialTheme.colorScheme.tertiary,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .height(52.dp)
                .testTag("tx_save_btn")
        ) {
            if (editorState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Text(
                    text = if (editorState.editingTransactionId != null) {
                        stringResource(R.string.tx_save_changes)
                    } else {
                        stringResource(R.string.tx_confirm_operation)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OperationTypeChip(
    label: String,
    selected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var textSize by remember(label) { mutableStateOf(13.sp) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedContainer else MaterialTheme.colorScheme.tertiary,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) selectedContent.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontSize = textSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layoutResult ->
                    if (layoutResult.didOverflowWidth && textSize.value > 10.5f) {
                        textSize = (textSize.value - 0.5f).sp
                    }
                }
            )
        }
    }
}

@Composable
private fun TransferSubtypeChip(
    label: String,
    selected: Boolean,
    selectedAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) selectedAccent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) selectedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun CoinAvatar(
    imageUrl: String,
    symbol: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 38
) {
    if (imageUrl.isNotBlank()) {
        GlideImage(
            model = imageUrl,
            contentDescription = symbol,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary)
        )
    } else {
        Box(
            modifier = modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = symbol.take(3).ifBlank { "?" },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
