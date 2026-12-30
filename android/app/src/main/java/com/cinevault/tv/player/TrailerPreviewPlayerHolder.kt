package com.cinevault.tv.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerSource
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit

/**
 * Inert host container for embedded ExoPlayer / YouTube WebView previews.
 * Ensures D-pad focus and KEYCODE_BACK are never stolen, and isolates AndroidView
 * onRelease cleanup to this container so departing cards cannot detach a shared player
 * that was already moved to a newly focused card.
 */
class NonInteractiveTrailerHost(context: Context) : FrameLayout(context) {
    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = false
        isLongClickable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean = false
    override fun dispatchKeyEventPreIme(event: KeyEvent?): Boolean = false
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean = false
}

/**
 * Wraps an embedded YouTube WebView's WebViewClient on Android 8+ so Chromium renderer crashes
 * or Android TV Low-Memory-Killer evictions never terminate the host CineVault TV app process.
 */
private class CrashSafeTrailerWebViewClient(
    private val delegate: WebViewClient?,
    private val onRendererGone: () -> Unit
) : WebViewClient() {
    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        runCatching { onRendererGone() }
        return true
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        return if (delegate != null) {
            delegate.shouldOverrideUrlLoading(view, request)
        } else {
            super.shouldOverrideUrlLoading(view, request)
        }
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        if (delegate != null) {
            delegate.onPageStarted(view, url, favicon)
        } else {
            super.onPageStarted(view, url, favicon)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        if (delegate != null) {
            delegate.onPageFinished(view, url)
        } else {
            super.onPageFinished(view, url)
        }
    }

    override fun onLoadResource(view: WebView?, url: String?) {
        if (delegate != null) {
            delegate.onLoadResource(view, url)
        } else {
            super.onLoadResource(view, url)
        }
    }

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        return if (delegate != null) {
            delegate.shouldInterceptRequest(view, request)
        } else {
            super.shouldInterceptRequest(view, request)
        }
    }

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        if (delegate != null) {
            delegate.onReceivedError(view, request, error)
        } else {
            super.onReceivedError(view, request, error)
        }
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        if (delegate != null) {
            delegate.onReceivedHttpError(view, request, errorResponse)
        } else {
            super.onReceivedHttpError(view, request, errorResponse)
        }
    }

    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
        if (delegate != null) {
            delegate.onReceivedSslError(view, handler, error)
        } else {
            super.onReceivedSslError(view, handler, error)
        }
    }
}

internal fun installTrailerWebViewCrashGuard(
    root: View?,
    onRendererGone: () -> Unit
) {
    if (root == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
        if (root is WebView) {
            val current = root.webViewClient
            if (current !is CrashSafeTrailerWebViewClient) {
                root.webViewClient = CrashSafeTrailerWebViewClient(current, onRendererGone)
            }
            return
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                installTrailerWebViewCrashGuard(root.getChildAt(i), onRendererGone)
            }
        }
    }
}

/**
 * Holds ONE shared Media3 ExoPlayer instance and ONE shared YouTubePlayerView instance
 * that move between expanded Home row cards, platform showcase cards, and focused poster cards.
 */
@OptIn(UnstableApi::class)
class TrailerPreviewPlayerHolder(
    context: Context,
    private val baseClientProvider: () -> OkHttpClient = { CineVaultApplication.instance.baseOkHttpClient }
) {
    private val appContext = context.applicationContext
    private val audioManager by lazy { appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    private val httpClient: OkHttpClient by lazy {
        baseClientProvider().newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private var exoPlayer: ExoPlayer? = null
    private var exoPlayerListener: Player.Listener? = null
    private var exoPlayerView: PlayerView? = null

    private var youTubePlayerView: YouTubePlayerView? = null
    private var activeYouTubePlayer: YouTubePlayer? = null
    private var youTubeInitializing = false
    private var pendingYouTubeKey: String? = null
    private var currentYouTubeKey: String? = null
    private var currentMuted = false
    private var currentDisableCaptions = false
    private var currentActiveCardKey: String? = null
    private var currentSource: TrailerSource? = null
    private var isPaused = false
    private var isReleased = false
    private val configuredViews = Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    private val _isVideoReady = MutableStateFlow(false)
    val isVideoReady: StateFlow<Boolean> = _isVideoReady.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackEndedCount = MutableStateFlow(0L)
    val playbackEndedCount: StateFlow<Long> = _playbackEndedCount.asStateFlow()

    private val _hasError = MutableStateFlow(false)
    val hasError: StateFlow<Boolean> = _hasError.asStateFlow()

    private val _activeCardKey = MutableStateFlow<String?>(null)
    val activeCardKey: StateFlow<String?> = _activeCardKey.asStateFlow()

    @Suppress("DEPRECATION")
    private val legacyAudioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            // Only mute ExoPlayer DirectStream previews on focus loss. Chromium WebView manages
            // its own Android AudioFocus for YouTube playback; requesting AudioFocus here caused
            // Chromium's own AUDIOFOCUS_GAIN to trigger AUDIOFOCUS_LOSS and self-mute YouTube.
            if (currentSource is TrailerSource.DirectStream) {
                currentMuted = true
                exoPlayer?.volume = 0f
            }
        }
    }

    private var audioFocusRequest: Any? = null

    fun play(
        cardKey: String,
        source: TrailerSource,
        muted: Boolean,
        disableCaptions: Boolean = false
    ) {
        if (isReleased) return
        if (currentActiveCardKey == cardKey && currentSource == source && !_hasError.value) {
            currentDisableCaptions = disableCaptions
            if (isPaused) {
                resume(cardKey, muted, disableCaptions)
            } else {
                setMuted(muted)
                if (disableCaptions) {
                    when (source) {
                        is TrailerSource.DirectStream -> applyExoCaptionsState(true)
                        is TrailerSource.YouTube -> {
                            applyYouTubeCaptionsDisabled()
                            scheduleYouTubeCaptionsVerify()
                        }
                    }
                }
            }
            return
        }
        currentActiveCardKey = cardKey
        currentSource = source
        currentDisableCaptions = disableCaptions
        isPaused = false
        _activeCardKey.value = cardKey
        currentMuted = muted
        _hasError.value = false
        _isVideoReady.value = false
        _isPlaying.value = false

        when (source) {
            is TrailerSource.DirectStream -> {
                stopYouTubeOnly()
                playDirectStream(source.url, muted, disableCaptions)
            }
            is TrailerSource.YouTube -> {
                stopExoOnly()
                playYouTube(source.videoKey, muted)
            }
        }
    }

    fun getOrCreateExoPlayerView(context: Context): PlayerView {
        val player = ensureExoPlayer()
        val view = exoPlayerView ?: PlayerView(context.applicationContext).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
            setKeepContentOnPlayerReset(false)
            this.player = player
            installFocusGuard(this)
        }.also { exoPlayerView = it }
        (view.parent as? ViewGroup)?.removeView(view)
        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        view.subtitleView?.visibility = if (currentDisableCaptions) View.GONE else View.VISIBLE
        view.player = player
        disableFocusRecursively(view)
        return view
    }

    fun getOrCreateYouTubePlayerView(context: Context): YouTubePlayerView {
        val existing = youTubePlayerView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            disableFocusRecursively(existing)
            installTrailerWebViewCrashGuard(existing) { handleYouTubeRenderProcessGone() }
            return existing
        }
        val created = YouTubePlayerView(appContext).apply {
            enableAutomaticInitialization = false
            setBackgroundColor(AndroidColor.TRANSPARENT)
            installFocusGuard(this)
            installTrailerWebViewCrashGuard(this) { handleYouTubeRenderProcessGone() }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.post {
                        installTrailerWebViewCrashGuard(v) { handleYouTubeRenderProcessGone() }
                        flushPendingYouTubeOnAttach(v)
                    }
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            })
        }
        youTubePlayerView = created
        initializeYouTubeView(created, appContext)
        return created
    }

    private fun handleYouTubeRenderProcessGone() {
        if (isReleased) return
        youTubeInitializing = false
        pendingYouTubeKey = null
        currentYouTubeKey = null
        activeYouTubePlayer = null
        val deadView = youTubePlayerView
        youTubePlayerView = null
        if (deadView != null) {
            runCatching { (deadView.parent as? ViewGroup)?.removeView(deadView) }
            runCatching { deadView.release() }
        }
        _isVideoReady.value = false
        _isPlaying.value = false
        _hasError.value = true
    }

    private fun flushPendingYouTubeOnAttach(view: View) {
        if (isReleased || !view.isAttachedToWindow || isPaused) return
        val yt = activeYouTubePlayer ?: return
        val src = currentSource as? TrailerSource.YouTube ?: return
        if (currentActiveCardKey == null) return
        runCatching {
            applyYouTubeMuteState(yt, currentMuted)
            val queued = pendingYouTubeKey
            if (queued != null) {
                currentYouTubeKey = queued
                pendingYouTubeKey = null
                yt.loadVideo(queued, 0f)
            } else if (currentYouTubeKey == src.videoKey && !_isVideoReady.value) {
                yt.play()
            } else if (currentYouTubeKey != src.videoKey) {
                currentYouTubeKey = src.videoKey
                yt.loadVideo(src.videoKey, 0f)
            }
            if (!currentMuted) {
                scheduleYouTubeUnmuteVerify(yt)
            }
            if (currentDisableCaptions) {
                applyYouTubeCaptionsDisabled()
                scheduleYouTubeCaptionsVerify()
            }
        }.onFailure {
            _isVideoReady.value = false
            _isPlaying.value = false
            _hasError.value = true
        }
    }

    private fun installFocusGuard(root: View) {
        disableFocusRecursively(root)
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            if (!isReleased && root.isAttachedToWindow) {
                disableFocusRecursively(root)
            }
        }
        var attachedObserver: ViewTreeObserver? = null
        fun register(v: View) {
            val prev = attachedObserver
            if (prev != null && prev.isAlive) {
                prev.removeOnGlobalLayoutListener(layoutListener)
            }
            val current = v.viewTreeObserver
            if (current.isAlive) {
                current.addOnGlobalLayoutListener(layoutListener)
                attachedObserver = current
            } else {
                attachedObserver = null
            }
        }
        fun unregister(v: View) {
            val prev = attachedObserver
            if (prev != null && prev.isAlive) {
                prev.removeOnGlobalLayoutListener(layoutListener)
            } else {
                val current = v.viewTreeObserver
                if (current.isAlive) {
                    current.removeOnGlobalLayoutListener(layoutListener)
                }
            }
            attachedObserver = null
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (!isReleased) {
                    disableFocusRecursively(v)
                    register(v)
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                unregister(v)
            }
        })
        if (root.isAttachedToWindow && !isReleased) {
            register(root)
        }
    }

    /**
     * Prevents embedded ExoPlayer / YouTube WebView descendants from ever taking Android TV
     * focus or consuming KEYCODE_BACK, including child WebViews attached asynchronously,
     * without overwriting internal ViewGroup.OnHierarchyChangeListener hooks.
     */
    private fun disableFocusRecursively(view: View) {
        runCatching {
            if (view.isFocusable) view.isFocusable = false
            if (view.isFocusableInTouchMode) view.isFocusableInTouchMode = false
            if (view.isClickable) view.isClickable = false
            if (view.isLongClickable) view.isLongClickable = false
            if (view.importantForAccessibility != View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) {
                view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            if (configuredViews.add(view)) {
                view.setOnKeyListener { _, _, _ -> false }
            }
            if (view is WebView) {
                runCatching {
                    if (view.settings.mediaPlaybackRequiresUserGesture) {
                        view.settings.mediaPlaybackRequiresUserGesture = false
                    }
                }
                installTrailerWebViewCrashGuard(view) { handleYouTubeRenderProcessGone() }
            }
            if (view.hasFocus()) {
                view.clearFocus()
            }
            if (view is ViewGroup) {
                if (view.descendantFocusability != ViewGroup.FOCUS_BLOCK_DESCENDANTS) {
                    view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                }
                for (i in 0 until view.childCount) {
                    disableFocusRecursively(view.getChildAt(i))
                }
            }
        }
    }

    private fun initializeYouTubeView(view: YouTubePlayerView, context: Context) {
        if (youTubeInitializing || activeYouTubePlayer != null) return
        youTubeInitializing = true
        val options = IFramePlayerOptions.Builder(context.applicationContext)
            .controls(0)
            .autoplay(1)
            .rel(0)
            .ccLoadPolicy(0)
            .ivLoadPolicy(3)
            .build()

        runCatching {
            view.initialize(
                object : AbstractYouTubePlayerListener() {
                    override fun onReady(youTubePlayer: YouTubePlayer) {
                        youTubeInitializing = false
                        if (isReleased) return
                        activeYouTubePlayer = youTubePlayer
                        runCatching {
                            applyYouTubeMuteState(youTubePlayer, currentMuted)
                            if (currentDisableCaptions) {
                                applyYouTubeCaptionsDisabled()
                            }
                            val queued = pendingYouTubeKey
                            if (queued != null && currentActiveCardKey != null && !isPaused) {
                                currentYouTubeKey = queued
                                pendingYouTubeKey = null
                                youTubePlayer.loadVideo(queued, 0f)
                            }
                        }.onFailure {
                            _hasError.value = true
                        }
                    }

                    override fun onApiChange(youTubePlayer: YouTubePlayer) {
                        if (isReleased) return
                        if (currentDisableCaptions) {
                            applyYouTubeCaptionsDisabled()
                        }
                    }

                    override fun onStateChange(
                        youTubePlayer: YouTubePlayer,
                        state: PlayerConstants.PlayerState
                    ) {
                        if (isReleased) return
                        when (state) {
                            PlayerConstants.PlayerState.PLAYING -> {
                                applyYouTubeMuteState(youTubePlayer, currentMuted)
                                if (!currentMuted) {
                                    scheduleYouTubeUnmuteVerify(youTubePlayer)
                                }
                                if (currentDisableCaptions) {
                                    applyYouTubeCaptionsDisabled()
                                    scheduleYouTubeCaptionsVerify()
                                }
                                if (currentActiveCardKey != null) {
                                    _isVideoReady.value = true
                                    _isPlaying.value = !isPaused
                                }
                            }
                            PlayerConstants.PlayerState.VIDEO_CUED -> {
                                _isPlaying.value = false
                                if (currentActiveCardKey != null && !isPaused) {
                                    runCatching {
                                        applyYouTubeMuteState(youTubePlayer, currentMuted)
                                        if (currentDisableCaptions) {
                                            applyYouTubeCaptionsDisabled()
                                        }
                                        youTubePlayer.play()
                                    }
                                }
                            }
                            PlayerConstants.PlayerState.ENDED -> {
                                _isPlaying.value = false
                                if (currentActiveCardKey != null) {
                                    _playbackEndedCount.value = _playbackEndedCount.value + 1L
                                    runCatching {
                                        youTubePlayer.seekTo(0f)
                                        youTubePlayer.play()
                                    }
                                }
                            }
                            PlayerConstants.PlayerState.PAUSED,
                            PlayerConstants.PlayerState.BUFFERING,
                            PlayerConstants.PlayerState.UNSTARTED -> {
                                _isPlaying.value = false
                            }
                            else -> Unit
                        }
                    }

                    override fun onError(
                        youTubePlayer: YouTubePlayer,
                        error: PlayerConstants.PlayerError
                    ) {
                        youTubeInitializing = false
                        _isVideoReady.value = false
                        _isPlaying.value = false
                        _hasError.value = true
                    }
                },
                options
            )
        }.onFailure {
            youTubeInitializing = false
            _hasError.value = true
        }
    }

    private fun ensureExoPlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        // Small buffer for instant card preview with minimal memory footprint
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 6_000, 500, 1_000)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        // Cap resolution and bitrate for low-bandwidth inline previews
        val trackSelector = DefaultTrackSelector(appContext).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(640, 360)
                .setMaxVideoBitrate(900_000)
                .setForceLowestBitrate(true)
                .build()
        }

        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent("CineVaultTV/1.0 (TrailerPreview)")

        val created = ExoPlayer.Builder(appContext)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                false
            )
            .setReleaseTimeoutMs(2_500L)
            .setDetachSurfaceTimeoutMs(4_000L)
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (isReleased) return
                        when (playbackState) {
                            Player.STATE_READY -> {
                                if (currentActiveCardKey != null) {
                                    _isVideoReady.value = true
                                }
                            }
                            Player.STATE_ENDED -> {
                                _isPlaying.value = false
                                if (currentActiveCardKey != null) {
                                    _playbackEndedCount.value = _playbackEndedCount.value + 1L
                                }
                            }
                            Player.STATE_BUFFERING, Player.STATE_IDLE -> {
                                _isPlaying.value = false
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isReleased) return
                        _isPlaying.value = isPlaying && currentActiveCardKey != null && !isPaused
                    }

                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int
                    ) {
                        if (isReleased) return
                        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && currentActiveCardKey != null) {
                            _playbackEndedCount.value = _playbackEndedCount.value + 1L
                        }
                    }

                    override fun onRenderedFirstFrame() {
                        if (isReleased) return
                        if (currentActiveCardKey != null) {
                            _isVideoReady.value = true
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (isReleased) return
                        _isVideoReady.value = false
                        _isPlaying.value = false
                        _hasError.value = true
                    }
                }
                exoPlayerListener = listener
                addListener(listener)
            }
        exoPlayer = created
        return created
    }

    private fun playDirectStream(url: String, muted: Boolean, disableCaptions: Boolean) {
        val player = runCatching { ensureExoPlayer() }.getOrElse {
            _isVideoReady.value = false
            _hasError.value = true
            return
        }
        syncAudioFocus(muted)
        runCatching {
            applyExoCaptionsState(disableCaptions)
            player.volume = if (muted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            player.playWhenReady = true
            player.prepare()
        }.onFailure {
            _isVideoReady.value = false
            _hasError.value = true
        }
    }

    private fun playYouTube(videoKey: String, muted: Boolean) {
        // Release any ExoPlayer AudioFocus so Chromium WebView can acquire AudioFocus cleanly without conflict
        abandonAudioFocus()
        val player = activeYouTubePlayer
        val view = youTubePlayerView
        if (player == null || view == null || !view.isAttachedToWindow) {
            pendingYouTubeKey = videoKey
            return
        }
        pendingYouTubeKey = null
        runCatching {
            applyYouTubeMuteState(player, muted)
            if (currentYouTubeKey != videoKey) {
                currentYouTubeKey = videoKey
                player.loadVideo(videoKey, 0f)
            } else {
                player.seekTo(0f)
                player.play()
            }
            if (!muted) {
                scheduleYouTubeUnmuteVerify(player)
            }
            if (currentDisableCaptions) {
                applyYouTubeCaptionsDisabled()
                scheduleYouTubeCaptionsVerify()
            }
        }.onFailure {
            _isVideoReady.value = false
            _isPlaying.value = false
            _hasError.value = true
        }
    }

    fun setMuted(muted: Boolean) {
        currentMuted = muted
        when (currentSource) {
            is TrailerSource.DirectStream -> {
                if (currentActiveCardKey != null) {
                    syncAudioFocus(muted)
                }
                exoPlayer?.volume = if (muted) 0f else 1f
            }
            is TrailerSource.YouTube -> {
                abandonAudioFocus()
                activeYouTubePlayer?.let { yt ->
                    applyYouTubeMuteState(yt, muted)
                    if (!muted) scheduleYouTubeUnmuteVerify(yt)
                }
            }
            null -> {
                exoPlayer?.volume = if (muted) 0f else 1f
                activeYouTubePlayer?.let { applyYouTubeMuteState(it, muted) }
            }
        }
    }

    private fun applyYouTubeMuteState(player: YouTubePlayer, muted: Boolean) {
        runCatching {
            if (muted) {
                player.mute()
            } else {
                player.unMute()
                player.setVolume(100)
            }
        }
    }

    private fun scheduleYouTubeUnmuteVerify(player: YouTubePlayer) {
        if (isReleased || currentMuted) return
        val view = youTubePlayerView ?: return
        view.postDelayed({
            if (!isReleased && !currentMuted && !isPaused && currentActiveCardKey != null && activeYouTubePlayer === player) {
                runCatching {
                    player.unMute()
                    player.setVolume(100)
                }
            }
        }, 250L)
    }

    private fun applyExoCaptionsState(disableCaptions: Boolean) {
        exoPlayer?.let { player ->
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disableCaptions)
                .build()
        }
        exoPlayerView?.subtitleView?.visibility = if (disableCaptions) View.GONE else View.VISIBLE
    }

    private fun findWebView(root: View?): WebView? {
        if (root == null) return null
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun applyYouTubeCaptionsDisabled() {
        if (isReleased || !currentDisableCaptions) return
        val webView = findWebView(youTubePlayerView) ?: return
        runCatching {
            webView.evaluateJavascript(DISABLE_YOUTUBE_CAPTIONS_JS, null)
        }
    }

    private fun scheduleYouTubeCaptionsVerify() {
        if (isReleased || !currentDisableCaptions) return
        val view = youTubePlayerView ?: return
        val expectedKey = currentActiveCardKey
        view.postDelayed({
            if (!isReleased && currentDisableCaptions && !isPaused && currentActiveCardKey == expectedKey) {
                applyYouTubeCaptionsDisabled()
            }
        }, 350L)
        view.postDelayed({
            if (!isReleased && currentDisableCaptions && !isPaused && currentActiveCardKey == expectedKey) {
                applyYouTubeCaptionsDisabled()
            }
        }, 900L)
    }

    fun pause(cardKey: String) {
        if (isReleased || currentActiveCardKey != cardKey || isPaused) return
        isPaused = true
        _isPlaying.value = false
        runCatching { exoPlayer?.pause() }
        runCatching { activeYouTubePlayer?.pause() }
        abandonAudioFocus()
    }

    fun resume(
        cardKey: String,
        muted: Boolean = currentMuted,
        disableCaptions: Boolean = currentDisableCaptions
    ) {
        if (isReleased || currentActiveCardKey != cardKey) return
        isPaused = false
        currentMuted = muted
        currentDisableCaptions = disableCaptions
        when (val source = currentSource) {
            is TrailerSource.DirectStream -> {
                syncAudioFocus(muted)
                applyExoCaptionsState(disableCaptions)
                runCatching {
                    exoPlayer?.apply {
                        volume = if (muted) 0f else 1f
                        playWhenReady = true
                        play()
                    }
                }
            }
            is TrailerSource.YouTube -> {
                abandonAudioFocus()
                val yt = activeYouTubePlayer
                if (yt != null) {
                    runCatching {
                        applyYouTubeMuteState(yt, muted)
                        val queued = pendingYouTubeKey
                        if (queued != null) {
                            currentYouTubeKey = queued
                            pendingYouTubeKey = null
                            yt.loadVideo(queued, 0f)
                        } else if (currentYouTubeKey == source.videoKey) {
                            yt.play()
                        } else {
                            currentYouTubeKey = source.videoKey
                            yt.loadVideo(source.videoKey, 0f)
                        }
                        if (!muted) {
                            scheduleYouTubeUnmuteVerify(yt)
                        }
                        if (disableCaptions) {
                            applyYouTubeCaptionsDisabled()
                            scheduleYouTubeCaptionsVerify()
                        }
                    }.onFailure {
                        _isVideoReady.value = false
                        _isPlaying.value = false
                        _hasError.value = true
                    }
                } else {
                    pendingYouTubeKey = source.videoKey
                }
            }
            null -> Unit
        }
    }

    fun pauseForLifecycle(cardKey: String? = null) {
        if (cardKey != null && currentActiveCardKey != cardKey) return
        isPaused = true
        _isPlaying.value = false
        runCatching { exoPlayer?.pause() }
        runCatching { activeYouTubePlayer?.pause() }
        abandonAudioFocus()
    }

    fun stopAndDetachIf(predicate: (String) -> Boolean) {
        val active = currentActiveCardKey ?: return
        if (predicate(active)) {
            stopAndDetach(active)
        }
    }

    fun stopAndDetach(
        cardKey: String? = null,
        releaseExoPlayer: Boolean = false,
        releaseYouTubePlayer: Boolean = false
    ) {
        if (cardKey != null && currentActiveCardKey != cardKey) return
        currentActiveCardKey = null
        currentSource = null
        currentDisableCaptions = false
        isPaused = false
        _activeCardKey.value = null
        pendingYouTubeKey = null
        _isVideoReady.value = false
        _isPlaying.value = false
        _hasError.value = false
        stopExoOnly(releaseExoPlayer = releaseExoPlayer)
        stopYouTubeOnly(releaseYouTubePlayer = releaseYouTubePlayer)
        abandonAudioFocus()
    }

    private fun stopExoOnly(releaseExoPlayer: Boolean = false) {
        if (releaseExoPlayer) {
            val player = exoPlayer
            exoPlayer = null
            val listener = exoPlayerListener
            exoPlayerListener = null
            if (player != null) {
                if (listener != null) {
                    runCatching { player.removeListener(listener) }
                }
                runCatching {
                    player.playWhenReady = false
                    player.stop()
                    player.clearMediaItems()
                    player.release()
                }
            }
            exoPlayerView?.player = null
            (exoPlayerView?.parent as? ViewGroup)?.removeView(exoPlayerView)
            exoPlayerView = null
        } else {
            runCatching {
                exoPlayer?.apply {
                    playWhenReady = false
                    stop()
                    clearMediaItems()
                    volume = 0f
                }
            }
            (exoPlayerView?.parent as? ViewGroup)?.removeView(exoPlayerView)
        }
    }

    private fun stopYouTubeOnly(releaseYouTubePlayer: Boolean = false) {
        pendingYouTubeKey = null
        currentYouTubeKey = null
        runCatching {
            activeYouTubePlayer?.apply {
                mute()
                pause()
            }
        }
        runCatching { (youTubePlayerView?.parent as? ViewGroup)?.removeView(youTubePlayerView) }
        if (releaseYouTubePlayer) {
            youTubeInitializing = false
            activeYouTubePlayer = null
            val view = youTubePlayerView
            youTubePlayerView = null
            runCatching { view?.release() }
        }
    }

    private fun syncAudioFocus(muted: Boolean) {
        if (muted) {
            abandonAudioFocus()
        } else {
            requestTransientAudioFocus()
        }
    }

    private fun requestTransientAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AndroidAudioAttributes.Builder()
                .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
                .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(legacyAudioFocusListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                legacyAudioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (audioFocusRequest as? AudioFocusRequest)?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(legacyAudioFocusListener)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopAndDetach(releaseExoPlayer = true)
        activeYouTubePlayer = null
        runCatching { youTubePlayerView?.release() }
        youTubePlayerView = null
        configuredViews.clear()
        abandonAudioFocus()
    }

    private companion object {
        private const val DISABLE_YOUTUBE_CAPTIONS_JS =
            "(function(){" +
                "try{" +
                    "if(typeof player!=='undefined'&&player!==null){" +
                        "if(typeof player.unloadModule==='function'){" +
                            "player.unloadModule('captions');" +
                            "player.unloadModule('cc');" +
                        "}" +
                        "if(typeof player.setOption==='function'){" +
                            "player.setOption('captions','track',{});" +
                            "player.setOption('cc','track',{});" +
                        "}" +
                    "}" +
                    "var iframes=document.querySelectorAll('iframe');" +
                    "for(var i=0;i<iframes.length;i++){" +
                        "var w=iframes[i].contentWindow;" +
                        "if(w&&typeof w.postMessage==='function'){" +
                            "w.postMessage('{\"event\":\"command\",\"func\":\"unloadModule\",\"args\":[\"captions\"]}','*');" +
                            "w.postMessage('{\"event\":\"command\",\"func\":\"unloadModule\",\"args\":[\"cc\"]}','*');" +
                            "w.postMessage('{\"event\":\"command\",\"func\":\"setOption\",\"args\":[\"captions\",\"track\",{}]}','*');" +
                            "w.postMessage('{\"event\":\"command\",\"func\":\"setOption\",\"args\":[\"cc\",\"track\",{}]}','*');" +
                        "}" +
                    "}" +
                "}catch(e){}" +
            "})();"
    }
}
