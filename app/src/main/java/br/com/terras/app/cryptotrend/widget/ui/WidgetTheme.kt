package br.com.terras.app.cryptotrend.widget.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import br.com.terras.app.common.settings.AppThemeMode
import br.com.terras.app.cryptotrend.widget.model.WidgetSurfaceOpacity
import br.com.terras.app.cryptotrend.widget.model.WidgetThemeOverride
import br.com.terras.app.dsm.ui.theme.md_theme_dark_background
import br.com.terras.app.dsm.ui.theme.md_theme_dark_error
import br.com.terras.app.dsm.ui.theme.md_theme_dark_inversePrimary
import br.com.terras.app.dsm.ui.theme.md_theme_dark_on_secondary_container
import br.com.terras.app.dsm.ui.theme.md_theme_dark_on_surface_variant
import br.com.terras.app.dsm.ui.theme.md_theme_dark_outline
import br.com.terras.app.dsm.ui.theme.md_theme_dark_outlineVariant
import br.com.terras.app.dsm.ui.theme.md_theme_dark_primary
import br.com.terras.app.dsm.ui.theme.md_theme_dark_scrim
import br.com.terras.app.dsm.ui.theme.md_theme_dark_secondary_container
import br.com.terras.app.dsm.ui.theme.md_theme_dark_surface
import br.com.terras.app.dsm.ui.theme.md_theme_light_background
import br.com.terras.app.dsm.ui.theme.md_theme_light_error
import br.com.terras.app.dsm.ui.theme.md_theme_light_inversePrimary
import br.com.terras.app.dsm.ui.theme.md_theme_light_on_secondary_container
import br.com.terras.app.dsm.ui.theme.md_theme_light_on_surface_variant
import br.com.terras.app.dsm.ui.theme.md_theme_light_outline
import br.com.terras.app.dsm.ui.theme.md_theme_light_outlineVariant
import br.com.terras.app.dsm.ui.theme.md_theme_light_primary
import br.com.terras.app.dsm.ui.theme.md_theme_light_scrim
import br.com.terras.app.dsm.ui.theme.md_theme_light_secondary
import br.com.terras.app.dsm.ui.theme.md_theme_light_secondary_container
import br.com.terras.app.dsm.ui.theme.md_theme_light_surface

/**
 * Palette resolved strictly from DSMTheme tokens for Jetpack Glance widgets.
 */
data class WidgetPalette(
    val isDark: Boolean,
    val background: Color,
    val surfaceRaised: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val positive: Color,
    val positiveContainer: Color,
    val positiveOnContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val pausedIcon: Color,
    val allocationColors: List<Int>
) {
    val positiveArgb: Int get() = colorToArgb(positive)
    val negativeArgb: Int get() = colorToArgb(negative)
    val dividerArgb: Int get() = colorToArgb(divider)
    val textMutedArgb: Int get() = colorToArgb(textSecondary)
    val surfaceRaisedArgb: Int get() = colorToArgb(surfaceRaised)
    val textPrimaryArgb: Int get() = colorToArgb(textPrimary)
}

object WidgetThemeResolver {

    fun resolvePalette(
        context: Context,
        themeOverride: WidgetThemeOverride,
        appThemeMode: AppThemeMode,
        opacity: WidgetSurfaceOpacity
    ): WidgetPalette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val useDark = when (themeOverride) {
            WidgetThemeOverride.DARK -> true
            WidgetThemeOverride.LIGHT -> false
            WidgetThemeOverride.SYSTEM -> when (appThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }
        }

        return if (useDark) {
            WidgetPalette(
                isDark = true,
                background = md_theme_dark_background.copy(alpha = opacity.alpha),
                surfaceRaised = md_theme_dark_primary,
                border = md_theme_dark_outlineVariant,
                divider = md_theme_dark_outlineVariant,
                textPrimary = md_theme_dark_surface,
                textSecondary = md_theme_dark_on_surface_variant,
                positive = md_theme_dark_scrim,
                positiveContainer = md_theme_dark_secondary_container,
                positiveOnContainer = md_theme_dark_on_secondary_container,
                negative = md_theme_dark_error,
                negativeContainer = md_theme_dark_error.copy(alpha = 0.16f),
                amber = md_theme_dark_inversePrimary,
                amberContainer = md_theme_dark_inversePrimary.copy(alpha = 0.16f),
                pausedIcon = md_theme_dark_outline,
                allocationColors = listOf(
                    colorToArgb(md_theme_dark_scrim),
                    colorToArgb(md_theme_dark_inversePrimary),
                    colorToArgb(md_theme_dark_outline)
                )
            )
        } else {
            WidgetPalette(
                isDark = false,
                background = md_theme_light_background.copy(alpha = opacity.alpha),
                surfaceRaised = md_theme_light_primary,
                border = md_theme_light_outlineVariant,
                divider = md_theme_light_outlineVariant,
                textPrimary = md_theme_light_surface,
                textSecondary = md_theme_light_on_surface_variant,
                positive = md_theme_light_secondary,
                positiveContainer = md_theme_light_secondary_container,
                positiveOnContainer = md_theme_light_on_secondary_container,
                negative = md_theme_light_error,
                negativeContainer = md_theme_light_error.copy(alpha = 0.12f),
                amber = md_theme_light_inversePrimary,
                amberContainer = md_theme_light_inversePrimary.copy(alpha = 0.14f),
                pausedIcon = md_theme_light_outline,
                allocationColors = listOf(
                    colorToArgb(md_theme_light_scrim),
                    colorToArgb(md_theme_light_inversePrimary),
                    colorToArgb(md_theme_light_outline)
                )
            )
        }
    }
}

private fun colorToArgb(color: Color): Int {
    val a = (color.alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (color.red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (color.green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (color.blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
