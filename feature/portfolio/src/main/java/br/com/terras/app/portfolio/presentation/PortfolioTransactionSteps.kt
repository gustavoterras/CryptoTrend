package br.com.terras.app.portfolio.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatMoney
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.SavedTransactionSummary
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionEditorStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun TransactionStepDragHandle(
    currentStep: TransactionEditorStep,
    modifier: Modifier = Modifier
) {
    val isSuccess = currentStep == TransactionEditorStep.SUCCESS
    val accentColor by animateColorAsState(
        targetValue = if (isSuccess) TrendColor.UP.onColor else MaterialTheme.colorScheme.scrim,
        animationSpec = tween(260),
        label = "StepDragAccentColor"
    )
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val stepCounterCd = stringResource(
        R.string.tx_step_counter,
        currentStep.stepNumber,
        TransactionEditorStep.TOTAL_STEPS
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = stepCounterCd }
            .testTag("tx_step_indicator"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (stepIndex in 1..TransactionEditorStep.TOTAL_STEPS) {
                val fillProgress by animateFloatAsState(
                    targetValue = if (stepIndex <= currentStep.stepNumber) 1f else 0f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "StepHandleSegment_$stepIndex"
                )
                Canvas(
                    modifier = Modifier
                        .width(24.dp)
                        .height(4.dp)
                ) {
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    if (fillProgress > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset.Zero,
                            size = Size(
                                width = size.width * fillProgress.coerceIn(0f, 1f),
                                height = size.height
                            ),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TransactionSuccessStepContent(
    summary: SavedTransactionSummary?,
    autoDismissDurationMs: Long,
    modifier: Modifier = Modifier
) {
    val badgeScale = remember { Animatable(0.45f) }
    val pulseScale = remember { Animatable(0.7f) }
    val pulseAlpha = remember { Animatable(0.42f) }
    val checkProgress = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }
    val contentOffsetY = remember { Animatable(18f) }
    val autoCloseProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            pulseScale.animateTo(
                targetValue = 1.48f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing)
            )
        }
        launch {
            pulseAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(130)
            checkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(180)
            contentAlpha.animateTo(1f, animationSpec = tween(300))
        }
        launch {
            delay(180)
            contentOffsetY.animateTo(0f, animationSpec = tween(320, easing = FastOutSlowInEasing))
        }
        launch {
            autoCloseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = autoDismissDurationMs.toInt().coerceAtLeast(300),
                    easing = LinearEasing
                )
            )
        }
    }

    val successFill = TrendColor.UP.color
    val successAccent = TrendColor.UP.onColor
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val successIconCd = stringResource(R.string.tx_success_icon_cd)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 420.dp)
            .padding(vertical = 36.dp, horizontal = 12.dp)
            .testTag("tx_success_step"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .semantics { contentDescription = successIconCd },
            contentAlignment = Alignment.Center
        ) {
            // Concentric pulse wave
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = pulseScale.value
                        scaleY = pulseScale.value
                        alpha = pulseAlpha.value
                    }
                    .clip(CircleShape)
                    .background(successAccent.copy(alpha = 0.28f))
            )

            // Main spring circle + self-drawing Canvas checkmark
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                    }
                    .clip(CircleShape)
                    .background(successFill)
                    .border(
                        width = 1.5.dp,
                        color = successAccent.copy(alpha = 0.42f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(46.dp)) {
                    val fullPath = Path().apply {
                        moveTo(size.width * 0.18f, size.height * 0.52f)
                        lineTo(size.width * 0.42f, size.height * 0.76f)
                        lineTo(size.width * 0.84f, size.height * 0.26f)
                    }
                    val measure = PathMeasure()
                    measure.setPath(fullPath, false)
                    val animatedPath = Path()
                    measure.getSegment(
                        startDistance = 0f,
                        stopDistance = measure.length * checkProgress.value,
                        destination = animatedPath,
                        startWithMoveTo = true
                    )
                    drawPath(
                        path = animatedPath,
                        color = successAccent,
                        style = Stroke(
                            width = 4.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = contentAlpha.value
                translationY = contentOffsetY.value
            }
        ) {
            Text(
                text = if (summary?.isEdit == true) {
                    stringResource(R.string.tx_success_title_edit)
                } else {
                    stringResource(R.string.tx_success_title_new)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                textAlign = TextAlign.Center
            )

            if (summary != null) {
                Spacer(modifier = Modifier.height(16.dp))

                val typeLabel = when (summary.type) {
                    PortfolioTransactionType.BUY -> stringResource(R.string.tx_type_buy)
                    PortfolioTransactionType.SELL -> stringResource(R.string.tx_type_sell)
                    PortfolioTransactionType.TRANSFER_IN ->
                        "${stringResource(R.string.tx_type_transfer)} • ${stringResource(R.string.tx_transfer_in)}"
                    PortfolioTransactionType.TRANSFER_OUT ->
                        "${stringResource(R.string.tx_type_transfer)} • ${stringResource(R.string.tx_transfer_out)}"
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CoinAvatar(
                        imageUrl = summary.coinImageUrl,
                        symbol = summary.coinSymbol,
                        sizeDp = 30
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${summary.quantity.formatCryptoQuantity()} ${summary.coinSymbol}",
                        style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                val detailLine = if (summary.totalValue > 0.0) {
                    "$typeLabel • ${summary.totalValue.formatMoney()}"
                } else {
                    typeLabel
                }
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Smooth auto-dismiss progress bar
            Canvas(
                modifier = Modifier
                    .width(164.dp)
                    .height(4.dp)
            ) {
                val radius = size.height / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(radius, radius)
                )
                drawRoundRect(
                    color = successAccent,
                    topLeft = Offset.Zero,
                    size = Size(
                        width = size.width * autoCloseProgress.value.coerceIn(0f, 1f),
                        height = size.height
                    ),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.tx_success_closing),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
