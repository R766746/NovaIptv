package com.nova.iptv.benchmark

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.StartupMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Seeds stable local data only in benchmark and baseline-profile target APKs. */
@AndroidEntryPoint
class BenchmarkCatalogReceiver : BroadcastReceiver() {
    @Inject lateinit var database: NovaDatabase
    @Inject lateinit var settings: SettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEED) return

        // The shell broadcast waits for this pending result, so setup remains
        // deterministic without blocking the receiver's main thread while the
        // 10k-row transaction is written.
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { seedCatalog() }
                .onSuccess { result.setResultCode(Activity.RESULT_OK) }
                .onFailure {
                    result.setResultCode(Activity.RESULT_CANCELED)
                    result.setResultData(it.message ?: it.javaClass.simpleName)
                }
            result.finish()
        }
    }

    private suspend fun seedCatalog() {
        database.withTransaction {
            database.playlists().upsert(
                PlaylistEntity(
                    id = PLAYLIST_ID,
                    name = "Benchmark 10k",
                    type = PlaylistType.M3U.name,
                    url = "",
                    username = "",
                    epgUrl = "",
                    userAgent = "",
                    referrer = "",
                    lastUpdate = 0L,
                    autoUpdate = false,
                    updateIntervalHours = 24,
                    enabled = true,
                    sortOrder = 0,
                ),
            )
            if (database.channels().count(PLAYLIST_ID) != CHANNEL_COUNT) {
                database.channels().replacePlaylistChannels(
                    PLAYLIST_ID,
                    List(CHANNEL_COUNT) { offset -> benchmarkChannel(offset + 1) },
                )
            }
        }

        settings.loadedSettings.filterNotNull().first()
        settings.update { current ->
            current.copy(
                firstRunDone = true,
                lastPlaylistId = PLAYLIST_ID,
                lastChannelId = "",
                lastCategory = HomeCategory.LIVE,
                lastGroup = "",
                liveSort = CatalogSort.PROVIDER,
                groupOrderJson = "",
                startupMode = StartupMode.HOME,
                preview = false,
                autoplayPreview = false,
                updateOnStart = false,
                updateEpgOnStart = false,
            )
        }
    }

    private fun benchmarkChannel(number: Int) = ChannelEntity(
        id = "$PLAYLIST_ID-channel-$number",
        playlistId = PLAYLIST_ID,
        number = number,
        name = "Benchmark Channel ${number.toString().padStart(5, '0')}",
        groupName = "Benchmark Group ${((number - 1) / 100) + 1}",
        logoUrl = "",
        logoText = "B${number % 100}",
        logoColor = 0xFF3B82F6.toInt(),
        streamUrl = "https://benchmark.invalid/live/$number.m3u8",
        epgId = "benchmark-$number",
        catchup = false,
        favorite = false,
        hidden = false,
        locked = false,
        userOrder = number,
    )

    companion object {
        const val ACTION_SEED = "studio.vesper.player.action.SEED_BENCHMARK_CATALOG"
        const val PLAYLIST_ID = "benchmark-10k"
        private const val CHANNEL_COUNT = 10_000
    }
}
