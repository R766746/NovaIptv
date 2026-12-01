package com.nova.iptv.data.support

import com.nova.iptv.BuildConfig

/**
 * Where people can support Vesper. The Play build never shows outside payment links
 * (Google Play policy): it offers Play tips and a rating instead. The web build
 * (`-Pvesper.store=web`) has no Play Billing and shows these links.
 */
object SupportLinks {
    const val KO_FI = "https://ko-fi.com/vesperapp"
    const val GITHUB_SPONSORS = "https://github.com/sponsors/R766746"
    const val GITHUB_REPO = "https://github.com/R766746/NovaIptv"
    const val PLAY_LISTING_WEB = "https://play.google.com/store/apps/details?id=studio.vesper.player"
    const val PLAY_LISTING_MARKET = "market://details?id=studio.vesper.player"

    val isPlayBuild: Boolean get() = BuildConfig.STORE == "play"
}
