package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.SetupAddonInfo
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.player.isLibassAvailable
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    isRouteActive: Boolean = true,
    onSwitchProfile: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val layoutStore = app.layoutModeStore
    val audioStore = app.audioSettingsStore
    val videoStore = app.videoSettingsStore
    val sourceFilterStore = app.sourceFilterStore
    val subtitleStore = app.subtitleSettingsStore
    val speedMeterStore = app.speedMeterSettingsStore
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val activeProfileName = remember(context) {
        val ps = ProfileStore(context)
        ps.load().firstOrNull { it.id == ps.activeId }?.name ?: "User"
    }

    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    val autoplayPreviews by layoutStore.autoplayPreviews.collectAsState()
    val hdrToSdrMode by videoStore.hdrToSdrMode.collectAsState()
    val audioDecoderMode by audioStore.decoderMode.collectAsState()
    val passthroughEnabled by audioStore.passthroughEnabled.collectAsState()
    val sourceFilterConfig by sourceFilterStore.config.collectAsState()
    val libassEnabled by subtitleStore.libassEnabled.collectAsState()
    val libassRenderMode by subtitleStore.renderMode.collectAsState()
    val preferredSubLanguages by subtitleStore.preferredLanguages.collectAsState()
    val subtitlesOffByDefault by subtitleStore.subtitlesOffByDefault.collectAsState()
    val onlyShowPreferredSubtitles by subtitleStore.onlyShowPreferredLanguages.collectAsState()
    val subtitleStyleConfig by subtitleStore.styleConfig.collectAsState()
    val speedMeterEnabled by speedMeterStore.enabled.collectAsState()
    val speedMeterSize by speedMeterStore.size.collectAsState()
    val ffmpegAvailable = remember { isFfmpegExtensionAvailable() }
    val libassAvailable = remember { isLibassAvailable() }
    val savedApiKey by tmdb.userApiKey.collectAsState()
    val addons by store.addons.collectAsState()
    var showLicencesDialog by remember { mutableStateOf(false) }

    val keyInputState = remember { mutableStateOf(savedApiKey) }
    var keyInput by keyInputState
    val showKeyState = remember { mutableStateOf(false) }
    val statusMessageState = remember { mutableStateOf<String?>(null) }
    val isSuccessState = remember { mutableStateOf(false) }
    val isTestingState = remember { mutableStateOf(false) }

    val addonUrlInputState = remember { mutableStateOf("") }
    val isInstallingAddonState = remember { mutableStateOf(false) }
    val addonFeedbackState = remember { mutableStateOf<String?>(null) }
    val addonFeedbackOkState = remember { mutableStateOf(true) }

    val subAddonUrlInputState = remember { mutableStateOf("") }
    val isInstallingSubAddonState = remember { mutableStateOf(false) }
    val subAddonFeedbackState = remember { mutableStateOf<String?>(null) }
    val subAddonFeedbackOkState = remember { mutableStateOf(true) }

    val companionServer = remember {
        CompanionSetupServer(
            context = app,
            onSetTmdbKey = { key ->
                withContext(Dispatchers.Main.immediate) {
                    tmdb.setApiKey(key)
                }
            },
            onHasTmdbKey = { tmdb.userApiKey.value.isNotBlank() },
            onGetAddons = {
                store.addons.value.map {
                    SetupAddonInfo(
                        installKey = it.installKey,
                        name = it.manifest.name,
                        version = it.manifest.version
                    )
                }
            },
            onValidateAddon = { url ->
                val fetched = AddonService.fetchManifest(url)
                "Valid: ${fetched.manifest.name} (v${fetched.manifest.version})"
            },
            onInstallAddon = { url ->
                val fetched = AddonService.fetchManifest(url)
                withContext(Dispatchers.Main.immediate) {
                    store.installAddon(fetched.manifestUrl, fetched.baseUrl, fetched.manifest)
                }
                "Installed ${fetched.manifest.name} (v${fetched.manifest.version})"
            },
            onRemoveAddon = { installKey ->
                withContext(Dispatchers.Main.immediate) {
                    val exists = store.addons.value.any { it.installKey == installKey }
                    if (exists) store.removeAddon(installKey)
                    exists
                }
            }
        )
    }
    val companionState by companionServer.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, companionServer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                companionServer.refreshIfActive()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            companionServer.release()
        }
    }

    LaunchedEffect(savedApiKey) {
        if (savedApiKey.isNotEmpty()) {
            keyInput = savedApiKey
        }
    }

    var selectedCategoryName by rememberSaveable { mutableStateOf(SettingsCategory.APPEARANCE.name) }
    val selectedCategory = remember(selectedCategoryName) {
        SettingsCategory.entries.firstOrNull { it.name == selectedCategoryName } ?: SettingsCategory.APPEARANCE
    }
    val detailListState = rememberLazyListState()
    var lastScrolledCategoryName by rememberSaveable { mutableStateOf(selectedCategoryName) }
    val licencesRowFocus = remember { FocusRequester() }

    val activeCategory: SettingsCategory = selectedCategory
    val categorySubtitle: (SettingsCategory) -> String = { cat ->
        when (cat) {
            SettingsCategory.APPEARANCE ->
                if (autoplayPreviews) "Previews On" else "Previews Off"
            SettingsCategory.PLAYBACK -> {
                val subLangPart = when {
                    preferredSubLanguages.isNotEmpty() -> {
                        val langs = preferredSubLanguages.joinToString(", ") { SubtitleLanguageHelper.displayName(it) }
                        if (onlyShowPreferredSubtitles) "$langs (Only)" else langs
                    }
                    subtitlesOffByDefault -> "Subs Off"
                    else -> if (libassEnabled) "libass ${libassRenderMode.shortLabel}" else "Standard subs"
                }
                val videoPart = if (hdrToSdrMode.isSdrConversionEnabled) "${hdrToSdrMode.shortLabel} · " else ""
                "$videoPart${audioDecoderMode.shortLabel} · $subLangPart"
            }
            SettingsCategory.SOURCES -> {
                val ap = if (sourceFilterConfig.autoPlayFirstSource) "Auto-play ON" else "Picker"
                val preload = if (sourceFilterConfig.preloadSourcesOnDetail) "Preload ON" else "Preload OFF"
                val excl = sourceFilterConfig.excludedTags.size
                if (excl > 0) "$ap · $preload · $excl excluded" else "$ap · $preload"
            }
            SettingsCategory.ADDONS_API -> {
                val enabledCount = addons.count { it.enabled }
                val keyPart = if (savedApiKey.isNotBlank()) "Key set" else "No key"
                "$keyPart · $enabledCount addon${if (enabledCount == 1) "" else "s"}"
            }
            SettingsCategory.ABOUT -> "Media3 ExoPlayer & licences"
        }
    }

    val categoryRequesters = remember { SettingsCategory.entries.associateWith { FocusRequester() } }
    var isDetailFocused by remember { mutableStateOf(false) }

    LaunchedEffect(activeCategory) {
        if (lastScrolledCategoryName != activeCategory.name) {
            lastScrolledCategoryName = activeCategory.name
            detailListState.scrollToItem(0)
        }
    }

    BackHandler(enabled = isRouteActive && isDetailFocused && !showLicencesDialog) {
        runCatching { categoryRequesters.getValue(activeCategory).requestFocus() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val sidebarWidth = (maxWidth * 0.27f).coerceIn(200.dp, 340.dp)
        val sidePad = (maxWidth * 0.042f).coerceIn(24.dp, hPad)
        val paneGap = (maxWidth * 0.025f).coerceIn(16.dp, 36.dp)
        val qrSize = (maxWidth * 0.16f).coerceIn(124.dp, 210.dp)
        val vPad = viewport.verticalPadding
        Row(modifier = Modifier.fillMaxSize()) {
            // TV Left Category Sidebar
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .width(sidebarWidth)
                    .fillMaxHeight()
                    .background(Color(0xFF0A0A0A))
                    .focusRestorer()
                    .focusGroup()
                    .padding(start = sidePad, end = 16.dp, top = 20.dp, bottom = vPad)
            ) {
                Text(
                    text = "Settings",
                    color = CineTextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 14.dp)
                )
                SettingsCategory.entries.forEach { category ->
                    SettingsCategoryRow(
                        category = category,
                        subtitle = categorySubtitle(category),
                        isSelected = selectedCategory == category,
                        onClick = {
                            if (selectedCategory == category) {
                                focusManager.moveFocus(FocusDirection.Right)
                            } else {
                                selectedCategoryName = category.name
                            }
                        },
                        modifier = Modifier.focusRequester(categoryRequesters.getValue(category))
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(CineBorder.copy(alpha = 0.7f))
            )

            // Active Category Content Pane
            LazyColumn(
                state = detailListState,
                contentPadding = PaddingValues(
                    start = paneGap,
                    end = sidePad,
                    top = 22.dp,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRestorer()
                    .focusGroup()
                    .onFocusChanged { isDetailFocused = it.hasFocus }
            ) {
                item(key = "settings_pane_header") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = activeCategory.title,
                            color = CineTextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = activeCategory.description,
                            color = CineTextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(CineBorder.copy(alpha = 0.7f))
                        )
                    }
                }

        if (activeCategory == SettingsCategory.APPEARANCE) {
            if (onSwitchProfile != null) {
                item(key = "settings_switch_profile") {
                    SettingsRow(
                        title = "Switch Profile",
                        description = "Open the profile picker to switch viewers or manage profiles. Watch history and lists are kept separate per profile.",
                        value = activeProfileName,
                        icon = Icons.Default.Person,
                        onClick = onSwitchProfile
                    )
                }
            }
            settingsGeneralSection(
                layoutStore = layoutStore,
                autoplayPreviews = autoplayPreviews
            )
        }

        if (activeCategory == SettingsCategory.PLAYBACK) {
            settingsPlaybackSection(
                audioStore = audioStore,
                videoStore = videoStore,
                subtitleStore = subtitleStore,
                speedMeterStore = speedMeterStore,
                hdrToSdrMode = hdrToSdrMode,
                audioDecoderMode = audioDecoderMode,
                passthroughEnabled = passthroughEnabled,
                libassEnabled = libassEnabled,
                libassRenderMode = libassRenderMode,
                preferredSubLanguages = preferredSubLanguages,
                subtitlesOffByDefault = subtitlesOffByDefault,
                onlyShowPreferredSubtitles = onlyShowPreferredSubtitles,
                subtitleStyleConfig = subtitleStyleConfig,
                speedMeterEnabled = speedMeterEnabled,
                speedMeterSize = speedMeterSize,
                ffmpegAvailable = ffmpegAvailable,
                libassAvailable = libassAvailable
            )
        }

        if (activeCategory == SettingsCategory.SOURCES) {
            settingsSourcesSection(
                sourceFilterStore = sourceFilterStore,
                sourceFilterConfig = sourceFilterConfig
            )
        }

        if (activeCategory == SettingsCategory.ADDONS_API) {
            settingsAddonsSection(
                tmdb = tmdb,
                store = store,
                scope = scope,
                focusManager = focusManager,
                clipboard = clipboard,
                savedApiKey = savedApiKey,
                addons = addons,
                keyInputState = keyInputState,
                showKeyState = showKeyState,
                statusMessageState = statusMessageState,
                isSuccessState = isSuccessState,
                isTestingState = isTestingState,
                addonUrlInputState = addonUrlInputState,
                isInstallingAddonState = isInstallingAddonState,
                addonFeedbackState = addonFeedbackState,
                addonFeedbackOkState = addonFeedbackOkState,
                subAddonUrlInputState = subAddonUrlInputState,
                isInstallingSubAddonState = isInstallingSubAddonState,
                subAddonFeedbackState = subAddonFeedbackState,
                subAddonFeedbackOkState = subAddonFeedbackOkState,
                companionServer = companionServer,
                companionState = companionState,
                qrSize = qrSize
            )
        }

        if (activeCategory == SettingsCategory.ABOUT) {
            settingsAboutSection(
                licencesFocusRequester = licencesRowFocus,
                onShowLicences = { showLicencesDialog = true }
            )
        }
            }
        }

        if (showLicencesDialog) {
            OpenSourceLicencesDialog(
                onDismiss = {
                    showLicencesDialog = false
                    scope.launch {
                        withFrameNanos { }
                        runCatching { licencesRowFocus.requestFocus() }
                    }
                }
            )
        }
    }
}
