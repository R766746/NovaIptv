package com.nova.iptv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import com.nova.iptv.domain.model.AnimSpeed
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.BufferSize
import com.nova.iptv.domain.model.EpgRowHeight
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.domain.model.StartupMode
import com.nova.iptv.domain.model.ThemeName

/**
 * Human-readable labels for settings enums.
 *
 * TV settings rows must never render raw Kotlin constants (`MIDNIGHT`, `RATIO_16_9`, …).
 * `CycleRow`'s `display` default is `{ it.toString() }`; every enum-typed row passes one of
 * these instead. All strings already existed (the mobile settings screen proved the pattern
 * with `themeLabel`); the TV side simply never wired them.
 */
@Composable
fun themeLabel(v: ThemeName): String = stringResource(
    when (v) {
        ThemeName.MIDNIGHT -> R.string.theme_midnight
        ThemeName.DARK -> R.string.theme_dark
        ThemeName.CINEMA -> R.string.theme_cinema
        ThemeName.LIGHT -> R.string.theme_light
    },
)

@Composable
fun listStyleLabel(v: ListStyle): String = stringResource(
    when (v) {
        ListStyle.LIST -> R.string.list_style_list
        ListStyle.COMPACT -> R.string.list_style_compact
        ListStyle.LOGOS -> R.string.list_style_logos
    },
)

@Composable
fun posterSizeLabel(v: PosterSize): String = stringResource(
    when (v) {
        PosterSize.SMALL -> R.string.poster_small
        PosterSize.MEDIUM -> R.string.poster_medium
        PosterSize.LARGE -> R.string.poster_large
    },
)

@Composable
fun animSpeedLabel(v: AnimSpeed): String = stringResource(
    when (v) {
        AnimSpeed.OFF -> R.string.anim_off
        AnimSpeed.NORMAL -> R.string.anim_normal
        AnimSpeed.FAST -> R.string.anim_fast
    },
)

@Composable
fun epgRowHeightLabel(v: EpgRowHeight): String = stringResource(
    when (v) {
        EpgRowHeight.COMPACT -> R.string.row_compact
        EpgRowHeight.NORMAL -> R.string.row_normal
        EpgRowHeight.TALL -> R.string.row_tall
    },
)

@Composable
fun aspectLabel(v: AspectMode): String = stringResource(
    when (v) {
        AspectMode.FIT -> R.string.aspect_fit
        AspectMode.RATIO_16_9 -> R.string.aspect_16_9
        AspectMode.RATIO_4_3 -> R.string.aspect_4_3
        AspectMode.FILL -> R.string.aspect_fill
    },
)

@Composable
fun startupLabel(v: StartupMode): String = stringResource(
    when (v) {
        StartupMode.HOME -> R.string.startup_home
        StartupMode.LIVE_TV -> R.string.startup_live_tv
        StartupMode.LAST_CHANNEL -> R.string.startup_last
        StartupMode.FAVORITES -> R.string.startup_favorites
        StartupMode.GUIDE -> R.string.startup_guide
    },
)

@Composable
fun bufferSizeLabel(v: BufferSize): String = stringResource(
    when (v) {
        BufferSize.NONE -> R.string.buffer_none
        BufferSize.SMALL -> R.string.buffer_small
        BufferSize.MEDIUM -> R.string.buffer_medium
        BufferSize.LARGE -> R.string.buffer_large
    },
)

@Composable
fun playlistTypeLabel(v: PlaylistType): String = stringResource(
    when (v) {
        PlaylistType.M3U -> R.string.playlist_type_m3u
        PlaylistType.XTREAM -> R.string.playlist_type_xtream
        PlaylistType.ONE_STREAM -> R.string.playlist_type_one_stream
        PlaylistType.STALKER -> R.string.playlist_type_stalker
        PlaylistType.FILE -> R.string.playlist_type_file
    },
)
