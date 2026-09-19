package com.nova.iptv.domain.model

data class EpgSource(
    val id: String,
    val playlistId: String,
    val url: String,
    val enabled: Boolean = true,
    val timeShiftHours: Int = 0,
    val name: String = "",
)

data class Program(
    val id: String,
    val channelId: String,
    val title: String,
    val description: String = "",
    val category: String = "",
    val startMs: Long,
    val endMs: Long,
    val catchup: Boolean = false,
    val subTitle: String = "",
    val episode: String = "",
    val rating: String = "",
    val categories: List<String> = emptyList(),
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    fun progress(now: Long): Float {
        if (durationMs <= 0L) return 0f
        return ((now - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
    }
    fun isNow(now: Long): Boolean = now in startMs until endMs
    fun isPast(now: Long): Boolean = endMs <= now
}

data class NowNext(
    val now: Program?,
    val next: Program?,
)
