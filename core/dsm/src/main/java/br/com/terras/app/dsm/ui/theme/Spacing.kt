package br.com.terras.app.dsm.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Shared top-edge spacing tokens so every top-level tab and detail screen starts
 * at the same visual distance below its top bar (`StickyHeaderView` or `TopAppBar`).
 */
object AppTopSpacing {
    /** Standard visual gap between the bottom of the top bar and the first content element. */
    val ContentTopPadding = 10.dp
}

/**
 * Shared bottom-edge spacing tokens so every floating control, bottom-pinned CTA button,
 * and modal sheet footer sits at the exact same distance above the system navigation bar
 * (or soft keyboard when open).
 */
object AppBottomSpacing {
    /** Distance from system navigation bar (or IME) to floating controls (nav bar, FABs). */
    val FloatingEdgePadding = 16.dp

    /** Distance from system navigation bar (or IME) to bottom-pinned action buttons and sheet footers. */
    val BottomActionPadding = 32.dp

    /**
     * Vertical clearance above the system navigation bar needed for content on tabs
     * where the 60.dp floating bottom navigation bar (at FloatingEdgePadding = 16.dp) is visible:
     * 16.dp bottom gap + 60.dp floating bar height + 32.dp breathing room above it = 108.dp.
     */
    val FloatingNavClearance = 108.dp
}
