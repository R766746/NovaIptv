package com.nova.iptv

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nova.iptv.core.util.isTvDevice
import com.nova.iptv.data.discovery.TvWatchNextContract
import com.nova.iptv.data.discovery.TvWatchNextLaunchPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.PipPolicy
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.PlayerMediaSessionController
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.data.recordings.ReminderNotifier
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.nav.NovaNav
import com.nova.iptv.nav.PlayTarget
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerManager: PlayerManager
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var reminderNotifier: ReminderNotifier
    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var artworkEnrichment: com.nova.iptv.data.remote.ArtworkEnrichment
    private val reminderLaunch = MutableStateFlow<ReminderLaunch?>(null)
    private val watchNextLaunch = MutableStateFlow<PlayTarget?>(null)
    private val searchLaunch = MutableStateFlow<PlayTarget?>(null)
    private val _pictureInPictureMode = MutableStateFlow(false)
    internal val pictureInPictureMode = _pictureInPictureMode.asStateFlow()

    private var mediaSessionController: PlayerMediaSessionController? = null
    private var pipReceiverRegistered = false
    private var pipPlayerScreenActive = false
    private var pipPlaying = false
    private var pipBuffering = false
    private var pipTitle: String = ""
    private var pipAspect: Rational = Rational(16, 9)

    private val pipControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_TOGGLE_PLAY) return
            val player = playerManager.attachablePlayer() ?: return
            val nextPlaying = if (player.isPlaying) {
                player.pause()
                false
            } else {
                player.play()
                true
            }
            pipPlaying = nextPlaying
            mediaSessionController?.update(
                active = pipPlayerScreenActive || isInPictureInPictureMode,
                playing = nextPlaying,
                buffering = pipBuffering,
                title = pipTitle,
                positionMs = runCatching { player.currentPosition }.getOrDefault(0L),
            )
            refreshPictureInPictureParams()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) lifecycleScope.launch { reminderRepository.reconcile() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reminderLaunch.value = intent.toReminderLaunch()
        watchNextLaunch.value = intent.toWatchNextTarget()
        searchLaunch.value = intent.toSearchTarget()
        enableEdgeToEdge()
        if (isTvDevice(this)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hideSystemBars()
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            showSystemBars()
        }
        mediaSessionController = PlayerMediaSessionController(
            context = this,
            playerManager = playerManager,
            seekStepMsProvider = { settingsRepository.settings.value.seekStepSec.coerceIn(5, 120) * 1_000L },
        )
        runCatching {
            ContextCompat.registerReceiver(
                this,
                pipControlReceiver,
                IntentFilter(ACTION_PIP_TOGGLE_PLAY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            pipReceiverRegistered = true
        }
        lifecycleScope.launch {
            playerManager.preferredDisplayModeId.collect { modeId ->
                if (Build.VERSION.SDK_INT >= 23 && window.attributes.preferredDisplayModeId != modeId) {
                    window.attributes = window.attributes.apply { preferredDisplayModeId = modeId }
                }
            }
        }
        setContent {
            val reminder by reminderLaunch.collectAsStateWithLifecycle()
            val watchNext by watchNextLaunch.collectAsStateWithLifecycle()
            val search by searchLaunch.collectAsStateWithLifecycle()
            // Poster cards on any screen can ask for a missing or broken poster to be looked up.
            val posterRepair = androidx.compose.runtime.remember {
                object : com.nova.iptv.ui.components.PosterRepair {
                    override fun isDead(url: String) = artworkEnrichment.isDeadPoster(url)
                    override fun request(vodId: String) {
                        artworkEnrichment.request(vodId)
                    }
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.nova.iptv.ui.components.LocalPosterRepair provides posterRepair,
            ) {
                NovaApp(
                    reminderLaunch = reminder,
                    onReminderConsumed = { reminderLaunch.value = null },
                    watchNextLaunch = watchNext,
                    onWatchNextConsumed = { watchNextLaunch.value = null },
                    searchLaunch = search,
                    onSearchConsumed = { searchLaunch.value = null },
                )
            }
        }
        reminderNotifier.ensureChannel()
        requestNotificationPermissionIfNeeded()
    }

    /**
     * A D-pad move whose fixed target (a `focusProperties` destination) is not on screen — for
     * example a card scrolled out of a lazy row — throws inside Compose and closed the app. Drop
     * that one key press instead; focus stays where it was.
     * (androidx.core marks its override restricted; overriding the platform Activity method is fine.)
     */
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        try {
            super.dispatchKeyEvent(event)
        } catch (e: IllegalStateException) {
            if (!com.nova.iptv.nav.FocusJumpGuard.isMissingFocusTarget(e)) throw e
            timber.log.Timber.w("Ignored a D-pad move to a focus target that is not on screen (key %d)", event.keyCode)
            true
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reminderLaunch.value = intent.toReminderLaunch()
        watchNextLaunch.value = intent.toWatchNextTarget()
        searchLaunch.value = intent.toSearchTarget()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            PipPolicy.shouldAutoEnterPip(
                supportsPip = supportsPlayerPictureInPicture(),
                isTv = isTvDevice(this),
                playerScreenActive = pipPlayerScreenActive,
                isPlaying = pipPlaying,
            )
        ) {
            enterPlayerPictureInPicture(pipTitle)
        }
    }

    override fun onStart() {
        super.onStart()
        playerManager.onActivityStart(inPip = isInPictureInPictureMode)
    }

    override fun onStop() {
        super.onStop()
        // Entering explicit PiP also stops the Activity on some TV firmware.
        // Treat it like a configuration transition so the main player continues.
        playerManager.onActivityStop(isChangingConfigurations || isInPictureInPictureMode)
        if (!isChangingConfigurations) {
            playerManager.releasePreview()
            playerManager.releaseMultiView()
        }
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipControlReceiver) }
            pipReceiverRegistered = false
        }
        mediaSessionController?.release()
        mediaSessionController = null
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _pictureInPictureMode.value = isInPictureInPictureMode
        if (!isInPictureInPictureMode && !isTvDevice(this)) {
            if (pipPlayerScreenActive) hideSystemBars() else showSystemBars()
        }
    }

    internal fun setPlayerImmersiveMode(immersive: Boolean) {
        if (isTvDevice(this)) return
        if (immersive) hideSystemBars() else showSystemBars()
    }

    internal fun setPlayerKeepScreenOn(keepOn: Boolean) {
        if (isTvDevice(this)) return
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    internal fun updatePlayerSessionAndPip(
        active: Boolean,
        playing: Boolean,
        buffering: Boolean,
        title: String,
        videoWidth: Int = 0,
        videoHeight: Int = 0,
        positionMs: Long = 0L,
    ) {
        pipPlayerScreenActive = active
        pipPlaying = playing
        pipBuffering = buffering
        pipTitle = title
        val (num, den) = PipPolicy.clampedRationalComponents(videoWidth, videoHeight)
        pipAspect = Rational(num, den)
        mediaSessionController?.update(
            active = active || isInPictureInPictureMode,
            playing = playing,
            buffering = buffering,
            title = title,
            positionMs = positionMs,
        )
        refreshPictureInPictureParams()
    }

    internal fun supportsPlayerPictureInPicture(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    internal fun enterPlayerPictureInPicture(title: String): Boolean {
        if (!supportsPlayerPictureInPicture() || isInPictureInPictureMode) return false
        if (title.isNotBlank()) pipTitle = title
        val params = buildPictureInPictureParams(pipTitle)
        return runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
    }

    private fun refreshPictureInPictureParams() {
        if (!supportsPlayerPictureInPicture()) return
        runCatching { setPictureInPictureParams(buildPictureInPictureParams(pipTitle)) }
    }

    private fun buildPictureInPictureParams(title: String): PictureInPictureParams {
        val sourceRect = Rect().also(window.decorView::getGlobalVisibleRect)
        val actionLabel = getString(if (pipPlaying) R.string.player_pause else R.string.play)
        val iconRes = if (pipPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_TOGGLE_PLAY,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(this, iconRes),
            actionLabel,
            actionLabel,
            toggleIntent,
        )
        val autoEnter = PipPolicy.shouldAutoEnterPip(
            supportsPip = supportsPlayerPictureInPicture(),
            isTv = isTvDevice(this),
            playerScreenActive = pipPlayerScreenActive,
            isPlaying = pipPlaying,
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(pipAspect)
            .setSourceRectHint(sourceRect)
            .setActions(listOf(playPauseAction))
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(autoEnter)
                    setSeamlessResizeEnabled(true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && title.isNotBlank()) {
                    setTitle(title)
                }
            }
            .build()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun showSystemBars() {
        // The shared theme sets android:windowFullscreen for TV; that legacy flag keeps the
        // status bar hidden on phones even after the insets controller shows it.
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return

        val preferences = getSharedPreferences(PERMISSION_PREFERENCES, Context.MODE_PRIVATE)
        if (preferences.getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, false)) return
        preferences.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        private const val PERMISSION_PREFERENCES = "runtime_permission_prompts"
        private const val KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
        private const val ACTION_PIP_TOGGLE_PLAY = "com.nova.iptv.action.PIP_TOGGLE_PLAY"
        private const val REQUEST_PIP_TOGGLE_PLAY = 4108
    }
}

private fun Intent?.toReminderLaunch(): ReminderLaunch? {
    if (this?.action != ReminderNotifier.ACTION_REMINDER) return null
    val channelId = getStringExtra(ReminderNotifier.EXTRA_CHANNEL_ID).orEmpty()
    if (channelId.isBlank()) return null
    return ReminderLaunch(
        channelId = channelId,
        programId = getStringExtra(ReminderNotifier.EXTRA_PROGRAM_ID).orEmpty(),
        playNow = getBooleanExtra(ReminderNotifier.EXTRA_PLAY_NOW, false),
    )
}

private fun Intent?.toWatchNextTarget(): PlayTarget? {
    if (this?.action != TvWatchNextContract.ACTION_PLAY) return null
    return TvWatchNextLaunchPolicy.targetFor(
        kind = getStringExtra(TvWatchNextContract.EXTRA_KIND),
        id = getStringExtra(TvWatchNextContract.EXTRA_ID),
        title = getStringExtra(TvWatchNextContract.EXTRA_TITLE),
        resumeMs = getLongExtra(TvWatchNextContract.EXTRA_RESUME_MS, 0L),
    )
}

private fun Intent?.toSearchTarget(): PlayTarget? {
    if (this == null) return null
    if (action == Intent.ACTION_VIEW) {
        val dataUri = data ?: return null
        val pathSegment = dataUri.lastPathSegment ?: return null
        return when {
            pathSegment.startsWith("channel:") -> PlayTarget.live(pathSegment.removePrefix("channel:"))
            pathSegment.startsWith("movie:") -> PlayTarget.vod(pathSegment.removePrefix("movie:"))
            pathSegment.startsWith("series:") -> PlayTarget.episode(pathSegment.removePrefix("series:"))
            pathSegment.startsWith("vod:") -> PlayTarget.vod(pathSegment.removePrefix("vod:"))
            else -> PlayTarget.live(pathSegment)
        }
    }
    return null
}

@androidx.compose.runtime.Composable
fun NovaApp(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
    watchNextLaunch: PlayTarget? = null,
    onWatchNextConsumed: () -> Unit = {},
    searchLaunch: PlayTarget? = null,
    onSearchConsumed: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = androidx.compose.runtime.remember(context) { isTvDevice(context) }
    if (isTv) {
        NovaNav(
            reminderLaunch = reminderLaunch,
            onReminderConsumed = onReminderConsumed,
            watchNextLaunch = watchNextLaunch,
            onWatchNextConsumed = onWatchNextConsumed,
            searchLaunch = searchLaunch,
            onSearchConsumed = onSearchConsumed,
        )
    } else {
        com.nova.iptv.nav.MobileNavHost(
            reminderLaunch = reminderLaunch,
            onReminderConsumed = onReminderConsumed,
            watchNextLaunch = watchNextLaunch,
            onWatchNextConsumed = onWatchNextConsumed,
            searchLaunch = searchLaunch,
            onSearchConsumed = onSearchConsumed,
        )
    }
}
