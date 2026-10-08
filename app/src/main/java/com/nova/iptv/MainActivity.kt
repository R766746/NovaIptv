package com.nova.iptv

import android.Manifest
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import android.os.Bundle
import android.content.Intent
import android.graphics.Rect
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.discovery.TvWatchNextContract
import com.nova.iptv.data.discovery.TvWatchNextLaunchPolicy
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.data.recordings.ReminderNotifier
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.nav.NovaNav
import com.nova.iptv.nav.PlayTarget
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerManager: PlayerManager
    @Inject lateinit var reminderNotifier: ReminderNotifier
    @Inject lateinit var reminderRepository: ReminderRepository
    private val reminderLaunch = MutableStateFlow<ReminderLaunch?>(null)
    private val watchNextLaunch = MutableStateFlow<PlayTarget?>(null)
    private val searchLaunch = MutableStateFlow<PlayTarget?>(null)
    private val _pictureInPictureMode = MutableStateFlow(false)
    internal val pictureInPictureMode = _pictureInPictureMode.asStateFlow()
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
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!com.nova.iptv.core.util.isTvDevice(this) && savedInstanceState == null) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        hideSystemBars()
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
            NovaApp(
                reminderLaunch = reminder,
                onReminderConsumed = { reminderLaunch.value = null },
                watchNextLaunch = watchNext,
                onWatchNextConsumed = { watchNextLaunch.value = null },
                searchLaunch = search,
                onSearchConsumed = { searchLaunch.value = null },
            )
        }
        reminderNotifier.ensureChannel()
        requestNotificationPermissionIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reminderLaunch.value = intent.toReminderLaunch()
        watchNextLaunch.value = intent.toWatchNextTarget()
        searchLaunch.value = intent.toSearchTarget()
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

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _pictureInPictureMode.value = isInPictureInPictureMode
    }

    internal fun supportsPlayerPictureInPicture(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    internal fun enterPlayerPictureInPicture(title: String): Boolean {
        if (!supportsPlayerPictureInPicture() || isInPictureInPictureMode) return false
        val sourceRect = Rect().also(window.decorView::getGlobalVisibleRect)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setSourceRectHint(sourceRect)
            .apply {
                if (Build.VERSION.SDK_INT >= 31) {
                    setAutoEnterEnabled(false)
                    setSeamlessResizeEnabled(true)
                }
                if (Build.VERSION.SDK_INT >= 33 && title.isNotBlank()) setTitle(title)
            }
            .build()
        return runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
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
    val isTv = androidx.compose.runtime.remember(context) { com.nova.iptv.core.util.isTvDevice(context) }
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
