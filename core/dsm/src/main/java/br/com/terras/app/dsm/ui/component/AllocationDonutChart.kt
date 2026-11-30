package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

@Immutable
data class AllocationSlice(
    val id: String,
    val symbol: String,
    val label: String,
    val valueText: String,
    val percentage: Float,
    val percentageText: String,
    val color: Color,
    val rawValue: Double? = null
)

private val DarkPortfolioChartPalette = listOf(
    Color(0xFF1ED788),
    Color(0xFFFBBF24),
    Color(0xFF38BDF8),
    Color(0xFFA78BFA),
    Color(0xFFFB7185),
    Color(0xFF94A3B8)
)

private val LightPortfolioChartPalette = listOf(
    Color(0xFF0D8756),
    Color(0xFFF59E0B),
    Color(0xFF0284C7),
    Color(0xFF7C3AED),
    Color(0xFFE11D48),
    Color(0xFF64748B)
)

@Composable
@ReadOnlyComposable
fun portfolioChartPalette(): List<Color> =
    if (isSystemInDarkTheme()) DarkPortfolioChartPalette else LightPortfolioChartPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllocationDonutChart(
    slices: List<AllocationSlice>,
    totalValueText: String,
    assetCountLabel: String,
    selectedSliceId: String?,
    onSelectSlice: (String?) -> Unit,
    modifier: Modifier = Modifier,
    totalValueRaw: Double? = null
) {
    if (slices.isEmpty()) return

    val sweepProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    val selectedSlice = remember(slices, selectedSliceId) {
        slices.firstOrNull { it.id == selectedSliceId }
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val latestSelectedSliceId by rememberUpdatedState(selectedSliceId)
    val latestOnSelectSlice by rememberUpdatedState(onSelectSlice)

    val sliceAngles = remember(slices) {
        val totalPct = slices.sumOf { it.percentage.toDouble() }.coerceAtLeast(0.0001)
        var cursor = 0f
        slices.map { slice ->
            val sweep = ((slice.percentage / totalPct.toFloat()) * 360f).coerceAtLeast(0f)
            val start = cursor
            cursor += sweep
            Triple(slice, start, sweep)
        }
    }

    val baseStrokeDp = 26.dp
    val selectedStrokeDp = 33.dp
    // Keep State<*> references without dereferencing .value in composition scope so animation frames
    // invalidate only the Canvas draw phase instead of recomposing the entire chart and legend pills.
    val animatedStrokeWidthStates: List<State<Dp>> = sliceAngles.map { (slice, _, _) ->
        key(slice.id) {
            animateDpAsState(
                targetValue = if (slice.id == selectedSliceId) selectedStrokeDp else baseStrokeDp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "donutSliceStroke_${slice.id}"
            )
        }
    }
    val animatedAlphaStates: List<State<Float>> = sliceAngles.map { (slice, _, _) ->
        key(slice.id) {
            animateFloatAsState(
                targetValue = if (selectedSliceId == null || slice.id == selectedSliceId) 1f else 0.40f,
                animationSpec = tween(durationMillis = 200),
                label = "donutSliceAlpha_${slice.id}"
            )
        }
    }
    val animatedStartAngleStates: List<State<Float>> = sliceAngles.map { (slice, startDeg, _) ->
        key(slice.id) {
            animateFloatAsState(
                targetValue = startDeg,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                label = "donutSliceStart_${slice.id}"
            )
        }
    }
    val animatedSweepAngleStates: List<State<Float>> = sliceAngles.map { (slice, _, rawSweepDeg) ->
        key(slice.id) {
            animateFloatAsState(
                targetValue = rawSweepDeg,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                label = "donutSliceSweep_${slice.id}"
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_allocation_chart"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier
                .size(248.dp)
                .pointerInput(sliceAngles) {
                    detectTapGestures { tapOffset ->
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val dx = tapOffset.x - centerX
                        val dy = tapOffset.y - centerY
                        val radius = minOf(centerX, centerY)
                        val distance = hypot(dx, dy)
                        if (distance < radius * 0.48f) {
                            latestOnSelectSlice(null)
                            return@detectTapGestures
                        }
                        if (distance <= radius * 1.05f) {
                            val rawDeg = atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)
                            val fromTopDeg = ((rawDeg + 90.0 + 360.0) % 360.0).toFloat()
                            val hit = sliceAngles.firstOrNull { (_, start, sweep) ->
                                fromTopDeg >= start && fromTopDeg <= start + sweep
                            }?.first
                            if (hit != null) {
                                latestOnSelectSlice(if (latestSelectedSliceId == hit.id) null else hit.id)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(236.dp)) {
                val maxStrokePx = selectedStrokeDp.toPx()
                val arcDiameter = size.minDimension - maxStrokePx
                val topLeft = Offset(
                    x = (size.width - arcDiameter) / 2f,
                    y = (size.height - arcDiameter) / 2f
                )
                val arcSize = Size(arcDiameter, arcDiameter)

                drawArc(
                    color = trackColor.copy(alpha = 0.45f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStrokeDp.toPx())
                )

                val progress = sweepProgress.value
                val gapDegrees = if (sliceAngles.size > 1) 2.4f else 0f

                for (index in sliceAngles.indices) {
                    val slice = sliceAngles[index].first
                    val startDeg = animatedStartAngleStates[index].value
                    val animatedSweep = animatedSweepAngleStates[index].value * progress
                    val drawnSweep = (animatedSweep - gapDegrees).coerceAtLeast(
                        if (animatedSweep > 0.5f) animatedSweep else 0f
                    )
                    if (drawnSweep > 0f) {
                        val strokeWidthPx = animatedStrokeWidthStates[index].value.toPx()
                        drawArc(
                            color = slice.color.copy(alpha = animatedAlphaStates[index].value),
                            startAngle = -90f + startDeg + gapDegrees / 2f,
                            sweepAngle = drawnSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = strokeWidthPx,
                                cap = StrokeCap.Butt
                            )
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = selectedSlice,
                contentKey = { it?.id },
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.92f))
                },
                label = "donutCenterReadout"
            ) { slice ->
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (slice != null) {
                        Text(
                            text = slice.symbol,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = slice.color,
                            maxLines = 1
                        )
                        OdometerText(
                            text = slice.percentageText,
                            rawValue = slice.percentage.toDouble(),
                            animateChanges = true,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        OdometerText(
                            text = slice.valueText,
                            rawValue = slice.rawValue,
                            animateChanges = slice.rawValue != null,
                            style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.portfolio_allocation_center_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = assetCountLabel,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        val percentageLabelStyle = MaterialTheme.typography.labelMedium.copy(
            fontFeatureSettings = "tnum"
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slices.forEach { slice ->
                key(slice.id) {
                    val isSelected = selectedSliceId == slice.id
                    Surface(
                        onClick = { onSelectSlice(if (isSelected) null else slice.id) },
                        shape = CircleShape,
                        color = if (isSelected) {
                            slice.color.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                slice.color.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.testTag("allocation_legend_${slice.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(slice.color)
                            )
                            Text(
                                text = slice.symbol,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = slice.percentageText,
                                style = percentageLabelStyle,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun AllocationDonutChartPreview() {
    DSMTheme {
        val palette = portfolioChartPalette()
        var selectedId by remember { mutableStateOf<String?>("bitcoin") }
        Surface(color = MaterialTheme.colorScheme.background) {
            AllocationDonutChart(
                slices = listOf(
                    AllocationSlice("bitcoin", "BTC", "Bitcoin", "R$ 32.000,00", 64f, "64,0%", palette[0]),
                    AllocationSlice("ethereum", "ETH", "Ethereum", "R$ 12.000,00", 24f, "24,0%", palette[1]),
                    AllocationSlice("solana", "SOL", "Solana", "R$ 6.000,00", 12f, "12,0%", palette[2])
                ),
                totalValueText = "R$ 50.000,00",
                assetCountLabel = "3 ativos",
                selectedSliceId = selectedId,
                onSelectSlice = { selectedId = it },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
