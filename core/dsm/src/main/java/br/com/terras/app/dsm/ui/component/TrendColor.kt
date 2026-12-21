package br.com.terras.app.dsm.ui.component

import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

enum class TrendColor {
    NONE,
    UP,
    DOWN,
    FLAT;

    val color: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val isDark = LocalIsDarkTheme.current
            return when (this) {
                UP -> if (isDark) Color(0xFF103A1E) else Color(0xFFD4FFE2)
                DOWN -> if (isDark) Color(0xFF281214) else Color(0xFFFFF0EE)
                FLAT -> MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.14f else 0.08f)
                NONE -> Color.Transparent
            }
        }

    val onColor: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val isDark = LocalIsDarkTheme.current
            return when (this) {
                UP -> if (isDark) Color(0xFF66FF8E) else Color(0xFF006128)
                DOWN -> if (isDark) Color(0xFFFF8F88) else Color(0xFFC02D22)
                FLAT, NONE -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        }

    val textColor: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val isDark = LocalIsDarkTheme.current
            return when (this) {
                UP -> if (isDark) Color(0xFF4BFF7A) else Color(0xFF00A846)
                DOWN -> if (isDark) Color(0xFFFF6B63) else Color(0xFFD93829)
                FLAT -> MaterialTheme.colorScheme.onSurfaceVariant
                NONE -> MaterialTheme.colorScheme.surface
            }
        }
}