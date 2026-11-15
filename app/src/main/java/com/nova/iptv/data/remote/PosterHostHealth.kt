package com.nova.iptv.data.remote

import android.content.Context
import android.content.SharedPreferences
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Which poster image servers are unreachable.
 *
 * Provider catalogs point many posters at their own image servers, and those die. Measured: on
 * one provider 30,000+ of 66,402 movie posters pointed at two hosts; one refused connections and
 * the other timed out after 12 s. With Coil limited to 2 downloads per host and 4 overall on
 * low-RAM TVs, those dead downloads held the slots and working posters waited behind them.
 *
 * A host is dead after [FAILURES_TO_DEAD] connection failures in a row with no success in between.
 * Requests to a dead host fail immediately; one request is let through every [RECHECK_MS] to see
 * whether it came back. Pure logic; [PosterHostHealthStore] persists it across restarts.
 */
class PosterHostLogic(private val now: () -> Long = System::currentTimeMillis) {
    private val failures = ConcurrentHashMap<String, Int>()
    private val deadSince = ConcurrentHashMap<String, Long>()
    private val lastProbe = ConcurrentHashMap<String, Long>()

    fun isDead(host: String): Boolean = deadSince.containsKey(host)

    /** True when a request to [host] should go out (alive, or a dead host's periodic recheck). */
    fun shouldTry(host: String): Boolean {
        if (!isDead(host)) return true
        val t = now()
        val last = lastProbe[host] ?: deadSince[host] ?: 0L
        if (t - last < RECHECK_MS) return false
        lastProbe[host] = t
        return true
    }

    /** Returns true when this success revived a dead host. */
    fun success(host: String): Boolean {
        failures.remove(host)
        lastProbe.remove(host)
        return deadSince.remove(host) != null
    }

    /** Returns true when this failure made [host] dead. */
    fun failure(host: String): Boolean {
        if (isDead(host)) return false
        val count = (failures[host] ?: 0) + 1
        failures[host] = count
        if (count < FAILURES_TO_DEAD) return false
        deadSince[host] = now()
        failures.remove(host)
        return true
    }

    fun deadHosts(): Map<String, Long> = HashMap(deadSince)

    fun restore(dead: Map<String, Long>) {
        deadSince.putAll(dead)
    }

    companion object {
        const val FAILURES_TO_DEAD = 3
        const val RECHECK_MS = 30 * 60_000L
    }
}

/** [PosterHostLogic] kept in SharedPreferences, plus the Coil interceptor that applies it. */
class PosterHostHealthStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("poster_hosts", Context.MODE_PRIVATE)
    val logic = PosterHostLogic()

    init {
        logic.restore(
            prefs.all.mapNotNull { (host, since) -> (since as? Long)?.let { host to it } }.toMap(),
        )
    }

    /** Hosts of poster URLs, as "scheme://host:port", the form stored in [deadHosts]. */
    fun hostOf(url: String): String? = url.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}:${it.port}" }

    fun deadHosts(): Set<String> = logic.deadHosts().keys

    fun isDeadUrl(url: String): Boolean = hostOf(url)?.let(logic::isDead) == true

    private fun persist() {
        prefs.edit().clear().apply {
            logic.deadHosts().forEach { (host, since) -> putLong(host, since) }
        }.apply()
    }

    /** Fails fast for dead hosts and records how each image download went. */
    val interceptor = Interceptor { chain ->
        val request = chain.request()
        val host = hostOf(request.url.toString()) ?: return@Interceptor chain.proceed(request)
        if (!logic.shouldTry(host)) throw IOException("poster host unavailable")
        val response: Response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            // Coil cancels downloads for posters scrolled off screen; that says nothing about the host.
            if (!chain.call().isCanceled() && logic.failure(host)) {
                timber.log.Timber.i("poster image server unreachable, skipping it: %s", host)
                persist()
            }
            throw e
        }
        // Any HTTP answer means the server is up; a missing image is not a dead host.
        if (logic.success(host)) persist()
        response
    }
}
