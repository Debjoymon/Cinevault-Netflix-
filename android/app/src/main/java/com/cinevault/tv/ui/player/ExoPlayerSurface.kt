package com.cinevault.tv.ui.player

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.cinevault.tv.player.AssMediaBridge
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SubtitleStyleConfig

internal const val LIBASS_OVERLAY_TAG = "cinevault_libass_overlay"

internal class ExoPlayerViewHolderState {
    var playerView: PlayerView? = null
    var mountedAssHandler: Any? = null
    var lastAppliedLibassScale: Float = -1f
    var lastAppliedSubtitleConfig: SubtitleStyleConfig? = null
    var lastAppliedControlsPadding: Boolean? = null
}

internal fun detachPlayerView(
    view: PlayerView?,
    viewState: ExoPlayerViewHolderState,
    expectedPlayer: Any? = null
) {
    view ?: return
    if (expectedPlayer == null || view.player === expectedPlayer) {
        view.player = null
    }
    view.overlayFrameLayout?.let { overlay ->
        for (i in overlay.childCount - 1 downTo 0) {
            if (overlay.getChildAt(i).tag == LIBASS_OVERLAY_TAG) {
                overlay.removeViewAt(i)
            }
        }
    }
    viewState.mountedAssHandler = null
    viewState.lastAppliedLibassScale = -1f
}

@OptIn(UnstableApi::class)
internal fun applySubtitleStyle(
    subView: SubtitleView,
    config: SubtitleStyleConfig,
    controlsVisible: Boolean,
    density: Float
) {
    subView.setViewType(SubtitleView.VIEW_TYPE_CANVAS)
    subView.setApplyEmbeddedStyles(config.useEmbeddedStyles)
    subView.setApplyEmbeddedFontSizes(config.useEmbeddedStyles)
    subView.setStyle(config.toCaptionStyleCompat())
    val sizeScale = config.fontSizePercent.coerceIn(
        SubtitleStyleConfig.MIN_FONT_SIZE_PERCENT,
        SubtitleStyleConfig.MAX_FONT_SIZE_PERCENT
    ) / 100f
    subView.setFractionalTextSize(0.062f * sizeScale)
    val userBottomFraction = (config.verticalPositionPercent.coerceIn(
        SubtitleStyleConfig.MIN_VERTICAL_POSITION_PERCENT,
        SubtitleStyleConfig.MAX_VERTICAL_POSITION_PERCENT
    ) / 100f).coerceAtLeast(0.055f)
    val controlsMinFraction = if (controlsVisible) 0.27f else 0.055f
    subView.setBottomPaddingFraction(maxOf(userBottomFraction, controlsMinFraction))
    val sidePadDp = config.horizontalMarginDp.coerceIn(
        SubtitleStyleConfig.MIN_HORIZONTAL_MARGIN_DP,
        SubtitleStyleConfig.MAX_HORIZONTAL_MARGIN_DP
    )
    val sidePadPx = (sidePadDp * density).toInt()
    val topPadPx = (24 * density).toInt()
    subView.setPadding(sidePadPx, topPadPx, sidePadPx, 0)
}

@OptIn(UnstableApi::class)
@Composable
internal fun ExoPlayerVideoSurface(
    engine: CineVaultExoEngine,
    viewState: ExoPlayerViewHolderState,
    subtitleStyleConfig: SubtitleStyleConfig,
    showControls: Boolean,
    isZoomedFill: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                viewState.playerView = this
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = false
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
                setKeepContentOnPlayerReset(false)
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                subtitleView?.let { subView ->
                    applySubtitleStyle(
                        subView = subView,
                        config = subtitleStyleConfig,
                        controlsVisible = showControls,
                        density = resources.displayMetrics.density
                    )
                }
                if (!engine.isEngineReleased) {
                    player = engine.exoPlayer
                    post {
                        if (viewState.playerView?.player === engine.exoPlayer && !engine.isEngineReleased) {
                            engine.startPlayback()
                        }
                    }
                }
            }
        },
        update = { view ->
            viewState.playerView = view
            if (!engine.isEngineReleased && view.player !== engine.exoPlayer) {
                view.player = engine.exoPlayer
                view.post {
                    if (viewState.playerView?.player === engine.exoPlayer && !engine.isEngineReleased) {
                        engine.startPlayback()
                    }
                }
            }
            if (viewState.mountedAssHandler !== engine.assHandler) {
                view.overlayFrameLayout?.let { overlay ->
                    for (i in overlay.childCount - 1 downTo 0) {
                        if (overlay.getChildAt(i).tag == LIBASS_OVERLAY_TAG) {
                            overlay.removeViewAt(i)
                        }
                    }
                    if (engine.usesLibassOverlay && !engine.isEngineReleased) {
                        engine.assHandler?.let { handler ->
                            runCatching {
                                val assView = AssMediaBridge.createSubtitleView(view.context, handler)
                                if (assView != null) {
                                    assView.tag = LIBASS_OVERLAY_TAG
                                    assView.isClickable = false
                                    assView.isFocusable = false
                                    overlay.addView(
                                        assView,
                                        ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                viewState.mountedAssHandler = engine.assHandler
                viewState.lastAppliedLibassScale = -1f
            }
            val desiredResizeMode = if (isZoomedFill) {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            if (view.resizeMode != desiredResizeMode) {
                view.resizeMode = desiredResizeMode
            }
            val density = view.resources.displayMetrics.density
            val viewportHeightPx = view.height.takeIf { it > 0 }
                ?: view.resources.displayMetrics.heightPixels

            // Apply custom subtitle appearance, size, and vertical position only when changed
            if (viewState.lastAppliedSubtitleConfig != subtitleStyleConfig ||
                viewState.lastAppliedControlsPadding != showControls
            ) {
                view.subtitleView?.let { subView ->
                    applySubtitleStyle(
                        subView = subView,
                        config = subtitleStyleConfig,
                        controlsVisible = showControls,
                        density = density
                    )
                }
                viewState.lastAppliedSubtitleConfig = subtitleStyleConfig
                viewState.lastAppliedControlsPadding = showControls
            }

            // Scale & offset libass overlay when customized (avoid reflective lookup every recomposition)
            val targetLibassScale = subtitleStyleConfig.fontSizePercent / 100f
            if (engine.assHandler != null && !engine.isEngineReleased &&
                kotlin.math.abs(viewState.lastAppliedLibassScale - targetLibassScale) >= 0.01f
            ) {
                engine.assHandler?.let { handler ->
                    AssMediaBridge.applyFontScale(handler, targetLibassScale)
                }
                viewState.lastAppliedLibassScale = targetLibassScale
            }
            view.overlayFrameLayout?.findViewWithTag<View>(LIBASS_OVERLAY_TAG)?.let { assView ->
                val posDelta = subtitleStyleConfig.verticalPositionPercent -
                    SubtitleStyleConfig.DEFAULT_VERTICAL_POSITION_PERCENT
                val targetTranslationY = if (posDelta == 0) {
                    0f
                } else {
                    -(posDelta / 100f) * viewportHeightPx * 0.85f
                }
                if (assView.translationY != targetTranslationY) {
                    assView.translationY = targetTranslationY
                }
            }
        },
        onReset = { view ->
            detachPlayerView(view, viewState)
            viewState.lastAppliedSubtitleConfig = null
            viewState.lastAppliedControlsPadding = null
        },
        onRelease = { view ->
            detachPlayerView(view, viewState)
            viewState.lastAppliedSubtitleConfig = null
            viewState.lastAppliedControlsPadding = null
            if (viewState.playerView === view) {
                viewState.playerView = null
            }
        },
        modifier = modifier
    )
}
