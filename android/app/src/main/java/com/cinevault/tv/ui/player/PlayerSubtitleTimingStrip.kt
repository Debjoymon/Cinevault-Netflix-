package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.SUBTITLE_OFFSET_STEP_MS
import com.cinevault.tv.player.formatSubtitleOffsetSeconds
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

private const val SUBTITLE_FINE_STEP_MS = 100L
private val TimingStripShape = RoundedCornerShape(14.dp)
private val TimingAdjusterShape = RoundedCornerShape(10.dp)

/**
 * Slim floating Frost-Glass strip anchored near the top of the screen so the viewer can
 * watch live dialogue and bottom subtitles completely unobstructed while tapping Left/Right
 * on the D-pad to shift subtitle timing earlier or later.
 */
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlayerSubtitleTimingStrip(
    offsetMs: Long,
    canAutoSync: Boolean,
    isAutoSyncing: Boolean,
    onAdjustOffsetMs: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onAutoSyncClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var stepMs by remember { mutableLongStateOf(SUBTITLE_OFFSET_STEP_MS) }
    var isAdjusterFocused by remember { mutableStateOf(false) }

    val adjusterFocus = remember { FocusRequester() }
    val stepChipFocus = remember { FocusRequester() }
    val autoSyncFocus = remember { FocusRequester() }
    val resetFocus = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        requestFocusWithRetry(focusRequester = adjusterFocus, maxAttempts = 10)
    }

    BackHandler(onBack = onDismiss)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .widthIn(min = 420.dp, max = 660.dp)
            .clip(TimingStripShape)
            .background(GlassDrawerBackground)
            .border(1.dp, GlassDrawerBorderBrush, TimingStripShape)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = GlassDrawerSpecularRim,
                    topLeft = Offset.Zero,
                    size = Size(size.width, 1.dp.toPx())
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Primary direct-D-pad adjuster row: Left = earlier, Right = later, OK = Done, Down = action chips
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(TimingAdjusterShape)
                .background(if (isAdjusterFocused) Color.White.copy(alpha = 0.14f) else GlassRowResting)
                .border(
                    width = if (isAdjusterFocused) 1.5.dp else 1.dp,
                    color = if (isAdjusterFocused) Color.White else GlassRowBorder,
                    shape = TimingAdjusterShape
                )
                .focusRequester(adjusterFocus)
                .focusProperties {
                    up = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                    down = stepChipFocus
                }
                .onFocusChanged { isAdjusterFocused = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                            onAdjustOffsetMs(-stepMs)
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onAdjustOffsetMs(stepMs)
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                onDismiss()
                            }
                            true
                        }
                        else -> false
                    }
                }
                .focusable()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = CineAccentRed,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Subtitle Timing",
                    color = CineTextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onAdjustOffsetMs(-stepMs) }
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Earlier",
                        tint = if (isAdjusterFocused) Color.White else CineTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Earlier",
                        color = if (isAdjusterFocused) Color.White.copy(alpha = 0.86f) else CineTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Text(
                    text = formatSubtitleOffsetSeconds(offsetMs),
                    color = if (offsetMs != 0L) CineAccentRed else Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 60.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onAdjustOffsetMs(stepMs) }
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Later",
                        color = if (isAdjusterFocused) Color.White.copy(alpha = 0.86f) else CineTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Later",
                        tint = if (isAdjusterFocused) Color.White else CineTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "◄ ► Adjust · OK Done",
                color = CineTextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1
            )
        }

        // Secondary quick controls row: Step toggle (0.5s / 0.1s), Auto-Sync, Reset, Done
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth()
        ) {
            GlassDrawerChip(
                text = if (stepMs == SUBTITLE_FINE_STEP_MS) "Step: 0.1s (Fine)" else "Step: 0.5s",
                isSelected = stepMs == SUBTITLE_FINE_STEP_MS,
                onClick = {
                    stepMs = if (stepMs == SUBTITLE_FINE_STEP_MS) {
                        SUBTITLE_OFFSET_STEP_MS
                    } else {
                        SUBTITLE_FINE_STEP_MS
                    }
                },
                modifier = Modifier
                    .focusRequester(stepChipFocus)
                    .focusProperties {
                        up = adjusterFocus
                        down = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = if (canAutoSync) autoSyncFocus else resetFocus
                    }
            )

            if (canAutoSync) {
                GlassDrawerChip(
                    text = if (isAutoSyncing) "Syncing…" else "Auto-Sync",
                    icon = Icons.Default.AutoFixHigh,
                    isSelected = isAutoSyncing,
                    onClick = { if (!isAutoSyncing) onAutoSyncClick() },
                    modifier = Modifier
                        .focusRequester(autoSyncFocus)
                        .focusProperties {
                            up = adjusterFocus
                            down = FocusRequester.Cancel
                            left = stepChipFocus
                            right = resetFocus
                        }
                )
            }

            GlassDrawerChip(
                text = "Reset",
                icon = Icons.Default.Refresh,
                isSelected = false,
                onClick = onResetOffset,
                modifier = Modifier
                    .focusRequester(resetFocus)
                    .focusProperties {
                        up = adjusterFocus
                        down = FocusRequester.Cancel
                        left = if (canAutoSync) autoSyncFocus else stepChipFocus
                        right = doneFocus
                    }
            )

            GlassDrawerButton(
                text = "Done",
                icon = Icons.Default.Check,
                isPrimary = true,
                onClick = onDismiss,
                modifier = Modifier
                    .focusRequester(doneFocus)
                    .focusProperties {
                        up = adjusterFocus
                        down = FocusRequester.Cancel
                        left = resetFocus
                        right = FocusRequester.Cancel
                    }
            )
        }
    }
}
