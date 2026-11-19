package com.nova.iptv.data.playlist

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * A paged list whose rows are finished with a live side value (channel overrides and provider
 * logins), without reading that value once per page and without collecting a PagingData twice.
 *
 * - [resolution] is collected once for the life of the list; each page reads its latest value
 *   while it loads.
 * - When the value changes (a channel was renamed, re-logoed, renumbered or moved), the current
 *   PagingSource is invalidated, so the rows on screen reload at the same position with the new
 *   value. The value is stored before the invalidation, so the reload never sees the old one.
 * - Each PagingData from the Pager is mapped and sent exactly once.
 *
 * Before this, `combine(pager, resolution.take(1))` kept the first value forever: edits did not
 * show until the screen was rebuilt (BUG-13 follow-up).
 */
internal object LiveResolvedPaging {

    fun <K : Any, T : Any, R : Any, O : Any> flow(
        config: PagingConfig,
        resolution: Flow<R>,
        sourceFactory: () -> PagingSource<K, T>,
        transform: (T, R) -> O,
    ): Flow<PagingData<O>> = channelFlow {
        val latest = MutableStateFlow<R?>(null)
        val currentSource = AtomicReference<PagingSource<K, T>?>(null)
        launch {
            resolution.distinctUntilChanged().collect { value ->
                val hadValue = latest.value != null
                latest.value = value
                if (hadValue) currentSource.get()?.invalidate()
            }
        }
        // The first page waits for the first value, as the old combine did.
        latest.filterNotNull().first()
        Pager(config) { sourceFactory().also(currentSource::set) }.flow.collect { page ->
            send(page.map { row -> transform(row, checkNotNull(latest.value)) })
        }
    }
}
