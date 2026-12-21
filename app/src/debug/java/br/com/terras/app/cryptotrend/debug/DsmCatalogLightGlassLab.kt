package br.com.terras.app.cryptotrend.debug

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.component.OptionChipStyle
import br.com.terras.app.dsm.ui.component.SparklineChartView
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.liquidGlassBackdropSource
import br.com.terras.app.dsm.ui.component.liquidGlassSurface
import br.com.terras.app.dsm.ui.component.rememberLiquidGlassBackdropState
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.roundToInt

private enum class LabBgStrength { WHITE, SOFT, RICH }
private enum class LabShadowStrength { NONE, SOFT, STRONG }
private enum class LabRimStrength { THIN, MEDIUM, BOLD }

private data class LightRecipeSpec(
    val id: String,
    val titleRes: Int,
    val descRes: Int,
    val bgBaseColor: Color,
    val bgBloomsAlpha: Float,
    val useEmeraldAmberBlooms: Boolean,
    val glassTopColor: Color,
    val glassBottomColor: Color,
    val glassTopAlpha: Float,
    val glassBottomAlpha: Float,
    val sheenTopAlpha: Float,
    val shadowElevation: Dp,
    val shadowSpotAlpha: Float,
    val borderWidth: Dp,
    val rimWhiteTopAlpha: Float,
    val rimDarkEdgeAlpha: Float,
    val rimAccentAlpha: Float,
    val innerBevelTopWidth: Dp,
    val innerBevelTopAlpha: Float,
    val causticAlpha: Float
)

@Composable
internal fun LightModeGlassLabSection(
    cornerRadius: Dp,
    onCardTapped: (String) -> Unit
) {
    var forceLightPreview by rememberSaveable { mutableStateOf(true) }
    var bgStrength by rememberSaveable { mutableStateOf(LabBgStrength.SOFT) }
    var shadowStrength by rememberSaveable { mutableStateOf(LabShadowStrength.SOFT) }
    var rimStrength by rememberSaveable { mutableStateOf(LabRimStrength.MEDIUM) }

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + Live Toggle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.dsm_lg_lab_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f)
                    )
                    val toggleState = stringResource(
                        if (forceLightPreview) R.string.dsm_state_on else R.string.dsm_state_off
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (forceLightPreview) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Switch) { forceLightPreview = !forceLightPreview }
                            .testTag("dsm_lg_lab_force_light")
                    ) {
                        Text(
                            text = stringResource(R.string.dsm_lg_lab_force_light, toggleState),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (forceLightPreview) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.dsm_lg_lab_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Interactive Sandbox Controls
            SandboxControlCard(
                bgStrength = bgStrength,
                onBgChange = { bgStrength = it },
                shadowStrength = shadowStrength,
                onShadowChange = { shadowStrength = it },
                rimStrength = rimStrength,
                onRimChange = { rimStrength = it },
                cornerRadius = cornerRadius,
                onCardTapped = onCardTapped
            )

            // 5 Curated Static Light Mode Recipes
            val recipes = remember { buildLightRecipes() }
            recipes.forEach { spec ->
                LightRecipeShowcaseBlock(
                    spec = spec,
                    cornerRadius = cornerRadius,
                    onCardTapped = onCardTapped
                )
            }

            // L6: Live AGSL Shader tuned for Light Mode
            LiveLightAgslBlock(cornerRadius = cornerRadius)
        }
    }

    if (forceLightPreview) {
        DSMTheme(useDarkTheme = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.padding(vertical = 8.dp)) {
                    content()
                }
            }
        }
    } else {
        content()
    }
}

@Composable
private fun SandboxControlCard(
    bgStrength: LabBgStrength,
    onBgChange: (LabBgStrength) -> Unit,
    shadowStrength: LabShadowStrength,
    onShadowChange: (LabShadowStrength) -> Unit,
    rimStrength: LabRimStrength,
    onRimChange: (LabRimStrength) -> Unit,
    cornerRadius: Dp,
    onCardTapped: (String) -> Unit
) {
    val bgWhiteLabel = stringResource(R.string.dsm_lg_lab_bg_white)
    val bgSoftLabel = stringResource(R.string.dsm_lg_lab_bg_soft)
    val bgRichLabel = stringResource(R.string.dsm_lg_lab_bg_rich)
    val shadowNoneLabel = stringResource(R.string.dsm_lg_lab_shadow_none)
    val shadowSoftLabel = stringResource(R.string.dsm_lg_lab_shadow_soft)
    val shadowStrongLabel = stringResource(R.string.dsm_lg_lab_shadow_strong)
    val rimThinLabel = stringResource(R.string.dsm_lg_lab_rim_thin)
    val rimMedLabel = stringResource(R.string.dsm_lg_lab_rim_med)
    val rimBoldLabel = stringResource(R.string.dsm_lg_lab_rim_bold)

    val bgItems = remember(bgWhiteLabel, bgSoftLabel, bgRichLabel) {
        listOf(
            OptionChipItem(LabBgStrength.WHITE, bgWhiteLabel, testTag = "dsm_lg_bg_white"),
            OptionChipItem(LabBgStrength.SOFT, bgSoftLabel, testTag = "dsm_lg_bg_soft"),
            OptionChipItem(LabBgStrength.RICH, bgRichLabel, testTag = "dsm_lg_bg_rich")
        )
    }
    val shadowItems = remember(shadowNoneLabel, shadowSoftLabel, shadowStrongLabel) {
        listOf(
            OptionChipItem(LabShadowStrength.NONE, shadowNoneLabel, testTag = "dsm_lg_shadow_none"),
            OptionChipItem(LabShadowStrength.SOFT, shadowSoftLabel, testTag = "dsm_lg_shadow_soft"),
            OptionChipItem(LabShadowStrength.STRONG, shadowStrongLabel, testTag = "dsm_lg_shadow_strong")
        )
    }
    val rimItems = remember(rimThinLabel, rimMedLabel, rimBoldLabel) {
        listOf(
            OptionChipItem(LabRimStrength.THIN, rimThinLabel, testTag = "dsm_lg_rim_thin"),
            OptionChipItem(LabRimStrength.MEDIUM, rimMedLabel, testTag = "dsm_lg_rim_med"),
            OptionChipItem(LabRimStrength.BOLD, rimBoldLabel, testTag = "dsm_lg_rim_bold")
        )
    }

    val spec = remember(bgStrength, shadowStrength, rimStrength) {
        val bgColor = when (bgStrength) {
            LabBgStrength.WHITE -> Color(0xFFFFFFFF)
            LabBgStrength.SOFT -> Color(0xFFE9EFF6)
            LabBgStrength.RICH -> Color(0xFFDCE6F2)
        }
        val bloomsAlpha = when (bgStrength) {
            LabBgStrength.WHITE -> 0f
            LabBgStrength.SOFT -> 0.19f
            LabBgStrength.RICH -> 0.34f
        }
        val elevation = when (shadowStrength) {
            LabShadowStrength.NONE -> 0.dp
            LabShadowStrength.SOFT -> 8.dp
            LabShadowStrength.STRONG -> 18.dp
        }
        val spotAlpha = when (shadowStrength) {
            LabShadowStrength.NONE -> 0f
            LabShadowStrength.SOFT -> 0.14f
            LabShadowStrength.STRONG -> 0.24f
        }
        val (borderWidth, darkEdgeAlpha) = when (rimStrength) {
            LabRimStrength.THIN -> 0.8.dp to 0.10f
            LabRimStrength.MEDIUM -> 1.15.dp to 0.18f
            LabRimStrength.BOLD -> 1.6.dp to 0.28f
        }
        LightRecipeSpec(
            id = "Sandbox",
            titleRes = R.string.dsm_lg_lab_sandbox_title,
            descRes = R.string.dsm_lg_lab_sandbox_title,
            bgBaseColor = bgColor,
            bgBloomsAlpha = bloomsAlpha,
            useEmeraldAmberBlooms = true,
            glassTopColor = Color.White,
            glassBottomColor = Color(0xFFF1F6FB),
            glassTopAlpha = 0.82f,
            glassBottomAlpha = 0.62f,
            sheenTopAlpha = 0.88f,
            shadowElevation = elevation,
            shadowSpotAlpha = spotAlpha,
            borderWidth = borderWidth,
            rimWhiteTopAlpha = 1f,
            rimDarkEdgeAlpha = darkEdgeAlpha,
            rimAccentAlpha = 0.24f,
            innerBevelTopWidth = 1.2.dp,
            innerBevelTopAlpha = 0.72f,
            causticAlpha = if (bgStrength == LabBgStrength.WHITE) 0.08f else 0.16f
        )
    }

    val summaryTag = "${bgStrength.name}/${shadowStrength.name}/${rimStrength.name}/${cornerRadius.value.toInt()}dp"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.dsm_lg_lab_sandbox_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_lab_bg_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp)
            )
            OptionChipGroup(
                items = bgItems,
                selectedValue = bgStrength,
                onSelect = onBgChange,
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_lab_shadow_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp)
            )
            OptionChipGroup(
                items = shadowItems,
                selectedValue = shadowStrength,
                onSelect = onShadowChange,
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_lab_rim_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp)
            )
            OptionChipGroup(
                items = rimItems,
                selectedValue = rimStrength,
                onSelect = onRimChange,
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )
        }

        LightRecipeCanvas(
            spec = spec,
            cornerRadius = cornerRadius,
            onCardTapped = { onCardTapped("Sandbox $summaryTag") }
        )

        Text(
            text = stringResource(R.string.dsm_lg_lab_sandbox_meta, summaryTag),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LightRecipeShowcaseBlock(
    spec: LightRecipeSpec,
    cornerRadius: Dp,
    onCardTapped: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(spec.titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = stringResource(spec.descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LightRecipeCanvas(
            spec = spec,
            cornerRadius = cornerRadius,
            onCardTapped = { onCardTapped(spec.id) }
        )
    }
}

@Composable
private fun LightRecipeCanvas(
    spec: LightRecipeSpec,
    cornerRadius: Dp,
    onCardTapped: () -> Unit
) {
    val emerald = MaterialTheme.colorScheme.scrim
    val amber = MaterialTheme.colorScheme.inversePrimary
    val slateAccent = Color(0xFF4F7CAC)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .drawWithCache {
                val w = size.width
                val h = size.height
                val maxDim = size.maxDimension.coerceAtLeast(1f)
                val bloom1Color = if (spec.useEmeraldAmberBlooms) emerald else slateAccent
                val bloom2Color = if (spec.useEmeraldAmberBlooms) amber else Color(0xFF7FA6C9)

                val bloom1 = Brush.radialGradient(
                    colors = listOf(bloom1Color.copy(alpha = spec.bgBloomsAlpha), Color.Transparent),
                    center = Offset(w * 0.16f, h * 0.18f),
                    radius = maxDim * 0.58f
                )
                val bloom2 = Brush.radialGradient(
                    colors = listOf(bloom2Color.copy(alpha = spec.bgBloomsAlpha * 0.85f), Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.72f),
                    radius = maxDim * 0.56f
                )
                val bloom3 = Brush.radialGradient(
                    colors = listOf(slateAccent.copy(alpha = spec.bgBloomsAlpha * 0.55f), Color.Transparent),
                    center = Offset(w * 0.78f, h * 0.14f),
                    radius = maxDim * 0.44f
                )
                onDrawBehind {
                    drawRect(color = spec.bgBaseColor)
                    if (spec.bgBloomsAlpha > 0f) {
                        drawRect(brush = bloom1)
                        drawRect(brush = bloom2)
                        drawRect(brush = bloom3)
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LightGlassCardSurface(
                spec = spec,
                cornerRadius = (cornerRadius.value + 2f).dp,
                elevated = true,
                onClick = onCardTapped
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.dsm_lg_hero_balance_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OdometerText(
                            text = "$48,920.34",
                            rawValue = 48920.34,
                            animateChanges = false,
                            style = MaterialTheme.typography.titleLarge.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                    }
                    Surface(
                        color = TrendColor.UP.color,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "+4.18%",
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = TrendColor.UP.onColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            LightGlassCardSurface(
                spec = spec,
                cornerRadius = cornerRadius,
                elevated = false,
                onClick = onCardTapped
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1.35f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(amber.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "B",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = amber
                            )
                        }
                        Column {
                            Text(
                                text = "BTC / USDT",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "#1  Bitcoin",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        SparklineChartView(
                            prices = listOf(93800.0, 94400.0, 94100.0, 95900.0, 96300.0, 97420.5),
                            lineColor = TrendColor.UP.textColor,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "$97,420",
                            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = "+3.42%",
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = TrendColor.UP.textColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LightGlassCardSurface(
    spec: LightRecipeSpec,
    cornerRadius: Dp,
    elevated: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val accent = MaterialTheme.colorScheme.scrim
    val shadowColor = Color(0xFF0F2540).copy(alpha = spec.shadowSpotAlpha)
    val ambientColor = Color(0xFF0F2540).copy(alpha = spec.shadowSpotAlpha * 0.65f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (spec.shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = if (elevated) spec.shadowElevation else (spec.shadowElevation * 0.72f),
                        shape = shape,
                        clip = false,
                        ambientColor = ambientColor,
                        spotColor = shadowColor
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .drawWithCache {
                val r = cornerRadius.toPx().coerceIn(0f, size.minDimension * 0.5f)
                val outerCorner = CornerRadius(r, r)

                val bodyBrush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to spec.glassTopColor.copy(alpha = spec.glassTopAlpha),
                        1.0f to spec.glassBottomColor.copy(alpha = spec.glassBottomAlpha)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )

                val sheenBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = spec.sheenTopAlpha),
                        0.40f to Color.White.copy(alpha = spec.sheenTopAlpha * 0.24f),
                        0.76f to Color.Transparent,
                        1.0f to accent.copy(alpha = spec.causticAlpha * 0.45f)
                    )
                )

                val causticBrush = if (spec.causticAlpha > 0f) {
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = spec.causticAlpha),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.90f),
                        radius = size.maxDimension * 0.56f
                    )
                } else {
                    null
                }

                val borderPx = spec.borderWidth.toPx()
                val halfStroke = borderPx / 2f
                val rimBrush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = spec.rimWhiteTopAlpha),
                        0.32f to Color(0xFF1E3A5F).copy(alpha = spec.rimDarkEdgeAlpha * 0.6f),
                        0.68f to accent.copy(alpha = spec.rimAccentAlpha),
                        1.0f to Color(0xFF0F172A).copy(alpha = spec.rimDarkEdgeAlpha)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )

                val innerBevelPx = spec.innerBevelTopWidth.toPx()
                val innerInset = borderPx + innerBevelPx * 0.5f

                onDrawBehind {
                    drawRoundRect(brush = bodyBrush, cornerRadius = outerCorner)
                    drawRoundRect(brush = sheenBrush, cornerRadius = outerCorner)
                    if (causticBrush != null) {
                        drawRoundRect(brush = causticBrush, cornerRadius = outerCorner)
                    }
                    if (spec.innerBevelTopAlpha > 0f && size.width > innerInset * 2f && size.height > innerInset * 2f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = spec.innerBevelTopAlpha),
                                0.55f to Color.Transparent,
                                1.0f to Color(0xFF0F172A).copy(alpha = spec.rimDarkEdgeAlpha * 0.35f)
                            ),
                            topLeft = Offset(innerInset, innerInset),
                            size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                            cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)),
                            style = Stroke(width = innerBevelPx)
                        )
                    }
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(
                            (size.width - borderPx).coerceAtLeast(0f),
                            (size.height - borderPx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((r - halfStroke).coerceAtLeast(0f)),
                        style = Stroke(width = borderPx)
                    )
                }
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        content()
    }
}

@Composable
private fun LiveLightAgslBlock(cornerRadius: Dp) {
    val backdropState = rememberLiquidGlassBackdropState()
    val infiniteTransition = rememberInfiniteTransition(label = "liveLightAgsl")
    val drift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lightOrbDrift"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_l6_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = stringResource(R.string.dsm_lg_l6_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(22.dp))
                .testTag("dsm_lg_light_live_demo")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(state = backdropState, enabled = true)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = Color(0xFFE7EEF6))
                    val w = size.width
                    val h = size.height
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF0E9F66).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(w * (0.22f + 0.16f * drift), h * 0.34f),
                            radius = w * 0.44f
                        ),
                        radius = w * 0.44f,
                        center = Offset(w * (0.22f + 0.16f * drift), h * 0.34f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFD97706).copy(alpha = 0.46f), Color.Transparent),
                            center = Offset(w * (0.78f - 0.16f * drift), h * 0.66f),
                            radius = w * 0.42f
                        ),
                        radius = w * 0.42f,
                        center = Offset(w * (0.78f - 0.16f * drift), h * 0.66f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF3B82F6).copy(alpha = 0.40f), Color.Transparent),
                            center = Offset(w * 0.52f, h * (0.20f + 0.22f * drift)),
                            radius = w * 0.34f
                        ),
                        radius = w * 0.34f,
                        center = Offset(w * 0.52f, h * (0.20f + 0.22f * drift))
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "BTC  $97,420.50   +3.42%",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A).copy(alpha = 0.85f)
                    )
                    Text(
                        text = "ETH  $3,318.14   -1.18%",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A).copy(alpha = 0.72f)
                    )
                    Text(
                        text = "SOL  $218.76   +6.85%",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0D8756).copy(alpha = 0.90f)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .offset { IntOffset(x = (drift * 10.dp.toPx()).roundToInt(), y = 0) }
                    .fillMaxWidth()
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(cornerRadius),
                        ambientColor = Color(0xFF0F2540).copy(alpha = 0.22f),
                        spotColor = Color(0xFF0F2540).copy(alpha = 0.24f)
                    )
                    .liquidGlassSurface(
                        backdropState = backdropState,
                        shape = RoundedCornerShape(cornerRadius),
                        isDark = false,
                        baseTint = Color(0xFFF3F7FC),
                        accentTint = Color(0xFF0E9F66),
                        blurRadius = 20.dp,
                        cornerRadius = cornerRadius
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.dsm_lg_hero_balance_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF475569)
                        )
                        OdometerText(
                            text = "$48,920.34",
                            rawValue = 48920.34,
                            animateChanges = false,
                            style = MaterialTheme.typography.titleLarge.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                    }
                    Surface(
                        color = Color(0xFFDDF5EB),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "SHADER",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF076E44),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun buildLightRecipes(): List<LightRecipeSpec> = listOf(
    LightRecipeSpec(
        id = "L1",
        titleRes = R.string.dsm_lg_l1_title,
        descRes = R.string.dsm_lg_l1_desc,
        bgBaseColor = Color(0xFFE8EEF5),
        bgBloomsAlpha = 0.14f,
        useEmeraldAmberBlooms = false,
        glassTopColor = Color.White,
        glassBottomColor = Color(0xFFF6F9FC),
        glassTopAlpha = 0.84f,
        glassBottomAlpha = 0.62f,
        sheenTopAlpha = 0.90f,
        shadowElevation = 10.dp,
        shadowSpotAlpha = 0.16f,
        borderWidth = 1.dp,
        rimWhiteTopAlpha = 1f,
        rimDarkEdgeAlpha = 0.14f,
        rimAccentAlpha = 0.12f,
        innerBevelTopWidth = 1.dp,
        innerBevelTopAlpha = 0.78f,
        causticAlpha = 0.08f
    ),
    LightRecipeSpec(
        id = "L2",
        titleRes = R.string.dsm_lg_l2_title,
        descRes = R.string.dsm_lg_l2_desc,
        bgBaseColor = Color(0xFFF6F8FB),
        bgBloomsAlpha = 0.10f,
        useEmeraldAmberBlooms = false,
        glassTopColor = Color(0xFFEBF2FA),
        glassBottomColor = Color(0xFFDCE7F3),
        glassTopAlpha = 0.76f,
        glassBottomAlpha = 0.56f,
        sheenTopAlpha = 0.82f,
        shadowElevation = 6.dp,
        shadowSpotAlpha = 0.12f,
        borderWidth = 1.2.dp,
        rimWhiteTopAlpha = 0.98f,
        rimDarkEdgeAlpha = 0.22f,
        rimAccentAlpha = 0.18f,
        innerBevelTopWidth = 1.dp,
        innerBevelTopAlpha = 0.70f,
        causticAlpha = 0.06f
    ),
    LightRecipeSpec(
        id = "L3",
        titleRes = R.string.dsm_lg_l3_title,
        descRes = R.string.dsm_lg_l3_desc,
        bgBaseColor = Color(0xFFEEF3F4),
        bgBloomsAlpha = 0.30f,
        useEmeraldAmberBlooms = true,
        glassTopColor = Color.White,
        glassBottomColor = Color(0xFFECF7F2),
        glassTopAlpha = 0.78f,
        glassBottomAlpha = 0.52f,
        sheenTopAlpha = 0.86f,
        shadowElevation = 10.dp,
        shadowSpotAlpha = 0.14f,
        borderWidth = 1.15.dp,
        rimWhiteTopAlpha = 1f,
        rimDarkEdgeAlpha = 0.14f,
        rimAccentAlpha = 0.34f,
        innerBevelTopWidth = 1.dp,
        innerBevelTopAlpha = 0.72f,
        causticAlpha = 0.20f
    ),
    LightRecipeSpec(
        id = "L4",
        titleRes = R.string.dsm_lg_l4_title,
        descRes = R.string.dsm_lg_l4_desc,
        bgBaseColor = Color(0xFFE5ECF4),
        bgBloomsAlpha = 0.18f,
        useEmeraldAmberBlooms = true,
        glassTopColor = Color.White,
        glassBottomColor = Color(0xFFEBF1F8),
        glassTopAlpha = 0.80f,
        glassBottomAlpha = 0.54f,
        sheenTopAlpha = 0.95f,
        shadowElevation = 16.dp,
        shadowSpotAlpha = 0.22f,
        borderWidth = 1.55.dp,
        rimWhiteTopAlpha = 1f,
        rimDarkEdgeAlpha = 0.28f,
        rimAccentAlpha = 0.28f,
        innerBevelTopWidth = 1.8.dp,
        innerBevelTopAlpha = 0.92f,
        causticAlpha = 0.14f
    ),
    LightRecipeSpec(
        id = "L5",
        titleRes = R.string.dsm_lg_l5_title,
        descRes = R.string.dsm_lg_l5_desc,
        bgBaseColor = Color(0xFFFFFFFF),
        bgBloomsAlpha = 0f,
        useEmeraldAmberBlooms = false,
        glassTopColor = Color(0xFFF9FBFD),
        glassBottomColor = Color(0xFFEEF3F8),
        glassTopAlpha = 0.94f,
        glassBottomAlpha = 0.86f,
        sheenTopAlpha = 0.92f,
        shadowElevation = 12.dp,
        shadowSpotAlpha = 0.18f,
        borderWidth = 1.15.dp,
        rimWhiteTopAlpha = 1f,
        rimDarkEdgeAlpha = 0.20f,
        rimAccentAlpha = 0.14f,
        innerBevelTopWidth = 1.dp,
        innerBevelTopAlpha = 0.80f,
        causticAlpha = 0f
    )
)

@ThemePreviews
@Composable
private fun LightModeGlassLabSectionPreview() {
    DSMTheme(useDarkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LightModeGlassLabSection(cornerRadius = 20.dp, onCardTapped = {})
        }
    }
}
