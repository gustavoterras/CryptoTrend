package br.com.terras.app.dsm.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

@Stable
class FullScreenOverlayHostState {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
        private set

    fun show(overlay: @Composable () -> Unit) {
        content = overlay
    }

    fun clear() {
        content = null
    }
}

val LocalFullScreenOverlayHost = staticCompositionLocalOf<FullScreenOverlayHostState?> { null }
