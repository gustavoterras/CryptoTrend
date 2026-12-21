package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme

/**
 * Subtle multi-bloom ambient light layer rendered behind Liquid Glass cards so
 * translucent frosted glass bodies, specular rims, and inner bevels read with
 * tactile optical depth in both dark and light themes.
 */
@Composable
fun LiquidGlassAtmosphere(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val baseColor = MaterialTheme.colorScheme.background
    val emeraldGlow = MaterialTheme.colorScheme.scrim
    val amberGlow = MaterialTheme.colorScheme.inversePrimary
    val slateWash = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val maxDim = size.maxDimension.coerceAtLeast(1f)

            val emeraldBrush = Brush.radialGradient(
                colors = listOf(
                    emeraldGlow.copy(alpha = if (isDark) 0.14f else 0.08f),
                    Color.Transparent
                ),
                center = Offset(w * 0.18f, h * 0.10f),
                radius = maxDim * 0.56f
            )
            val amberBrush = Brush.radialGradient(
                colors = listOf(
                    amberGlow.copy(alpha = if (isDark) 0.09f else 0.055f),
                    Color.Transparent
                ),
                center = Offset(w * 0.90f, h * 0.28f),
                radius = maxDim * 0.50f
            )
            val lowerEmeraldBrush = Brush.radialGradient(
                colors = listOf(
                    emeraldGlow.copy(alpha = if (isDark) 0.085f else 0.05f),
                    Color.Transparent
                ),
                center = Offset(w * 0.72f, h * 0.84f),
                radius = maxDim * 0.58f
            )
            val washBrush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to slateWash.copy(alpha = if (isDark) 0.20f else 0.42f),
                    0.5f to Color.Transparent,
                    1.0f to slateWash.copy(alpha = if (isDark) 0.16f else 0.30f)
                )
            )

            onDrawBehind {
                drawRect(color = baseColor)
                drawRect(brush = washBrush)
                drawRect(brush = emeraldBrush)
                drawRect(brush = amberBrush)
                drawRect(brush = lowerEmeraldBrush)
            }
        },
        content = content
    )
}

/**
 * Lightweight, GPU-friendly Liquid Glass card surface designed for scrolling lists
 * and structured content sections. Uses cached diagonal specular washes, fine inner
 * bevels, and crisp luminous glass rims derived strictly from [MaterialTheme.colorScheme].
 *
 * When [backdropState] is provided for floating/hero cards drawn outside the source
 * subtree, it seamlessly upgrades to live GPU blur + AGSL refraction on API 31+/33+.
 */
fun Modifier.liquidGlassCardSurface(
    cornerRadius: Dp = 20.dp,
    isDark: Boolean,
    elevated: Boolean = false,
    accentTint: Color,
    surfaceTint: Color,
    fallbackTint: Color,
    highlightColor: Color? = null,
    backdropState: LiquidGlassBackdropState? = null
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    if (backdropState != null) {
        return this.liquidGlassSurface(
            backdropState = backdropState,
            shape = shape,
            isDark = isDark,
            baseTint = surfaceTint,
            accentTint = highlightColor ?: accentTint,
            blurRadius = if (elevated) 22.dp else 16.dp,
            cornerRadius = cornerRadius
        )
    }

    return this
        .clip(shape)
        .drawWithCache {
            val radiusPx = cornerRadius.toPx().coerceIn(0f, size.minDimension * 0.5f)
            val outerCorner = CornerRadius(radiusPx, radiusPx)
            val borderWidthPx = if (elevated) 1.2.dp.toPx() else 0.95.dp.toPx()
            val innerHairlinePx = 0.7.dp.toPx()
            val borderStroke = Stroke(width = borderWidthPx)
            val innerHairlineStroke = Stroke(width = innerHairlinePx)

            val activeHighlight = highlightColor ?: accentTint

            // Translucent frosted glass body gradient
            val bodyBrush = Brush.linearGradient(
                colorStops = if (isDark) {
                    arrayOf(
                        0.0f to fallbackTint.copy(alpha = if (elevated) 0.72f else 0.58f),
                        0.55f to surfaceTint.copy(alpha = if (elevated) 0.58f else 0.48f),
                        1.0f to surfaceTint.copy(alpha = if (elevated) 0.48f else 0.40f)
                    )
                } else {
                    arrayOf(
                        0.0f to Color.White.copy(alpha = if (elevated) 0.86f else 0.78f),
                        0.52f to surfaceTint.copy(alpha = if (elevated) 0.68f else 0.60f),
                        1.0f to fallbackTint.copy(alpha = if (elevated) 0.58f else 0.52f)
                    )
                },
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )

            // Diagonal top-left specular glass sheen catching ambient light
            val topSheenBrush = Brush.verticalGradient(
                colorStops = if (isDark) {
                    arrayOf(
                        0.0f to Color.White.copy(alpha = if (elevated) 0.14f else 0.085f),
                        0.32f to Color.White.copy(alpha = if (elevated) 0.035f else 0.02f),
                        0.72f to Color.Transparent,
                        1.0f to activeHighlight.copy(alpha = if (elevated) 0.075f else 0.035f)
                    )
                } else {
                    arrayOf(
                        0.0f to Color.White.copy(alpha = if (elevated) 0.72f else 0.58f),
                        0.34f to Color.White.copy(alpha = if (elevated) 0.22f else 0.14f),
                        0.75f to Color.Transparent,
                        1.0f to activeHighlight.copy(alpha = if (elevated) 0.08f else 0.04f)
                    )
                }
            )

            // Subtle corner caustic glow on elevated / highlighted glass cards
            val causticBrush = if (elevated || highlightColor != null) {
                Brush.radialGradient(
                    colors = listOf(
                        activeHighlight.copy(
                            alpha = when {
                                highlightColor != null && isDark -> 0.20f
                                highlightColor != null -> 0.12f
                                isDark -> 0.10f
                                else -> 0.06f
                            }
                        ),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                    radius = size.maxDimension * 0.65f
                )
            } else {
                null
            }

            // Crisp directional glass rim border
            val rimBrush = Brush.linearGradient(
                colorStops = if (isDark) {
                    arrayOf(
                        0.0f to Color.White.copy(alpha = if (elevated) 0.34f else 0.24f),
                        0.34f to Color.White.copy(alpha = if (elevated) 0.12f else 0.08f),
                        0.68f to activeHighlight.copy(
                            alpha = when {
                                highlightColor != null -> 0.42f
                                elevated -> 0.20f
                                else -> 0.10f
                            }
                        ),
                        1.0f to Color.White.copy(alpha = if (elevated) 0.20f else 0.12f)
                    )
                } else {
                    arrayOf(
                        0.0f to Color.White.copy(alpha = 0.96f),
                        0.38f to Color.Black.copy(alpha = if (elevated) 0.09f else 0.07f),
                        0.72f to activeHighlight.copy(
                            alpha = when {
                                highlightColor != null -> 0.34f
                                elevated -> 0.18f
                                else -> 0.10f
                            }
                        ),
                        1.0f to Color.Black.copy(alpha = if (elevated) 0.08f else 0.06f)
                    )
                },
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )

            val innerBevelColor = if (isDark) {
                Color.Black.copy(alpha = if (elevated) 0.26f else 0.20f)
            } else {
                Color.White.copy(alpha = if (elevated) 0.56f else 0.42f)
            }

            val halfStroke = borderWidthPx / 2f
            val borderTopLeft = Offset(halfStroke, halfStroke)
            val borderSize = Size(
                width = (size.width - borderWidthPx).coerceAtLeast(0f),
                height = (size.height - borderWidthPx).coerceAtLeast(0f)
            )
            val borderCorner = CornerRadius(
                (radiusPx - halfStroke).coerceAtLeast(0f),
                (radiusPx - halfStroke).coerceAtLeast(0f)
            )

            val innerInset = borderWidthPx + innerHairlinePx * 0.5f
            val innerTopLeft = Offset(innerInset, innerInset)
            val innerSize = Size(
                width = (size.width - innerInset * 2f).coerceAtLeast(0f),
                height = (size.height - innerInset * 2f).coerceAtLeast(0f)
            )
            val innerCorner = CornerRadius(
                (radiusPx - innerInset).coerceAtLeast(0f),
                (radiusPx - innerInset).coerceAtLeast(0f)
            )

            onDrawBehind {
                drawRoundRect(brush = bodyBrush, cornerRadius = outerCorner)
                drawRoundRect(brush = topSheenBrush, cornerRadius = outerCorner)
                if (causticBrush != null) {
                    drawRoundRect(brush = causticBrush, cornerRadius = outerCorner)
                }
                if (innerSize.width > 0f && innerSize.height > 0f) {
                    drawRoundRect(
                        color = innerBevelColor,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        cornerRadius = innerCorner,
                        style = innerHairlineStroke
                    )
                }
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCorner,
                    style = borderStroke
                )
            }
        }
}

/**
 * Reusable Liquid Glass card container supporting optional click ripple and
 * elevated hero styling.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    elevated: Boolean = false,
    highlightColor: Color? = null,
    backdropState: LiquidGlassBackdropState? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val baseModifier = modifier
        .liquidGlassCardSurface(
            cornerRadius = cornerRadius,
            isDark = isDark,
            elevated = elevated,
            accentTint = MaterialTheme.colorScheme.scrim,
            surfaceTint = MaterialTheme.colorScheme.primary,
            fallbackTint = MaterialTheme.colorScheme.tertiary,
            highlightColor = highlightColor,
            backdropState = backdropState
        )
        .let { mod ->
            if (onClick != null) {
                mod.clickable(role = role, onClick = onClick)
            } else {
                mod
            }
        }
        .padding(contentPadding)

    Column(modifier = baseModifier, content = content)
}

/**
 * Elevated hero Liquid Glass card with generous curvature and luminous rim highlight
 * for primary KPI summaries and featured sections.
 */
@Composable
fun LiquidGlassHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightColor: Color? = null,
    backdropState: LiquidGlassBackdropState? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cornerRadius,
        elevated = true,
        highlightColor = highlightColor,
        backdropState = backdropState,
        contentPadding = contentPadding,
        onClick = onClick,
        role = role,
        content = content
    )
}
