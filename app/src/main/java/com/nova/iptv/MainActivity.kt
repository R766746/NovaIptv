package com.nova.iptv

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.data.recordings.ReminderWorker
import com.nova.iptv.nav.NovaNav
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerManager: PlayerManager
    private val reminderLaunch = MutableStateFlow<ReminderLaunch?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reminderLaunch.value = intent.toReminderLaunch()
        enableEdgeToEdge()
        hideSystemBars()
        lifecycleScope.launch {
            playerManager.preferredDisplayModeId.collect { modeId ->
                if (Build.VERSION.SDK_INT >= 23 && window.attributes.preferredDisplayModeId != modeId) {
                    window.attributes = window.attributes.apply { preferredDisplayModeId = modeId }
                }
            }
        }
        setContent {
            val reminder by reminderLaunch.collectAsState()
            NovaApp(reminderLaunch = reminder, onReminderConsumed = { reminderLaunch.value = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reminderLaunch.value = intent.toReminderLaunch()
    }

    override fun onStop() {
        super.onStop()
        playerManager.onActivityStop(isChangingConfigurations)
        if (!isChangingConfigurations && !isInPictureInPictureMode) {
            playerManager.releasePreview()
            playerManager.releaseMultiView()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playerManager.setPip(isInPictureInPictureMode)
    }

    /** Explicit in-app action only. Do not call from onUserLeaveHint. */
    fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

private fun Intent?.toReminderLaunch(): ReminderLaunch? {
    if (this?.action != ReminderWorker.ACTION_REMINDER) return null
    val channelId = getStringExtra(ReminderWorker.EXTRA_CHANNEL_ID).orEmpty()
    if (channelId.isBlank()) return null
    return ReminderLaunch(
        channelId = channelId,
        programId = getStringExtra(ReminderWorker.EXTRA_PROGRAM_ID).orEmpty(),
        playNow = getBooleanExtra(ReminderWorker.EXTRA_PLAY_NOW, false),
    )
}

@androidx.compose.runtime.Composable
fun NovaApp(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
) {
    NovaNav(reminderLaunch = reminderLaunch, onReminderConsumed = onReminderConsumed)
}
