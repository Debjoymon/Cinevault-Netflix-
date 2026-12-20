package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.SetupAddonInfo
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.LibassRenderMode
import com.cinevault.tv.player.SOURCE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SourceExcludeTag
import com.cinevault.tv.player.SourceSortPriority
import com.cinevault.tv.player.SubtitleColorPreset
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.player.isLibassAvailable
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }
    BackHandler { onDismiss() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 760.dp)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(18.dp))
                .background(CineObsidian)
                .border(1.dp, CineBorder, RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Open source licences",
                    color = CineTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                CineTVButton(
                    text = "Close",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocus)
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
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CineCard)
                            .border(
                                width = if (focused) 1.5.dp else 1.dp,
                                color = if (focused) Color.White else CineBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .onFocusChanged { focused = it.isFocused }
                            .focusable()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = entry.name,
                            color = CineTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.licence,
                            color = CineAccentRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = entry.notice,
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}
