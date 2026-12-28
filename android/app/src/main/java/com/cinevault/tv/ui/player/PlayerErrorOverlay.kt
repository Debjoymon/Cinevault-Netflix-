package com.cinevault.tv.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioPlaybackError
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineError
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioPlaybackErrorOverlay(
    error: AudioPlaybackError,
    currentTimeSeconds: Double,
    currentDecoderMode: AudioDecoderMode,
    passthroughEnabled: Boolean,
    canDismiss: Boolean,
    onSwitchDecoderMode: (AudioDecoderMode) -> Unit,
    onDisablePassthrough: () -> Unit,
    onPickAnotherTrack: () -> Unit,
    onRetry: () -> Unit,
    onDismissOrClose: () -> Unit
) {
    val primaryFocus = remember { FocusRequester() }
    val alternateModes = remember(currentDecoderMode) {
        when (currentDecoderMode) {
            AudioDecoderMode.AUTO -> listOf(AudioDecoderMode.SOFTWARE_FIRST, AudioDecoderMode.DEVICE_ONLY)
            AudioDecoderMode.DEVICE_ONLY -> listOf(AudioDecoderMode.AUTO, AudioDecoderMode.SOFTWARE_FIRST)
            AudioDecoderMode.SOFTWARE_FIRST -> listOf(AudioDecoderMode.AUTO, AudioDecoderMode.DEVICE_ONLY)
        }
    }

    LaunchedEffect(error) {
        requestFocusWithRetry(focusRequester = primaryFocus, maxAttempts = 10)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .clip(CineShapes.Dialog)
                .background(CineObsidian)
                .border(1.dp, CineError.copy(alpha = 0.65f), CineShapes.Dialog)
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = CineError,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "Audio track failed to play",
                    color = CineTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = error.message,
                color = CineTextPrimary,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )

            error.failedTrackLabel?.let { trackLabel ->
                Text(
                    text = "Track: $trackLabel",
                    color = CineAccentRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = error.detail,
                color = CineTextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            Text(
                text = "Position kept at ${formatMediaTime(currentTimeSeconds)} · Decoder: ${currentDecoderMode.shortLabel} · Passthrough: ${if (passthroughEnabled) "On" else "Off"}",
                color = CineTextSecondary,
                fontSize = 12.sp
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                var assignedFocus = false

                if (error.isAudioTrackError && passthroughEnabled) {
                    assignedFocus = true
                    CineTVButton(
                        text = "Turn Off Passthrough (PCM)",
                        isPrimary = true,
                        onClick = onDisablePassthrough,
                        modifier = Modifier.focusRequester(primaryFocus)
                    )
                }

                alternateModes.forEach { mode ->
                    val isFirst = !assignedFocus
                    if (isFirst) assignedFocus = true
                    CineTVButton(
                        text = "Try ${mode.shortLabel}",
                        isPrimary = isFirst,
                        onClick = { onSwitchDecoderMode(mode) },
                        modifier = if (isFirst) Modifier.focusRequester(primaryFocus) else Modifier
                    )
                }

                CineTVButton(
                    text = "Pick Another Audio Track",
                    icon = Icons.Default.Audiotrack,
                    onClick = onPickAnotherTrack
                )

                if (!canDismiss) {
                    CineTVButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        onClick = onRetry
                    )
                }

                CineTVButton(
                    text = if (canDismiss) "Keep Watching" else "Close Player",
                    onClick = onDismissOrClose
                )
            }
        }
    }
}
