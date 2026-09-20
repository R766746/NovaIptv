package com.nova.iptv.data.discovery

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.BaseColumns
import androidx.core.net.toUri
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.nova.iptv.MainActivity
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.nav.PlayTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

object TvWatchNextContract {
    const val ACTION_PLAY = "studio.vesper.player.action.PLAY_WATCH_NEXT"
    const val EXTRA_KIND = "watch_next_kind"
    const val EXTRA_ID = "watch_next_id"
    const val EXTRA_TITLE = "watch_next_title"
    const val EXTRA_RESUME_MS = "watch_next_resume_ms"
}

internal object TvWatchNextLaunchPolicy {
    fun targetFor(kind: String?, id: String?, title: String?, resumeMs: Long): PlayTarget? {
        val safeId = id.orEmpty()
        val safeKind = kind.orEmpty().uppercase()
        if (safeId.isBlank() || (safeKind != "MOVIE" && safeKind != "SERIES")) return null
        val safeTitle = title.orEmpty().take(300)
        val safeResume = resumeMs.coerceAtLeast(0L)
        return if (safeKind == "MOVIE") {
            PlayTarget.vod(id = safeId, title = safeTitle, resumeMs = safeResume)
        } else {
            PlayTarget.episode(id = safeId, title = safeTitle, resumeMs = safeResume)
        }
    }
}

internal data class TvWatchNextEntry(
    val internalId: String,
    val kind: WatchKind,
    val refId: String,
    val title: String,
    val subtitle: String,
    val positionMs: Long,
    val durationMs: Long,
    val engagementMs: Long,
    val artwork: Uri?,
)

internal object TvWatchNextPolicy {
    private const val TWO_MINUTES_MS = 120_000L
    private const val FINISHED_FRACTION = 0.95

    fun entryFor(history: WatchHistory): TvWatchNextEntry? {
        if (history.kind != WatchKind.MOVIE && history.kind != WatchKind.SERIES) return null
        if (history.targetId.isBlank() || history.title.isBlank() || history.durationMs <= 0L) return null
        val position = history.positionMs.coerceIn(0L, history.durationMs)
        val fraction = position.toDouble() / history.durationMs.toDouble()
        if (fraction >= FINISHED_FRACTION) return null
        val started = when (history.kind) {
            WatchKind.MOVIE -> position >= minOf(TWO_MINUTES_MS, history.durationMs * 3L / 100L)
            WatchKind.SERIES -> position >= TWO_MINUTES_MS
            else -> false
        }
        if (!started) return null
        val artwork = runCatching { history.posterUrl.toUri() }
            .getOrNull()
            ?.takeIf { it.scheme.equals("https", true) || it.scheme.equals("http", true) }
        return TvWatchNextEntry(
            internalId = "$INTERNAL_ID_PREFIX${history.kind.name}:${history.targetId}",
            kind = history.kind,
            refId = history.targetId,
            title = history.title,
            subtitle = history.subtitle,
            positionMs = position,
            durationMs = history.durationMs,
            engagementMs = history.watchedAt,
            artwork = artwork,
        )
    }

    const val INTERNAL_ID_PREFIX = "vesper:continue:"
}

/** Keeps Vesper's optional Android TV Continue Watching entries in sync with local history. */
@Singleton
class TvWatchNextPublisher @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val helper = PreviewChannelHelper(appContext)

    suspend fun sync(enabled: Boolean, history: List<WatchHistory>) = withContext(Dispatchers.IO) {
        if (!isTvDevice()) {
            Timber.i("Android TV Continue Watching skipped: device has no Leanback feature")
            return@withContext
        }
        runCatching {
            val desired = if (enabled) {
                history.asSequence()
                    .mapNotNull(TvWatchNextPolicy::entryFor)
                    .sortedByDescending(TvWatchNextEntry::engagementMs)
                    .take(MAX_ENTRIES)
                    .associateBy(TvWatchNextEntry::internalId)
            } else {
                emptyMap()
            }
            val existing = existingRows()
            Timber.i(
                "Android TV Continue Watching sync enabled=%s history=%d desired=%d existing=%d",
                enabled,
                history.size,
                desired.size,
                existing.size,
            )
            existing.forEach { (internalId, programId) ->
                if (internalId !in desired) {
                    resolver.delete(TvContractCompat.buildWatchNextProgramUri(programId), null, null)
                }
            }
            desired.values.forEach { entry ->
                val program = programFor(entry)
                existing[entry.internalId]?.let { id ->
                    helper.updateWatchNextProgram(program, id)
                    Timber.i("Android TV Continue Watching updated provider row id=%d", id)
                } ?: run {
                    val id = helper.publishWatchNextProgram(program)
                    Timber.i("Android TV Continue Watching published provider row id=%d", id)
                }
            }
        }.onFailure { error ->
            // Some TV firmware exposes Leanback without a writable TvProvider.
            // Discovery is optional, so provider failures must never affect playback.
            Timber.w(error, "Android TV Continue Watching sync unavailable")
        }
    }

    private fun isTvDevice(): Boolean =
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private fun existingRows(): Map<String, Long> {
        val rows = linkedMapOf<String, Long>()
        resolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            arrayOf(
                BaseColumns._ID,
                COLUMN_PACKAGE_NAME,
                TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            val packageColumn = cursor.getColumnIndexOrThrow(COLUMN_PACKAGE_NAME)
            val internalIdColumn = cursor.getColumnIndexOrThrow(
                TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            )
            while (cursor.moveToNext()) {
                if (cursor.getString(packageColumn) != appContext.packageName) continue
                val internalId = cursor.getString(internalIdColumn).orEmpty()
                if (internalId.startsWith(TvWatchNextPolicy.INTERNAL_ID_PREFIX)) {
                    rows[internalId] = cursor.getLong(idColumn)
                }
            }
        }
        return rows
    }

    // AndroidX 1.1.0 documents these inherited builder methods as the public
    // Watch Next API, but their base builder still carries a library-group
    // restriction annotation. Keep the suppression at this one adapter seam.
    @SuppressLint("RestrictedApi")
    private fun programFor(entry: TvWatchNextEntry): WatchNextProgram {
        val launchIntent = Intent(appContext, MainActivity::class.java)
            .setAction(TvWatchNextContract.ACTION_PLAY)
            .putExtra(TvWatchNextContract.EXTRA_KIND, entry.kind.name)
            .putExtra(TvWatchNextContract.EXTRA_ID, entry.refId)
            .putExtra(TvWatchNextContract.EXTRA_TITLE, entry.title)
            .putExtra(TvWatchNextContract.EXTRA_RESUME_MS, entry.positionMs)
        return WatchNextProgram.Builder()
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setType(
                if (entry.kind == WatchKind.MOVIE) {
                    TvContractCompat.PreviewPrograms.TYPE_MOVIE
                } else {
                    TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE
                },
            )
            .setInternalProviderId(entry.internalId)
            .setContentId(entry.refId)
            .setTitle(entry.title)
            .setDescription(entry.subtitle.ifBlank { "Continue watching in Vesper" })
            .setIntentUri(launchIntent.toUri(Intent.URI_INTENT_SCHEME).toUri())
            .setLastEngagementTimeUtcMillis(entry.engagementMs)
            .setLastPlaybackPositionMillis(entry.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .setDurationMillis(entry.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .apply { entry.artwork?.let { artwork -> setPosterArtUri(artwork) } }
            .build()
    }

    private companion object {
        const val COLUMN_PACKAGE_NAME = "package_name"
        const val MAX_ENTRIES = 10
    }
}

