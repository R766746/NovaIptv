package com.nova.iptv.data.support

import android.content.Context
import com.nova.iptv.domain.support.SupportPromptPolicy
import com.nova.iptv.domain.support.SupportPromptRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Local-only counters for the occasional support reminder. Nothing leaves the device. */
@Singleton
class SupportPromptStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs by lazy { context.getSharedPreferences("support_prompt", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun read() = SupportPromptRecord(
        firstSeenAtMs = prefs.getLong(FIRST_SEEN, 0L),
        playbackCount = prefs.getInt(PLAYBACKS, 0),
        timesShown = prefs.getInt(TIMES_SHOWN, 0),
        lastShownAtMs = prefs.getLong(LAST_SHOWN, 0L),
        optedOut = prefs.getBoolean(OPTED_OUT, false),
    )

    /** Called when the viewer opens something to watch (not on zaps or automatic retries). */
    fun notePlayback() {
        scope.launch {
            val now = System.currentTimeMillis()
            prefs.edit().apply {
                if (!prefs.contains(FIRST_SEEN)) putLong(FIRST_SEEN, now)
                putInt(PLAYBACKS, (prefs.getInt(PLAYBACKS, 0) + 1).coerceAtMost(10_000))
            }.apply()
        }
    }

    /** Starts the 14-day clock on first launch. */
    fun noteAppOpened() {
        scope.launch {
            if (!prefs.contains(FIRST_SEEN)) prefs.edit().putLong(FIRST_SEEN, System.currentTimeMillis()).apply()
        }
    }

    suspend fun shouldShow(nowMs: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) { SupportPromptPolicy.shouldShow(read(), nowMs) }

    /** "Maybe later" or Back: ask once more after the snooze period. */
    fun markShown() {
        scope.launch {
            prefs.edit()
                .putInt(TIMES_SHOWN, prefs.getInt(TIMES_SHOWN, 0) + 1)
                .putLong(LAST_SHOWN, System.currentTimeMillis())
                .apply()
        }
    }

    /** Rated, opened Support, or "Don't ask again". */
    fun optOut() {
        scope.launch { prefs.edit().putBoolean(OPTED_OUT, true).apply() }
    }

    private companion object {
        const val FIRST_SEEN = "first_seen_ms"
        const val PLAYBACKS = "playbacks"
        const val TIMES_SHOWN = "times_shown"
        const val LAST_SHOWN = "last_shown_ms"
        const val OPTED_OUT = "opted_out"
    }
}
