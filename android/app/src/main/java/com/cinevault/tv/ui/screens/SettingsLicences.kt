package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

internal data class OpenSourceLicenceEntry(
    val name: String,
    val licence: String,
    val notice: String
)

internal val OPEN_SOURCE_LICENCES = listOf(
    OpenSourceLicenceEntry(
        name = "FFmpeg",
        licence = "GNU Lesser General Public License v2.1 (LGPLv2.1)",
        notice = "This software uses code of FFmpeg (https://ffmpeg.org) licensed under the LGPLv2.1 and its source can be downloaded at https://ffmpeg.org/download.html (branch release/6.0). " +
            "FFmpeg is compiled without GPL or nonfree components (--disable-gpl --disable-nonfree), enabling only the configured audio decoders (ac3 and eac3 by default, and optionally dca and truehd). " +
            "Under LGPLv2.1, FFmpeg is linked into the Media3 decoder_ffmpeg native library (libffmpegJNI.so) using the Apache-2.0 JNI wrapper; you may rebuild and relink against a modified compatible version of FFmpeg using the project's scripts/build-ffmpeg-decoder.sh and the AndroidX Media3 decoder_ffmpeg source."
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Media3 (ExoPlayer & decoder_ffmpeg)",
        licence = "Apache License 2.0",
        notice = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0)."
    ),
    OpenSourceLicenceEntry(
        name = "libass / libass-android (ass-media)",
        licence = "ISC License / Apache License 2.0",
        notice = "ASS/SSA subtitle rendering powered by libass (ISC License) via io.github.peerless2012:ass-media (Apache License 2.0)."
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Jetpack, Compose & Compose for TV",
        licence = "Apache License 2.0",
        notice = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0."
    ),
    OpenSourceLicenceEntry(
        name = "Kotlin, Kotlinx Coroutines & Kotlinx Serialization",
        licence = "Apache License 2.0",
        notice = "Copyright JetBrains s.r.o. and Kotlin Programming Language contributors. Licensed under the Apache License, Version 2.0."
    ),
    OpenSourceLicenceEntry(
        name = "OkHttp",
        licence = "Apache License 2.0",
        notice = "Copyright Square, Inc. Licensed under the Apache License, Version 2.0."
    ),
    OpenSourceLicenceEntry(
        name = "Coil",
        licence = "Apache License 2.0",
        notice = "Copyright Coil Contributors. Licensed under the Apache License, Version 2.0."
    ),
    OpenSourceLicenceEntry(
        name = "ZXing",
        licence = "Apache License 2.0",
        notice = "Copyright ZXing authors. Licensed under the Apache License, Version 2.0."
    ),
    OpenSourceLicenceEntry(
        name = "android-youtube-player",
        licence = "MIT License",
        notice = "Copyright Pierfrancesco Soffritti. Licensed under the MIT License."
    )
)

@Composable
internal fun OpenSourceLicencesDialog(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val closeFocus = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        requestFocusUntilFocused(
            focusRequester = closeFocus,
            isFocused = { closeFocused },
            maxAttempts = 16
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 760.dp)
                .fillMaxHeight(0.84f)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f).padding(end = 16.dp)
                ) {
                    Text(
                        text = "Open source licences",
                        color = CineTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Attribution and licence notices for bundled third-party components.",
                        color = CineTextSecondary,
                        fontSize = 12.5.sp
                    )
                }
                CineTVButton(
                    text = "Close",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier
                        .focusRequester(closeFocus)
                        .onFocusChanged { closeFocused = it.hasFocus }
                )
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(OPEN_SOURCE_LICENCES, key = { it.name }, contentType = { "licence_item" }) { entry ->
                    var focused by remember { mutableStateOf(false) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (focused) CineSurface else CineCard)
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = if (focused) Color.White else CineBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .onFocusChanged { focused = it.hasFocus }
                            .focusable()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = entry.name,
                                color = CineTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f).padding(end = 12.dp)
                            )
                            SettingsStatusChip(
                                label = entry.licence,
                                tone = SettingsStatusTone.NEUTRAL
                            )
                        }
                        Text(
                            text = entry.notice,
                            color = CineTextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

