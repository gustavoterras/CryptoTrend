package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme

val LocalOpenSettingsDrawer = staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalIsDrawerOpen = staticCompositionLocalOf { false }

@Composable
fun StickyHeaderView(
    onOpenMenu: (() -> Unit)? = LocalOpenSettingsDrawer.current,
    isOpen: Boolean = LocalIsDrawerOpen.current,
    trailingAction: @Composable (() -> Unit)? = null
) {
    val rotation by animateFloatAsState(
        targetValue = if (isOpen) 360f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "logoRotation"
    )
    val scale by animateFloatAsState(
        targetValue = if (isOpen) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "logoScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val logoModifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.scrim)
            .graphicsLayer {
                rotationZ = rotation
                scaleX = scale
                scaleY = scale
            }
            .let { mod ->
                if (onOpenMenu != null) {
                    mod
                        .clickable(role = Role.Button, onClick = onOpenMenu)
                        .testTag("open_settings_drawer_button")
                } else {
                    mod
                }
            }

        Box(
            modifier = logoModifier,
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(id = R.drawable.crypto_trend_logo),
                contentDescription = stringResource(R.string.drawer_menu_open_cd),
                modifier = Modifier.fillMaxSize()
            )
        }

        trailingAction?.invoke()
    }
}

@ThemePreviews
@Composable
private fun StickyHeaderViewPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            StickyHeaderView()
        }
    }
}