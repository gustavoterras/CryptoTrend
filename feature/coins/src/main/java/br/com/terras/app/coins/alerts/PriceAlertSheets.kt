@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)

package br.com.terras.app.coins.alerts

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import br.com.terras.app.coins.detail.domain.TradingConfluenceResult
import br.com.terras.app.coins.detail.domain.TradingHorizon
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
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.component.RippleTextFieldVariant
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

internal fun parseAlertTargetPriceInput(raw: String): Double? {
    val cleaned = raw.trim()
        .replace("\\s+".toRegex(), "")
    if (cleaned.isEmpty()) return null

    val lastComma = cleaned.lastIndexOf(',')
    val lastDot = cleaned.lastIndexOf('.')
    val normalized = when {
        lastComma >= 0 && lastDot >= 0 -> {
            if (lastComma > lastDot) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        }
        lastComma >= 0 -> cleaned.replace(',', '.')
        else -> cleaned
    }

    val value = normalized.toDoubleOrNull() ?: return null
    return value.takeIf { it.isFinite() && it > 0.0 }
}

internal fun formatEditableTargetPrice(price: Double): String {
    if (!price.isFinite() || price <= 0.0) return ""
    val decimals = when {
        price >= 100.0 -> 2
        price >= 1.0 -> 2
        price >= 0.01 -> 4
        price >= 0.0001 -> 6
        else -> 8
    }
    return BigDecimal.valueOf(price)
        .setScale(decimals, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

internal fun hasNotificationPermission(context: Context): Boolean {
    val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
internal fun rememberNotificationPermissionRequester(
    onDeniedOrDisabled: () -> Unit
): (onAuthorized: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pendingAuthorizedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingAuthorizedAction
        pendingAuthorizedAction = null
        if (granted && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            action?.invoke()
        } else {
            onDeniedOrDisabled()
        }
    }

    return remember(context, launcher, onDeniedOrDisabled) {
        { onAuthorized ->
            if (hasNotificationPermission(context)) {
                onAuthorized()
            } else if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingAuthorizedAction = onAuthorized
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onDeniedOrDisabled()
            }
        }
    }
}

@Composable
fun AlertsHeaderButton(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActive = activeCount > 0
    val contentDesc = if (hasActive) {
        stringResource(R.string.alert_home_button_active_cd, activeCount)
    } else {
        stringResource(R.string.alert_home_button_cd)
    }

    Box(modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .semantics { contentDescription = contentDesc }
                .testTag("home_alerts_button")
        ) {
            Box(
                modifier = Modifier.padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (hasActive) {
                    val composition by rememberLottieComposition(
                        LottieCompositionSpec.RawRes(R.raw.alert_bell_active)
                    )
                    val bellTintArgb = MaterialTheme.colorScheme.onSecondaryContainer.toArgb()
                    val waveTintArgb = MaterialTheme.colorScheme.scrim.toArgb()
                    val dynamicProperties = rememberLottieDynamicProperties(
                        rememberLottieDynamicProperty(
                            property = LottieProperty.COLOR,
                            value = bellTintArgb,
                            keyPath = arrayOf("**", "BellFill")
                        ),
                        rememberLottieDynamicProperty(
                            property = LottieProperty.STROKE_COLOR,
                            value = waveTintArgb,
                            keyPath = arrayOf("**", "WaveStroke")
                        )
                    )
                    if (composition != null) {
                        LottieAnimation(
                            composition = composition,
                            iterations = LottieConstants.IterateForever,
                            dynamicProperties = dynamicProperties,
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("home_alerts_active_lottie")
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_notifications_active_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_notifications_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DetailAlertBellButton(
    hasActiveAlerts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (hasActiveAlerts) {
        MaterialTheme.colorScheme.inversePrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("detail_alert_button")
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                painter = painterResource(
                    id = if (hasActiveAlerts) R.drawable.ic_notifications_active_24dp else R.drawable.ic_notifications_24dp
                ),
                contentDescription = stringResource(R.string.alert_detail_button_cd),
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (hasActiveAlerts) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim)
                )
            }
        }
    }
}

@Composable
fun PriceAlertQuickSheet(
    coinName: String,
    coinSymbol: String,
    coinImageUrl: String,
    currentPrice: Double,
    currentPriceFormatted: String,
    quoteCurrencyCode: String,
    coinAlerts: List<PriceAlertRecord>,
    onCreateAlert: (direction: PriceAlertDirection, targetPrice: Double, frequency: ConfluenceAlertFrequency) -> Unit,
    onToggleAlert: (alertId: Long, enabled: Boolean) -> Unit,
    onDeleteAlert: (alertId: Long) -> Unit,
    onOpenAllAlerts: (() -> Unit)? = null,
    initialMode: QuickAlertMode = QuickAlertMode.PRICE,
    confluenceResult: TradingConfluenceResult? = null,
    selectedTradingHorizon: TradingHorizon = TradingHorizon.SHORT_TERM,
    coinConfluenceAlerts: List<ConfluenceAlertRecord> = emptyList(),
    onCreateConfluenceAlert: (ConfluenceAlertFormSubmission) -> Unit = {},
    onToggleConfluenceAlert: (alertId: Long, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteConfluenceAlert: (alertId: Long) -> Unit = {},
    activeVsCurrency: String = quoteCurrencyCode.lowercase(Locale.US).ifBlank { currentVsCurrency() },
    usdToBrlRate: Double? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }

    // Price alert state
    var selectedDirection by remember { mutableStateOf(PriceAlertDirection.ABOVE) }
    var targetPriceInput by remember(currentPrice) {
        val suggested = if (currentPrice > 0.0) currentPrice * 1.05 else 0.0
        mutableStateOf(formatEditableTargetPrice(suggested))
    }
    var showValidationError by remember { mutableStateOf(false) }
    var priceAlertFrequency by remember { mutableStateOf(ConfluenceAlertFrequency.ONCE) }

    // Confluence alert state
    var confluenceHorizon by remember(selectedTradingHorizon) {
        mutableStateOf(
            if (selectedTradingHorizon == TradingHorizon.SWING) {
                ConfluenceAlertHorizon.SWING
            } else {
                ConfluenceAlertHorizon.SHORT_TERM
            }
        )
    }
    var confluenceCondition by remember { mutableStateOf(ConfluenceAlertCondition.ABOVE) }
    var confluenceScoreInput by remember { mutableStateOf("55") }
    var showConfluenceValidationError by remember { mutableStateOf(false) }
    var confluenceFrequency by remember { mutableStateOf(ConfluenceAlertFrequency.ONCE) }

    var showPermissionWarning by remember { mutableStateOf(false) }

    val requestNotificationPermission = rememberNotificationPermissionRequester {
        showPermissionWarning = true
    }

    val parsedTarget = remember(targetPriceInput) { parseAlertTargetPriceInput(targetPriceInput) }
    val distancePercent = remember(parsedTarget, currentPrice) {
        if (parsedTarget != null && currentPrice > 0.0) {
            ((parsedTarget - currentPrice) / currentPrice) * 100.0
        } else {
            null
        }
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("price_alert_quick_sheet")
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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlideImage(
                    model = coinImageUrl,
                    contentDescription = coinName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (activeMode == QuickAlertMode.PRICE) {
                                R.string.alert_sheet_title
                            } else {
                                R.string.alert_confluence_sheet_title
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = "$coinName (${coinSymbol.uppercase(Locale.US)}) • ${
                            stringResource(R.string.alert_sheet_subtitle_current_price, currentPriceFormatted)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Mode selector: Price vs Confluence
            val modeTrackShape = RoundedCornerShape(10.dp)
            val activeModeColor = if (LocalIsDarkTheme.current) {
                MaterialTheme.colorScheme.background
            } else {
                MaterialTheme.colorScheme.primary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(modeTrackShape)
                    .background(MaterialTheme.colorScheme.tertiary)
                    .padding(3.dp)
                    .testTag("quick_alert_mode_selector"),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    QuickAlertMode.PRICE to stringResource(R.string.alert_mode_price),
                    QuickAlertMode.CONFLUENCE to stringResource(R.string.alert_mode_confluence)
                ).forEach { (mode, label) ->
                    val selected = activeMode == mode
                    val modeOptionShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(modeOptionShape)
                            .background(if (selected) activeModeColor else Color.Transparent)
                            .clickable { activeMode = mode }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("quick_alert_mode_${mode.name.lowercase(Locale.US)}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.scrim
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showPermissionWarning) {
                NotificationPermissionWarningCard(
                    onOpenSettings = { openAppNotificationSettings(context) }
                )
            }

            if (activeMode == QuickAlertMode.PRICE) {
                // Direction toggle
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
                                .testTag("alert_direction_above_chip")
                        )
                        DirectionOptionChip(
                            label = "▼ ${stringResource(R.string.alert_direction_below)}",
                            selected = selectedDirection == PriceAlertDirection.BELOW,
                            accentColor = MaterialTheme.colorScheme.error,
                            onClick = { selectedDirection = PriceAlertDirection.BELOW },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("alert_direction_below_chip")
                        )
                    }
                }

                // Quick percentage chips when currentPrice > 0
                if (currentPrice > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(-10, -5, 5, 10).forEach { pct ->
                            val label = if (pct > 0) "+$pct%" else "$pct%"
                            Surface(
                                onClick = {
                                    val computed = currentPrice * (1.0 + pct / 100.0)
                                    selectedDirection = if (pct >= 0) PriceAlertDirection.ABOVE else PriceAlertDirection.BELOW
                                    targetPriceInput = formatEditableTargetPrice(computed)
                                    showValidationError = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("alert_preset_${pct}_chip")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (pct >= 0) {
                                            MaterialTheme.colorScheme.scrim
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Target price input
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = targetPriceInput,
                        onValueChange = { updated ->
                            targetPriceInput = updated
                            showValidationError = false
                        },
                        label = {
                            Text(stringResource(R.string.alert_target_price_label, quoteCurrencyCode))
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
                            .testTag("alert_target_price_input")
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
                    selectedFrequency = priceAlertFrequency,
                    onSelectFrequency = { priceAlertFrequency = it },
                    testTagPrefix = "price"
                )

                // Existing price alerts for this coin (flat, cardless list)
                if (coinAlerts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(
                            R.string.alert_coin_existing_title,
                            coinSymbol.uppercase(Locale.US),
                            coinAlerts.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Column {
                        coinAlerts.forEachIndexed { index, alert ->
                            CoinAlertRowItem(
                                alert = alert,
                                activeVsCurrency = activeVsCurrency,
                                usdToBrlRate = usdToBrlRate,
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
                                onDelete = { onDeleteAlert(alert.id) }
                            )
                            if (index < coinAlerts.lastIndex) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }

                QuickAlertBottomActions(
                    onOpenAllAlerts = onOpenAllAlerts?.let { openAll ->
                        {
                            onDismiss()
                            openAll()
                        }
                    },
                    onCreateClick = {
                        val target = parseAlertTargetPriceInput(targetPriceInput)
                        if (target == null) {
                            showValidationError = true
                        } else {
                            requestNotificationPermission {
                                showPermissionWarning = false
                                onCreateAlert(selectedDirection, target, priceAlertFrequency)
                            }
                        }
                    },
                    createButtonTestTag = "alert_create_submit_button"
                )
            } else {
                val liveScoreForSelectedHorizon = confluenceResult
                    ?.takeIf {
                        !it.isLoadingInitial &&
                            ((confluenceHorizon == ConfluenceAlertHorizon.SHORT_TERM &&
                                it.horizon == TradingHorizon.SHORT_TERM) ||
                                (confluenceHorizon == ConfluenceAlertHorizon.SWING &&
                                    it.horizon == TradingHorizon.SWING))
                    }
                    ?.score

                ConfluenceAlertFormFields(
                    selectedHorizon = confluenceHorizon,
                    onSelectHorizon = { confluenceHorizon = it },
                    selectedCondition = confluenceCondition,
                    onSelectCondition = { condition ->
                        confluenceCondition = condition
                        val currentVal = parseConfluenceTargetScoreInput(confluenceScoreInput)
                        if (condition == ConfluenceAlertCondition.ABOVE && currentVal != null && currentVal < 0) {
                            confluenceScoreInput = (-currentVal).toString()
                        } else if (condition == ConfluenceAlertCondition.BELOW && currentVal != null && currentVal > 0) {
                            confluenceScoreInput = (-currentVal).toString()
                        }
                    },
                    targetScoreInput = confluenceScoreInput,
                    onTargetScoreInputChange = { confluenceScoreInput = it },
                    showValidationError = showConfluenceValidationError,
                    onClearValidationError = { showConfluenceValidationError = false },
                    selectedFrequency = confluenceFrequency,
                    onSelectFrequency = { confluenceFrequency = it },
                    currentLiveScore = liveScoreForSelectedHorizon
                )

                if (coinConfluenceAlerts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(
                            R.string.alert_confluence_coin_existing_title,
                            coinSymbol.uppercase(Locale.US),
                            coinConfluenceAlerts.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Column {
                        coinConfluenceAlerts.forEachIndexed { index, alert ->
                            CoinConfluenceAlertRowItem(
                                alert = alert,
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
                                onDelete = { onDeleteConfluenceAlert(alert.id) }
                            )
                            if (index < coinConfluenceAlerts.lastIndex) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }

                QuickAlertBottomActions(
                    onOpenAllAlerts = onOpenAllAlerts?.let { openAll ->
                        {
                            onDismiss()
                            openAll()
                        }
                    },
                    onCreateClick = {
                        val parsedScore = parseConfluenceTargetScoreInput(confluenceScoreInput)
                        if (parsedScore == null) {
                            showConfluenceValidationError = true
                        } else {
                            requestNotificationPermission {
                                showPermissionWarning = false
                                onCreateConfluenceAlert(
                                    ConfluenceAlertFormSubmission(
                                        horizon = confluenceHorizon,
                                        condition = confluenceCondition,
                                        targetScore = parsedScore,
                                        frequency = confluenceFrequency
                                    )
                                )
                            }
                        }
                    },
                    createButtonTestTag = "confluence_alert_create_submit_button"
                )
            }
        }
    }
}

@Composable
private fun QuickAlertBottomActions(
    onOpenAllAlerts: (() -> Unit)?,
    onCreateClick: () -> Unit,
    createButtonTestTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onOpenAllAlerts != null) {
            OutlinedButton(
                onClick = onOpenAllAlerts,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 52.dp)
                    .testTag("alert_open_all_screen_button")
            ) {
                Text(
                    text = stringResource(R.string.alert_screen_open_all_cta),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    textAlign = TextAlign.Center
                )
            }
        }

        Button(
            onClick = onCreateClick,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = 52.dp)
                .testTag(createButtonTestTag)
        ) {
            Text(
                text = stringResource(R.string.alert_create_cta),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PriceAlertsManagerSheet(
    alerts: List<PriceAlertRecord>,
    onToggleAlert: (alertId: Long, enabled: Boolean) -> Unit,
    onDeleteAlert: (alertId: Long) -> Unit,
    onClearTriggeredHistory: () -> Unit,
    onOpenCoin: (coinId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPermissionWarning by remember { mutableStateOf(!hasNotificationPermission(context)) }
    val requestNotificationPermission = rememberNotificationPermissionRequester {
        showPermissionWarning = true
    }

    val activeAlerts = remember(alerts) { alerts.filter { it.isEnabled } }
    val inactiveAlerts = remember(alerts) { alerts.filterNot { it.isEnabled } }
    val hasTriggered = remember(inactiveAlerts) { inactiveAlerts.any { it.triggeredAtMillis != null } }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("price_alerts_manager_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.alert_manager_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = stringResource(R.string.alert_manager_subtitle, activeAlerts.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (hasTriggered) {
                    TextButton(
                        onClick = onClearTriggeredHistory,
                        modifier = Modifier.testTag("alert_clear_triggered_button")
                    ) {
                        Text(
                            text = stringResource(R.string.alert_manager_clear_history),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showPermissionWarning && alerts.isNotEmpty()) {
                NotificationPermissionWarningCard(
                    onOpenSettings = { openAppNotificationSettings(context) }
                )
            }

            Text(
                text = stringResource(R.string.alert_manager_background_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            if (alerts.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                        .testTag("alerts_empty_watermark"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertsEmptyStateLottie(size = 148.dp)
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
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    if (activeAlerts.isNotEmpty()) {
                        item(key = "header_active") {
                            Text(
                                text = stringResource(R.string.alert_manager_active_section, activeAlerts.size),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        items(
                            items = activeAlerts,
                            key = { "active_${it.id}" }
                        ) { alert ->
                            AlertManagerItemRow(
                                alert = alert,
                                onClick = {
                                    onDismiss()
                                    onOpenCoin(alert.coinId)
                                },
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
                                onDelete = { onDeleteAlert(alert.id) }
                            )
                        }
                    }

                    if (inactiveAlerts.isNotEmpty()) {
                        item(key = "header_inactive") {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.alert_manager_history_section, inactiveAlerts.size),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        items(
                            items = inactiveAlerts,
                            key = { "inactive_${it.id}" }
                        ) { alert ->
                            AlertManagerItemRow(
                                alert = alert,
                                onClick = {
                                    onDismiss()
                                    onOpenCoin(alert.coinId)
                                },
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
                                onDelete = { onDeleteAlert(alert.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DirectionOptionChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = 50.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun NotificationPermissionWarningCard(
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.alert_permission_banner_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.inversePrimary
        )
        Text(
            text = stringResource(R.string.alert_permission_banner_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.inversePrimary),
            modifier = Modifier
                .heightIn(min = 40.dp)
                .testTag("alert_open_settings_button")
        ) {
            Text(
                text = stringResource(R.string.alert_permission_open_settings),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun CoinAlertRowItem(
    alert: PriceAlertRecord,
    activeVsCurrency: String,
    usdToBrlRate: Double?,
    onToggleEnabled: (Boolean) -> Unit,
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
    val directionPrefix = if (alert.direction == PriceAlertDirection.ABOVE) "▲ ≥" else "▼ ≤"
    val directionColor = if (alert.direction == PriceAlertDirection.ABOVE) {
        MaterialTheme.colorScheme.scrim
    } else {
        MaterialTheme.colorScheme.error
    }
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("coin_alert_item_${alert.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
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
                        text = directionPrefix,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = directionColor,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = formattedTarget,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            modifier = Modifier.testTag("coin_alert_toggle_${alert.id}")
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("coin_alert_delete_${alert.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.alert_delete_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AlertManagerItemRow(
    alert: PriceAlertRecord,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val contentLocale = defaultContentLocale()
    val targetLocale = remember(alert.vsCurrency, contentLocale) {
        localeForVsCurrency(alert.vsCurrency, contentLocale)
    }
    val formattedTarget = remember(alert.targetPrice, targetLocale) {
        alert.targetPrice.formatLivePrice(targetLocale)
    }
    val directionColor = if (alert.direction == PriceAlertDirection.ABOVE) {
        MaterialTheme.colorScheme.scrim
    } else {
        MaterialTheme.colorScheme.error
    }
    val directionSymbol = if (alert.direction == PriceAlertDirection.ABOVE) "▲" else "▼"
    val directionLabel = if (alert.direction == PriceAlertDirection.ABOVE) {
        stringResource(R.string.alert_direction_above)
    } else {
        stringResource(R.string.alert_direction_below)
    }
    val frequencyLabel = confluenceFrequencyLabel(alert.frequency)
    val triggeredAt = alert.triggeredAtMillis
    val triggeredPrice = alert.lastTriggeredPrice
    val statusText = when {
        alert.isEnabled && alert.repeatEnabled && triggeredAt != null && triggeredPrice != null -> {
            stringResource(
                R.string.alert_price_status_repeating_last,
                frequencyLabel,
                triggeredAt.toFormatDateTime(),
                triggeredPrice.formatLivePrice(targetLocale)
            )
        }
        alert.isEnabled && alert.repeatEnabled -> {
            stringResource(R.string.alert_price_status_repeating, frequencyLabel)
        }
        alert.isEnabled -> stringResource(R.string.alert_status_active)
        triggeredAt != null && triggeredPrice != null -> {
            stringResource(
                R.string.alert_status_triggered,
                triggeredAt.toFormatDateTime(),
                triggeredPrice.formatLivePrice(targetLocale)
            )
        }
        else -> stringResource(R.string.alert_status_paused)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp)
                .testTag("manager_alert_card_${alert.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlideImage(
                model = alert.coinImageUrl,
                contentDescription = alert.coinName,
                modifier = Modifier
                    .size(34.dp)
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
                    Text(
                        text = "$directionSymbol $directionLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = directionColor,
                        fontSize = 11.sp
                    )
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}
