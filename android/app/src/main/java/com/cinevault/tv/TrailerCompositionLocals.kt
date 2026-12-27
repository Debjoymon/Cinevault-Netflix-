package com.cinevault.tv

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.cinevault.tv.player.TrailerPreviewPlayerHolder

val LocalTrailerPreviewPlayerHolder = staticCompositionLocalOf<TrailerPreviewPlayerHolder?> { null }
val LocalIsRouteActive = compositionLocalOf { true }
