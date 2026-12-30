package com.cinevault.tv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.BuildConfig
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.network.AppUpdateChecker
import com.cinevault.tv.network.AppUpdateDownloadState
import com.cinevault.tv.network.AppUpdateInfo
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineTextMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.CineWarningStrong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    showSkipVersion: Boolean,
    onSkipVersion: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloadState by remember(updateInfo.tagName) {
        mutableStateOf<AppUpdateDownloadState>(AppUpdateDownloadState.Idle)
    }
    var permissionHint by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val primaryButtonFocus = remember { FocusRequester() }
    val laterButtonFocus = remember { FocusRequester() }
    val skipButtonFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { primaryButtonFocus.requestFocus() }
    }

    DisposableEffect(Unit) {
        onDispose {
            downloadJob?.cancel()
        }
    }

    fun cancelAndDismiss() {
        downloadJob?.cancel()
        onDismiss()
    }

    fun triggerInstall(apkFile: java.io.File) {
        val launched = runCatching {
            AppUpdateChecker.installApk(context, apkFile)
        }.getOrElse { err ->
            permissionHint = err.localizedMessage ?: "Could not open Android package installer."
            return
        }
        permissionHint = if (launched) {
            null
        } else {
            "Enable \"Install unknown apps\" for CineVault TV, then return and press Install Now."
        }
    }

    fun startDownload() {
        if (downloadJob?.isActive == true) return
        permissionHint = null
        downloadState = AppUpdateDownloadState.Downloading(
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = updateInfo.apkSizeBytes
        )
        downloadJob = scope.launch {
            try {
                val apkFile = AppUpdateChecker.downloadApk(
                    client = CineVaultApplication.instance.baseOkHttpClient,
                    info = updateInfo,
                    cacheDir = context.cacheDir,
                    onProgress = { pct, downloaded, total ->
                        downloadState = AppUpdateDownloadState.Downloading(pct, downloaded, total)
                    }
                )
                downloadState = AppUpdateDownloadState.ReadyToInstall(apkFile)
                triggerInstall(apkFile)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                downloadState = AppUpdateDownloadState.Error(
                    t.localizedMessage ?: "Failed to download update APK."
                )
            }
        }
    }

    BackHandler { cancelAndDismiss() }

    val glassSurface = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xEE181B24),
                Color(0xF5101218)
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .pointerInput(Unit) { detectTapGestures { cancelAndDismiss() } }
            .padding(horizontal = 36.dp, vertical = 24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(min = 440.dp, max = 580.dp)
                .focusGroup()
                .clip(CineShapes.Dialog)
                .background(glassSurface)
                .border(1.dp, Color.White.copy(alpha = 0.16f), CineShapes.Dialog)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CineShapes.Control)
                        .background(CineAccentRed.copy(alpha = 0.18f))
                        .border(1.dp, CineAccentRed.copy(alpha = 0.45f), CineShapes.Control)
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = CineAccentRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Update Available",
                        color = CineTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeLabel = AppUpdateChecker.formatSizeMb(updateInfo.apkSizeBytes)
                    val meta = buildString {
                        append("v${BuildConfig.VERSION_NAME} → v${updateInfo.versionName}")
                        if (sizeLabel.isNotEmpty()) append(" · $sizeLabel")
                    }
                    Text(
                        text = meta,
                        color = CineTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(CineBorder)
            )

            val notesText = updateInfo.releaseNotes.ifBlank {
                "A newer version of CineVault TV (${updateInfo.tagName}) is ready to install."
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = notesText,
                    color = CineTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            when (val state = downloadState) {
                is AppUpdateDownloadState.Downloading -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val progressFraction = (state.progressPercent / 100f).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = CineAccentRed,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CineShapes.Badge)
                        )
                        val downloadedLabel = AppUpdateChecker.formatSizeMb(state.downloadedBytes)
                        val totalLabel = AppUpdateChecker.formatSizeMb(state.totalBytes)
                        val progressText = if (totalLabel.isNotEmpty()) {
                            "Downloading APK… ${state.progressPercent}% ($downloadedLabel / $totalLabel)"
                        } else {
                            "Downloading APK… ${state.progressPercent}%"
                        }
                        Text(
                            text = progressText,
                            color = CineTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                is AppUpdateDownloadState.ReadyToInstall -> {
                    Text(
                        text = "APK downloaded. Ready to install.",
                        color = Color(0xFF66E39A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                is AppUpdateDownloadState.Error -> {
                    Text(
                        text = state.message,
                        color = CineWarningStrong,
                        fontSize = 12.sp
                    )
                }
                AppUpdateDownloadState.Idle -> Unit
            }

            if (!permissionHint.isNullOrBlank()) {
                Text(
                    text = permissionHint!!,
                    color = CineWarningStrong,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            val isDownloading = downloadState is AppUpdateDownloadState.Downloading
            val readyFile = (downloadState as? AppUpdateDownloadState.ReadyToInstall)?.apkFile
            val isError = downloadState is AppUpdateDownloadState.Error

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CineTVButton(
                    text = when {
                        isDownloading -> "Downloading…"
                        readyFile != null -> "Install Now"
                        isError -> "Retry"
                        else -> "Update Now"
                    },
                    icon = when {
                        readyFile != null -> Icons.Default.InstallMobile
                        isError -> Icons.Default.Refresh
                        else -> Icons.Default.Download
                    },
                    isPrimary = true,
                    enabled = !isDownloading,
                    onClick = {
                        if (readyFile != null) {
                            triggerInstall(readyFile)
                        } else {
                            startDownload()
                        }
                    },
                    modifier = Modifier
                        .focusRequester(primaryButtonFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = laterButtonFocus
                        }
                )

                CineTVButton(
                    text = if (isDownloading) "Cancel" else "Later",
                    isPrimary = false,
                    onClick = { cancelAndDismiss() },
                    modifier = Modifier
                        .focusRequester(laterButtonFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = primaryButtonFocus
                            right = if (showSkipVersion && onSkipVersion != null) skipButtonFocus else FocusRequester.Cancel
                        }
                )

                if (showSkipVersion && onSkipVersion != null) {
                    CineTVButton(
                        text = "Skip Version",
                        isPrimary = false,
                        onClick = {
                            downloadJob?.cancel()
                            onSkipVersion()
                            onDismiss()
                        },
                        modifier = Modifier
                            .focusRequester(skipButtonFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = laterButtonFocus
                                right = FocusRequester.Cancel
                            }
                    )
                }
            }

            Text(
                text = "You can disable automatic update checks anytime in Settings → About.",
                color = CineTextMuted,
                fontSize = 11.sp
            )
        }
    }
}
