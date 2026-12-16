package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun AnimatedSearchFab(
    isSearchOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "market_search_fab",
    backdropState: LiquidGlassBackdropState? = null
) {
    val hapticFeedback = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "searchFabPressScale"
    )

    val dropletScale by animateFloatAsState(
        targetValue = if (isSearchOpen) 1f else 0.55f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "searchFabDropletScale"
    )

    val dropletAlpha by animateFloatAsState(
        targetValue = if (isSearchOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "searchFabDropletAlpha"
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isSearchOpen -> MaterialTheme.colorScheme.scrim
            isDark -> Color.White.copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "searchFabIconTint"
    )

    val dotScale by animateFloatAsState(
        targetValue = if (isSearchOpen) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "searchFabDotScale"
    )

    val iconBounce = remember { Animatable(1f) }
    val iconRotation = remember { Animatable(0f) }
    val pulseProgress = remember { Animatable(0f) }
    var showPulse by remember { mutableStateOf(false) }

    var previousOpen by remember { mutableStateOf(isSearchOpen) }
    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen != previousOpen) {
            previousOpen = isSearchOpen
            showPulse = true
            pulseProgress.snapTo(0f)
            coroutineScope {
                launch {
                    pulseProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                    )
                    showPulse = false
                }
                launch {
                    iconBounce.snapTo(0.84f)
                    iconBounce.animateTo(
                        targetValue = 1.2f,
                        animationSpec = tween(durationMillis = 115, easing = FastOutSlowInEasing)
                    )
                    iconBounce.animateTo(
                        targetValue = if (isSearchOpen) 1.06f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
                launch {
                    iconRotation.snapTo(if (isSearchOpen) -90f else 90f)
                    iconRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }
        }
    }

    val haloColor = MaterialTheme.colorScheme.scrim
    val glassBaseTint = if (isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        Color.White
    }
    val ambientShadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.20f)
    }
    val spotShadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        haloColor.copy(alpha = 0.22f)
    }
    val orbSizePx = with(density) { 60.dp.toPx() }
    val dropletRadiusPx = with(density) { 26.dp.toPx() }

    Box(
        modifier = modifier.size(60.dp),
        contentAlignment = Alignment.Center
    ) {
        if (showPulse) {
            Canvas(modifier = Modifier.requiredSize(72.dp)) {
                val t = pulseProgress.value
                val radius = (18.dp + 15.dp * t).toPx()
                val alpha = (1f - t).coerceIn(0f, 1f) * 0.50f
                drawCircle(
                    color = haloColor.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = (2.dp * (1f - t * 0.6f)).toPx())
                )
            }
        }

        Box(
            modifier = Modifier
                .size(60.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = if (isDark) 20.dp else 14.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = ambientShadowColor,
                    spotColor = spotShadowColor
                )
                .liquidGlassSurface(
                    backdropState = backdropState,
                    shape = CircleShape,
                    isDark = isDark,
                    baseTint = glassBaseTint,
                    accentTint = haloColor,
                    blurRadius = 20.dp,
                    lensCenterXProvider = { orbSizePx * 0.5f },
                    lensRadiusProvider = { if (isSearchOpen || isPressed) dropletRadiusPx else dropletRadiusPx * 0.75f },
                    lensZoomProvider = {
                        when {
                            isPressed -> 1.36f
                            isSearchOpen -> 1.18f
                            else -> 1.0f
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = if (isSearchOpen) {
                            stringResource(R.string.search_close_cd)
                        } else {
                            stringResource(R.string.search_open_cd)
                        },
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    )
                    .testTag(testTag),
                contentAlignment = Alignment.Center
            ) {
                if (dropletAlpha > 0.01f) {
                    LiquidGlassDroplet(
                        isDark = isDark,
                        accentColor = haloColor,
                        secondaryContainer = MaterialTheme.colorScheme.secondaryContainer,
                        isEmphasized = isPressed,
                        modifier = Modifier
                            .size(46.dp)
                            .graphicsLayer {
                                scaleX = dropletScale
                                scaleY = dropletScale
                                alpha = dropletAlpha
                            }
                    )
                }

                AnimatedContent(
                    targetState = isSearchOpen,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(180)) +
                            scaleIn(
                                initialScale = 0.65f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ))
                            .togetherWith(
                                fadeOut(animationSpec = tween(120)) +
                                    scaleOut(targetScale = 0.65f, animationSpec = tween(120))
                            )
                    },
                    label = "searchFabIconMorph",
                    modifier = Modifier
                        .offset(y = if (isSearchOpen) (-1).dp else 0.dp)
                        .graphicsLayer {
                            val effectiveScale = if (isSearchOpen) {
                                iconBounce.value.coerceAtLeast(1.04f)
                            } else {
                                iconBounce.value
                            }
                            scaleX = effectiveScale
                            scaleY = effectiveScale
                            rotationZ = iconRotation.value
                        }
                ) { open ->
                    if (open) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.search_close_cd),
                            tint = iconTint,
                            modifier = Modifier.size(23.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.search_24dp),
                            contentDescription = stringResource(R.string.search_open_cd),
                            tint = iconTint,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .size(4.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                            alpha = dotScale.coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(haloColor)
                )
            }
        }
    }
}

@Composable
fun AnimatedSearchClearButton(
    hasQuery: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "market_search_clear_button"
) {
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.8f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "searchClearPressScale"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (hasQuery) 90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "searchClearIconRotation"
    )
    val iconTint by animateColorAsState(
        targetValue = if (hasQuery) {
            MaterialTheme.colorScheme.scrim
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "searchClearIconTint"
    )

    IconButton(
        onClick = {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = if (hasQuery) {
                stringResource(R.string.search_clear_cd)
            } else {
                stringResource(R.string.search_close_cd)
            },
            tint = iconTint,
            modifier = Modifier.graphicsLayer {
                rotationZ = iconRotation
            }
        )
    }
}

@ThemePreviews
@Composable
private fun AnimatedSearchButtonPreview() {
    var open by remember { mutableStateOf(false) }
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedSearchFab(
                    isSearchOpen = open,
                    onClick = { open = !open }
                )
                AnimatedSearchClearButton(
                    hasQuery = open,
                    onClick = { open = !open }
                )
            }
        }
    }
}
