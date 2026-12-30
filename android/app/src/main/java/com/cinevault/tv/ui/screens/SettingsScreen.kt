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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.BuildConfig
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.AppUpdateCheckResult
import com.cinevault.tv.network.AppUpdateChecker
import com.cinevault.tv.network.AppUpdateInfo
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.DnsProvider
import com.cinevault.tv.network.SetupAddonInfo
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.player.isLibassAvailable
import com.cinevault.tv.ui.components.AppUpdateDialog
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    isRouteActive: Boolean = true,
    focusContentTrigger: Int = 0,
    onMoveToTopNav: () -> Unit = {},
    onFocusRestored: () -> Unit = {},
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
    val playbackCacheStore = app.playbackCacheSettingsStore
    val appUpdateStore = app.appUpdateSettingsStore
    val dnsStore = app.dnsSettingsStore
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val activeProfileId by store.activeProfileId.collectAsState()
    val activeProfileName = remember(context, activeProfileId) {
        val ps = ProfileStore(context)
        ps.load().firstOrNull { it.id == activeProfileId }?.name ?: "User"
    }

    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    val autoplayPreviews by layoutStore.autoplayPreviews.collectAsState()
    val detailsTrailerEnabled by layoutStore.detailsTrailerEnabled.collectAsState()
    val hdrToSdrMode by videoStore.hdrToSdrMode.collectAsState()
    val audioDecoderMode by audioStore.decoderMode.collectAsState()
    val audioOutputMode by audioStore.outputMode.collectAsState()
    val sourceFilterConfig by sourceFilterStore.config.collectAsState()
    val libassEnabled by subtitleStore.libassEnabled.collectAsState()
    val libassRenderMode by subtitleStore.renderMode.collectAsState()
    val preferredSubLanguages by subtitleStore.preferredLanguages.collectAsState()
    val subtitlesOffByDefault by subtitleStore.subtitlesOffByDefault.collectAsState()
    val onlyShowPreferredSubtitles by subtitleStore.onlyShowPreferredLanguages.collectAsState()
    val autoSyncExternalSubtitles by subtitleStore.autoSyncExternalSubtitles.collectAsState()
    val subtitleStyleConfig by subtitleStore.styleConfig.collectAsState()
    val speedMeterEnabled by speedMeterStore.enabled.collectAsState()
    val speedMeterSize by speedMeterStore.size.collectAsState()
    val parallelConnections by playbackCacheStore.parallelConnections.collectAsState()
    val rebufferCushion by playbackCacheStore.rebufferCushion.collectAsState()
    val ffmpegAvailable = remember { isFfmpegExtensionAvailable() }
    val libassAvailable = remember { isLibassAvailable() }
    val savedApiKey by tmdb.userApiKey.collectAsState()
    val addons by store.addons.collectAsState()
    val platformPrefsStore = app.platformPreferencesStore
    val platformPrefsRevision by platformPrefsStore.settingsRevision.collectAsState()
    val platformPrefs = remember(activeProfileId, platformPrefsRevision) {
        platformPrefsStore.getPrefs(activeProfileId)
    }
    val platformsSummary = remember(platformPrefs) {
        val modePart = if (platformPrefs.isManualOrder) "Custom" else "Auto"
        val hiddenCount = platformPrefs.hiddenIds.size
        if (hiddenCount > 0) "$modePart · $hiddenCount hidden" else "$modePart · All shown"
    }
    var showPlatformsDialog by remember { mutableStateOf(false) }
    var showLicencesDialog by remember { mutableStateOf(false) }
    val dnsProvider by dnsStore.provider.collectAsState()
    val customDohUrl by dnsStore.customDohUrl.collectAsState()
    var showDnsDialog by remember { mutableStateOf(false) }
    var showCustomDnsDialog by remember { mutableStateOf(false) }
    var isTestingDns by remember { mutableStateOf(false) }
    var dnsTestStatusText by remember {
        mutableStateOf("Verify that the selected DNS resolves TMDB & add-ons.")
    }
    val dnsRowFocus = remember { FocusRequester() }
    var dnsRowFocused by remember { mutableStateOf(false) }
    val autoCheckUpdatesEnabled by appUpdateStore.autoCheckEnabled.collectAsState()
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var updateCheckStatusText by remember { mutableStateOf<String?>(null) }
    var manualUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    val updateCheckRowFocus = remember { FocusRequester() }
    var updateCheckRowFocused by remember { mutableStateOf(false) }
    val hasActiveSettingsDialog = showLicencesDialog ||
        showPlatformsDialog ||
        showDnsDialog ||
        showCustomDnsDialog ||
        manualUpdateInfo != null

    val statusMessageState = remember { mutableStateOf<String?>(null) }
    val isSuccessState = remember { mutableStateOf(false) }
    val isTestingState = remember { mutableStateOf(false) }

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

    var selectedCategoryName by rememberSaveable { mutableStateOf(SettingsCategory.APPEARANCE.name) }
    val selectedCategory = remember(selectedCategoryName) {
        SettingsCategory.entries.firstOrNull { it.name == selectedCategoryName } ?: SettingsCategory.APPEARANCE
    }
    val detailListState = rememberLazyListState()
    var lastScrolledCategoryName by rememberSaveable { mutableStateOf(selectedCategoryName) }
    val platformsRowFocus = remember { FocusRequester() }
    val licencesRowFocus = remember { FocusRequester() }

    val installedStreamAddons = remember(addons) {
        addons
            .filter { it.supportsStreams || !it.supportsSubtitles }
            .map { it.manifest.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val activeCategory: SettingsCategory = selectedCategory
    val categorySubtitle: (SettingsCategory) -> String = { cat ->
        when (cat) {
            SettingsCategory.APPEARANCE -> {
                val previewPart = if (autoplayPreviews) "Previews On" else "Previews Off"
                if (dnsProvider != DnsProvider.SYSTEM) "$previewPart · ${dnsProvider.shortLabel}" else previewPart
            }
            SettingsCategory.PLAYBACK -> {
                val subLangPart = when {
                    preferredSubLanguages.isNotEmpty() -> {
                        val firstLang = SubtitleLanguageHelper.displayName(preferredSubLanguages.first())
                        val langs = if (preferredSubLanguages.size > 1) {
                            "$firstLang +${preferredSubLanguages.size - 1}"
                        } else {
                            firstLang
                        }
                        if (onlyShowPreferredSubtitles) "$langs (Only)" else langs
                    }
                    subtitlesOffByDefault -> "Subs Off"
                    else -> if (libassEnabled) "libass" else "Standard subs"
                }
                val videoPart = if (hdrToSdrMode.isSdrConversionEnabled) "${hdrToSdrMode.shortLabel} · " else ""
                "$videoPart${audioDecoderMode.shortLabel} · $subLangPart"
            }
            SettingsCategory.SOURCES -> {
                val exclTotal = sourceFilterConfig.excludedTags.size + sourceFilterConfig.excludedSources.size
                if (exclTotal > 0) "$exclTotal hidden" else "Filter & sort"
            }
            SettingsCategory.ADDONS_API -> {
                val enabledCount = addons.count { it.enabled }
                val keyPart = if (savedApiKey.isNotBlank()) "Key set" else "No key"
                "$keyPart · $enabledCount addon${if (enabledCount == 1) "" else "s"}"
            }
            SettingsCategory.ABOUT -> "ExoPlayer & licences"
        }
    }

    val categoryRequesters = remember { SettingsCategory.entries.associateWith { FocusRequester() } }
    val detailFirstItemFocus = remember { FocusRequester() }
    var focusedSidebarCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var isSidebarFocused by remember { mutableStateOf(false) }
    var isDetailFocused by remember { mutableStateOf(false) }
    var platformsRowFocused by remember { mutableStateOf(false) }
    var licencesRowFocused by remember { mutableStateOf(false) }
    var focusTransitionJob by remember { mutableStateOf<Job?>(null) }

    fun focusSidebar(targetCategory: SettingsCategory = activeCategory) {
        focusTransitionJob?.cancel()
        val requester = categoryRequesters.getValue(targetCategory)
        val immediate = runCatching {
            requester.requestFocus()
            true
        }.getOrDefault(false)
        if (immediate && focusedSidebarCategory == targetCategory) return
        focusTransitionJob = scope.launch {
            requestFocusUntilFocused(
                focusRequester = requester,
                isFocused = { focusedSidebarCategory == targetCategory },
                maxAttempts = 16,
                delayMs = 20L,
                isStillValid = { isRouteActive && !hasActiveSettingsDialog }
            )
        }
    }

    fun focusRightPane(targetCategory: SettingsCategory, forceScrollTop: Boolean = false) {
        focusTransitionJob?.cancel()
        val categoryChanged = selectedCategoryName != targetCategory.name
        if (categoryChanged) {
            selectedCategoryName = targetCategory.name
        }
        lastScrolledCategoryName = targetCategory.name

        if (!categoryChanged && !forceScrollTop && detailListState.firstVisibleItemIndex == 0) {
            val immediate = runCatching {
                detailFirstItemFocus.requestFocus()
                true
            }.getOrDefault(false)
            if (immediate && isDetailFocused) return
        }

        focusTransitionJob = scope.launch {
            withFrameNanos { }
            if (forceScrollTop || categoryChanged || detailListState.firstVisibleItemIndex > 0) {
                detailListState.scrollToItem(0)
                withFrameNanos { }
            }
            val focused = requestFocusUntilFocused(
                focusRequester = detailFirstItemFocus,
                isFocused = { isDetailFocused },
                maxAttempts = 16,
                delayMs = 20L,
                isStillValid = { isRouteActive && selectedCategoryName == targetCategory.name }
            )
            if (!focused) {
                runCatching { focusManager.moveFocus(FocusDirection.Right) }
            }
        }
    }

    LaunchedEffect(isRouteActive, focusContentTrigger) {
        if (!isRouteActive || hasActiveSettingsDialog) return@LaunchedEffect
        if (focusContentTrigger > 0 || (!isDetailFocused && !isSidebarFocused)) {
            focusTransitionJob?.cancel()
            requestFocusUntilFocused(
                focusRequester = categoryRequesters.getValue(activeCategory),
                isFocused = { focusedSidebarCategory == activeCategory },
                maxAttempts = 16,
                isStillValid = { isRouteActive && !hasActiveSettingsDialog }
            )
        }
        onFocusRestored()
    }

    LaunchedEffect(activeCategory) {
        if (lastScrolledCategoryName != activeCategory.name) {
            lastScrolledCategoryName = activeCategory.name
            detailListState.scrollToItem(0)
        }
    }

    BackHandler(enabled = isRouteActive && isDetailFocused && !hasActiveSettingsDialog) {
        focusSidebar(activeCategory)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val sidebarWidth = (maxWidth * 0.22f).coerceIn(180.dp, 250.dp)
        val sidePad = (maxWidth * 0.035f).coerceIn(20.dp, hPad)
        val paneGap = (maxWidth * 0.022f).coerceIn(14.dp, 28.dp)
        val qrSize = (maxWidth * 0.16f).coerceIn(124.dp, 210.dp)
        val vPad = viewport.verticalPadding
        Row(modifier = Modifier.fillMaxSize()) {
            // TV Left Category Sidebar
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .width(sidebarWidth)
                    .fillMaxHeight()
                    .background(CineBackgroundDeep)
                    .onFocusChanged {
                        isSidebarFocused = it.hasFocus
                        if (!it.hasFocus) focusedSidebarCategory = null
                    }
                    .focusGroup()
                    .padding(start = sidePad, end = 12.dp, top = 16.dp, bottom = vPad)
            ) {
                Text(
                    text = "Settings",
                    color = CineTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
                )
                val categories = SettingsCategory.entries
                categories.forEachIndexed { index, category ->
                    SettingsCategoryRow(
                        category = category,
                        subtitle = categorySubtitle(category),
                        isSelected = selectedCategory == category,
                        onFocused = {
                            focusedSidebarCategory = category
                            if (selectedCategoryName != category.name) {
                                selectedCategoryName = category.name
                            }
                        },
                        onClick = {
                            selectedCategoryName = category.name
                            focusRightPane(category)
                        },
                        modifier = Modifier
                            .focusRequester(categoryRequesters.getValue(category))
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionRight -> {
                                        selectedCategoryName = category.name
                                        focusRightPane(category)
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        if (index == 0) {
                                            onMoveToTopNav()
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    else -> false
                                }
                            }
                            .focusProperties {
                                left = FocusRequester.Cancel
                                if (index > 0) {
                                    up = categoryRequesters.getValue(categories[index - 1])
                                }
                                down = if (index < categories.lastIndex) {
                                    categoryRequesters.getValue(categories[index + 1])
                                } else {
                                    FocusRequester.Cancel
                                }
                            }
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
                    top = 16.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { isDetailFocused = it.hasFocus }
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        if (event.key == Key.Escape) {
                            if (event.type == KeyEventType.KeyUp &&
                                !event.nativeKeyEvent.isCanceled &&
                                isDetailFocused &&
                                !hasActiveSettingsDialog
                            ) {
                                focusSidebar(activeCategory)
                                return@onPreviewKeyEvent true
                            }
                            return@onPreviewKeyEvent false
                        }
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (activeCategory != SettingsCategory.ADDONS_API) {
                                    focusSidebar(activeCategory)
                                    true
                                } else {
                                    false
                                }
                            }
                            Key.DirectionRight -> {
                                // Single-column panes have no items to the right; keep focus stable.
                                activeCategory != SettingsCategory.ADDONS_API
                            }
                            else -> false
                        }
                    }
            ) {
                item(key = "settings_pane_header") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = activeCategory.title,
                            color = CineTextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = activeCategory.description,
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(CineBorder)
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
                        onClick = onSwitchProfile,
                        modifier = Modifier
                            .focusRequester(detailFirstItemFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                left = categoryRequesters.getValue(SettingsCategory.APPEARANCE)
                                right = FocusRequester.Cancel
                            }
                    )
                }
            }
            settingsGeneralSection(
                layoutStore = layoutStore,
                autoplayPreviews = autoplayPreviews,
                platformsSummary = platformsSummary,
                platformsRowFocusRequester = platformsRowFocus,
                onPlatformsRowFocusChanged = { platformsRowFocused = it },
                onOpenPlatformsSettings = { showPlatformsDialog = true },
                activeDnsProvider = dnsProvider,
                customDohUrl = customDohUrl,
                dnsRowFocusRequester = dnsRowFocus,
                onDnsRowFocusChanged = { dnsRowFocused = it },
                onOpenDnsPicker = { showDnsDialog = true },
                dnsTestStatusText = dnsTestStatusText,
                isTestingDns = isTestingDns,
                onTestDns = {
                    if (!isTestingDns) {
                        isTestingDns = true
                        dnsTestStatusText = "Testing ${dnsProvider.shortLabel} DNS…"
                        scope.launch {
                            val res = app.appDnsResolver.testActiveDns()
                            dnsTestStatusText = if (res.success) {
                                "${res.providerLabel} connected · ${res.latencyMs} ms (${res.resolvedIp})"
                            } else {
                                "${res.providerLabel} failed: ${res.errorMessage}"
                            }
                            isTestingDns = false
                        }
                    }
                },
                firstItemFocusRequester = if (onSwitchProfile == null) detailFirstItemFocus else null,
                sidebarFocusRequester = categoryRequesters.getValue(SettingsCategory.APPEARANCE)
            )
        }

        if (activeCategory == SettingsCategory.PLAYBACK) {
            settingsPlaybackSection(
                layoutStore = layoutStore,
                audioStore = audioStore,
                videoStore = videoStore,
                subtitleStore = subtitleStore,
                speedMeterStore = speedMeterStore,
                playbackCacheStore = playbackCacheStore,
                detailsTrailerEnabled = detailsTrailerEnabled,
                hdrToSdrMode = hdrToSdrMode,
                audioDecoderMode = audioDecoderMode,
                audioOutputMode = audioOutputMode,
                libassEnabled = libassEnabled,
                libassRenderMode = libassRenderMode,
                preferredSubLanguages = preferredSubLanguages,
                subtitlesOffByDefault = subtitlesOffByDefault,
                onlyShowPreferredSubtitles = onlyShowPreferredSubtitles,
                autoSyncExternalSubtitles = autoSyncExternalSubtitles,
                subtitleStyleConfig = subtitleStyleConfig,
                speedMeterEnabled = speedMeterEnabled,
                speedMeterSize = speedMeterSize,
                parallelConnections = parallelConnections,
                rebufferCushion = rebufferCushion,
                ffmpegAvailable = ffmpegAvailable,
                libassAvailable = libassAvailable,
                firstItemFocusRequester = detailFirstItemFocus,
                sidebarFocusRequester = categoryRequesters.getValue(SettingsCategory.PLAYBACK)
            )
        }

        if (activeCategory == SettingsCategory.SOURCES) {
            settingsSourcesSection(
                sourceFilterStore = sourceFilterStore,
                sourceFilterConfig = sourceFilterConfig,
                installedStreamAddons = installedStreamAddons,
                firstItemFocusRequester = detailFirstItemFocus,
                sidebarFocusRequester = categoryRequesters.getValue(SettingsCategory.SOURCES),
                onResetFocusToTop = { focusRightPane(SettingsCategory.SOURCES, forceScrollTop = true) }
            )
        }

        if (activeCategory == SettingsCategory.ADDONS_API) {
            settingsAddonsSection(
                tmdb = tmdb,
                store = store,
                scope = scope,
                focusManager = focusManager,
                savedApiKey = savedApiKey,
                addons = addons,
                statusMessageState = statusMessageState,
                isSuccessState = isSuccessState,
                isTestingState = isTestingState,
                companionServer = companionServer,
                companionState = companionState,
                qrSize = qrSize,
                firstItemFocusRequester = detailFirstItemFocus,
                sidebarFocusRequester = categoryRequesters.getValue(SettingsCategory.ADDONS_API)
            )
        }

        if (activeCategory == SettingsCategory.ABOUT) {
            settingsAboutSection(
                autoCheckUpdatesEnabled = autoCheckUpdatesEnabled,
                onSetAutoCheckUpdates = { enabled ->
                    appUpdateStore.setAutoCheckEnabled(enabled)
                    if (enabled) appUpdateStore.clearSkippedVersion()
                },
                updateCheckDescription = updateCheckStatusText
                    ?: "Installed version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                updateCheckValue = when {
                    isCheckingUpdates -> "Checking…"
                    manualUpdateInfo != null -> "v${manualUpdateInfo!!.versionName}"
                    else -> "v${BuildConfig.VERSION_NAME}"
                },
                updateCheckFocusRequester = updateCheckRowFocus,
                onUpdateCheckFocusChanged = { updateCheckRowFocused = it },
                onCheckForUpdatesNow = {
                    if (!isCheckingUpdates) {
                        isCheckingUpdates = true
                        updateCheckStatusText = "Checking GitHub releases…"
                        scope.launch {
                            when (val result = AppUpdateChecker.checkForUpdate(app.baseOkHttpClient)) {
                                is AppUpdateCheckResult.UpdateAvailable -> {
                                    updateCheckStatusText = "Update available: v${result.info.versionName}"
                                    manualUpdateInfo = result.info
                                }
                                is AppUpdateCheckResult.UpToDate -> {
                                    updateCheckStatusText = "You're up to date (v${result.currentVersion})."
                                }
                                is AppUpdateCheckResult.Error -> {
                                    updateCheckStatusText = result.message
                                }
                            }
                            isCheckingUpdates = false
                        }
                    }
                },
                firstItemFocusRequester = detailFirstItemFocus,
                sidebarFocusRequester = categoryRequesters.getValue(SettingsCategory.ABOUT),
                licencesFocusRequester = licencesRowFocus,
                onLicencesFocusChanged = { licencesRowFocused = it },
                onShowLicences = { showLicencesDialog = true }
            )
        }
            }
        }

        if (showPlatformsDialog) {
            StreamingPlatformsSettingsDialog(
                profileId = activeProfileId,
                profileName = activeProfileName,
                platformPrefsStore = platformPrefsStore,
                onDismiss = {
                    showPlatformsDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = platformsRowFocus,
                            isFocused = { platformsRowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }

        if (showLicencesDialog) {
            OpenSourceLicencesDialog(
                onDismiss = {
                    showLicencesDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = licencesRowFocus,
                            isFocused = { licencesRowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }

        if (showDnsDialog) {
            SettingsChoiceDialog(
                title = "Private DNS (DoH)",
                description = "Encrypt DNS lookups with DNS-over-HTTPS across TMDB, add-ons, streams, and updates. Falls back to system DNS if unreachable.",
                options = DnsProvider.entries.map { option ->
                    val hostHint = option.dohUrl?.removePrefix("https://")?.substringBefore('/')
                    val desc = when {
                        option == DnsProvider.CUSTOM && customDohUrl.isNotBlank() -> customDohUrl
                        hostHint != null -> "${option.description} ($hostHint)"
                        else -> option.description
                    }
                    SettingsChoiceOption(
                        value = option,
                        label = option.label,
                        description = desc
                    )
                },
                selectedValue = dnsProvider,
                onSelect = { selected ->
                    showDnsDialog = false
                    if (selected == DnsProvider.CUSTOM) {
                        showCustomDnsDialog = true
                    } else {
                        dnsStore.setProvider(selected)
                        app.onDnsSettingsChanged()
                        dnsTestStatusText = "Switched to ${selected.shortLabel}. Tap to test connection."
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = dnsRowFocus,
                                isFocused = { dnsRowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                },
                onDismiss = {
                    showDnsDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = dnsRowFocus,
                            isFocused = { dnsRowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }

        if (showCustomDnsDialog) {
            CustomDohUrlDialog(
                initialUrl = customDohUrl,
                onSave = { url ->
                    showCustomDnsDialog = false
                    dnsStore.setCustomDohUrl(url)
                    app.onDnsSettingsChanged()
                    dnsTestStatusText = "Custom DoH saved. Tap to test connection."
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = dnsRowFocus,
                            isFocused = { dnsRowFocused },
                            maxAttempts = 24
                        )
                    }
                },
                onDismiss = {
                    showCustomDnsDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = dnsRowFocus,
                            isFocused = { dnsRowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }

        manualUpdateInfo?.let { info ->
            AppUpdateDialog(
                updateInfo = info,
                showSkipVersion = false,
                onDismiss = {
                    manualUpdateInfo = null
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = updateCheckRowFocus,
                            isFocused = { updateCheckRowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }
    }
}
