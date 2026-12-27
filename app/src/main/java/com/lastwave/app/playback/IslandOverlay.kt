package com.lastwave.app.playback

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lastwave.app.ui.common.ArtworkViewModel
import com.lastwave.app.ui.common.LocalArtworkViewModel
import com.lastwave.app.ui.player.FloatingIsland
import com.lastwave.app.util.AppVisibility
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The floating island over other apps (Settings -> Floating Island ->
 * "Show over other apps").
 *
 * While a song is playing and R2 Music is in the background, the same
 * in-app island pill/card is drawn in a TYPE_APPLICATION_OVERLAY window
 * anchored at the camera / punch-hole area, with the user's size and
 * position customization applied. Bringing the app forward hides the
 * overlay (the in-app island takes over), pausing hides it, and without
 * the system "Display over other apps" grant it simply never appears —
 * the Settings row says so honestly instead of pretending.
 *
 * The window is only as wide as the expanded card and only as tall as the
 * current island state, so touches elsewhere reach the app underneath.
 * No backdrop capture is used, so the island can never sample its own
 * layer (the v2.2.3 crash class).
 */
internal class IslandOverlayController(private val service: MusicPlaybackService) {

    private var job: Job? = null
    private var composeView: ComposeView? = null
    private var lifecycleRegistry: LifecycleRegistry? = null
    private var expanded = false
    private var lastScale = 1f
    private var lastOffsetXDp = 0f
    private var lastOffsetYDp = 0f

    // ArtworkImage falls back to hiltViewModel() without this local, which
    // has no Hilt context inside an overlay window. The service already
    // injects both dependencies, so hand the island a real instance.
    private val artworkViewModel by lazy {
        ArtworkViewModel(service.artworkRepository, service.networkMonitor)
    }

    fun start() {
        if (job != null) return
        job = service.scope.launch {
            // The ticker re-checks the overlay permission grant, which can
            // change in system settings without any flow here emitting.
            val ticker = flow {
                while (true) {
                    emit(Unit)
                    delay(2_000L)
                }
            }
            combine(
                service.musicPlayer.stateWithoutProgress,
                service.settingsPreferences.settings,
                AppVisibility.visibleFlow,
                service.trackLikeController.likedTrackKeys,
                ticker,
            ) { state, settings, appVisible, likedKeys, _ ->
                OverlayInput(state, settings, appVisible, likedKeys)
            }
                .distinctUntilChanged { old, new ->
                    old.state.current == new.state.current &&
                        old.state.isPlaying == new.state.isPlaying &&
                        old.state.repeatMode == new.state.repeatMode &&
                        old.appVisible == new.appVisible &&
                        old.likedKeys == new.likedKeys &&
                        old.settings.floatingIslandEnabled == new.settings.floatingIslandEnabled &&
                        old.settings.islandOverlayEnabled == new.settings.islandOverlayEnabled &&
                        old.settings.floatingIslandScale == new.settings.floatingIslandScale &&
                        old.settings.floatingIslandOffsetXDp == new.settings.floatingIslandOffsetXDp &&
                        old.settings.floatingIslandOffsetYDp == new.settings.floatingIslandOffsetYDp
                }
                .collect { input -> update(input) }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        hide()
    }

    private data class OverlayInput(
        val state: MusicPlayerState,
        val settings: com.lastwave.app.data.local.MiscSettings,
        val appVisible: Boolean,
        val likedKeys: Set<String>,
    )

    private fun update(input: OverlayInput) {
        val settings = input.settings
        val track = input.state.current
        val shouldShow = settings.floatingIslandEnabled &&
            settings.islandOverlayEnabled &&
            !input.appVisible &&
            input.state.isPlaying &&
            track != null &&
            !service.isCarMode() &&
            Settings.canDrawOverlays(service)
        if (!shouldShow || track == null) {
            hide()
            return
        }
        lastScale = settings.floatingIslandScale
        lastOffsetXDp = settings.floatingIslandOffsetXDp
        lastOffsetYDp = settings.floatingIslandOffsetYDp
        if (composeView == null) {
            show(input, track)
        } else {
            // Track / like / repeat changes recompose through the flows the
            // content collects; size and position need a window relayout.
            relayout()
            refreshContent(input, track)
        }
    }

    private fun show(input: OverlayInput, track: PlayableTrack) {
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return
        val owner = OverlayOwner()
        lifecycleRegistry = owner.lifecycleRegistry
        val view = ComposeView(service)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
        composeView = view
        refreshContent(input, track, owner)
        runCatching {
            windowManager.addView(view, layoutParams())
            owner.lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }.onFailure {
            android.util.Log.w("IslandOverlay", "Overlay window failed", it)
            composeView = null
            lifecycleRegistry = null
        }
    }

    private fun refreshContent(
        input: OverlayInput,
        track: PlayableTrack,
        owner: OverlayOwner? = null,
    ) {
        val view = composeView ?: return
        val settings = input.settings
        val state = input.state
        val isLiked = service.trackLikeController.isLiked(track, input.likedKeys)
        val backOwner = owner ?: currentBackOwner ?: return
        view.setContent {
            CompositionLocalProvider(
                LocalArtworkViewModel provides artworkViewModel,
                LocalOnBackPressedDispatcherOwner provides backOwner,
            ) {
                Box(Modifier.fillMaxSize()) {
                    FloatingIsland(
                        track = track,
                        isPlaying = state.isPlaying,
                        repeatMode = state.repeatMode,
                        isLiked = isLiked,
                        progressState = service.musicPlayer.progressState,
                        islandScale = settings.floatingIslandScale,
                        // Horizontal position moves the window itself;
                        // applying it inside too would double the offset.
                        islandOffsetXDp = 0f,
                        islandOffsetYDp = settings.floatingIslandOffsetYDp,
                        applyCameraHorizontalShift = false,
                        onExpandedChange = { isExpanded ->
                            if (expanded != isExpanded) {
                                expanded = isExpanded
                                relayout()
                            }
                        },
                        onTogglePlayPause = service.musicPlayer::togglePlayPause,
                        onPrevious = service.musicPlayer::previous,
                        onNext = service.musicPlayer::next,
                        onSeek = service.musicPlayer::seekTo,
                        onToggleLike = {
                            service.scope.launch {
                                runCatching { service.trackLikeController.toggle(track) }
                            }
                        },
                        onCycleRepeat = service.musicPlayer::cycleRepeatMode,
                    )
                }
            }
        }
        if (owner != null) currentBackOwner = owner
    }

    private var currentBackOwner: OverlayOwner? = null

    /** Punch-hole camera rect in display pixels, or null when unknown. */
    private fun cutoutRect(): android.graphics.Rect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE)
            as? WindowManager ?: return null
        val rects = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowManager.currentWindowMetrics.windowInsets.displayCutout
                    ?.boundingRects
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.cutout?.boundingRects
            }
        }.getOrNull().orEmpty()
        return rects.filter { it.top <= it.height() * 2 }.minByOrNull { it.top }
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        val density = service.resources.displayMetrics.density
        val screenWidthDp = service.resources.displayMetrics.widthPixels / density
        val cardWidthDp = minOf(364f * lastScale, screenWidthDp - 12f)
        val islandHeightDp = if (expanded) 248f * lastScale else 38f * lastScale
        // Camera anchor (same as in-app): pill centres on the punch-hole;
        // user offsets apply on top. Height covers anchor + offset + island
        // + breathing room for the expand spring overshoot.
        val rect = cutoutRect()
        val anchorTopDp = if (rect != null && rect.height() > 0) {
            (rect.exactCenterY() / density - 19f * lastScale).coerceAtLeast(2f)
        } else {
            6f
        }
        val cameraShiftDp = if (rect != null && rect.height() > 0) {
            (rect.exactCenterX() -
                service.resources.displayMetrics.widthPixels / 2f) / density
        } else {
            0f
        }
        val heightDp = anchorTopDp + lastOffsetYDp.coerceAtLeast(0f) +
            islandHeightDp + 28f
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            (cardWidthDp * density).roundToInt(),
            (heightDp * density).roundToInt(),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = ((cameraShiftDp + lastOffsetXDp) * density).roundToInt()
            y = 0
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
    }

    private fun relayout() {
        val view = composeView ?: return
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return
        runCatching { windowManager.updateViewLayout(view, layoutParams()) }
    }

    private fun hide() {
        val view = composeView ?: return
        composeView = null
        expanded = false
        runCatching { lifecycleRegistry?.currentState = Lifecycle.State.DESTROYED }
        lifecycleRegistry = null
        currentBackOwner = null
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        runCatching { windowManager?.removeView(view) }
    }

    /** Minimal lifecycle/saved-state/view-model owners for the overlay window. */
    private class OverlayOwner :
        LifecycleOwner,
        SavedStateRegistryOwner,
        ViewModelStoreOwner,
        OnBackPressedDispatcherOwner {
        val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry
        override val viewModelStore: ViewModelStore = ViewModelStore()
        override val onBackPressedDispatcher: OnBackPressedDispatcher =
            OnBackPressedDispatcher()

        init {
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }
}
