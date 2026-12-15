@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)

package br.com.terras.app.coins.alerts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.common.resolveConvertedAmount
import br.com.terras.app.common.toFormatDateTime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.dsm.ui.component.PullToRefreshWrapper
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.util.Locale

internal enum class AlertFilterTab {
    ALL,
    PRICE,
    CONFLUENCE
}

@Composable
fun PriceAlertsScreenCompose(
    onBackPress: () -> Unit,
    onOpenCoin: (coinId: String) -> Unit,
    viewModel: PriceAlertsViewModel = hiltViewModel()
) {
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val confluenceAlerts by viewModel.confluenceAlerts.collectAsStateWithLifecycle()
    val livePrices by viewModel.livePrices.collectAsStateWithLifecycle()
    val activeVsCurrency by viewModel.activeVsCurrency.collectAsStateWithLifecycle()
    val usdToBrlRate by viewModel.usdToBrlRate.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    PriceAlertsScreenContent(
        alerts = alerts,
        confluenceAlerts = confluenceAlerts,
        livePrices = livePrices,
        activeVsCurrency = activeVsCurrency,
        usdToBrlRate = usdToBrlRate,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refreshLivePrices,
        onBackPress = onBackPress,
        onOpenCoin = onOpenCoin,
        onToggleAlert = viewModel::toggleAlert,
        onDeleteAlert = viewModel::deleteAlert,
        onUpdateAlert = viewModel::updateAlert,
        onToggleConfluenceAlert = viewModel::toggleConfluenceAlert,
        onDeleteConfluenceAlert = viewModel::deleteConfluenceAlert,
        onUpdateConfluenceAlert = viewModel::updateConfluenceAlert,
        onClearTriggeredHistory = viewModel::clearTriggeredHistory
    )
}

@Composable
internal fun PriceAlertsScreenContent(
    alerts: List<PriceAlertRecord>,
    confluenceAlerts: List<ConfluenceAlertRecord> = emptyList(),
    livePrices: Map<String, Double>,
    activeVsCurrency: String = currentVsCurrency(),
    usdToBrlRate: Double? = null,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBackPress: () -> Unit,
    onOpenCoin: (coinId: String) -> Unit,
    onToggleAlert: (alertId: Long, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteAlert: (alertId: Long) -> Unit,
    onUpdateAlert: (
        alert: PriceAlertRecord,
        newDirection: PriceAlertDirection,
        newTargetPrice: Double,
        newFrequency: ConfluenceAlertFrequency,
        newVsCurrency: String?
    ) -> Unit,
    onToggleConfluenceAlert: (alertId: Long, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteConfluenceAlert: (alertId: Long) -> Unit = {},
    onUpdateConfluenceAlert: (alertId: Long, submission: ConfluenceAlertFormSubmission) -> Unit = { _, _ -> },
    onClearTriggeredHistory: () -> Unit
) {
    BackHandler(onBack = onBackPress)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showPermissionWarning by remember { mutableStateOf(!hasNotificationPermission(context)) }
    val requestNotificationPermission = rememberNotificationPermissionRequester {
        showPermissionWarning = true
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showPermissionWarning = !hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedFilter by rememberSaveable { mutableStateOf(AlertFilterTab.ALL) }
    var editingAlert by remember { mutableStateOf<PriceAlertRecord?>(null) }
    var editingConfluenceAlert by remember { mutableStateOf<ConfluenceAlertRecord?>(null) }
    val totalAlertsCount = alerts.size + confluenceAlerts.size
    val triggeredCount = remember(alerts, confluenceAlerts) {
        alerts.count { !it.isEnabled } +
            confluenceAlerts.count { !it.isEnabled && it.triggeredAtMillis != null }
    }

    val visiblePriceAlerts = remember(alerts, selectedFilter) {
        when (selectedFilter) {
            AlertFilterTab.ALL, AlertFilterTab.PRICE -> alerts
            AlertFilterTab.CONFLUENCE -> emptyList()
        }
    }
    val visibleConfluenceAlerts = remember(confluenceAlerts, selectedFilter) {
        when (selectedFilter) {
            AlertFilterTab.ALL, AlertFilterTab.CONFLUENCE -> confluenceAlerts
            AlertFilterTab.PRICE -> emptyList()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("price_alerts_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.alert_manager_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackPress,
                        modifier = Modifier.testTag("alerts_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.surface
                        )
                    }
                },
                actions = {
                    if (triggeredCount > 0) {
                        TextButton(
                            onClick = onClearTriggeredHistory,
                            modifier = Modifier.testTag("alert_clear_triggered_button")
                        ) {
                            Text(
                                text = stringResource(R.string.alert_manager_clear_history),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.scrim
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    navigationIconContentColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        PullToRefreshWrapper(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            indicatorTestTag = "alerts_pull_to_refresh"
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                )
            ) {
                item(key = "top_message") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_notifications_active_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.scrim,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.alert_manager_background_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                if (showPermissionWarning && totalAlertsCount > 0) {
                    item(key = "permission_warning") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            NotificationPermissionWarningCard(
                                onOpenSettings = { openAppNotificationSettings(context) }
                            )
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                item(key = "filter_tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("alerts_filter_tabs"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AlertFilterTab.ALL to stringResource(R.string.alert_manager_tab_all, totalAlertsCount),
                            AlertFilterTab.PRICE to stringResource(R.string.alert_manager_tab_price, alerts.size),
                            AlertFilterTab.CONFLUENCE to stringResource(R.string.alert_manager_tab_confluence, confluenceAlerts.size)
                        ).forEach { (tab, label) ->
                            val selected = selectedFilter == tab
                            val accent = MaterialTheme.colorScheme.scrim
                            Surface(
                                onClick = { selectedFilter = tab },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiary,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("alerts_filter_${tab.name.lowercase(Locale.US)}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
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

                if (visiblePriceAlerts.isEmpty() && visibleConfluenceAlerts.isEmpty()) {
                    item(key = "empty_state") {
                        AlertsEmptyStateSection()
                    }
                } else {
                    items(
                        items = visibleConfluenceAlerts,
                        key = { alert -> "confluence_${alert.id}" }
                    ) { alert ->
                        DedicatedConfluenceAlertRowItem(
                            alert = alert,
                            onClick = { onOpenCoin(alert.coinId) },
                            onToggleEnabled = { enabled ->
                                if (enabled) {
                                    requestNotificationPermission {
                                        showPermissionWarning = false
                                        onToggleConfluenceAlert(alert.id, true)
                                    }
                                } else {
                                    onToggleConfluenceAlert(alert.id, false)
                                }
                            },
                            onEdit = { editingConfluenceAlert = alert },
                            onDelete = { onDeleteConfluenceAlert(alert.id) }
                        )
                    }

                    items(
                        items = visiblePriceAlerts,
                        key = { alert -> "price_${alert.id}" }
                    ) { alert ->
                        DedicatedAlertRowItem(
                            alert = alert,
                            activeVsCurrency = activeVsCurrency,
                            usdToBrlRate = usdToBrlRate,
                            onClick = { onOpenCoin(alert.coinId) },
                            onToggleEnabled = { enabled ->
                                if (enabled) {
                                    requestNotificationPermission {
                                        showPermissionWarning = false
                                        onToggleAlert(alert.id, true)
                                    }
                                } else {
                                    onToggleAlert(alert.id, false)
                                }
                            },
                            onEdit = { editingAlert = alert },
                            onDelete = { onDeleteAlert(alert.id) }
                        )
                    }
                }
            }
        }
    }

    val currentEditing = editingAlert
    if (currentEditing != null) {
        val effectiveEditCurrency = if (
            currentEditing.vsCurrency.equals(activeVsCurrency, ignoreCase = true) ||
            (usdToBrlRate != null && usdToBrlRate > 0.0)
        ) {
            activeVsCurrency
        } else {
            currentEditing.vsCurrency
        }
        val lookupKey = PriceAlertsViewModel.priceLookupKey(
            coinId = currentEditing.coinId,
            vsCurrency = effectiveEditCurrency
        )
        val fallbackKey = PriceAlertsViewModel.priceLookupKey(
            coinId = currentEditing.coinId,
            vsCurrency = currentEditing.vsCurrency
        )
        val resolvedSpotPrice = livePrices[lookupKey] ?: livePrices[fallbackKey]?.let { fallbackSpot ->
            resolveConvertedAmount(
                amount = fallbackSpot,
                storedVsCurrency = currentEditing.vsCurrency,
                targetVsCurrency = effectiveEditCurrency,
                usdToBrlRate = usdToBrlRate
            ).first
        }
        EditPriceAlertSheet(
            alert = currentEditing,
            activeVsCurrency = activeVsCurrency,
            usdToBrlRate = usdToBrlRate,
            currentSpotPrice = resolvedSpotPrice,
            onSave = { direction, targetPrice, frequency, vsCurrency ->
                requestNotificationPermission {
                    showPermissionWarning = false
                    onUpdateAlert(currentEditing, direction, targetPrice, frequency, vsCurrency)
                    editingAlert = null
                }
            },
            onDismiss = { editingAlert = null }
        )
    }

    val currentEditingConfluence = editingConfluenceAlert
    if (currentEditingConfluence != null) {
        EditConfluenceAlertSheet(
            alert = currentEditingConfluence,
            onSave = { submission ->
                requestNotificationPermission {
                    showPermissionWarning = false
                    onUpdateConfluenceAlert(currentEditingConfluence.id, submission)
                    editingConfluenceAlert = null
                }
            },
            onDismiss = { editingConfluenceAlert = null }
        )
    }
}

@Composable
internal fun AlertsEmptyStateLottie(
    size: Dp = 180.dp,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.alerts_empty_bell)
    )
    val watermarkBaseArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val watermarkAccentArgb = MaterialTheme.colorScheme.scrim.toArgb()
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "AlertBaseFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "AlertSoftFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "AlertBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "AlertBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "AlertAccentFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "AlertAccentStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "AlertAccentStroke")
        )
    )
    val emptyContentDescription = stringResource(R.string.alert_manager_empty_animation_cd)

    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        speed = 0.85f,
        dynamicProperties = dynamicProperties,
        modifier = modifier
            .size(size)
            .alpha(0.28f)
            .semantics {
                contentDescription = emptyContentDescription
            }
            .testTag("alerts_empty_lottie")
    )
}

@Composable
private fun AlertsEmptyStateSection() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp)
            .testTag("alerts_empty_watermark"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AlertsEmptyStateLottie(size = 180.dp)
        Text(
            text = stringResource(R.string.alert_manager_empty_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.alert_manager_empty_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DedicatedAlertRowItem(
    alert: PriceAlertRecord,
    activeVsCurrency: String,
    usdToBrlRate: Double?,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val contentLocale = defaultContentLocale()
    val (displayTargetPrice, effectiveCurrency) = remember(
        alert.targetPrice,
        alert.vsCurrency,
        activeVsCurrency,
        usdToBrlRate
    ) {
        resolveConvertedAmount(
            amount = alert.targetPrice,
            storedVsCurrency = alert.vsCurrency,
            targetVsCurrency = activeVsCurrency,
            usdToBrlRate = usdToBrlRate
        )
    }
    val targetLocale = remember(effectiveCurrency, contentLocale) {
        localeForVsCurrency(effectiveCurrency, contentLocale)
    }
    val formattedTarget = remember(displayTargetPrice, targetLocale) {
        displayTargetPrice.formatLivePrice(targetLocale)
    }
    val directionColor = if (alert.direction == PriceAlertDirection.ABOVE) {
        MaterialTheme.colorScheme.scrim
    } else {
        MaterialTheme.colorScheme.error
    }
    val directionBadge = if (alert.direction == PriceAlertDirection.ABOVE) "▲ ≥" else "▼ ≤"
    val frequencyLabel = confluenceFrequencyLabel(alert.frequency)
    val triggeredAt = alert.triggeredAtMillis
    val displayTriggeredPrice = remember(
        alert.lastTriggeredPrice,
        alert.vsCurrency,
        effectiveCurrency,
        usdToBrlRate
    ) {
        alert.lastTriggeredPrice?.let { price ->
            resolveConvertedAmount(
                amount = price,
                storedVsCurrency = alert.vsCurrency,
                targetVsCurrency = effectiveCurrency,
                usdToBrlRate = usdToBrlRate
            ).first
        }
    }
    val statusText = when {
        alert.isEnabled && alert.repeatEnabled && triggeredAt != null && displayTriggeredPrice != null -> {
            stringResource(
                R.string.alert_price_status_repeating_last,
                frequencyLabel,
                triggeredAt.toFormatDateTime(),
                displayTriggeredPrice.formatLivePrice(targetLocale)
            )
        }
        alert.isEnabled && alert.repeatEnabled -> {
            stringResource(R.string.alert_price_status_repeating, frequencyLabel)
        }
        alert.isEnabled -> stringResource(R.string.alert_status_active)
        triggeredAt != null && displayTriggeredPrice != null -> {
            stringResource(
                R.string.alert_status_triggered,
                triggeredAt.toFormatDateTime(),
                displayTriggeredPrice.formatLivePrice(targetLocale)
            )
        }
        else -> stringResource(R.string.alert_status_paused)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)
                .testTag("manager_alert_card_${alert.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlideImage(
                model = alert.coinImageUrl,
                contentDescription = alert.coinName,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = alert.coinSymbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = alert.coinName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(directionColor.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = directionBadge,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = directionColor,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = formattedTarget,
                        style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alert.isEnabled) {
                        MaterialTheme.colorScheme.scrim
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = alert.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.testTag("manager_alert_toggle_${alert.id}")
            )

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manager_alert_edit_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.alert_screen_edit_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manager_alert_delete_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.alert_delete_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun DedicatedConfluenceAlertRowItem(
    alert: ConfluenceAlertRecord,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val conditionColor = if (alert.condition == ConfluenceAlertCondition.ABOVE) {
        TrendColor.UP.textColor
    } else {
        TrendColor.DOWN.textColor
    }
    val horizonLabel = stringResource(
        if (alert.horizon == ConfluenceAlertHorizon.SHORT_TERM) {
            R.string.analysis_confluence_horizon_short
        } else {
            R.string.analysis_confluence_horizon_swing
        }
    )
    val conditionSymbol = if (alert.condition == ConfluenceAlertCondition.ABOVE) "▲ ≥" else "▼ ≤"
    val targetText = "$conditionSymbol ${formatConfluenceSignedScore(alert.targetScore)}"
    val frequencyLabel = confluenceFrequencyLabel(alert.frequency)
    val triggeredAt = alert.triggeredAtMillis
    val triggeredScore = alert.lastTriggeredScore
    val statusText = when {
        alert.isEnabled && alert.repeatEnabled && triggeredAt != null && triggeredScore != null -> {
            stringResource(
                R.string.alert_confluence_status_repeating_last,
                frequencyLabel,
                triggeredAt.toFormatDateTime(),
                formatConfluenceSignedScore(triggeredScore)
            )
        }
        alert.isEnabled && alert.repeatEnabled -> {
            stringResource(R.string.alert_confluence_status_repeating, frequencyLabel)
        }
        alert.isEnabled -> stringResource(R.string.alert_status_active)
        triggeredAt != null && triggeredScore != null -> {
            stringResource(
                R.string.alert_confluence_status_triggered,
                triggeredAt.toFormatDateTime(),
                formatConfluenceSignedScore(triggeredScore)
            )
        }
        else -> stringResource(R.string.alert_status_paused)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)
                .testTag("manager_confluence_alert_card_${alert.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlideImage(
                model = alert.coinImageUrl,
                contentDescription = alert.coinName,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = alert.coinSymbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = alert.coinName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(conditionColor.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = targetText,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = conditionColor,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = horizonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alert.isEnabled) {
                        MaterialTheme.colorScheme.scrim
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = alert.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.testTag("manager_confluence_alert_toggle_${alert.id}")
            )

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manager_confluence_alert_edit_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.alert_screen_edit_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manager_confluence_alert_delete_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.alert_delete_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun EditPriceAlertSheet(
    alert: PriceAlertRecord,
    activeVsCurrency: String,
    usdToBrlRate: Double?,
    currentSpotPrice: Double?,
    onSave: (
        direction: PriceAlertDirection,
        targetPrice: Double,
        frequency: ConfluenceAlertFrequency,
        vsCurrency: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val contentLocale = defaultContentLocale()
    val (convertedInitialTarget, effectiveCurrency) = remember(
        alert.id,
        alert.targetPrice,
        alert.vsCurrency,
        activeVsCurrency,
        usdToBrlRate
    ) {
        resolveConvertedAmount(
            amount = alert.targetPrice,
            storedVsCurrency = alert.vsCurrency,
            targetVsCurrency = activeVsCurrency,
            usdToBrlRate = usdToBrlRate
        )
    }
    val targetLocale = remember(effectiveCurrency, contentLocale) {
        localeForVsCurrency(effectiveCurrency, contentLocale)
    }

    var selectedDirection by remember(alert.id) { mutableStateOf(alert.direction) }
    var targetPriceInput by remember(alert.id, effectiveCurrency) {
        mutableStateOf(formatEditableTargetPrice(convertedInitialTarget))
    }
    var selectedFrequency by remember(alert.id) { mutableStateOf(alert.frequency) }
    var showValidationError by remember { mutableStateOf(false) }

    val parsedTarget = remember(targetPriceInput) { parseAlertTargetPriceInput(targetPriceInput) }
    val distancePercent = remember(parsedTarget, currentSpotPrice) {
        if (parsedTarget != null && currentSpotPrice != null && currentSpotPrice > 0.0) {
            ((parsedTarget - currentSpotPrice) / currentSpotPrice) * 100.0
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("edit_price_alert_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlideImage(
                    model = alert.coinImageUrl,
                    contentDescription = alert.coinName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.alert_screen_edit_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    val subtitleText = if (currentSpotPrice != null && currentSpotPrice > 0.0) {
                        "${alert.coinName} (${alert.coinSymbol}) • ${
                            stringResource(
                                R.string.alert_sheet_subtitle_current_price,
                                currentSpotPrice.formatLivePrice(targetLocale)
                            )
                        }"
                    } else {
                        "${alert.coinName} (${alert.coinSymbol})"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.alert_direction_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DirectionOptionChip(
                        label = "▲ ${stringResource(R.string.alert_direction_above)}",
                        selected = selectedDirection == PriceAlertDirection.ABOVE,
                        accentColor = MaterialTheme.colorScheme.scrim,
                        onClick = { selectedDirection = PriceAlertDirection.ABOVE },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("edit_alert_direction_above_chip")
                    )
                    DirectionOptionChip(
                        label = "▼ ${stringResource(R.string.alert_direction_below)}",
                        selected = selectedDirection == PriceAlertDirection.BELOW,
                        accentColor = MaterialTheme.colorScheme.error,
                        onClick = { selectedDirection = PriceAlertDirection.BELOW },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("edit_alert_direction_below_chip")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = targetPriceInput,
                    onValueChange = { updated ->
                        targetPriceInput = updated
                        showValidationError = false
                    },
                    label = {
                        Text(
                            stringResource(
                                R.string.alert_target_price_label,
                                effectiveCurrency.uppercase(Locale.US)
                            )
                        )
                    },
                    placeholder = {
                        Text(stringResource(R.string.alert_target_price_placeholder))
                    },
                    singleLine = true,
                    isError = showValidationError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.surface,
                        unfocusedTextColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.scrim,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.scrim,
                        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        cursorColor = MaterialTheme.colorScheme.scrim
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_alert_target_price_input")
                )

                if (showValidationError) {
                    Text(
                        text = stringResource(R.string.alert_error_invalid_price),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (distancePercent != null) {
                    Text(
                        text = stringResource(
                            R.string.alert_distance_from_current,
                            distancePercent.formatPercentage()
                        ),
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = if (distancePercent >= 0.0) {
                            MaterialTheme.colorScheme.scrim
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            AlertFrequencyDropdown(
                selectedFrequency = selectedFrequency,
                onSelectFrequency = { selectedFrequency = it },
                testTagPrefix = "edit_price"
            )

            Button(
                onClick = {
                    val target = parseAlertTargetPriceInput(targetPriceInput)
                    if (target == null) {
                        showValidationError = true
                    } else {
                        onSave(selectedDirection, target, selectedFrequency, effectiveCurrency)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .heightIn(min = 52.dp)
                    .testTag("edit_alert_save_button")
            ) {
                Text(
                    text = stringResource(R.string.alert_screen_save_changes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
