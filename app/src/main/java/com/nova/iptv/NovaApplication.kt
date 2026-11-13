package com.nova.iptv

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.nova.iptv.core.perf.CoilConfig
import com.nova.iptv.core.perf.LowRam
import com.nova.iptv.core.perf.PlayerBudget
import com.nova.iptv.core.util.CredentialRedactor
import com.nova.iptv.data.billing.BillingGateway
import com.nova.iptv.data.discovery.TvWatchNextPublisher
import com.nova.iptv.data.epg.EpgRefreshWorker
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.remote.ArtworkEnrichWorker
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.PlaylistUpdateWorker
import com.nova.iptv.data.recordings.RecordingReconcileWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class NovaApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var imageLoader: ImageLoader
    @Inject lateinit var playerBudget: PlayerBudget
    @Inject lateinit var playerManager: PlayerManager
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var passwordVault: PasswordVault
    @Inject lateinit var playlists: PlaylistRepository
    @Inject lateinit var billingGateway: BillingGateway
    @Inject lateinit var tvWatchNextPublisher: TvWatchNextPublisher

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.ERROR)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoader

    override fun onCreate() {
        super.onCreate()
        LowRam.init(this)
        if (BuildConfig.DEBUG) {
            Timber.plant(RedactingDebugTree())
            installStrictMode()
        }
        billingGateway.initialize()
        appScope.launch {
            runCatching { passwordVault.migrateLegacySecrets() }
                .onSuccess { count -> if (count > 0) Timber.i("Migrated %d legacy secret(s) into secure storage", count) }
                .onFailure { Timber.e(it, "Legacy secret migration failed") }
            runCatching { playlists.migrateStalkerMacsToVault() }
                .onSuccess { count -> if (count > 0) Timber.i("Migrated %d Stalker MAC(s) into keystore vault", count) }
                .onFailure { Timber.e(it, "Stalker MAC migration failed") }
            // Remove the legacy showcase catalog from existing installations.
            runCatching { playlists.deletePlaylist("demo") }
            RecordingReconcileWorker.enqueue(this@NovaApplication)
            val s = settings.loadedSettings.filterNotNull().first()
            if (s.lastPlaylistId == "demo") {
                settings.update { it.copy(lastPlaylistId = "", lastChannelId = "", firstRunDone = false) }
            }
            PlaylistUpdateWorker.schedule(this@NovaApplication, s.updateOnStart)
            ArtworkEnrichWorker.schedule(this@NovaApplication)
            if (s.updateEpgOnStart) {
                EpgRefreshWorker.enqueueNow(this@NovaApplication)
            }
        }
        appScope.launch {
            val discoveryEnabled = settings.loadedSettings
                .filterNotNull()
                .map { it.tvHomeContinueWatching && !it.parentalEnabled }
                .distinctUntilChanged()
            combine(discoveryEnabled, playlists.continueWatchingHistory(50)) { enabled, history -> enabled to history }
                .retryWhen { error, attempt ->
                    if (error is CancellationException) return@retryWhen false
                    val retryDelayMs = (1_000L shl attempt.coerceAtMost(6).toInt()).coerceAtMost(60_000L)
                    Timber.w(
                        error,
                        "Android TV Continue Watching observer failed; retrying in %d ms",
                        retryDelayMs,
                    )
                    delay(retryDelayMs)
                    true
                }
                .collectLatest { (enabled, history) ->
                    tvWatchNextPublisher.sync(enabled, history)
                }
        }
        Timber.i("Vesper started on %s / %s  lowRam=%s mem=%dMB", Build.MODEL, Build.DEVICE, LowRam.isLowRam, LowRam.totalMemMb)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            playerManager.releasePreview()
            playerBudget.releasePreview()
            CoilConfig.onTrimMemory(imageLoader, level)
            Timber.w("onTrimMemory level=%d — dropped preview + Coil memory", level)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        playerManager.releasePreview()
        playerManager.releaseMultiView()
        if (playerManager.currentMainPlayer() == null) {
            playerBudget.emergencyReleaseAll()
        }
        imageLoader.memoryCache?.clear()
    }

    private fun installStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }

    private class RedactingDebugTree : Timber.DebugTree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            // Timber has already appended any throwable stack trace to [message].
            // Passing null prevents the original throwable message being appended again.
            super.log(priority, tag, CredentialRedactor.redact(message), null)
        }
    }
}
