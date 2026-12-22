package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme

val LocalOpenSettingsDrawer = staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalIsDrawerOpen = staticCompositionLocalOf { false }

enum class MenuIconAnimationState {
    Waiting,
    Playing,
    Completed
}

val LocalMenuIconAnimationState = staticCompositionLocalOf { MenuIconAnimationState.Completed }
val LocalOnMenuIconAnimationCompleted = staticCompositionLocalOf<() -> Unit> { {} }

private val StickyHeaderHeight = 60.dp
private val StickyHeaderLogoTouchSize = 48.dp
private val StickyHeaderMenuVisualSize = 36.dp
private const val MENU_TO_LOGO_DURATION_MS = 2_850

@Composable
fun StickyHeaderView(
    title: String? = null,
    onOpenMenu: (() -> Unit)? = LocalOpenSettingsDrawer.current,
    isOpen: Boolean = LocalIsDrawerOpen.current,
    animateMenuEntrance: Boolean = false,
    centerContent: @Composable (() -> Unit)? = null,
    trailingAction: @Composable (() -> Unit)? = null
) {
    val scale by animateFloatAsState(
        targetValue = if (isOpen) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "menuIconScale"
    )
    val menuAnimationState = LocalMenuIconAnimationState.current
    val onMenuAnimationCompleted = LocalOnMenuIconAnimationCompleted.current
    val menuProgress = remember {
        Animatable(
            if (!animateMenuEntrance || menuAnimationState == MenuIconAnimationState.Completed) 1f else 0f
        )
    }

    LaunchedEffect(animateMenuEntrance, menuAnimationState) {
        if (!animateMenuEntrance || menuAnimationState == MenuIconAnimationState.Completed) {
            menuProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (menuAnimationState == MenuIconAnimationState.Waiting) {
            menuProgress.snapTo(0f)
            return@LaunchedEffect
        }
        try {
            menuProgress.snapTo(0f)
            menuProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MENU_TO_LOGO_DURATION_MS,
                    easing = LinearEasing
                )
            )
        } finally {
            onMenuAnimationCompleted()
        }
    }

    val openMenuContentDescription = stringResource(R.string.drawer_menu_open_cd)

    val logoContainerModifier = Modifier
        .size(StickyHeaderLogoTouchSize)
        .clip(CircleShape)
        .semantics { contentDescription = openMenuContentDescription }
        .let { mod ->
            if (onOpenMenu != null) {
                mod
                    .clickable(role = Role.Button, onClick = onOpenMenu)
                    .testTag("open_settings_drawer_button")
            } else {
                mod
            }
        }

    val headerStartContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = logoContainerModifier,
                contentAlignment = Alignment.Center
            ) {
                NeonMenuToLogoIcon(
                    progress = {
                        when {
                            !animateMenuEntrance || menuAnimationState == MenuIconAnimationState.Completed -> 1f
                            menuAnimationState == MenuIconAnimationState.Waiting -> 0f
                            else -> menuProgress.value
                        }
                    },
                    strokeWidth = 1.65.dp,
                    modifier = Modifier
                        .size(StickyHeaderMenuVisualSize)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }

            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("sticky_header_title")
                )
            }
        }
    }

    if (centerContent != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(color = MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .height(StickyHeaderHeight)
                .padding(start = 13.dp, end = 10.dp)
        ) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                headerStartContent()
            }
            Box(modifier = Modifier.align(Alignment.Center)) {
                centerContent()
            }
            if (trailingAction != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailingAction()
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(color = MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .height(StickyHeaderHeight)
                .padding(start = 13.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                headerStartContent()
            }
            trailingAction?.invoke()
        }
    }
}

@ThemePreviews
@Composable
private fun StickyHeaderViewPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            StickyHeaderView(title = stringResource(R.string.nav_market))
        }
    }
}