package com.nova.iptv.data.remote

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Titles whose poster was looked up recently, so a title no source knows is not looked up again on
 * every pass. (The old batch always took the first 30 poster-less titles in catalog order, so the
 * same unfindable titles were retried forever and the rest never got a turn.)
 *
 * Kept in a small append-only file of "id<TAB>epochMillis" lines; entries older than [forgetMs]
 * are dropped when the file is loaded, and the file is rewritten when it has grown well past the
 * live entries.
 */
class ArtworkAttempts(
    private val file: File,
    private val now: () -> Long = System::currentTimeMillis,
    private val forgetMs: Long = RETRY_AFTER_MS,
) {
    private val tried = ConcurrentHashMap<String, Long>()
    @Volatile private var loaded = false

    fun recentlyTried(id: String): Boolean {
        load()
        val at = tried[id] ?: return false
        return now() - at < forgetMs
    }

    @Synchronized
    fun markTried(id: String) {
        load()
        val t = now()
        tried[id] = t
        runCatching { file.parentFile?.mkdirs(); file.appendText("$id\t$t\n") }
    }

    @Synchronized
    private fun load() {
        if (loaded) return
        loaded = true
        val lines = runCatching { if (file.exists()) file.readLines() else emptyList() }.getOrDefault(emptyList())
        val cutoff = now() - forgetMs
        lines.forEach { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@forEach
            val at = line.substring(tab + 1).toLongOrNull() ?: return@forEach
            if (at >= cutoff) tried[line.substring(0, tab)] = at
        }
        if (lines.size > 2 * tried.size + 100) {
            runCatching { file.writeText(tried.entries.joinToString("") { "${it.key}\t${it.value}\n" }) }
        }
    }

    companion object {
        const val RETRY_AFTER_MS = 14L * 24 * 60 * 60 * 1000
    }
}
