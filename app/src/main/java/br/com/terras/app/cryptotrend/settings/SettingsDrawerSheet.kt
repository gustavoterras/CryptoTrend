package br.com.terras.app.cryptotrend.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.settings.AppCurrency
import br.com.terras.app.common.settings.AppLanguage
import br.com.terras.app.common.settings.AppSettingsState
import br.com.terras.app.common.settings.AppThemeMode
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme

@Composable
fun SettingsDrawerSheet(
    settingsState: AppSettingsState,
    activeAlertsCount: Int,
    onCloseDrawer: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectCurrency: (AppCurrency) -> Unit,
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        modifier = modifier
            .widthIn(max = 336.dp)
            .testTag("settings_drawer_sheet"),
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            DrawerHeader(onCloseDrawer = onCloseDrawer)

            DrawerAlertsRow(
                onClick = onNavigateToAlerts
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DrawerSectionLabel(
                    iconRes = R.drawable.ic_palette_24dp,
                    title = stringResource(R.string.drawer_section_appearance)
                )

                DrawerSegmentedOptionsRow(
                    options = listOf(
                        DrawerOption(
                            value = AppThemeMode.SYSTEM,
                            label = stringResource(R.string.drawer_theme_system),
                            testTag = "settings_theme_system"
                        ),
                        DrawerOption(
                            value = AppThemeMode.LIGHT,
                            label = stringResource(R.string.drawer_theme_light),
                            testTag = "settings_theme_light"
                        ),
                        DrawerOption(
                            value = AppThemeMode.DARK,
                            label = stringResource(R.string.drawer_theme_dark),
                            testTag = "settings_theme_dark"
                        )
                    ),
                    selectedValue = settingsState.themeMode,
                    onSelect = onSelectThemeMode
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DrawerSectionLabel(
                    iconRes = R.drawable.ic_language_24dp,
                    title = stringResource(R.string.drawer_section_language)
                )

                DrawerSegmentedOptionsRow(
                    options = listOf(
                        DrawerOption(
                            value = AppLanguage.PT,
                            label = stringResource(R.string.drawer_language_pt_full),
                            badge = stringResource(R.string.drawer_language_pt),
                            testTag = "settings_language_pt"
                        ),
                        DrawerOption(
                            value = AppLanguage.EN,
                            label = stringResource(R.string.drawer_language_en_full),
                            badge = stringResource(R.string.drawer_language_en),
                            testTag = "settings_language_en"
                        )
                    ),
                    selectedValue = settingsState.language,
                    onSelect = onSelectLanguage
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DrawerSectionLabel(
                    iconRes = R.drawable.ic_currency_exchange_24dp,
                    title = stringResource(R.string.drawer_section_currency)
                )

                DrawerSegmentedOptionsRow(
                    options = listOf(
                        DrawerOption(
                            value = AppCurrency.BRL,
                            label = stringResource(R.string.drawer_currency_brl),
                            testTag = "settings_currency_brl"
                        ),
                        DrawerOption(
                            value = AppCurrency.USD,
                            label = stringResource(R.string.drawer_currency_usd),
                            testTag = "settings_currency_usd"
                        )
                    ),
                    selectedValue = settingsState.currency,
                    onSelect = onSelectCurrency
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.drawer_footer_independent_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun DrawerHeader(onCloseDrawer: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.crypto_trend_logo),
                    contentDescription = stringResource(R.string.splash_logo_content_description),
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.drawer_menu_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.drawer_menu_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onCloseDrawer,
            modifier = Modifier
                .size(48.dp)
                .testTag("settings_drawer_close_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.drawer_menu_close_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DrawerSectionLabel(
    iconRes: Int,
    title: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start)
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.scrim,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun DrawerAlertsRow(
    onClick: () -> Unit
) {
    val openCd = stringResource(R.string.drawer_alerts_open_cd)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = openCd }
            .testTag("settings_drawer_alerts_item")
            .padding(horizontal = 0.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start)
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_notifications_active_24dp),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.scrim,
            modifier = Modifier.size(20.dp)
        )

        Text(
            text = stringResource(R.string.drawer_alerts_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

private data class DrawerOption<T>(
    val value: T,
    val label: String,
    val badge: String? = null,
    val testTag: String
)

@Composable
private fun <T> DrawerSegmentedOptionsRow(
    options: List<DrawerOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit
) {
    val isDarkTheme = LocalIsDarkTheme.current
    val selectedPillColor = if (isDarkTheme) {
        MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.primary
    }
    val selectedIndex = options.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0)

    SegmentedControl(
        items = options.map { it.label },
        defaultSelectedItemIndex = selectedIndex,
        equalWidth = true,
        itemHeight = 48.dp,
        itemSpacing = 4.dp,
        chipHorizontalPadding = 8.dp,
        chipVerticalPadding = 10.dp,
        color = selectedPillColor,
        unselectedColor = Color.Transparent,
        selectedTextColorOverride = MaterialTheme.colorScheme.surface,
        trackColor = MaterialTheme.colorScheme.tertiary,
        trackPadding = 4.dp,
        itemTestTags = options.map { it.testTag },
        itemBadges = options.map { it.badge },
        showSelectionDot = true,
        modifier = Modifier.fillMaxWidth(),
        onItemSelection = { index ->
            options.getOrNull(index)?.let { onSelect(it.value) }
        }
    )
}

@ThemePreviews
@Composable
private fun SettingsDrawerSheetPreview() {
    DSMTheme(activeQuoteCurrency = "USD") {
        SettingsDrawerSheet(
            settingsState = AppSettingsState(
                themeMode = AppThemeMode.DARK,
                language = AppLanguage.PT,
                currency = AppCurrency.USD
            ),
            activeAlertsCount = 3,
            onCloseDrawer = {},
            onNavigateToAlerts = {},
            onSelectThemeMode = {},
            onSelectLanguage = {},
            onSelectCurrency = {}
        )
    }
}
