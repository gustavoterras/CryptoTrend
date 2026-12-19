package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FloatBottomNavigation(
    items: List<BottomNavItem>,
    navController: NavController,
    isCollapsed: Boolean = false,
    onExpandRequest: () -> Unit = {},
    modifier: Modifier = Modifier,
    backdropState: LiquidGlassBackdropState? = LocalLiquidGlassBackdrop.current
) {
    if (items.isEmpty()) return

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val hapticFeedback = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current

    val matchedIndex = items.indexOfFirst { item ->
        currentDestination?.hierarchy?.any {
            it.hasRoute(item.destination::class)
        } == true
    }

    var lastSelectedIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(matchedIndex) {
        if (matchedIndex >= 0) {
            lastSelectedIndex = matchedIndex
        }
    }

    val selectedIndex = if (matchedIndex >= 0) {
        matchedIndex
    } else {
        lastSelectedIndex.coerceIn(0, items.lastIndex)
    }

    val navigateToIndex = remember(navController, items) {
        { index: Int ->
            val target = items.getOrNull(index) ?: return@remember
            navController.navigate(target.destination) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val currentNavigateToIndex by rememberUpdatedState(navigateToIndex)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    // Capsule pop / settle spring when expanding or collapsing
    val capsuleScale = remember { Animatable(1f) }
    var previousCollapsed by remember { mutableStateOf(isCollapsed) }
    LaunchedEffect(isCollapsed) {
        if (isCollapsed != previousCollapsed) {
            previousCollapsed = isCollapsed
            if (!isCollapsed) {
                capsuleScale.snapTo(0.92f)
                capsuleScale.animateTo(
                    targetValue = 1.045f,
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                )
                capsuleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            } else {
                capsuleScale.snapTo(1.03f)
                capsuleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    // Track unscaled local center X of each tab button inside the inner capsule container
    var innerContainerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val itemCenterXMap = remember { mutableStateMapOf<Int, Float>() }

    // Interactive horizontal drag-to-scrub across the Liquid Glass capsule
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFingerX by remember { mutableFloatStateOf(0f) }
    var scrubHoveredIndex by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(isCollapsed) {
        if (isCollapsed) {
            isScrubbing = false
        }
    }

    val paddingPx = with(density) { 6.dp.toPx() }
    val buttonSizePx = with(density) { 48.dp.toPx() }
    val dropletWidthDp = 48.dp
    val dropletHeightDp = 46.dp
    val dropletWidthPx = with(density) { dropletWidthDp.toPx() }
    val stretchDistancePx = with(density) { 88.dp.toPx() }

    val targetCenterX = itemCenterXMap[selectedIndex] ?: (buttonSizePx / 2f)
    val animatedCenterXState = animateFloatAsState(
        targetValue = if (isScrubbing) scrubFingerX else targetCenterX,
        animationSpec = if (isScrubbing) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessHigh
            )
        } else {
            spring(
                dampingRatio = 0.72f,
                stiffness = 380f
            )
        },
        label = "liquidGlassDropletX"
    )

    val scrubMagnifyState = animateFloatAsState(
        targetValue = if (isScrubbing) 1.13f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidGlassDropletScrubScale"
    )

    val currentScrubbing by rememberUpdatedState(isScrubbing)
    val currentScrubFingerX by rememberUpdatedState(scrubFingerX)
    val currentTargetCenterX by rememberUpdatedState(targetCenterX)

    val glassBaseTint = if (isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        Color.White
    }
    val accentEmerald = MaterialTheme.colorScheme.scrim
    val ambientShadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.20f)
    }
    val spotShadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        accentEmerald.copy(alpha = 0.22f)
    }

    val horizontalBias by animateFloatAsState(
        targetValue = if (isCollapsed) -1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floatingNavHorizontalBias"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                bottom = AppBottomSpacing.FloatingEdgePadding,
                start = AppBottomSpacing.FloatingEdgePadding,
                end = AppBottomSpacing.FloatingEdgePadding
            ),
        contentAlignment = BiasAlignment(horizontalBias = horizontalBias, verticalBias = 0f)
    ) {
        // Soft floating shadow shell (drawn outside the clipped glass surface)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = capsuleScale.value
                    scaleY = capsuleScale.value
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
                    accentTint = accentEmerald,
                    blurRadius = 20.dp,
                    lensCenterXProvider = { paddingPx + animatedCenterXState.value },
                    lensRadiusProvider = { (dropletWidthPx * 0.62f) * scrubMagnifyState.value },
                    lensZoomProvider = {
                        if (currentScrubbing) {
                            1.38f
                        } else {
                            val delta = abs(animatedCenterXState.value - currentTargetCenterX)
                            val stretch = (delta / stretchDistancePx).coerceIn(0f, 1f)
                            1.05f + stretch * 0.2f
                        }
                    }
                )
                .testTag("floating_bottom_navigation")
        ) {
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .onGloballyPositioned { coords ->
                        innerContainerCoords = coords
                    }
                    .pointerInput(isCollapsed, items.size) {
                        if (isCollapsed || items.size <= 1) return@pointerInput
                        var cachedCenters: List<Pair<Int, Float>> = emptyList()
                        var minX = 0f
                        var maxX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                cachedCenters = itemCenterXMap.entries
                                    .sortedBy { it.key }
                                    .map { it.key to it.value }
                                if (cachedCenters.isEmpty()) return@detectHorizontalDragGestures
                                minX = cachedCenters.first().second
                                maxX = cachedCenters.last().second
                                isScrubbing = true
                                scrubFingerX = startOffset.x.coerceIn(minX, maxX)
                                val nearest = cachedCenters.minByOrNull { abs(it.second - scrubFingerX) }?.first
                                    ?: currentSelectedIndex
                                scrubHoveredIndex = nearest
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                if (cachedCenters.isEmpty()) return@detectHorizontalDragGestures
                                scrubFingerX = (scrubFingerX + dragAmount).coerceIn(minX, maxX)
                                val nearest = cachedCenters.minByOrNull { abs(it.second - scrubFingerX) }?.first
                                    ?: scrubHoveredIndex
                                if (nearest != scrubHoveredIndex) {
                                    scrubHoveredIndex = nearest
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val chosen = scrubHoveredIndex
                                isScrubbing = false
                                cachedCenters = emptyList()
                                if (chosen != currentSelectedIndex) {
                                    currentNavigateToIndex(chosen)
                                }
                            },
                            onDragCancel = {
                                isScrubbing = false
                                cachedCenters = emptyList()
                                scrubHoveredIndex = currentSelectedIndex
                            }
                        )
                    }
            ) {
                // Single cohesive gliding Liquid Glass droplet indicator behind the tab icons
                if (itemCenterXMap.containsKey(selectedIndex)) {
                    LiquidGlassDroplet(
                        isDark = isDark,
                        accentColor = accentEmerald,
                        secondaryContainer = MaterialTheme.colorScheme.secondaryContainer,
                        isEmphasized = isScrubbing,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                IntOffset(
                                    x = (animatedCenterXState.value - dropletWidthPx / 2f).roundToInt(),
                                    y = 0
                                )
                            }
                            .size(width = dropletWidthDp, height = dropletHeightDp)
                            .graphicsLayer {
                                val refX = if (currentScrubbing) currentScrubFingerX else currentTargetCenterX
                                val delta = abs(animatedCenterXState.value - refX)
                                val stretch = (delta / stretchDistancePx).coerceIn(0f, 1f)
                                val magnify = scrubMagnifyState.value
                                scaleX = magnify * (1f + stretch * 0.22f)
                                scaleY = magnify * (1f - stretch * 0.08f)
                            }
                    )
                }

                Row(
                    modifier = Modifier.animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == selectedIndex
                        val isHighlighted = if (isScrubbing) index == scrubHoveredIndex else isSelected
                        val isVisible = !isCollapsed || isSelected

                        AnimatedVisibility(
                            visible = isVisible,
                            enter = fadeIn(animationSpec = tween(220)) +
                                expandHorizontally(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    ),
                                    expandFrom = Alignment.CenterHorizontally
                                ) +
                                scaleIn(
                                    initialScale = 0.8f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ),
                            exit = fadeOut(animationSpec = tween(150)) +
                                shrinkHorizontally(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    shrinkTowards = Alignment.CenterHorizontally
                                ) +
                                scaleOut(
                                    targetScale = 0.8f,
                                    animationSpec = tween(150)
                                )
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (index > selectedIndex) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                FloatingNavIconButton(
                                    item = item,
                                    isSelected = isSelected,
                                    isHighlighted = isHighlighted,
                                    isCollapsed = isCollapsed,
                                    isDark = isDark,
                                    onPositioned = { itemCoords ->
                                        val parentCoords = innerContainerCoords
                                        if (parentCoords != null && parentCoords.isAttached && itemCoords.isAttached) {
                                            val localX = parentCoords.localPositionOf(itemCoords, Offset.Zero).x
                                            val centerX = localX + itemCoords.size.width / 2f
                                            val prev = itemCenterXMap[index]
                                            if (prev == null || abs(prev - centerX) > 0.5f) {
                                                itemCenterXMap[index] = centerX
                                            }
                                        }
                                    },
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isCollapsed) {
                                            onExpandRequest()
                                        } else {
                                            navigateToIndex(index)
                                        }
                                    }
                                )

                                if (index < selectedIndex) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavIconButton(
    item: BottomNavItem,
    isSelected: Boolean,
    isHighlighted: Boolean,
    isCollapsed: Boolean,
    isDark: Boolean,
    onPositioned: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "floatingNavPressScale"
    )

    val selectionBounce = remember { Animatable(1f) }
    val selectionTilt = remember { Animatable(0f) }
    val selectionOffsetY = remember { Animatable(0f) }
    val haloPulseProgress = remember { Animatable(0f) }
    var showHaloPulse by remember { mutableStateOf(false) }

    var previousSelected by remember { mutableStateOf(isSelected) }
    LaunchedEffect(isSelected) {
        if (isSelected != previousSelected) {
            previousSelected = isSelected
            if (isSelected) {
                showHaloPulse = true
                haloPulseProgress.snapTo(0f)
                coroutineScope {
                    launch {
                        haloPulseProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                        showHaloPulse = false
                    }
                    launch {
                        selectionBounce.snapTo(0.84f)
                        selectionBounce.animateTo(
                            targetValue = 1.22f,
                            animationSpec = tween(durationMillis = 115, easing = FastOutSlowInEasing)
                        )
                        selectionBounce.animateTo(
                            targetValue = 1.06f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    launch {
                        selectionTilt.snapTo(-10f)
                        selectionTilt.animateTo(
                            targetValue = 6f,
                            animationSpec = tween(durationMillis = 125, easing = FastOutSlowInEasing)
                        )
                        selectionTilt.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    launch {
                        selectionOffsetY.snapTo(0f)
                        selectionOffsetY.animateTo(
                            targetValue = -3.5f,
                            animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                        )
                        selectionOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                }
            } else {
                selectionBounce.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    val iconTint by animateColorAsState(
        targetValue = when {
            isHighlighted -> MaterialTheme.colorScheme.scrim
            isDark -> Color.White.copy(alpha = 0.72f)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
        },
        animationSpec = tween(180),
        label = "floatingNavIconTint"
    )

    val haloColor = MaterialTheme.colorScheme.scrim

    Box(
        modifier = Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .onGloballyPositioned(onPositioned)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClickLabel = if (isCollapsed) {
                    stringResource(R.string.nav_expand_bar)
                } else {
                    item.title
                },
                onClick = onClick
            )
            .testTag("floating_nav_item_${item.title.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        // Expanding emerald glass ripple ring when selected
        if (showHaloPulse) {
            Canvas(modifier = Modifier.size(48.dp)) {
                val t = haloPulseProgress.value
                val radius = (11.dp + 12.dp * t).toPx()
                val alpha = (1f - t).coerceIn(0f, 1f) * 0.50f
                drawCircle(
                    color = haloColor.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = (1.8.dp * (1f - t * 0.6f)).toPx())
                )
            }
        }

        Icon(
            painter = painterResource(id = item.icon),
            contentDescription = if (isCollapsed) {
                stringResource(R.string.nav_item_collapsed_cd, item.title)
            } else {
                item.title
            },
            tint = iconTint,
            modifier = Modifier
                .size(23.dp)
                .graphicsLayer {
                    val effectiveScale = if (isHighlighted) selectionBounce.value.coerceAtLeast(1.06f) else 1f
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    rotationZ = selectionTilt.value
                    translationY = selectionOffsetY.value
                }
        )
    }
}

@ThemePreviews
@Composable
fun FloatBottomNavigationPreview() {
    val items = listOf(
        BottomNavItem("Mercado", android.R.drawable.star_on, "Mercado"),
        BottomNavItem("Carteira", android.R.drawable.ic_menu_compass, "Carteira"),
        BottomNavItem("Notícias", android.R.drawable.sym_action_call, "Notícias")
    )

    DSMTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FloatBottomNavigation(
                items = items,
                navController = rememberNavController(),
                isCollapsed = false
            )
            FloatBottomNavigation(
                items = items,
                navController = rememberNavController(),
                isCollapsed = true
            )
        }
    }
}