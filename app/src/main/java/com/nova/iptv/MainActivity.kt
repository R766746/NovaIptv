package com.nova.iptv

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.data.recordings.ReminderNotifier
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.nav.NovaNav
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerManager: PlayerManager
    @Inject lateinit var reminderNotifier: ReminderNotifier
    @Inject lateinit var reminderRepository: ReminderRepository
    private val reminderLaunch = MutableStateFlow<ReminderLaunch?>(null)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) lifecycleScope.launch { reminderRepository.reconcile() }
    }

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
        reminderNotifier.ensureChannel()
        requestNotificationPermissionIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reminderLaunch.value = intent.toReminderLaunch()
    }

    override fun onStop() {
        super.onStop()
        playerManager.onActivityStop(isChangingConfigurations)
        if (!isChangingConfigurations) {
            playerManager.releasePreview()
            playerManager.releaseMultiView()
        }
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

@androidx.compose.runtime.Composable
fun NovaApp(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
) {
    NovaNav(reminderLaunch = reminderLaunch, onReminderConsumed = onReminderConsumed)
}
