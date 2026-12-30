package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.HdrToSdrMode
import com.cinevault.tv.player.formatPlaybackSpeed
import com.cinevault.tv.ui.theme.DisplayFontFamily

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlayerControlsOverlay(
    visible: Boolean,
    hasModalOverlayOpen: Boolean,
    engine: CineVaultExoEngine,
    title: String,
    subtitle: String?,
    isSeries: Boolean,
    currentSeason: Int,
    currentEpisode: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isZoomedFill: Boolean,
    playbackSpeed: Float,
    effectiveHdrToSdrMode: HdrToSdrMode,
    hasSelectedSubtitle: Boolean,
    playbackTechBadges: List<String>,
    canOpenSourcePicker: Boolean,
    canOpenEpisodePicker: Boolean,
    hasNextEpisodeAction: Boolean,
    backButtonFocusRequester: FocusRequester,
    playPauseFocusRequester: FocusRequester,
    seekBarFocusRequester: FocusRequester,
    speedFocusRequester: FocusRequester,
    zoomFocusRequester: FocusRequester,
    hdrFocusRequester: FocusRequester,
    sourcesFocusRequester: FocusRequester,
    episodesFocusRequester: FocusRequester,
    audioSubsFocusRequester: FocusRequester,
    nextEpFocusRequester: FocusRequester,
    actionRowListState: LazyListState,
    onFocusBottomActionRow: () -> Boolean,
    onActionFocused: (String) -> Unit,
    onBackClick: () -> Unit,
    onCycleHdrToSdrMode: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onOpenAudioSubs: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(220)),
        modifier = modifier
            .fillMaxSize()
            .focusProperties { canFocus = !hasModalOverlayOpen }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engine) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Move -> {
                                    engine.notifyUserInput()
                                    engine.resetAutoHideTimerIfNeeded()
                                }
                                PointerEventType.Scroll -> {
                                    engine.notifyUserInput()
                                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (delta < -0.1f) {
                                        engine.skipBy(10.0, showFlash = true)
                                    } else if (delta > 0.1f) {
                                        engine.skipBy(-10.0, showFlash = true)
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(engine) {
                    detectTapGestures(
                        onTap = {
                            engine.notifyUserInput()
                            engine.setControlsVisible(false)
                        },
                        onDoubleTap = { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val relX = offset.x / width
                            when {
                                relX < 0.35f -> engine.skipBy(-10.0, showFlash = true)
                                relX > 0.65f -> engine.skipBy(10.0, showFlash = true)
                                else -> engine.togglePlayPause()
                            }
                        }
                    )
                }
        ) {
            val isCompact = maxWidth < 800.dp || maxHeight < 500.dp
            val hPad = (maxWidth * 0.048f).coerceIn(24.dp, 64.dp)
            val vPad = (maxHeight * 0.048f).coerceIn(18.dp, 36.dp)
            val transportGap = (maxWidth * 0.085f).coerceIn(40.dp, 96.dp)
            val transportSize = if (isCompact) 52.dp else 64.dp
            val transportIconSize = if (isCompact) 36.dp else 46.dp
            val playHeroSize = if (isCompact) 72.dp else 88.dp
            val titleFontSize = if (isCompact) 20.sp else 24.sp
            val actionGap = if (isCompact) 14.dp else 20.dp
            val episodeMetaLine = remember(subtitle, isSeries, currentSeason, currentEpisode) {
                if (isSeries) {
                    val epName = subtitle?.substringAfter(" · ", missingDelimiterValue = "")?.trim().orEmpty()
                    if (epName.isNotEmpty()) {
                        "S$currentSeason:E$currentEpisode · $epName"
                    } else {
                        subtitle?.takeIf { it.isNotBlank() } ?: "S$currentSeason:E$currentEpisode"
                    }
                } else {
                    subtitle?.takeIf { it.isNotBlank() }
                }
            }

            // Smooth multi-stop cinema scrim keeping center video crystal clear
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.52f),
                                0.16f to Color.Black.copy(alpha = 0.10f),
                                0.48f to Color.Black.copy(alpha = 0.14f),
                                0.74f to Color.Black.copy(alpha = 0.64f),
                                1.0f to Color.Black.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            // Top Header Bar: back arrow only
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .padding(horizontal = hPad, vertical = vPad)
            ) {
                NetflixTransportIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    size = if (isCompact) 40.dp else 44.dp,
                    iconSize = if (isCompact) 22.dp else 26.dp,
                    onClick = onBackClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .focusRequester(backButtonFocusRequester)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                runCatching {
                                    playPauseFocusRequester.requestFocus()
                                    true
                                }.getOrDefault(false)
                            } else {
                                false
                            }
                        }
                )
            }

            // Center Transport Buttons: -10s | Play/Pause | +10s
            Row(
                horizontalArrangement = Arrangement.spacedBy(transportGap),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.Center)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.nativeKeyEvent.keyCode) {
                            AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                                runCatching {
                                    backButtonFocusRequester.requestFocus()
                                    true
                                }.getOrDefault(false)
                            }
                            AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                runCatching {
                                    seekBarFocusRequester.requestFocus()
                                    true
                                }.getOrDefault(false)
                            }
                            else -> false
                        }
                    }
            ) {
                NetflixTransportIconButton(
                    icon = Icons.Default.Replay10,
                    contentDescription = "Rewind 10 seconds",
                    size = transportSize,
                    iconSize = transportIconSize,
                    onClick = { engine.skipBy(-10.0, showFlash = true) }
                )

                PlayPauseHeroButton(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    buttonSize = playHeroSize,
                    focusRequester = playPauseFocusRequester,
                    onClick = { engine.togglePlayPause() }
                )

                NetflixTransportIconButton(
                    icon = Icons.Default.Forward10,
                    contentDescription = "Forward 10 seconds",
                    size = transportSize,
                    iconSize = transportIconSize,
                    onClick = { engine.skipBy(10.0, showFlash = true) }
                )
            }

            // Bottom-only layout: title & episode info (left above red bar) + scrubber + action row
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp),
                horizontalAlignment = Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = hPad, vertical = vPad)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(0.82f)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = titleFontSize,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!episodeMetaLine.isNullOrBlank()) {
                            Text(
                                text = episodeMetaLine,
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = if (isCompact) 13.sp else 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (playbackTechBadges.isNotEmpty()) {
                            PlayerTechBadgesRow(techBadges = playbackTechBadges)
                        }
                    }
                }

                PlayerSeekBarHost(
                    engine = engine,
                    isPlaying = isPlaying,
                    playbackSpeed = playbackSpeed,
                    isCompact = isCompact,
                    focusRequester = seekBarFocusRequester,
                    onMoveUp = {
                        runCatching {
                            playPauseFocusRequester.requestFocus()
                            true
                        }.getOrDefault(false)
                    },
                    onMoveDown = onFocusBottomActionRow,
                    onTogglePlayPause = { engine.togglePlayPause() },
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(
                    state = actionRowListState,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(actionGap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer()
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.nativeKeyEvent.keyCode) {
                                AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                                    runCatching {
                                        seekBarFocusRequester.requestFocus()
                                        true
                                    }.getOrDefault(false)
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> true
                                else -> false
                            }
                        }
                ) {
                    item(key = "action_speed") {
                        NetflixActionButton(
                            text = "Speed (${formatPlaybackSpeed(playbackSpeed)})",
                            icon = Icons.Default.Speed,
                            isHighlighted = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f,
                            isCompact = isCompact,
                            onClick = { engine.cyclePlaybackSpeed() },
                            onFocused = { onActionFocused("action_speed") },
                            modifier = Modifier.focusRequester(speedFocusRequester)
                        )
                    }

                    item(key = "action_zoom") {
                        NetflixActionButton(
                            text = if (isZoomedFill) "Zoom: Fill" else "Zoom: Fit",
                            icon = Icons.Default.AspectRatio,
                            isHighlighted = isZoomedFill,
                            isCompact = isCompact,
                            onClick = { engine.toggleZoomFill() },
                            onFocused = { onActionFocused("action_zoom") },
                            modifier = Modifier.focusRequester(zoomFocusRequester)
                        )
                    }

                    item(key = "action_hdr_sdr") {
                        NetflixActionButton(
                            text = effectiveHdrToSdrMode.playerButtonLabel,
                            icon = Icons.Default.Brightness6,
                            isHighlighted = effectiveHdrToSdrMode.isSdrConversionEnabled,
                            isCompact = isCompact,
                            onClick = onCycleHdrToSdrMode,
                            onFocused = { onActionFocused("action_hdr_sdr") },
                            modifier = Modifier.focusRequester(hdrFocusRequester)
                        )
                    }

                    if (canOpenSourcePicker) {
                        item(key = "action_sources") {
                            NetflixActionButton(
                                text = "Sources",
                                icon = Icons.Default.Layers,
                                isCompact = isCompact,
                                onClick = onOpenSources,
                                onFocused = { onActionFocused("action_sources") },
                                modifier = Modifier.focusRequester(sourcesFocusRequester)
                            )
                        }
                    }

                    if (canOpenEpisodePicker) {
                        item(key = "action_episodes") {
                            NetflixActionButton(
                                text = "Episodes",
                                icon = Icons.Default.VideoLibrary,
                                isCompact = isCompact,
                                onClick = onOpenEpisodes,
                                onFocused = { onActionFocused("action_episodes") },
                                modifier = Modifier.focusRequester(episodesFocusRequester)
                            )
                        }
                    }

                    item(key = "action_audio_subs") {
                        NetflixActionButton(
                            text = "Audio & Subtitles",
                            icon = Icons.Default.ClosedCaption,
                            isHighlighted = hasSelectedSubtitle,
                            isCompact = isCompact,
                            onClick = onOpenAudioSubs,
                            onFocused = { onActionFocused("action_audio_subs") },
                            modifier = Modifier.focusRequester(audioSubsFocusRequester)
                        )
                    }

                    if (hasNextEpisodeAction) {
                        item(key = "action_next_ep") {
                            NetflixActionButton(
                                text = "Next Episode",
                                icon = Icons.Default.SkipNext,
                                isCompact = isCompact,
                                onClick = { engine.triggerNextEpisodeNow() },
                                onFocused = { onActionFocused("action_next_ep") },
                                modifier = Modifier.focusRequester(nextEpFocusRequester)
                            )
                        }
                    }
                }
            }
        }
    }
}
