package com.nova.iptv.ui.home

/**
 * Who may offer a trailer from the Home spotlight.
 *
 * Live television has no trailer, and a spotlight slide whose catalog item was never resolved (the
 * fallback hero built from a title string) has nothing to look up. Everything else is offered only
 * while the viewer has switched the opt-in on — the trailer costs a TMDB lookup and Wi-Fi data, so
 * the default stays off.
 */
internal object HeroTrailerPolicy {

    /** True when [slide] names a catalog title that can be looked up. */
    fun eligible(slide: HomeHeroSlide): Boolean =
        slide.kind != HomeHeroKind.LIVE &&
            slide.vod != null &&
            slide.title.isNotBlank()

    /** True when the spotlight should offer the trailer button at all. */
    fun offered(slide: HomeHeroSlide, enabled: Boolean): Boolean = enabled && eligible(slide)
}
