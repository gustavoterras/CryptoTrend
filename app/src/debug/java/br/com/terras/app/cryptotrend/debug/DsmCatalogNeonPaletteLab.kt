package br.com.terras.app.cryptotrend.debug

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.component.OptionChipStyle
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.SparklineChartView
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale

internal enum class NeonPaletteOption(
    val shortCode: String,
    val labelRes: Int,
    val descRes: Int
) {
    CURRENT(
        shortCode = "Atual",
        labelRes = R.string.dsm_neon_opt_current,
        descRes = R.string.dsm_neon_opt_current_desc
    ),
    N1_MINT_AMBER(
        shortCode = "N1",
        labelRes = R.string.dsm_neon_opt_n1,
        descRes = R.string.dsm_neon_opt_n1_desc
    ),
    N2_LIME_GOLD(
        shortCode = "N2",
        labelRes = R.string.dsm_neon_opt_n2,
        descRes = R.string.dsm_neon_opt_n2_desc
    ),
    N3_EMERALD_SUNSET(
        shortCode = "N3",
        labelRes = R.string.dsm_neon_opt_n3,
        descRes = R.string.dsm_neon_opt_n3_desc
    )
}

internal data class NeonPaletteTokens(
    val greenAccent: Color,
    val greenStrong: Color,
    val greenContainer: Color,
    val onGreenContainer: Color,
    val amberAccent: Color,
    val errorAccent: Color
)

internal fun NeonPaletteOption.tokensFor(isDark: Boolean): NeonPaletteTokens = when (this) {
    NeonPaletteOption.CURRENT -> if (isDark) {
        NeonPaletteTokens(
            greenAccent = Color(0xFF4BFF7A),
            greenStrong = Color(0xFF16C954),
            greenContainer = Color(0xFF103A1E),
            onGreenContainer = Color(0xFF66FF8E),
            amberAccent = Color(0xFFFFD028),
            errorAccent = Color(0xFFE04838)
        )
    } else {
        NeonPaletteTokens(
            greenAccent = Color(0xFF00D65B),
            greenStrong = Color(0xFF00AD47),
            greenContainer = Color(0xFFD4FFE2),
            onGreenContainer = Color(0xFF006128),
            amberAccent = Color(0xFFF5B700),
            errorAccent = Color(0xFFE04838)
        )
    }

    NeonPaletteOption.N1_MINT_AMBER -> if (isDark) {
        NeonPaletteTokens(
            greenAccent = Color(0xFF39FF9C),
            greenStrong = Color(0xFF0FBF6A),
            greenContainer = Color(0xFF0E3B27),
            onGreenContainer = Color(0xFF4BFFAD),
            amberAccent = Color(0xFFFFB020),
            errorAccent = Color(0xFFFF4D5E)
        )
    } else {
        NeonPaletteTokens(
            greenAccent = Color(0xFF00C875),
            greenStrong = Color(0xFF00A862),
            greenContainer = Color(0xFFD2FDE9),
            onGreenContainer = Color(0xFF006B3E),
            amberAccent = Color(0xFFFF9F0A),
            errorAccent = Color(0xFFEF3B4C)
        )
    }

    NeonPaletteOption.N2_LIME_GOLD -> if (isDark) {
        NeonPaletteTokens(
            greenAccent = Color(0xFF4BFF7A),
            greenStrong = Color(0xFF16C954),
            greenContainer = Color(0xFF103A1E),
            onGreenContainer = Color(0xFF66FF8E),
            amberAccent = Color(0xFFFFD028),
            errorAccent = Color(0xFFFF4769)
        )
    } else {
        NeonPaletteTokens(
            greenAccent = Color(0xFF00D65B),
            greenStrong = Color(0xFF00AD47),
            greenContainer = Color(0xFFD4FFE2),
            onGreenContainer = Color(0xFF006128),
            amberAccent = Color(0xFFF5B700),
            errorAccent = Color(0xFFE63956)
        )
    }

    NeonPaletteOption.N3_EMERALD_SUNSET -> if (isDark) {
        NeonPaletteTokens(
            greenAccent = Color(0xFF4EF5B3),
            greenStrong = Color(0xFF14B881),
            greenContainer = Color(0xFF0D382B),
            onGreenContainer = Color(0xFF6DFFCB),
            amberAccent = Color(0xFFFFA62B),
            errorAccent = Color(0xFFFF5470)
        )
    } else {
        NeonPaletteTokens(
            greenAccent = Color(0xFF05C484),
            greenStrong = Color(0xFF009E6B),
            greenContainer = Color(0xFFCCFBF1),
            onGreenContainer = Color(0xFF065F46),
            amberAccent = Color(0xFFFF8A00),
            errorAccent = Color(0xFFE63956)
        )
    }
}

internal fun ColorScheme.withNeonPalette(option: NeonPaletteOption, isDark: Boolean): ColorScheme {
    if (option == NeonPaletteOption.CURRENT) return this
    val t = option.tokensFor(isDark)
    return copy(
        secondary = t.greenStrong,
        secondaryContainer = t.greenContainer,
        onSecondaryContainer = t.onGreenContainer,
        scrim = t.greenAccent,
        surfaceTint = t.greenAccent,
        inversePrimary = t.amberAccent,
        error = t.errorAccent
    )
}

@Composable
internal fun NeonPaletteLabSection(
    selectedPalette: NeonPaletteOption,
    onSelectPalette: (NeonPaletteOption) -> Unit,
    applyAcrossCatalog: Boolean,
    onToggleApplyAcrossCatalog: () -> Unit,
    onCardTapped: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val baseTokens = remember(isDark) { NeonPaletteOption.CURRENT.tokensFor(isDark) }
    val activeTokens = remember(selectedPalette, isDark) { selectedPalette.tokensFor(isDark) }

    val labels = NeonPaletteOption.entries.map { stringResource(it.labelRes) }
    val chipItems = remember(labels) {
        NeonPaletteOption.entries.mapIndexed { idx, opt ->
            OptionChipItem(
                value = opt,
                label = labels[idx],
                testTag = "dsm_neon_chip_${opt.shortCode.lowercase(Locale.US)}"
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Title + Global Catalog Apply Toggle
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.dsm_neon_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f)
                )
                val toggleState = stringResource(
                    if (applyAcrossCatalog) R.string.dsm_state_on else R.string.dsm_state_off
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (applyAcrossCatalog) activeTokens.greenContainer else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Switch, onClick = onToggleApplyAcrossCatalog)
                        .testTag("dsm_neon_apply_global")
                ) {
                    Text(
                        text = stringResource(R.string.dsm_neon_apply_global, toggleState),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (applyAcrossCatalog) activeTokens.onGreenContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.dsm_neon_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OptionChipGroup(
                items = chipItems,
                selectedValue = selectedPalette,
                onSelect = onSelectPalette,
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )
            Text(
                text = stringResource(selectedPalette.descRes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Reference-inspired Liquid Glass Stage (Neon Mint Ring + Glowing Amber + Chromatic Button)
        NeonGlassShowcaseStage(
            tokens = activeTokens,
            isDark = isDark,
            paletteName = selectedPalette.shortCode,
            onTap = { onCardTapped("Paleta ${selectedPalette.shortCode}") }
        )

        // Side-by-side comparison cards for ALL 4 palettes
        Text(
            text = stringResource(R.string.dsm_neon_compare_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        NeonPaletteOption.entries.forEach { option ->
            val tokens = option.tokensFor(isDark)
            val isSelected = option == selectedPalette
            PaletteCompareRow(
                option = option,
                tokens = tokens,
                baseTokens = baseTokens,
                isDark = isDark,
                selected = isSelected,
                onClick = { onSelectPalette(option) }
            )
        }

        // Action & Controls preview with active neon tokens
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = activeTokens.greenContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(activeTokens.greenAccent)
                        )
                        Text(
                            text = "  +14.8% LONG",
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = activeTokens.onGreenContainer
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = activeTokens.amberAccent.copy(alpha = if (isDark) 0.18f else 0.20f),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (isDark) activeTokens.amberAccent else Color(0xFF9A5B00),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "  SIMBOT +30%",
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) activeTokens.amberAccent else Color(0xFF8A4F00)
                        )
                    }
                }
            }

            RippleButton(
                text = stringResource(R.string.dsm_neon_cta_demo),
                onClick = { onCardTapped("CTA ${selectedPalette.shortCode}") },
                variant = RippleButtonVariant.PRIMARY,
                size = RippleButtonSize.MEDIUM,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NeonGlassShowcaseStage(
    tokens: NeonPaletteTokens,
    isDark: Boolean,
    paletteName: String,
    onTap: () -> Unit
) {
    val stageShape = RoundedCornerShape(24.dp)
    val glassShape = RoundedCornerShape(20.dp)
    val inkPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val inkSecondary = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
    val amberInk = if (isDark) tokens.amberAccent else Color(0xFF8A4F00)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(stageShape)
            .drawWithCache {
                val base = if (isDark) Color(0xFF14171D) else Color(0xFFE7ECF3)
                val w = size.width
                val h = size.height
                val maxDim = size.maxDimension.coerceAtLeast(1f)
                val amberGlow = Brush.radialGradient(
                    colors = listOf(tokens.amberAccent.copy(alpha = if (isDark) 0.44f else 0.34f), Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.88f),
                    radius = maxDim * 0.68f
                )
                val greenGlow = Brush.radialGradient(
                    colors = listOf(tokens.greenAccent.copy(alpha = if (isDark) 0.36f else 0.28f), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.20f),
                    radius = maxDim * 0.62f
                )
                val slateMist = Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(Color(0xFF1B202A), Color(0xFF12151C))
                    } else {
                        listOf(Color(0xFFEDF2F7), Color(0xFFE2E8F0))
                    },
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
                onDrawBehind {
                    drawRect(color = base)
                    drawRect(brush = slateMist)
                    drawRect(brush = greenGlow)
                    drawRect(brush = amberGlow)
                }
            }
            .clickable(role = Role.Button, onClick = onTap)
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Glass Card inspired by Screenshot 2 (Neon Mint radial ring + crisp typography)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 14.dp,
                        shape = glassShape,
                        clip = false,
                        ambientColor = (if (isDark) Color.Black else Color(0xFF0F2540)).copy(alpha = if (isDark) 0.45f else 0.16f),
                        spotColor = (if (isDark) Color.Black else Color(0xFF0F2540)).copy(alpha = if (isDark) 0.55f else 0.22f)
                    )
                    .clip(glassShape)
                    .drawWithCache {
                        val r = 20.dp.toPx()
                        val bodyBrush = Brush.linearGradient(
                            colors = if (isDark) {
                                listOf(Color(0xFF282F3A).copy(alpha = 0.66f), Color(0xFF171B22).copy(alpha = 0.52f))
                            } else {
                                listOf(Color.White.copy(alpha = 0.80f), Color(0xFFF1F5FA).copy(alpha = 0.58f))
                            },
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                        val borderPx = 1.25.dp.toPx()
                        val half = borderPx / 2f
                        val rimBrush = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = if (isDark) 0.62f else 1f),
                            0.35f to tokens.greenAccent.copy(alpha = if (isDark) 0.42f else 0.30f),
                            0.70f to tokens.amberAccent.copy(alpha = if (isDark) 0.48f else 0.36f),
                            1.0f to (if (isDark) Color.White else Color(0xFF0F172A)).copy(alpha = 0.22f)
                        )
                        onDrawBehind {
                            drawRoundRect(brush = bodyBrush, cornerRadius = CornerRadius(r))
                            drawRoundRect(
                                brush = rimBrush,
                                topLeft = Offset(half, half),
                                size = Size(size.width - borderPx, size.height - borderPx),
                                cornerRadius = CornerRadius((r - half).coerceAtLeast(0f)),
                                style = Stroke(borderPx)
                            )
                        }
                    }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = tokens.amberAccent.copy(alpha = if (isDark) 0.22f else 0.24f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = paletteName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = amberInk,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.dsm_neon_ring_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = inkSecondary
                            )
                        }
                        OdometerText(
                            text = "$48,920.34",
                            rawValue = 48920.34,
                            animateChanges = false,
                            style = MaterialTheme.typography.headlineSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = inkPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "+30.4%",
                                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) tokens.amberAccent else Color(0xFF9A5B00)
                            )
                            SparklineChartView(
                                prices = listOf(100.0, 108.0, 105.0, 118.0, 121.0, 130.4),
                                lineColor = tokens.greenAccent,
                                modifier = Modifier
                                    .size(width = 62.dp, height = 20.dp)
                            )
                        }
                    }

                    // Luminous Neon Mint Progress Ring (inspired by Image 2)
                    Box(
                        modifier = Modifier.size(68.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 7.dp.toPx()
                            val inset = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            drawArc(
                                color = (if (isDark) Color.White else Color.Black).copy(alpha = 0.14f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = tokens.greenAccent.copy(alpha = 0.28f),
                                startAngle = -90f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth * 1.9f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    0.0f to tokens.greenAccent,
                                    0.55f to tokens.amberAccent,
                                    1.0f to tokens.greenAccent
                                ),
                                startAngle = -90f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "75",
                            style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                            fontWeight = FontWeight.ExtraBold,
                            color = inkPrimary
                        )
                    }
                }
            }

            // Bottom Floating Pills Row inspired by Image 1 (+30% amber glow) & Image 2 (chromatic circle button)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF1F242C).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.80f))
                        .border(
                            width = 1.6.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.9f),
                                    tokens.greenAccent.copy(alpha = 0.75f),
                                    tokens.amberAccent.copy(alpha = 0.85f),
                                    Color(0xFF60A5FA).copy(alpha = 0.75f),
                                    Color.White.copy(alpha = 0.9f)
                                )
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.dsm_neon_icon_cd),
                        tint = inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (isDark) Color(0xFF232831).copy(alpha = 0.64f) else Color.White.copy(alpha = 0.72f))
                        .border(
                            width = 1.1.dp,
                            color = tokens.amberAccent.copy(alpha = if (isDark) 0.56f else 0.45f),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Performance",
                            style = MaterialTheme.typography.labelLarge,
                            color = inkSecondary
                        )
                        Text(
                            text = "+30%",
                            style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                            fontWeight = FontWeight.ExtraBold,
                            color = amberInk
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteCompareRow(
    option: NeonPaletteOption,
    tokens: NeonPaletteTokens,
    baseTokens: NeonPaletteTokens,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) tokens.greenAccent else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primary)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("dsm_neon_row_${option.shortCode.lowercase(Locale.US)}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(option.labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HexSwatchPill("G", tokens.greenAccent, showDotDiff = tokens.greenAccent != baseTokens.greenAccent)
                HexSwatchPill("Y", tokens.amberAccent, showDotDiff = tokens.amberAccent != baseTokens.amberAccent)
                HexSwatchPill("R", tokens.errorAccent, showDotDiff = tokens.errorAccent != baseTokens.errorAccent)
            }
        }

        // Mini glowing preview badge
        Surface(
            color = tokens.greenContainer,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "+8.4%",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontWeight = FontWeight.ExtraBold,
                color = tokens.onGreenContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        Surface(
            color = tokens.amberAccent.copy(alpha = if (isDark) 0.22f else 0.24f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "BOT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDark) tokens.amberAccent else Color(0xFF8A4F00),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun HexSwatchPill(prefix: String, color: Color, showDotDiff: Boolean) {
    val hex = remember(color) {
        String.format(Locale.US, "#%06X", color.toArgb() and 0xFFFFFF)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
                .border(0.6.dp, Color.Black.copy(alpha = 0.18f), CircleShape)
        )
        Text(
            text = if (showDotDiff) "$prefix $hex" else hex,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@ThemePreviews
@Composable
private fun NeonPaletteLabSectionPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            NeonPaletteLabSection(
                selectedPalette = NeonPaletteOption.N1_MINT_AMBER,
                onSelectPalette = {},
                applyAcrossCatalog = true,
                onToggleApplyAcrossCatalog = {},
                onCardTapped = {}
            )
        }
    }
}
