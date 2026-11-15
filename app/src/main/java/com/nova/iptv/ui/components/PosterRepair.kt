package com.nova.iptv.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lets a poster card report that it has nothing to show, so the title's poster is looked up while
 * it is on screen. Provided once at the app root (see MainActivity); the default does nothing, which
 * keeps previews and tests free of network work.
 */
interface PosterRepair {
    /** True when [url] is on an image server known to be down: the card should not even try it. */
    fun isDead(url: String): Boolean

    /** The card for [vodId] has no usable poster. */
    fun request(vodId: String)
}

object NoPosterRepair : PosterRepair {
    override fun isDead(url: String): Boolean = false
    override fun request(vodId: String) = Unit
}

val LocalPosterRepair = staticCompositionLocalOf<PosterRepair> { NoPosterRepair }
