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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.LiquidGlassAtmosphere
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
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.roundToInt

private enum class GlassModelStyle {
    FROSTED_CRYSTAL,
    PRISM_SPECULAR,
    SMOKED_MINIMAL
}

private data class SampleCoin(
    val id: String,
    val symbol: String,
    val name: String,
    val rank: String,
    val price: String,
    val change: String,
    val trend: TrendColor,
    val sparkline: List<Double>,
    val tintIndex: Int
)

private val SampleCoins = listOf(
    SampleCoin(
        id = "btc",
        symbol = "BTC",
        name = "Bitcoin",
        rank = "#1",
        price = "$97,420.50",
        change = "+3.42%",
        trend = TrendColor.UP,
        sparkline = listOf(93800.0, 94400.0, 94100.0, 95900.0, 96300.0, 97420.5),
        tintIndex = 0
    ),
    SampleCoin(
        id = "eth",
        symbol = "ETH",
        name = "Ethereum",
        rank = "#2",
        price = "$3,318.14",
        change = "-1.18%",
        trend = TrendColor.DOWN,
        sparkline = listOf(3410.0, 3385.0, 3392.0, 3350.0, 3334.0, 3318.1),
        tintIndex = 1
    ),
    SampleCoin(
        id = "sol",
        symbol = "SOL",
        name = "Solana",
        rank = "#4",
        price = "$218.76",
        change = "+6.85%",
        trend = TrendColor.UP,
        sparkline = listOf(202.0, 206.5, 205.2, 211.8, 214.1, 218.8),
        tintIndex = 2
    )
)

@Composable
internal fun LiquidGlassCatalogSection(
    onCardTapped: (String) -> Unit
) {
    var showAtmosphere by rememberSaveable { mutableStateOf(true) }
    var selectedRadiusDp by rememberSaveable { mutableStateOf(20) }
    val cornerRadius = selectedRadiusDp.dp

    val radiusItems = remember {
        listOf(
            OptionChipItem(value = 14, label = "14.dp", testTag = "dsm_lg_radius_14"),
            OptionChipItem(value = 18, label = "18.dp", testTag = "dsm_lg_radius_18"),
            OptionChipItem(value = 20, label = "20.dp", testTag = "dsm_lg_radius_20"),
            OptionChipItem(value = 24, label = "24.dp", testTag = "dsm_lg_radius_24")
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Interactive Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.dsm_sec_liquid_glass),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.dsm_lg_radius_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val stateLabel = stringResource(
                    if (showAtmosphere) R.string.dsm_state_on else R.string.dsm_state_off
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (showAtmosphere) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Switch) { showAtmosphere = !showAtmosphere }
                        .testTag("dsm_lg_atmosphere_toggle")
                ) {
                    Text(
                        text = stringResource(R.string.dsm_lg_atmosphere_toggle, stateLabel),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showAtmosphere) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            OptionChipGroup(
                items = radiusItems,
                selectedValue = selectedRadiusDp,
                onSelect = { selectedRadiusDp = it },
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )
        }

        // Dedicated Light Mode Lab (L1–L6 + Interactive Sandbox)
        LightModeGlassLabSection(
            cornerRadius = cornerRadius,
            onCardTapped = onCardTapped
        )

        // Model A — Frosted Crystal
        GlassModelShowcaseBlock(
            title = stringResource(R.string.dsm_lg_model_a_title),
            description = stringResource(R.string.dsm_lg_model_a_desc),
            style = GlassModelStyle.FROSTED_CRYSTAL,
            cornerRadius = cornerRadius,
            showAtmosphere = showAtmosphere,
            onCardTapped = onCardTapped
        )

        // Model B — Prism Specular
        GlassModelShowcaseBlock(
            title = stringResource(R.string.dsm_lg_model_b_title),
            description = stringResource(R.string.dsm_lg_model_b_desc),
            style = GlassModelStyle.PRISM_SPECULAR,
            cornerRadius = cornerRadius,
            showAtmosphere = showAtmosphere,
            onCardTapped = onCardTapped
        )

        // Model C — Smoked Minimal
        GlassModelShowcaseBlock(
            title = stringResource(R.string.dsm_lg_model_c_title),
            description = stringResource(R.string.dsm_lg_model_c_desc),
            style = GlassModelStyle.SMOKED_MINIMAL,
            cornerRadius = cornerRadius,
            showAtmosphere = showAtmosphere,
            onCardTapped = onCardTapped
        )

        // Model D — Live AGSL Refraction
        LiveAgslGlassShowcaseBlock(
            cornerRadius = cornerRadius,
            showAtmosphere = showAtmosphere,
            onToggleAtmosphere = { showAtmosphere = !showAtmosphere }
        )
    }
}

@Composable
private fun GlassModelShowcaseBlock(
    title: String,
    description: String,
    style: GlassModelStyle,
    cornerRadius: Dp,
    showAtmosphere: Boolean,
    onCardTapped: (String) -> Unit
) {
    val labelPrefix = when (style) {
        GlassModelStyle.FROSTED_CRYSTAL -> "Modelo A"
        GlassModelStyle.PRISM_SPECULAR -> "Modelo B"
        GlassModelStyle.SMOKED_MINIMAL -> "Modelo C"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val canvasContent: @Composable BoxScope.() -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Hero Portfolio Card
                StyledGlassCard(
                    style = style,
                    cornerRadius = (cornerRadius.value + 4f).dp,
                    elevated = true,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onClick = { onCardTapped("$labelPrefix Hero") }
                ) {
                    SamplePortfolioHeroContent()
                }

                // Coin List Cards
                SampleCoins.forEach { coin ->
                    StyledGlassCard(
                        style = style,
                        cornerRadius = cornerRadius,
                        highlightColor = if (coin.id == "btc") {
                            MaterialTheme.colorScheme.inversePrimary
                        } else {
                            null
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                        onClick = { onCardTapped("$labelPrefix ${coin.symbol}") }
                    ) {
                        SampleCoinRowContent(coin)
                    }
                }

                // Bottom row: SimBot Active + Editorial Card preview
                StyledGlassCard(
                    style = style,
                    cornerRadius = cornerRadius,
                    highlightColor = MaterialTheme.colorScheme.scrim,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = { onCardTapped("$labelPrefix SimBot") }
                ) {
                    SampleSimBotCardContent()
                }

                if (style == GlassModelStyle.FROSTED_CRYSTAL) {
                    StyledGlassCard(
                        style = style,
                        cornerRadius = (cornerRadius.value + 2f).dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        onClick = { onCardTapped("$labelPrefix News") }
                    ) {
                        SampleNewsCardContent()
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(22.dp))
        ) {
            if (showAtmosphere) {
                LiquidGlassAtmosphere(
                    modifier = Modifier.fillMaxWidth(),
                    content = canvasContent
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
                    content = canvasContent
                )
            }
        }
    }
}

@Composable
private fun LiveAgslGlassShowcaseBlock(
    cornerRadius: Dp,
    showAtmosphere: Boolean,
    onToggleAtmosphere: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val backdropState = rememberLiquidGlassBackdropState()
    val infiniteTransition = rememberInfiniteTransition(label = "liveAgslFloat")
    val drift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbDrift"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.dsm_lg_model_d_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dsm_lg_model_d_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.dsm_lg_model_d_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(230.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClick = onToggleAtmosphere)
                .testTag("dsm_lg_live_shader_demo")
        ) {
            // Source layer captured by RenderNode for live blur + AGSL refraction
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(state = backdropState, enabled = true)
            ) {
                val baseColor = MaterialTheme.colorScheme.background
                val emerald = MaterialTheme.colorScheme.scrim
                val amber = MaterialTheme.colorScheme.inversePrimary
                val danger = MaterialTheme.colorScheme.error

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = baseColor)
                    if (showAtmosphere) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(emerald.copy(alpha = if (isDark) 0.55f else 0.36f), Color.Transparent),
                                center = Offset(w * (0.28f + 0.14f * drift), h * 0.35f),
                                radius = w * 0.42f
                            ),
                            radius = w * 0.42f,
                            center = Offset(w * (0.28f + 0.14f * drift), h * 0.35f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(amber.copy(alpha = if (isDark) 0.50f else 0.34f), Color.Transparent),
                                center = Offset(w * (0.76f - 0.12f * drift), h * 0.60f),
                                radius = w * 0.40f
                            ),
                            radius = w * 0.40f,
                            center = Offset(w * (0.76f - 0.12f * drift), h * 0.60f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(danger.copy(alpha = if (isDark) 0.35f else 0.24f), Color.Transparent),
                                center = Offset(w * 0.52f, h * (0.22f + 0.18f * drift)),
                                radius = w * 0.30f
                            ),
                            radius = w * 0.30f,
                            center = Offset(w * 0.52f, h * (0.22f + 0.18f * drift))
                        )
                    }
                }

                // High-contrast backdrop rows so optical edge bending is clearly visible
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    SampleCoins.forEach { coin ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${coin.symbol} / USDT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                            )
                            Text(
                                text = coin.price,
                                style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                                fontWeight = FontWeight.Bold,
                                color = coin.trend.textColor
                            )
                        }
                    }
                }
            }

            // Floating Live Liquid Glass Card refracting the animated orbs & tickers below
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .offset { IntOffset(x = (drift * 10.dp.toPx()).roundToInt(), y = 0) }
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        backdropState = backdropState,
                        shape = RoundedCornerShape(cornerRadius),
                        isDark = isDark,
                        baseTint = MaterialTheme.colorScheme.primary,
                        accentTint = MaterialTheme.colorScheme.scrim,
                        blurRadius = 18.dp,
                        cornerRadius = cornerRadius
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SamplePortfolioHeroContent()
                    Text(
                        text = stringResource(R.string.dsm_lg_model_d_floating_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun StyledGlassCard(
    style: GlassModelStyle,
    cornerRadius: Dp,
    elevated: Boolean = false,
    highlightColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val surfaceTint = MaterialTheme.colorScheme.primary
    val fallbackTint = MaterialTheme.colorScheme.tertiary
    val accentTint = highlightColor ?: MaterialTheme.colorScheme.scrim
    val shape = RoundedCornerShape(cornerRadius)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .drawWithCache {
                val r = cornerRadius.toPx().coerceIn(0f, size.minDimension * 0.5f)
                val outerCorner = CornerRadius(r, r)

                val bodyTopAlpha: Float
                val bodyBotAlpha: Float
                val sheenTopAlpha: Float
                val borderWidthDp: Dp
                val rimTopAlpha: Float
                val rimAccentAlpha: Float
                val innerBevelAlpha: Float
                val drawCaustic: Boolean

                when (style) {
                    GlassModelStyle.FROSTED_CRYSTAL -> {
                        bodyTopAlpha = if (isDark) (if (elevated) 0.72f else 0.58f) else (if (elevated) 0.86f else 0.78f)
                        bodyBotAlpha = if (isDark) (if (elevated) 0.48f else 0.40f) else (if (elevated) 0.62f else 0.54f)
                        sheenTopAlpha = if (isDark) (if (elevated) 0.14f else 0.085f) else (if (elevated) 0.74f else 0.58f)
                        borderWidthDp = if (elevated) 1.2.dp else 0.95.dp
                        rimTopAlpha = if (isDark) (if (elevated) 0.34f else 0.24f) else 0.96f
                        rimAccentAlpha = if (highlightColor != null) 0.42f else if (elevated) 0.20f else 0.10f
                        innerBevelAlpha = if (isDark) 0.22f else 0.48f
                        drawCaustic = elevated || highlightColor != null
                    }
                    GlassModelStyle.PRISM_SPECULAR -> {
                        bodyTopAlpha = if (isDark) (if (elevated) 0.62f else 0.46f) else (if (elevated) 0.82f else 0.70f)
                        bodyBotAlpha = if (isDark) (if (elevated) 0.34f else 0.26f) else (if (elevated) 0.50f else 0.42f)
                        sheenTopAlpha = if (isDark) (if (elevated) 0.28f else 0.20f) else (if (elevated) 0.92f else 0.82f)
                        borderWidthDp = if (elevated) 1.6.dp else 1.25.dp
                        rimTopAlpha = if (isDark) 0.56f else 1.0f
                        rimAccentAlpha = if (highlightColor != null) 0.62f else 0.38f
                        innerBevelAlpha = if (isDark) 0.34f else 0.70f
                        drawCaustic = true
                    }
                    GlassModelStyle.SMOKED_MINIMAL -> {
                        bodyTopAlpha = if (isDark) (if (elevated) 0.36f else 0.24f) else (if (elevated) 0.52f else 0.38f)
                        bodyBotAlpha = if (isDark) (if (elevated) 0.18f else 0.12f) else (if (elevated) 0.28f else 0.20f)
                        sheenTopAlpha = if (isDark) 0.06f else 0.36f
                        borderWidthDp = 0.75.dp
                        rimTopAlpha = if (isDark) 0.22f else 0.76f
                        rimAccentAlpha = if (highlightColor != null) 0.36f else 0.14f
                        innerBevelAlpha = 0f
                        drawCaustic = false
                    }
                }

                val bodyBrush = Brush.linearGradient(
                    colorStops = if (isDark) {
                        arrayOf(
                            0.0f to fallbackTint.copy(alpha = bodyTopAlpha),
                            1.0f to surfaceTint.copy(alpha = bodyBotAlpha)
                        )
                    } else {
                        arrayOf(
                            0.0f to Color.White.copy(alpha = bodyTopAlpha),
                            1.0f to surfaceTint.copy(alpha = bodyBotAlpha)
                        )
                    },
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )

                val sheenBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = sheenTopAlpha),
                        0.36f to Color.White.copy(alpha = sheenTopAlpha * 0.22f),
                        0.72f to Color.Transparent,
                        1.0f to accentTint.copy(alpha = if (style == GlassModelStyle.PRISM_SPECULAR) 0.12f else 0.04f)
                    )
                )

                val causticBrush = if (drawCaustic) {
                    Brush.radialGradient(
                        colors = listOf(
                            accentTint.copy(
                                alpha = when {
                                    style == GlassModelStyle.PRISM_SPECULAR && isDark -> 0.26f
                                    style == GlassModelStyle.PRISM_SPECULAR -> 0.16f
                                    highlightColor != null && isDark -> 0.18f
                                    else -> 0.10f
                                }
                            ),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.maxDimension * 0.62f
                    )
                } else {
                    null
                }

                val borderWidthPx = borderWidthDp.toPx()
                val borderStroke = Stroke(width = borderWidthPx)
                val halfStroke = borderWidthPx / 2f
                val rimBrush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = rimTopAlpha),
                        0.38f to (if (isDark) Color.White else Color.Black).copy(alpha = 0.09f),
                        0.74f to accentTint.copy(alpha = rimAccentAlpha),
                        1.0f to (if (isDark) Color.White else Color.Black).copy(alpha = 0.10f)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )

                val innerStrokePx = 0.75.dp.toPx()
                val innerInset = borderWidthPx + innerStrokePx * 0.6f
                val innerColor = if (isDark) {
                    Color.Black.copy(alpha = innerBevelAlpha)
                } else {
                    Color.White.copy(alpha = innerBevelAlpha)
                }

                onDrawBehind {
                    drawRoundRect(brush = bodyBrush, cornerRadius = outerCorner)
                    drawRoundRect(brush = sheenBrush, cornerRadius = outerCorner)
                    if (causticBrush != null) {
                        drawRoundRect(brush = causticBrush, cornerRadius = outerCorner)
                    }
                    if (innerBevelAlpha > 0f && size.width > innerInset * 2f && size.height > innerInset * 2f) {
                        drawRoundRect(
                            color = innerColor,
                            topLeft = Offset(innerInset, innerInset),
                            size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                            cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)),
                            style = Stroke(width = innerStrokePx)
                        )
                    }
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(
                            (size.width - borderWidthPx).coerceAtLeast(0f),
                            (size.height - borderWidthPx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((r - halfStroke).coerceAtLeast(0f)),
                        style = borderStroke
                    )
                }
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        content = content
    )
}

@Composable
private fun SamplePortfolioHeroContent() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.dsm_lg_hero_balance_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                color = TrendColor.UP.color,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "+4.18% 24h",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = TrendColor.UP.onColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        OdometerText(
            text = "$48,920.34",
            rawValue = 48920.34,
            animateChanges = false,
            style = MaterialTheme.typography.headlineMedium.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stringResource(R.string.dsm_lg_hero_pnl_label)}: +$6,412.80",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = TrendColor.UP.textColor
            )
            Text(
                text = "${stringResource(R.string.dsm_lg_hero_invested_label)}: $42,507.54",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SampleCoinRowContent(coin: SampleCoin) {
    val avatarColor = when (coin.tintIndex) {
        0 -> MaterialTheme.colorScheme.inversePrimary
        1 -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.scrim
    }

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
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(avatarColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = coin.symbol.take(1),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = avatarColor
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "${coin.symbol} / USDT",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${coin.rank}  ${coin.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .width(64.dp)
                .height(26.dp)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            SparklineChartView(
                prices = coin.sparkline,
                lineColor = coin.trend.textColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = coin.price,
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1
            )
            Surface(
                color = coin.trend.color,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = coin.change,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = coin.trend.onColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SampleSimBotCardContent() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim)
                )
                Text(
                    text = stringResource(R.string.dsm_lg_simbot_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
            Text(
                text = "SOL  LONG  •  Score 84/100",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
        }
        Text(
            text = "+$142.60",
            style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = TrendColor.UP.textColor
        )
    }
}

@Composable
private fun SampleNewsCardContent() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.22f)
                        )
                    )
                )
        )
        Text(
            text = stringResource(R.string.dsm_lg_news_title),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.dsm_lg_news_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.dsm_lg_news_cta),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline,
            color = MaterialTheme.colorScheme.surfaceTint,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@ThemePreviews
@Composable
private fun LiquidGlassCatalogSectionPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LiquidGlassCatalogSection(onCardTapped = {})
        }
    }
}
