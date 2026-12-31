package com.cinevault.tv

import com.cinevault.tv.ui.screens.ProfileScreen
import com.cinevault.tv.ui.screens.IntroScreen
import androidx.compose.runtime.saveable.rememberSaveable
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.imageLoader
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.ProductionCompany
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.AppUpdateCheckResult
import com.cinevault.tv.network.AppUpdateChecker
import com.cinevault.tv.network.AppUpdateInfo
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.AppUpdateDialog
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineProfileAvatar
import com.cinevault.tv.ui.screens.BrowseScreen
import com.cinevault.tv.ui.screens.DetailScreen
import com.cinevault.tv.ui.screens.HomeScreen
import com.cinevault.tv.ui.screens.LibraryScreen
import com.cinevault.tv.ui.screens.PersonScreen
import com.cinevault.tv.ui.screens.SearchScreen
import com.cinevault.tv.ui.screens.SeeAllScreen
import com.cinevault.tv.ui.screens.SettingsScreen
import com.cinevault.tv.ui.screens.StreamingPlatformScreen
import com.cinevault.tv.ui.screens.StudioScreen
import com.cinevault.tv.ui.screens.WatchScreen
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineVaultTVTheme
import com.cinevault.tv.ui.theme.CineWarningStrong
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.ui.theme.TVViewportMetrics
import com.cinevault.tv.util.PerfLogger
import com.cinevault.tv.viewmodel.HomeCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicLong

private val detailNavCounter = AtomicLong(0L)

enum class TopTab(
    val label: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SETTINGS("Profile & Settings", Icons.Default.Person, Icons.Outlined.Person),
    SEARCH("Search", Icons.Default.Search, Icons.Outlined.Search),
    HOME("Home", Icons.Default.Home, Icons.Outlined.Home),
    SHOWS("Shows", Icons.Default.Tv, Icons.Outlined.Tv),
    MOVIES("Movies", Icons.Default.Movie, Icons.Outlined.Movie),
    CATEGORIES("Categories", Icons.Default.Explore, Icons.Outlined.Explore),
    ANIME("Anime", Icons.Default.AutoAwesome, Icons.Outlined.AutoAwesome),
    LIBRARY("My List", Icons.Default.Bookmark, Icons.Outlined.BookmarkBorder)
}

sealed interface TVRoute {
    data object Root : TVRoute
    data object Browse : TVRoute
    data class Detail(
        val item: MediaItem,
        val navId: Long = 0L
    ) : TVRoute
    data class Watch(val target: WatchTarget) : TVRoute
    data class Person(val personId: Int) : TVRoute
    data class Studio(
        val company: ProductionCompany,
        val isNetwork: Boolean = false
    ) : TVRoute
    data class SeeAll(val title: String, val items: List<MediaItem>) : TVRoute
    data class PlatformHub(
        val platform: StreamingPlatform,
        val initialMediaType: String = "all"
    ) : TVRoute
}

class MainActivity : ComponentActivity() {
    private val deepLinkWatchId = mutableStateOf<String?>(null)
    override fun dispatchKeyEvent(event: AndroidKeyEvent): Boolean {
        if (super.dispatchKeyEvent(event)) {
            return true
        }
        val code = event.keyCode
        val isAlternateBackKey = code == AndroidKeyEvent.KEYCODE_ESCAPE ||
            code == AndroidKeyEvent.KEYCODE_BUTTON_B
        if (isAlternateBackKey &&
            event.action == AndroidKeyEvent.ACTION_UP &&
            !event.isCanceled
        ) {
            val imeVisible = ViewCompat.getRootWindowInsets(window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (!imeVisible) {
                onBackPressedDispatcher.onBackPressed()
                return true
            }
        }
        return false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.parseColor("#121212")
        WindowCompat.getInsetsController(window, window.decorView)?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val decorView = window.decorView
        val firstFrameListener = object : ViewTreeObserver.OnDrawListener {
            private var recorded = false
            override fun onDraw() {
                if (recorded) return
                recorded = true
                PerfLogger.markFirstFrame()
                decorView.post {
                    if (decorView.viewTreeObserver.isAlive) {
                        decorView.viewTreeObserver.removeOnDrawListener(this)
                    }
                }
            }
        }
        decorView.viewTreeObserver.addOnDrawListener(firstFrameListener)
        handleWatchIntent(intent)
        setContent {
            CineVaultTVTheme {
                val pendingId by deepLinkWatchId
                // Intro plays once per launch; skipped when opened from a "watch" link.
                var showIntro by rememberSaveable { mutableStateOf(deepLinkWatchId.value == null) }
                var profileChosen by rememberSaveable { mutableStateOf(deepLinkWatchId.value != null) }
                var returningFromHome by remember { mutableStateOf(false) }
                LaunchedEffect(pendingId) {
                    if (pendingId != null) {
                        showIntro = false
                        profileChosen = true
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPreviewKeyEvent { showIntro } // ignore remote keys during the intro
                ) {
                    val activeProfileId by CineVaultApplication.instance.libraryStore.activeProfileId.collectAsState()
                    if (profileChosen) {
                        key(activeProfileId) {
                            CineVaultTVRoot(
                                pendingWatchId = pendingId,
                                onConsumePendingWatch = { deepLinkWatchId.value = null },
                                onSwitchProfile = {
                                    returningFromHome = true
                                    profileChosen = false
                                }
                            )
                        }
                    } else if (!showIntro) {
                        ProfileScreen(
                            onSelected = {
                                returningFromHome = false
                                profileChosen = true
                            },
                            onCancel = if (returningFromHome) {
                                {
                                    returningFromHome = false
                                    profileChosen = true
                                }
                            } else {
                                null
                            }
                        )
                    }
                    if (showIntro) {
                        IntroScreen(onFinished = { showIntro = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWatchIntent(intent)
    }

    private fun handleWatchIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "cinevault" && uri.host == "watch") {
            val id = uri.getQueryParameter("id")?.takeIf { it.isNotBlank() }
            if (id != null) {
                deepLinkWatchId.value = id
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CineVaultTVRoot(
    pendingWatchId: String? = null,
    onConsumePendingWatch: () -> Unit = {},
    onSwitchProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance

    var activeTab by remember { mutableStateOf(TopTab.HOME) }
    var homeFocusTrigger by remember { mutableIntStateOf(0) }
    var browseFocusTrigger by remember { mutableIntStateOf(0) }
    var settingsFocusTrigger by remember { mutableIntStateOf(0) }
    var hasHomeRows by remember { mutableStateOf(false) }
    var isHomeScrolledPastHero by remember { mutableStateOf(false) }
    var isTopNavFocused by remember { mutableStateOf(false) }
    var pendingTopNavFocusTab by remember { mutableStateOf<TopTab?>(null) }
    var suppressHomeInitialFocus by remember { mutableStateOf(false) }
    var suppressTopNavDuringBackRestore by remember { mutableStateOf(false) }
    var backRestoreToken by remember { mutableIntStateOf(0) }
    val navTabFocusRequesters = remember { TopTab.entries.associateWith { FocusRequester() } }
    val attachedNavTabs = remember { mutableSetOf<TopTab>() }

    val backStack = remember { mutableStateListOf<TVRoute>(TVRoute.Root) }
    val currentRoute = backStack.lastOrNull() ?: TVRoute.Root
    val backStackSnapshot = backStack.toList()
    var pendingStartupUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

    // Non-blocking background update check once per session (skipped completely if disabled in Settings -> About)
    LaunchedEffect(Unit) {
        val updateStore = app.appUpdateSettingsStore
        if (!updateStore.autoCheckEnabled.value) return@LaunchedEffect
        delay(2500L)
        if (!updateStore.autoCheckEnabled.value) return@LaunchedEffect
        val result = AppUpdateChecker.checkForUpdate(client = app.baseOkHttpClient)
        if (result is AppUpdateCheckResult.UpdateAvailable) {
            val skipped = updateStore.skippedVersionTag.value
            if (skipped == null || !skipped.equals(result.info.tagName, ignoreCase = true)) {
                pendingStartupUpdate = result.info
            }
        }
    }

    // Cancel background preloads only when a title is no longer in the backStack (never on Detail -> Watch)
    LaunchedEffect(backStackSnapshot) {
        val activeTitleKeys = buildSet {
            backStackSnapshot.forEach { route ->
                when (route) {
                    is TVRoute.Detail -> add("${route.item.resolvedMediaType.rawValue}:${route.item.id}")
                    is TVRoute.Watch -> add("${route.target.mediaType.rawValue}:${route.target.tmdbId}")
                    else -> Unit
                }
            }
        }
        AddonService.retainOnlyTitles(activeTitleKeys)
    }

    LaunchedEffect(Unit) {
        val activity = context as? Activity ?: return@LaunchedEffect
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    LaunchedEffect(pendingWatchId) {
        val watchId = pendingWatchId ?: return@LaunchedEffect
        app.libraryStore.isHydrated.first { it }
        val item = app.libraryStore.continueWatching.value.firstOrNull { it.id == watchId }
        onConsumePendingWatch()
        if (item != null) {
            backStack.clear()
            backStack.add(TVRoute.Root)
            backStack.add(TVRoute.Watch(item.toWatchTarget()))
        }
    }

    val sharedTrailerPlayerHolder = remember(context.applicationContext) {
        TrailerPreviewPlayerHolder(context.applicationContext) { app.baseOkHttpClient }
    }
    val saveableStateHolder = rememberSaveableStateHolder()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sharedTrailerPlayerHolder) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                sharedTrailerPlayerHolder.pauseForLifecycle()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(sharedTrailerPlayerHolder) {
        onDispose {
            sharedTrailerPlayerHolder.release()
        }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute is TVRoute.Watch) {
            sharedTrailerPlayerHolder.stopAndDetach(
                releaseExoPlayer = true,
                releaseYouTubePlayer = true
            )
            if (CineVaultApplication.instance.isLowRamTv) {
                runCatching { CineVaultApplication.instance.imageLoader.memoryCache?.clear() }
            }
        }
    }

    fun routeStateKeyFor(route: TVRoute): String = when (route) {
        is TVRoute.Root -> "root"
        is TVRoute.Browse -> "browse"
        is TVRoute.Detail -> "detail_${route.navId}_${route.item.resolvedMediaType.rawValue}_${route.item.id}"
        is TVRoute.Watch -> "watch_${route.target.id}"
        is TVRoute.Person -> "person_${route.personId}"
        is TVRoute.Studio -> "studio_${if (route.isNetwork) "net" else "co"}_${route.company.id}"
        is TVRoute.SeeAll -> "seeall_${route.title}"
        is TVRoute.PlatformHub -> "platform_${route.platform.id}_${route.initialMediaType}"
    }

    val lastNavigateUptimeMs = remember { AtomicLong(0L) }

    fun sameRouteIdentity(a: TVRoute?, b: TVRoute): Boolean = when {
        a == null -> false
        a is TVRoute.Root && b is TVRoute.Root -> true
        a is TVRoute.Browse && b is TVRoute.Browse -> true
        a is TVRoute.Detail && b is TVRoute.Detail ->
            a.item.id == b.item.id && a.item.resolvedMediaType == b.item.resolvedMediaType
        a is TVRoute.Watch && b is TVRoute.Watch ->
            a.target.id == b.target.id &&
                a.target.season == b.target.season &&
                a.target.episode == b.target.episode
        a is TVRoute.Person && b is TVRoute.Person -> a.personId == b.personId
        a is TVRoute.Studio && b is TVRoute.Studio ->
            a.company.id == b.company.id && a.isNetwork == b.isNetwork
        a is TVRoute.SeeAll && b is TVRoute.SeeAll -> a.title == b.title
        a is TVRoute.PlatformHub && b is TVRoute.PlatformHub ->
            a.platform.id == b.platform.id && a.initialMediaType == b.initialMediaType
        else -> false
    }

    fun navigate(route: TVRoute) {
        val top = backStack.lastOrNull()
        if (sameRouteIdentity(top, route)) {
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastNavigateUptimeMs.get() < 300L) {
            return
        }
        lastNavigateUptimeMs.set(now)
        if (route is TVRoute.Watch) {
            sharedTrailerPlayerHolder.stopAndDetach(
                releaseExoPlayer = true,
                releaseYouTubePlayer = true
            )
        }
        backStack.add(route)
    }

    fun openDetail(item: MediaItem) {
        val targetRoute = TVRoute.Detail(
            item = item,
            navId = detailNavCounter.incrementAndGet()
        )
        val top = backStack.lastOrNull()
        if (sameRouteIdentity(top, targetRoute)) {
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastNavigateUptimeMs.get() < 300L) {
            return
        }
        lastNavigateUptimeMs.set(now)
        PerfLogger.markSelectTitle(item.id, item.resolvedMediaType.rawValue)
        backStack.add(targetRoute)
    }

    fun popBack() {
        if (backStack.size > 1) {
            val popped = backStack.removeAt(backStack.lastIndex)
            if (popped is TVRoute.Detail) {
                sharedTrailerPlayerHolder.stopAndDetach()
            } else if (popped is TVRoute.Watch) {
                sharedTrailerPlayerHolder.stopAndDetach(
                    releaseExoPlayer = true,
                    releaseYouTubePlayer = true
                )
            }
            if (backStack.lastOrNull() is TVRoute.Root) {
                pendingTopNavFocusTab = null
                isTopNavFocused = false
                suppressHomeInitialFocus = false
                suppressTopNavDuringBackRestore = true
                backRestoreToken++
            }
            saveableStateHolder.removeState(routeStateKeyFor(popped))
        }
    }

    LaunchedEffect(backRestoreToken, suppressTopNavDuringBackRestore) {
        if (suppressTopNavDuringBackRestore) {
            delay(450L)
            suppressTopNavDuringBackRestore = false
        }
    }

    fun popToRoot() {
        while (backStack.size > 1) {
            popBack()
        }
    }

    fun requestTopNavFocus(preferredTab: TopTab = activeTab): Boolean {
        val targetTab = if (attachedNavTabs.contains(preferredTab)) {
            preferredTab
        } else if (attachedNavTabs.contains(TopTab.HOME)) {
            TopTab.HOME
        } else {
            return false
        }
        return runCatching {
            navTabFocusRequesters.getValue(targetTab).requestFocus()
            true
        }.getOrDefault(false)
    }

    LaunchedEffect(pendingTopNavFocusTab, activeTab) {
        val target = pendingTopNavFocusTab ?: return@LaunchedEffect
        if (activeTab != target) return@LaunchedEffect
        for (attempt in 0 until 12) {
            withFrameNanos { }
            if (attachedNavTabs.contains(target) && requestTopNavFocus(target)) {
                isTopNavFocused = true
                break
            }
            delay(25L)
        }
        pendingTopNavFocusTab = null
    }

    androidx.activity.compose.BackHandler(enabled = backStack.size > 1) {
        popBack()
    }
    androidx.activity.compose.BackHandler(
        enabled = backStack.size == 1 && (!isTopNavFocused || activeTab != TopTab.HOME)
    ) {
        if (!isTopNavFocused) {
            if (!requestTopNavFocus(activeTab) && activeTab != TopTab.HOME) {
                suppressHomeInitialFocus = true
                pendingTopNavFocusTab = TopTab.HOME
                activeTab = TopTab.HOME
            }
        } else if (activeTab != TopTab.HOME) {
            suppressHomeInitialFocus = true
            pendingTopNavFocusTab = TopTab.HOME
            activeTab = TopTab.HOME
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val viewportMetrics = remember(maxWidth, maxHeight) {
            TVViewportMetrics(screenWidth = maxWidth, screenHeight = maxHeight)
        }
        CompositionLocalProvider(LocalTVViewport provides viewportMetrics) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        OfflineStatusBanner()

            @Composable
            fun RouteContent(route: TVRoute, isRouteActive: Boolean) {
                saveableStateHolder.SaveableStateProvider(routeStateKeyFor(route)) {
                    when (route) {
                        is TVRoute.Root -> {
                            val isHomeTab = activeTab == TopTab.HOME ||
                                activeTab == TopTab.SHOWS ||
                                activeTab == TopTab.MOVIES ||
                                activeTab == TopTab.ANIME
                            val homeCategory = when (activeTab) {
                                TopTab.SHOWS -> HomeCategory.SHOWS
                                TopTab.MOVIES -> HomeCategory.MOVIES
                                TopTab.ANIME -> HomeCategory.ANIME
                                else -> HomeCategory.HOME
                            }
                            fun selectHomeCategory(category: HomeCategory) {
                                activeTab = when (category) {
                                    HomeCategory.HOME -> TopTab.HOME
                                    HomeCategory.SHOWS -> TopTab.SHOWS
                                    HomeCategory.MOVIES -> TopTab.MOVIES
                                    HomeCategory.ANIME -> TopTab.ANIME
                                }
                            }
                            fun moveDownFromTopNav(): Boolean {
                                if (isHomeTab && hasHomeRows) {
                                    suppressHomeInitialFocus = false
                                    homeFocusTrigger++
                                    return true
                                }
                                if (activeTab == TopTab.CATEGORIES) {
                                    browseFocusTrigger++
                                    return true
                                }
                                if (activeTab == TopTab.SETTINGS) {
                                    settingsFocusTrigger++
                                    return true
                                }
                                return false
                            }

                            @Composable
                            fun ActiveTabContent() {
                                val tabSlot = when (activeTab) {
                                    TopTab.HOME, TopTab.SHOWS, TopTab.MOVIES, TopTab.ANIME -> "HOME_FEED"
                                    else -> activeTab.name
                                }
                                AnimatedContent(
                                    targetState = tabSlot,
                                    contentKey = { it },
                                    transitionSpec = {
                                        fadeIn(tween(150, easing = NavCinemaEasing)) togetherWith
                                            fadeOut(tween(110, easing = FastOutSlowInEasing))
                                    },
                                    label = "rootTabTransition",
                                    modifier = Modifier.fillMaxSize()
                                ) { slot ->
                                    val slotTab = when (slot) {
                                        "HOME_FEED" -> if (activeTab == TopTab.SHOWS || activeTab == TopTab.MOVIES || activeTab == TopTab.ANIME) activeTab else TopTab.HOME
                                        else -> TopTab.valueOf(slot)
                                    }
                                    val tabStateKey = "root_tab_${slotTab.name}"
                                    val nonHomeTopInset = viewportMetrics.topNavTotalHeight
                                    val slotContainerModifier = when (slot) {
                                        "HOME_FEED" -> Modifier.fillMaxSize()
                                        TopTab.CATEGORIES.name -> Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                        else -> Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .padding(top = nonHomeTopInset)
                                    }
                                    Box(modifier = slotContainerModifier) {
                                        saveableStateHolder.SaveableStateProvider(tabStateKey) {
                                            when (slot) {
                                                "HOME_FEED" -> HomeScreen(
                                                    category = homeCategory,
                                                    onSelectCategory = ::selectHomeCategory,
                                                    onOpenDetail = {
                                                        suppressHomeInitialFocus = false
                                                        openDetail(it)
                                                    },
                                                    onOpenWatch = {
                                                        suppressHomeInitialFocus = false
                                                        navigate(TVRoute.Watch(it))
                                                    },
                                                    onOpenPlatform = { platform, initialType ->
                                                        suppressHomeInitialFocus = false
                                                        navigate(TVRoute.PlatformHub(platform, initialType))
                                                    },
                                                    onOpenSettings = {
                                                        suppressHomeInitialFocus = false
                                                        activeTab = TopTab.SETTINGS
                                                    },
                                                    onOpenSearch = {
                                                        suppressHomeInitialFocus = false
                                                        activeTab = TopTab.SEARCH
                                                    },
                                                    onOpenMyList = {
                                                        suppressHomeInitialFocus = false
                                                        activeTab = TopTab.LIBRARY
                                                    },
                                                    onMoveToTopNav = {
                                                        suppressTopNavDuringBackRestore = false
                                                        requestTopNavFocus(activeTab)
                                                    },
                                                    onHasRowsChanged = { hasHomeRows = it },
                                                    onScrolledPastHeroChanged = { isHomeScrolledPastHero = it },
                                                    focusContentTrigger = homeFocusTrigger,
                                                    suppressInitialFocus = suppressHomeInitialFocus,
                                                    sharedTrailerPlayerHolder = sharedTrailerPlayerHolder,
                                                    isRouteActive = isRouteActive && slot == tabSlot,
                                                    onFocusRestored = { suppressTopNavDuringBackRestore = false }
                                                )
                                                TopTab.SEARCH.name -> SearchScreen(
                                                    onOpenDetail = ::openDetail,
                                                    onOpenPerson = { navigate(TVRoute.Person(it)) },
                                                    isRouteActive = isRouteActive && slot == tabSlot,
                                                    onFocusRestored = { suppressTopNavDuringBackRestore = false }
                                                )
                                                TopTab.CATEGORIES.name -> BrowseScreen(
                                                    onOpenDetail = ::openDetail,
                                                    onOpenWatch = { navigate(TVRoute.Watch(it)) },
                                                    onMoveToTopNav = {
                                                        suppressTopNavDuringBackRestore = false
                                                        requestTopNavFocus(TopTab.CATEGORIES)
                                                    },
                                                    focusContentTrigger = browseFocusTrigger,
                                                    isRouteActive = isRouteActive && slot == tabSlot,
                                                    topNavBarHeight = nonHomeTopInset,
                                                    onFocusRestored = { suppressTopNavDuringBackRestore = false }
                                                )
                                                TopTab.LIBRARY.name -> LibraryScreen(
                                                    onOpenDetail = ::openDetail,
                                                    onOpenWatch = { navigate(TVRoute.Watch(it)) },
                                                    isRouteActive = isRouteActive && slot == tabSlot,
                                                    onFocusRestored = { suppressTopNavDuringBackRestore = false }
                                                )
                                                TopTab.SETTINGS.name -> SettingsScreen(
                                                    isRouteActive = isRouteActive && slot == tabSlot,
                                                    focusContentTrigger = settingsFocusTrigger,
                                                    onMoveToTopNav = {
                                                        suppressTopNavDuringBackRestore = false
                                                        requestTopNavFocus(TopTab.SETTINGS)
                                                    },
                                                    onFocusRestored = { suppressTopNavDuringBackRestore = false },
                                                    onSwitchProfile = {
                                                        sharedTrailerPlayerHolder.stopAndDetach()
                                                        onSwitchProfile()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                ActiveTabContent()
                                CineTopNavBarTV(
                                    activeTab = activeTab,
                                    overHeroBackdrop = isHomeTab,
                                    isScrolled = if (isHomeTab) isHomeScrolledPastHero else true,
                                    canFocus = isRouteActive && !suppressTopNavDuringBackRestore,
                                    tabFocusRequesters = navTabFocusRequesters,
                                    onTabAttachmentChanged = { tab, attached ->
                                        if (attached) attachedNavTabs.add(tab) else attachedNavTabs.remove(tab)
                                    },
                                    onFocusChanged = { focused ->
                                        if (focused || pendingTopNavFocusTab == null) {
                                            isTopNavFocused = focused
                                        }
                                    },
                                    onSelectTab = {
                                        suppressHomeInitialFocus = false
                                        suppressTopNavDuringBackRestore = false
                                        pendingTopNavFocusTab = null
                                        activeTab = it
                                    },
                                    onMoveDown = ::moveDownFromTopNav,
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )
                            }
                    }

                    is TVRoute.Browse -> Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            BrowseScreen(
                                onOpenDetail = ::openDetail,
                                onOpenWatch = { navigate(TVRoute.Watch(it)) },
                                onMoveToTopNav = {
                                    runCatching {
                                        navTabFocusRequesters.getValue(TopTab.CATEGORIES).requestFocus()
                                        true
                                    }.getOrDefault(false)
                                },
                                focusContentTrigger = browseFocusTrigger,
                                isRouteActive = isRouteActive,
                                topNavBarHeight = viewportMetrics.topNavTotalHeight
                            )
                        }
                        CineTopNavBarTV(
                            activeTab = TopTab.CATEGORIES,
                            overHeroBackdrop = false,
                            canFocus = isRouteActive,
                            tabFocusRequesters = navTabFocusRequesters,
                            onTabAttachmentChanged = { tab, attached ->
                                if (attached) attachedNavTabs.add(tab) else attachedNavTabs.remove(tab)
                            },
                            onSelectTab = { tab ->
                                activeTab = tab
                                popToRoot()
                            },
                            onMoveDown = {
                                browseFocusTrigger++
                                true
                            },
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }

                    is TVRoute.Detail -> DetailScreen(
                        item = route.item,
                        onBack = ::popBack,
                        onOpenDetail = ::openDetail,
                        onOpenWatch = { navigate(TVRoute.Watch(it)) },
                        onOpenPerson = { navigate(TVRoute.Person(it)) },
                        onOpenStudio = { company, isNetwork -> navigate(TVRoute.Studio(company, isNetwork)) },
                        sharedTrailerPlayerHolder = sharedTrailerPlayerHolder,
                        isRouteActive = isRouteActive
                    )

                    is TVRoute.Watch -> WatchScreen(
                        target = route.target,
                        onBack = ::popBack,
                        isRouteActive = isRouteActive
                    )

                    is TVRoute.Person -> PersonScreen(
                        personId = route.personId,
                        onBack = ::popBack,
                        onOpenDetail = ::openDetail,
                        isRouteActive = isRouteActive
                    )

                    is TVRoute.Studio -> StudioScreen(
                        company = route.company,
                        isNetwork = route.isNetwork,
                        onBack = ::popBack,
                        onOpenDetail = ::openDetail,
                        isRouteActive = isRouteActive
                    )

                    is TVRoute.SeeAll -> SeeAllScreen(
                        title = route.title,
                        items = route.items,
                        onBack = ::popBack,
                        onOpenDetail = ::openDetail,
                        isRouteActive = isRouteActive
                    )

                    is TVRoute.PlatformHub -> StreamingPlatformScreen(
                        platform = route.platform,
                        initialMediaType = route.initialMediaType,
                        onBack = ::popBack,
                        onOpenDetail = ::openDetail,
                        onOpenWatch = { navigate(TVRoute.Watch(it)) },
                        sharedTrailerPlayerHolder = sharedTrailerPlayerHolder,
                        isRouteActive = isRouteActive
                    )
                }
            }
        }

        AnimatedContent(
            targetState = currentRoute,
            contentKey = ::routeStateKeyFor,
            transitionSpec = {
                when {
                    targetState is TVRoute.Watch || initialState is TVRoute.Watch -> {
                        // Instant pure opacity dissolve for video surface transitions (zero scale jitter).
                        fadeIn(tween(130, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110, easing = FastOutSlowInEasing))
                    }
                    targetState is TVRoute.Root -> {
                        // Returning back to Home/Root: fast 180ms settle with subtle depth recovery.
                        (fadeIn(tween(180, easing = NavCinemaEasing)) +
                            scaleIn(initialScale = 0.992f, animationSpec = tween(180, easing = NavCinemaEasing))) togetherWith
                            (fadeOut(tween(135, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.985f, animationSpec = tween(150, easing = FastOutSlowInEasing)))
                    }
                    else -> {
                        // Home/Row -> Detail (or Person/Studio/SeeAll/PlatformHub): crisp 180ms 0.985 -> 1.0 depth bloom.
                        (fadeIn(tween(180, easing = NavCinemaEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(185, easing = NavCinemaEasing))) togetherWith
                            fadeOut(tween(135, easing = FastOutSlowInEasing))
                    }
                }
            },
            label = "tvRouteNavTransition",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { route ->
            val routeIsActive = route == currentRoute
            CompositionLocalProvider(
                LocalTrailerPreviewPlayerHolder provides sharedTrailerPlayerHolder,
                LocalIsRouteActive provides routeIsActive
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusProperties { canFocus = routeIsActive }
                ) {
                    RouteContent(
                        route = route,
                        isRouteActive = routeIsActive
                    )
                }
            }
        }
    }
        pendingStartupUpdate?.let { updateInfo ->
            if (currentRoute !is TVRoute.Watch) {
                AppUpdateDialog(
                    updateInfo = updateInfo,
                    showSkipVersion = true,
                    onSkipVersion = { app.appUpdateSettingsStore.skipVersion(updateInfo.tagName) },
                    onDismiss = { pendingStartupUpdate = null }
                )
            }
        }
        }
    }
}

@Composable
private fun OfflineStatusBanner() {
    val networkConnected by CineVaultApplication.instance.networkMonitor.isConnected.collectAsState()
    if (!networkConnected) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(CineCard)
                .border(1.dp, CineWarningStrong.copy(alpha = 0.4f))
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.WifiOff, contentDescription = null, tint = CineWarningStrong, modifier = Modifier.size(16.dp))
            Text(
                text = "Offline Mode · Showing cached & Media3 downloaded content",
                color = CineTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private val NavCinemaEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CineTopNavBarTV(
    activeTab: TopTab?,
    overHeroBackdrop: Boolean,
    tabFocusRequesters: Map<TopTab, FocusRequester>,
    onTabAttachmentChanged: (TopTab, Boolean) -> Unit,
    onSelectTab: (TopTab) -> Unit,
    onMoveDown: () -> Boolean,
    modifier: Modifier = Modifier,
    isScrolled: Boolean = !overHeroBackdrop,
    canFocus: Boolean = true,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    val allowFocus = canFocus
    val inactiveTint = Color.White.copy(alpha = 0.90f)
    val scrollDepthProgress by animateFloatAsState(
        targetValue = if (!overHeroBackdrop || isScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "topNavScrollDepth"
    )
    val selectedPillColor = if (overHeroBackdrop && !isScrolled) CineSurfaceMuted.copy(alpha = 0.87f) else CineSurfaceMuted
    val avatarRequester = tabFocusRequesters.getValue(TopTab.SETTINGS)
    val searchRequester = tabFocusRequesters.getValue(TopTab.SEARCH)
    val centerTabs = remember {
        listOf(TopTab.HOME, TopTab.SHOWS, TopTab.MOVIES, TopTab.CATEGORIES, TopTab.ANIME, TopTab.LIBRARY)
    }
    val scrimBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Black.copy(alpha = 0.92f),
                0.48f to Color.Black.copy(alpha = 0.56f),
                0.82f to Color.Black.copy(alpha = 0.16f),
                1.0f to Color.Transparent
            )
        )
    }

    val viewport = LocalTVViewport.current
    val navScrimHeight = (viewport.topNavHeight + 68.dp).coerceIn(104.dp, 136.dp)
    val navTopPad = viewport.topNavTopPadding
    val barBackgroundModifier = if (overHeroBackdrop) {
        Modifier
            .height(navScrimHeight)
            .drawBehind {
                drawRect(brush = scrimBrush)
                val depth = scrollDepthProgress
                if (depth > 0.01f && size.height > 0f) {
                    val solidBarH = (navTopPad + viewport.topNavHeight + 12.dp).toPx()
                        .coerceAtMost(size.height * 0.72f)
                    val solidStop = (solidBarH / size.height).coerceIn(0.50f, 0.72f)
                    val fadeRange = 1f - solidStop
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to CineObsidian.copy(alpha = depth),
                                solidStop to CineObsidian.copy(alpha = depth),
                                (solidStop + fadeRange * 0.42f) to CineObsidian.copy(alpha = 0.62f * depth),
                                (solidStop + fadeRange * 0.76f) to CineObsidian.copy(alpha = 0.22f * depth),
                                1.0f to Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height
                        )
                    )
                }
            }
    } else {
        Modifier
            .background(CineObsidian)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .then(barBackgroundModifier)
            .statusBarsPadding()
            .padding(
                start = viewport.horizontalPadding,
                end = viewport.horizontalPadding,
                top = navTopPad,
                bottom = if (overHeroBackdrop) 0.dp else viewport.topNavBottomSpacing
            )
            .focusProperties { this.canFocus = allowFocus }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    onMoveDown()
                } else {
                    false
                }
            }
            .onFocusChanged { onFocusChanged(it.hasFocus) }
            .focusRestorer()
            .focusGroup()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(viewport.topNavHeight)
        ) {
            // Left: Rounded-square profile/settings avatar with subtle dropdown chevron.
            val settingsSelected = activeTab == TopTab.SETTINGS
            var avatarFocused by remember { mutableStateOf(false) }
            DisposableEffect(TopTab.SETTINGS) {
                onTabAttachmentChanged(TopTab.SETTINGS, true)
                onDispose { onTabAttachmentChanged(TopTab.SETTINGS, false) }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                CineInteractiveSurface(
                    onClick = { onSelectTab(TopTab.SETTINGS) },
                    shape = RoundedCornerShape(6.dp),
                    containerColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    borderWidth = if (avatarFocused || settingsSelected) 2.dp else 0.dp,
                    borderColor = if (avatarFocused || settingsSelected) Color.White else Color.Transparent,
                    focusedBorderWidth = 2.dp,
                    focusedBorderColor = Color.White,
                    glowColor = Color.Transparent,
                    focusedScale = 1.06f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    cornerRadius = 6.dp,
                    onFocusStateChange = { avatarFocused = it },
                    modifier = Modifier
                        .size(32.dp)
                        .focusRequester(avatarRequester)
                        .focusProperties {
                            this.canFocus = allowFocus
                            up = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = searchRequester
                        }
                ) {
                    val context = LocalContext.current
                    val activeProfileId by CineVaultApplication.instance.libraryStore.activeProfileId.collectAsState()
                    val activeProfile = remember(context, activeProfileId) {
                        ProfileStore(context).load().firstOrNull { it.id == activeProfileId }
                    }
                    val avatarDefaultBrush = remember {
                        Brush.linearGradient(listOf(CineSurfaceMuted, CineCard))
                    }
                    when {
                        activeProfile != null -> CineProfileAvatar(
                            name = activeProfile.name,
                            colorIndex = activeProfile.color,
                            monogramSize = 14.sp,
                            cornerRadius = 6.dp,
                            maxChars = 1,
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(avatarDefaultBrush)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = TopTab.SETTINGS.label,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (avatarFocused) 0.95f else 0.62f),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Center: Clean borderless navigation row (no outer capsule wrapper).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val searchSelected = activeTab == TopTab.SEARCH
                var searchFocused by remember { mutableStateOf(false) }
                DisposableEffect(TopTab.SEARCH) {
                    onTabAttachmentChanged(TopTab.SEARCH, true)
                    onDispose { onTabAttachmentChanged(TopTab.SEARCH, false) }
                }
                CineInteractiveSurface(
                    onClick = { onSelectTab(TopTab.SEARCH) },
                    shape = CircleShape,
                    containerColor = if (searchSelected) selectedPillColor else Color.Transparent,
                    focusedContainerColor = Color.White,
                    borderWidth = 0.dp,
                    borderColor = Color.Transparent,
                    focusedBorderWidth = 0.dp,
                    glowColor = Color.Transparent,
                    focusedScale = 1.03f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    isCircle = true,
                    onFocusStateChange = { searchFocused = it },
                    modifier = Modifier
                        .size(42.dp)
                        .focusRequester(searchRequester)
                        .focusProperties {
                            this.canFocus = allowFocus
                            up = FocusRequester.Cancel
                            left = avatarRequester
                            right = tabFocusRequesters.getValue(centerTabs.first())
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = TopTab.SEARCH.label,
                            tint = when {
                                searchFocused -> Color.Black
                                searchSelected -> Color.White
                                else -> inactiveTint
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                centerTabs.forEachIndexed { index, tab ->
                    val selected = activeTab == tab
                    var tabFocused by remember { mutableStateOf(false) }
                    val requester = tabFocusRequesters.getValue(tab)
                    val leftRequester = if (index == 0) searchRequester else tabFocusRequesters.getValue(centerTabs[index - 1])
                    val rightRequester = if (index == centerTabs.lastIndex) FocusRequester.Cancel else tabFocusRequesters.getValue(centerTabs[index + 1])

                    DisposableEffect(tab) {
                        onTabAttachmentChanged(tab, true)
                        onDispose { onTabAttachmentChanged(tab, false) }
                    }

                    CineInteractiveSurface(
                        onClick = { onSelectTab(tab) },
                        shape = CineShapes.Control,
                        containerColor = if (selected) selectedPillColor else Color.Transparent,
                        focusedContainerColor = Color.White,
                        borderWidth = 0.dp,
                        borderColor = Color.Transparent,
                        focusedBorderWidth = 0.dp,
                        glowColor = Color.Transparent,
                        focusedScale = 1.02f,
                        focusedElevation = 0.dp,
                        restingElevation = 0.dp,
                        isPill = true,
                        onFocusStateChange = { tabFocused = it },
                        modifier = Modifier
                            .height(42.dp)
                            .focusRequester(requester)
                            .focusProperties {
                                this.canFocus = allowFocus
                                up = FocusRequester.Cancel
                                left = leftRequester
                                right = rightRequester
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(42.dp)
                                .padding(horizontal = if (viewport.isCompactWidth) 12.dp else 18.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = when {
                                    tabFocused -> Color.Black
                                    selected -> Color.White
                                    else -> inactiveTint
                                },
                                fontSize = 15.sp,
                                fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                            if (selected && !tabFocused) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                        .width(18.dp)
                                        .height(2.dp)
                                        .clip(CineShapes.Capsule)
                                        .background(CineAccentRed)
                                )
                            }
                        }
                    }
                }
            }

            // Right: Bold red CineVault vector logo mark.
            Image(
                painter = painterResource(id = R.drawable.ic_cinevault_mark),
                contentDescription = "CineVault",
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(36.dp)
            )
        }
    }
}
