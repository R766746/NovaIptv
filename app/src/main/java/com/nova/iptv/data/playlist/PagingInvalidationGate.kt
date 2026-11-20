package com.nova.iptv.data.playlist

import androidx.paging.PagingSource
import androidx.paging.PagingState

/**
 * Holds back "the table changed" for a paged list while the screen that shows it is in the
 * background, and delivers it when the screen is back.
 *
 * A paged list that is invalidated while nobody is collecting it does not reload until it is shown
 * again, and then it starts from nothing: Back from a title page showed the Movies grid empty with a
 * spinner (about 1.4 s for 66,504 movies on the Onn) whenever the catalog had been written meanwhile
 * (the title page's details, poster repair). Held back, Back shows the grid from its cache at once,
 * and the reload then swaps the rows in place.
 *
 * Open by default, so a list nobody gates behaves exactly as before.
 */
class PagingInvalidationGate {
    private val lock = Any()
    private var open = true
    private val held = ArrayList<() -> Unit>()

    /** Opens or closes the gate; opening delivers everything held back while it was closed. */
    fun setOpen(value: Boolean) {
        val deliver = synchronized(lock) {
            open = value
            if (value) held.toList().also { held.clear() } else emptyList()
        }
        deliver.forEach { it() }
    }

    internal fun onInvalidated(invalidate: () -> Unit) {
        val now = synchronized(lock) {
            if (!open) held += invalidate
            open
        }
        if (now) invalidate()
    }

    /** [source], with its invalidations passing through this gate. */
    fun <K : Any, V : Any> wrap(source: PagingSource<K, V>): PagingSource<K, V> = GatedPagingSource(source, this)
}

private class GatedPagingSource<K : Any, V : Any>(
    private val inner: PagingSource<K, V>,
    gate: PagingInvalidationGate,
) : PagingSource<K, V>() {
    init {
        inner.registerInvalidatedCallback { gate.onInvalidated(::invalidate) }
        registerInvalidatedCallback(inner::invalidate)
    }

    override val jumpingSupported: Boolean get() = inner.jumpingSupported
    override val keyReuseSupported: Boolean get() = inner.keyReuseSupported

    override fun getRefreshKey(state: PagingState<K, V>): K? = inner.getRefreshKey(state)

    // A load on a source whose table already changed returns Invalid (Room checks), and Paging then
    // invalidates this wrapper and reloads, which is what should happen once the list is on screen.
    override suspend fun load(params: PagingSource.LoadParams<K>): PagingSource.LoadResult<K, V> = inner.load(params)
}
