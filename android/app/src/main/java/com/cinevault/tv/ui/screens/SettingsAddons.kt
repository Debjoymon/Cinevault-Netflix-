package com.cinevault.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.data.LibraryStore
import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.CompanionServerState
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.TMDBService
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.components.tvTextFieldFocusEscape
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun LazyListScope.settingsAddonsSection(
    tmdb: TMDBService,
    store: LibraryStore,
    scope: CoroutineScope,
    focusManager: FocusManager,
    clipboard: ClipboardManager,
    savedApiKey: String,
    addons: List<InstalledAddon>,
    keyInputState: MutableState<String>,
    showKeyState: MutableState<Boolean>,
    statusMessageState: MutableState<String?>,
    isSuccessState: MutableState<Boolean>,
    isTestingState: MutableState<Boolean>,
    addonUrlInputState: MutableState<String>,
    isInstallingAddonState: MutableState<Boolean>,
    addonFeedbackState: MutableState<String?>,
    addonFeedbackOkState: MutableState<Boolean>,
    subAddonUrlInputState: MutableState<String>,
    isInstallingSubAddonState: MutableState<Boolean>,
    subAddonFeedbackState: MutableState<String?>,
    subAddonFeedbackOkState: MutableState<Boolean>,
    companionServer: CompanionSetupServer,
    companionState: CompanionServerState,
    qrSize: Dp,
    firstItemFocusRequester: FocusRequester? = null,
    onMoveLeftToSidebar: () -> Boolean = { false }
) {
    var keyInput by keyInputState
    var showKey by showKeyState
    var statusMessage by statusMessageState
    var isSuccess by isSuccessState
    var isTesting by isTestingState
    var addonUrlInput by addonUrlInputState
    var isInstallingAddon by isInstallingAddonState
    var addonFeedback by addonFeedbackState
    var addonFeedbackOk by addonFeedbackOkState
    var subAddonUrlInput by subAddonUrlInputState
    var isInstallingSubAddon by isInstallingSubAddonState
    var subAddonFeedback by subAddonFeedbackState
    var subAddonFeedbackOk by subAddonFeedbackOkState

    val streamAddonsList = addons.filter { it.supportsStreams || !it.supportsSubtitles }
    val subtitleAddonsList = addons.filter { it.supportsSubtitles }

    item(key = "addons_tmdb_header") {
        SettingsGroupHeader(
            title = "TMDB API Key",
            subtitle = "Saved directly in your device's local storage to query TMDB natively via OkHttp. Get a free key at themoviedb.org/settings/api."
        )
    }

    item(key = "addons_tmdb_card") {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CineCard)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(20.dp))
                    Text("TMDB API Key (Native OkHttp)", color = CineTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                SettingsStatusChip(
                    label = if (savedApiKey.isNotBlank()) "Configured" else "Not set",
                    tone = if (savedApiKey.isNotBlank()) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                var keyFieldFocused by remember { mutableStateOf(false) }
                val fieldShape = RoundedCornerShape(12.dp)
                val keyboardController = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    placeholder = { Text("Paste TMDB API Key / Bearer Token", color = CineTextSecondary) },
                    singleLine = true,
                    shape = fieldShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.moveFocus(FocusDirection.Right)
                        }
                    ),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CineSurface,
                        unfocusedContainerColor = CineSurface,
                        focusedTextColor = CineTextPrimary,
                        unfocusedTextColor = CineTextPrimary,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = CineBorder,
                        cursorColor = CineAccentRed
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                        .tvTextFieldFocusEscape(
                            onHorizontalEscape = { dir ->
                                when (dir) {
                                    FocusDirection.Left -> onMoveLeftToSidebar()
                                    FocusDirection.Right -> focusManager.moveFocus(FocusDirection.Right)
                                    else -> false
                                }
                            }
                        )
                        .tvFocusHighlight(
                            isFocused = keyFieldFocused,
                            shape = fieldShape,
                            glowColor = Color.White,
                            focusedScale = 1.015f,
                            focusedElevation = 14.dp,
                            restingElevation = 0.dp,
                            cornerRadius = 12.dp,
                            pulseGlow = false
                        )
                        .onFocusChanged { keyFieldFocused = it.isFocused }
                )

                CineTVIconButton(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "Paste TMDB key from clipboard",
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            keyInput = pasted
                            isSuccess = true
                            statusMessage = "Pasted key from clipboard."
                        } else {
                            isSuccess = false
                            statusMessage = "Clipboard is empty."
                        }
                    }
                )

                CineTVIconButton(
                    icon = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showKey) "Hide key" else "Show key",
                    onClick = { showKey = !showKey }
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CineTVButton(
                    text = "Save Key",
                    isPrimary = true,
                    onClick = {
                        tmdb.setApiKey(keyInput)
                        isSuccess = true
                        statusMessage = "Key saved to device local storage."
                    }
                )

                CineTVButton(
                    text = if (isTesting) "Testing..." else "Test",
                    enabled = !isTesting,
                    onClick = {
                        val candidate = keyInput.trim()
                        if (candidate.isEmpty()) {
                            isSuccess = false
                            statusMessage = "Please enter a key first."
                        } else {
                            isTesting = true
                            statusMessage = null
                            scope.launch {
                                val (ok, msg) = tmdb.testKey(candidate)
                                isTesting = false
                                isSuccess = ok
                                statusMessage = msg
                                if (ok) tmdb.setApiKey(candidate)
                            }
                        }
                    }
                )

                if (savedApiKey.isNotEmpty()) {
                    CineTVButton(
                        text = "Clear",
                        onClick = {
                            tmdb.setApiKey("")
                            keyInput = ""
                            isSuccess = false
                            statusMessage = "Cleared API key."
                        }
                    )
                }

                if (isTesting) {
                    CircularProgressIndicator(color = CineAccentRed, modifier = Modifier.size(22.dp))
                }
            }

            statusMessage?.let { msg ->
                AddonFeedbackBanner(message = msg, isOk = isSuccess)
            }
        }
    }

    item(key = "addons_stream_header") {
        SettingsGroupHeader(
            title = "Stremio Stream Addons",
            subtitle = "Install Stremio addon manifest URLs natively in Kotlin to stream MKV, MP4, DASH, and HLS directly inside Media3 ExoPlayer."
        )
    }

    item(key = "addons_stream_install") {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CineCard)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Extension, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(20.dp))
                    Text("Install stream manifest", color = CineTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                val enabledCount = streamAddonsList.count { it.enabled }
                SettingsStatusChip(
                    label = if (streamAddonsList.isEmpty()) "None installed" else "$enabledCount/${streamAddonsList.size} enabled",
                    tone = if (enabledCount > 0) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                var addonFieldFocused by remember { mutableStateOf(false) }
                val addonFieldShape = RoundedCornerShape(12.dp)
                val keyboardController = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = addonUrlInput,
                    onValueChange = { addonUrlInput = it },
                    placeholder = { Text("https://addon.example.com/manifest.json", color = CineTextSecondary) },
                    singleLine = true,
                    shape = addonFieldShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.moveFocus(FocusDirection.Right)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CineSurface,
                        unfocusedContainerColor = CineSurface,
                        focusedTextColor = CineTextPrimary,
                        unfocusedTextColor = CineTextPrimary,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = CineBorder,
                        cursorColor = CineAccentRed
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .tvTextFieldFocusEscape(
                            onHorizontalEscape = { dir ->
                                when (dir) {
                                    FocusDirection.Left -> onMoveLeftToSidebar()
                                    FocusDirection.Right -> focusManager.moveFocus(FocusDirection.Right)
                                    else -> false
                                }
                            }
                        )
                        .tvFocusHighlight(
                            isFocused = addonFieldFocused,
                            shape = addonFieldShape,
                            glowColor = Color.White,
                            focusedScale = 1.015f,
                            focusedElevation = 14.dp,
                            restingElevation = 0.dp,
                            cornerRadius = 12.dp,
                            pulseGlow = false
                        )
                        .onFocusChanged { addonFieldFocused = it.isFocused }
                )

                CineTVIconButton(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "Paste addon URL from clipboard",
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            addonUrlInput = pasted
                            addonFeedbackOk = true
                            addonFeedback = "Pasted manifest URL from clipboard."
                        } else {
                            addonFeedbackOk = false
                            addonFeedback = "Clipboard is empty."
                        }
                    }
                )

                CineTVButton(
                    text = if (isInstallingAddon) "Installing..." else "Install",
                    isPrimary = true,
                    enabled = !isInstallingAddon && addonUrlInput.trim().isNotEmpty(),
                    onClick = {
                        isInstallingAddon = true
                        addonFeedback = null
                        scope.launch {
                            try {
                                val fetched = AddonService.fetchManifest(addonUrlInput)
                                store.installAddon(fetched.manifestUrl, fetched.baseUrl, fetched.manifest)
                                addonFeedbackOk = true
                                addonFeedback = "Installed ${fetched.manifest.name} (v${fetched.manifest.version})."
                                addonUrlInput = ""
                            } catch (e: Exception) {
                                addonFeedbackOk = false
                                addonFeedback = e.localizedMessage ?: "Failed to install addon."
                            }
                            isInstallingAddon = false
                        }
                    }
                )
            }

            addonFeedback?.let { msg ->
                AddonFeedbackBanner(message = msg, isOk = addonFeedbackOk)
            }
        }
    }

    items(
        items = streamAddonsList,
        key = { "stream_addon_${it.installKey}" }
    ) { addon ->
        InstalledAddonItemRow(
            name = addon.manifest.name,
            subtitle = "v${addon.manifest.version} · ${addon.manifest.resources.joinToString(", ")}",
            enabled = addon.enabled,
            removeDescription = "Remove addon",
            onToggle = { store.toggleAddon(addon.installKey) },
            onRemove = { store.removeAddon(addon.installKey) }
        )
    }

    item(key = "addons_sub_header") {
        SettingsGroupHeader(
            title = "External Subtitle Addons (Stremio)",
            subtitle = "Add subtitle Stremio addon manifest URLs (such as SubSource, OpenSubtitles, or SubDL). Matching subtitles appear in the player's Audio & Subtitles menu and follow your preferred subtitle language."
        )
    }

    item(key = "addons_sub_install") {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CineCard)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(20.dp))
                    Text("Install subtitle manifest", color = CineTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                val activeCount = subtitleAddonsList.count { it.enabled }
                SettingsStatusChip(
                    label = if (subtitleAddonsList.isEmpty()) "None installed" else "$activeCount/${subtitleAddonsList.size} enabled",
                    tone = if (activeCount > 0) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                var subAddonFieldFocused by remember { mutableStateOf(false) }
                val subAddonFieldShape = RoundedCornerShape(12.dp)
                val keyboardController = LocalSoftwareKeyboardController.current
                OutlinedTextField(
                    value = subAddonUrlInput,
                    onValueChange = { subAddonUrlInput = it },
                    placeholder = { Text("https://subsource.strem.top/.../manifest.json", color = CineTextSecondary) },
                    singleLine = true,
                    shape = subAddonFieldShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.moveFocus(FocusDirection.Right)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CineSurface,
                        unfocusedContainerColor = CineSurface,
                        focusedTextColor = CineTextPrimary,
                        unfocusedTextColor = CineTextPrimary,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = CineBorder,
                        cursorColor = CineAccentRed
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .tvTextFieldFocusEscape(
                            onHorizontalEscape = { dir ->
                                when (dir) {
                                    FocusDirection.Left -> onMoveLeftToSidebar()
                                    FocusDirection.Right -> focusManager.moveFocus(FocusDirection.Right)
                                    else -> false
                                }
                            }
                        )
                        .tvFocusHighlight(
                            isFocused = subAddonFieldFocused,
                            shape = subAddonFieldShape,
                            glowColor = Color.White,
                            focusedScale = 1.015f,
                            focusedElevation = 14.dp,
                            restingElevation = 0.dp,
                            cornerRadius = 12.dp,
                            pulseGlow = false
                        )
                        .onFocusChanged { subAddonFieldFocused = it.isFocused }
                )

                CineTVIconButton(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "Paste subtitle addon URL from clipboard",
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            subAddonUrlInput = pasted
                            subAddonFeedbackOk = true
                            subAddonFeedback = "Pasted subtitle addon manifest URL from clipboard."
                        } else {
                            subAddonFeedbackOk = false
                            subAddonFeedback = "Clipboard is empty."
                        }
                    }
                )

                CineTVButton(
                    text = if (isInstallingSubAddon) "Installing..." else "Install",
                    isPrimary = true,
                    enabled = !isInstallingSubAddon && subAddonUrlInput.trim().isNotEmpty(),
                    onClick = {
                        isInstallingSubAddon = true
                        subAddonFeedback = null
                        scope.launch {
                            try {
                                val fetched = AddonService.fetchManifest(subAddonUrlInput)
                                store.installAddon(fetched.manifestUrl, fetched.baseUrl, fetched.manifest)
                                val hasSubs = fetched.manifest.resources.any { it.equals("subtitles", ignoreCase = true) }
                                subAddonFeedbackOk = hasSubs
                                subAddonFeedback = if (hasSubs) {
                                    "Installed ${fetched.manifest.name} (v${fetched.manifest.version}) · Subtitles ready."
                                } else {
                                    "Installed ${fetched.manifest.name}, but its manifest does not list a 'subtitles' resource."
                                }
                                subAddonUrlInput = ""
                            } catch (e: Exception) {
                                subAddonFeedbackOk = false
                                subAddonFeedback = e.localizedMessage ?: "Failed to install subtitle addon."
                            }
                            isInstallingSubAddon = false
                        }
                    }
                )
            }

            subAddonFeedback?.let { msg ->
                AddonFeedbackBanner(message = msg, isOk = subAddonFeedbackOk)
            }
        }
    }

    if (subtitleAddonsList.isEmpty()) {
        item(key = "addons_sub_empty") {
            SettingsRow(
                title = "No subtitle addons installed",
                description = "Paste a manifest.json URL above or use Companion QR Setup below.",
                onClick = null
            )
        }
    } else {
        items(
            items = subtitleAddonsList,
            key = { "sub_addon_${it.installKey}" }
        ) { addon ->
            val typesText = addon.manifest.types.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "movie, series"
            InstalledAddonItemRow(
                name = addon.manifest.name,
                subtitle = "v${addon.manifest.version} · Subtitles · $typesText",
                enabled = addon.enabled,
                removeDescription = "Remove subtitle addon",
                onToggle = { store.toggleAddon(addon.installKey) },
                onRemove = { store.removeAddon(addon.installKey) }
            )
        }
    }

    item(key = "addons_companion_header") {
        SettingsGroupHeader(
            title = "Companion QR & Advanced Setup",
            subtitle = "Avoid typing long TMDB tokens or Stremio URLs with a TV remote. Start a local Wi-Fi link, scan the QR code or open the URL in a browser, and paste them directly."
        )
    }

    item(key = "addons_companion_card") {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CineCard)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            val statusText = when {
                companionState.isStarting -> "Starting server..."
                companionState.isRunning -> "Server running"
                companionState.errorMessage != null -> companionState.errorMessage!!
                else -> "Server stopped"
            }
            val statusTone = when {
                companionState.isRunning -> SettingsStatusTone.ACTIVE
                companionState.isStarting -> SettingsStatusTone.WARNING
                companionState.errorMessage != null -> SettingsStatusTone.ERROR
                else -> SettingsStatusTone.NEUTRAL
            }
            val statusLabel = when {
                companionState.isRunning -> "Running"
                companionState.isStarting -> "Starting"
                companionState.errorMessage != null -> "Error"
                else -> "Stopped"
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(20.dp))
                    Text("Phone / Browser Companion Setup", color = CineTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                SettingsStatusChip(label = statusLabel, tone = statusTone)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CineTVButton(
                    text = if (companionState.isRunning || companionState.isStarting) "Stop Setup Link" else "Start Setup Link",
                    icon = Icons.Default.QrCode2,
                    isPrimary = !companionState.isRunning && !companionState.isStarting,
                    onClick = {
                        if (companionState.isRunning || companionState.isStarting) {
                            companionServer.stop()
                        } else {
                            companionServer.start()
                        }
                    }
                )
                if (companionState.isRunning || companionState.errorMessage != null) {
                    CineTVButton(
                        text = "Restart Server",
                        icon = Icons.Default.Refresh,
                        enabled = !companionState.isStarting,
                        onClick = { companionServer.restart() }
                    )
                }
            }

            val statusDotColor = when {
                companionState.isRunning -> Color(0xFF4CAF50)
                companionState.isStarting -> CineAccentRed
                companionState.errorMessage != null -> Color(0xFFCF6679)
                else -> Color(0xFF757575)
            }
            val statusBgColor = when {
                companionState.isRunning -> Color(0xFF1B3822)
                companionState.errorMessage != null -> Color(0xFF33181E)
                else -> CineSurface
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusBgColor)
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusText,
                        color = if (companionState.errorMessage != null) Color(0xFFF28B9C) else if (companionState.isRunning) Color(0xFF81C784) else CineTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Test connection: Phone and TV must be on the same Wi-Fi. You can also enter keys and addon URLs directly above with your remote or clipboard paste.",
                    color = CineTextSecondary,
                    fontSize = 12.sp
                )
            }

            companionState.url?.let { setupUrl ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CineSurface)
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        QrCodeView(content = setupUrl, modifier = Modifier.size(qrSize))
                        CompanionConnectionDetails(
                            setupUrl = setupUrl,
                            fallbackUrls = companionState.fallbackUrls,
                            pin = companionState.pin,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            companionState.lastEventMessage?.let { evt ->
                Text(evt, color = Color(0xFF4CAF50), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AddonFeedbackBanner(
    message: String,
    isOk: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 32.dp)
    ) {
        Icon(
            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (isOk) Color(0xFF4CAF50) else Color(0xFFCF6679),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            color = if (isOk) Color(0xFF4CAF50) else Color(0xFFCF6679),
            fontSize = 13.sp,
            modifier = Modifier
                .weight(1f)
                .wrapContentHeight()
        )
    }
}

@Composable
private fun InstalledAddonItemRow(
    name: String,
    subtitle: String,
    enabled: Boolean,
    removeDescription: String,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CineCard)
            .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
            .defaultMinSize(minHeight = 68.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f)
                .wrapContentHeight()
        ) {
            Text(
                text = name,
                color = CineTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = CineTextSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        SettingsStatusChip(
            label = if (enabled) "Enabled" else "Paused",
            tone = if (enabled) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
        )

        var switchFocused by remember { mutableStateOf(false) }
        Switch(
            checked = enabled,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CineAccentRed,
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = CineSurface,
                uncheckedBorderColor = CineBorder
            ),
            modifier = Modifier
                .tvFocusHighlight(
                    isFocused = switchFocused,
                    shape = RoundedCornerShape(50),
                    glowColor = Color.White,
                    focusedScale = 1.05f,
                    focusedElevation = 12.dp,
                    restingElevation = 0.dp,
                    isPill = true,
                    pulseGlow = false
                )
                .border(
                    width = if (switchFocused) 2.dp else 0.dp,
                    color = if (switchFocused) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(50)
                )
                .onFocusChanged { switchFocused = it.isFocused }
        )

        CineTVIconButton(
            icon = Icons.Default.Delete,
            contentDescription = removeDescription,
            onClick = onRemove
        )
    }
}

