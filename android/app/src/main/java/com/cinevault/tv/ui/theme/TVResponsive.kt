package com.cinevault.tv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Viewport metrics scaled proportionally to the current Android TV window size.
 * Supports 720p (640x360dp / 853x480dp), standard 1080p TV (960x540dp),
 * high-density/unscaled 1080p (1280x720dp), and 4K/large displays (1920x1080dp)
 * while maintaining safe TV overscan margins (~5% horizontal and vertical).
 */
@Immutable
data class TVViewportMetrics(
    val screenWidth: Dp,
    val screenHeight: Dp
) {
    val horizontalPadding: Dp
        get() = (screenWidth * 0.048f).coerceIn(24.dp, 64.dp)

    val verticalPadding: Dp
        get() = (screenHeight * 0.05f).coerceIn(18.dp, 40.dp)

    val isCompactWidth: Boolean
        get() = screenWidth < 840.dp

    val isCompactHeight: Boolean
        get() = screenHeight <= 500.dp

    val isLargeScreen: Boolean
        get() = screenWidth >= 1200.dp && screenHeight >= 680.dp

    val topNavHeight: Dp
        get() = when {
            screenHeight <= 440.dp -> 40.dp
            screenHeight <= 500.dp -> 44.dp
            screenHeight >= 700.dp -> 52.dp
            else -> 48.dp
        }

    val topNavBottomSpacing: Dp
        get() = if (screenHeight <= 500.dp) 6.dp else 10.dp

    val topNavTopPadding: Dp
        get() = if (isCompactHeight) 10.dp else 16.dp

    val topNavTotalHeight: Dp
        get() = topNavTopPadding + topNavHeight + topNavBottomSpacing

    val gridCardMinWidth: Dp
        get() = (screenWidth * 0.148f).coerceIn(112.dp, 184.dp)

    val gridSpacing: Dp
        get() = (screenWidth * 0.016f).coerceIn(10.dp, 22.dp)

    val searchColumns: Int
        get() = when {
            screenWidth < 760.dp -> 3
            screenWidth >= 1240.dp -> 5
            else -> 4
        }

    val drawerWidth: Dp
        get() = (screenWidth * 0.44f).coerceIn(280.dp, 480.dp)
}

val LocalTVViewport = compositionLocalOf {
    TVViewportMetrics(screenWidth = 960.dp, screenHeight = 540.dp)
}
