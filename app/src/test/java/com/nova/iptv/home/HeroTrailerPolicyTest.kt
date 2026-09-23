package com.nova.iptv.home

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.ui.home.HeroTrailerPolicy
import com.nova.iptv.ui.home.HomeHeroKind
import com.nova.iptv.ui.home.HomeHeroSlide
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The spotlight's trailer button is the only place on Home that spends provider bandwidth on the
 * viewer's behalf, so who is offered it is pinned here: catalog titles only, and only with the
 * setting on.
 */
class HeroTrailerPolicyTest {

    private fun slide(
        kind: HomeHeroKind,
        vod: VodItem? = null,
        title: String = "The Bear",
        channel: Channel? = null,
    ) = HomeHeroSlide(
        id = "slide",
        kind = kind,
        title = title,
        subtitle = "",
        imageUrl = "",
        vod = vod,
        channel = channel,
    )

    private fun vod(title: String = "The Bear") = VodItem(
        id = "v1",
        playlistId = "p1",
        kind = VodKind.SERIES,
        title = title,
    )

    @Test
    fun aFeaturedTitleCanHaveATrailer() {
        assertTrue(HeroTrailerPolicy.eligible(slide(HomeHeroKind.FEATURED, vod = vod())))
    }

    @Test
    fun aResumeCanHaveATrailerWhenItsCatalogItemIsKnown() {
        assertTrue(HeroTrailerPolicy.eligible(slide(HomeHeroKind.RESUME, vod = vod())))
    }

    @Test
    fun liveIsNeverOfferedATrailer() {
        assertFalse(
            HeroTrailerPolicy.eligible(
                slide(
                    HomeHeroKind.LIVE,
                    vod = vod(),
                    channel = Channel(
                        id = "c1",
                        playlistId = "p1",
                        number = 1,
                        name = "BBC One",
                        groupName = "News",
                        streamUrl = "http://example.test/c1.m3u8",
                    ),
                ),
            ),
        )
    }

    @Test
    fun aSlideWithoutItsCatalogItemIsNotOffered() {
        assertFalse(HeroTrailerPolicy.eligible(slide(HomeHeroKind.FEATURED)))
        assertFalse(HeroTrailerPolicy.eligible(slide(HomeHeroKind.FEATURED, vod = vod(), title = "  ")))
    }

    @Test
    fun theSettingGatesAnOtherwiseEligibleSlide() {
        val featured = slide(HomeHeroKind.FEATURED, vod = vod())

        assertFalse(HeroTrailerPolicy.offered(featured, enabled = false))
        assertTrue(HeroTrailerPolicy.offered(featured, enabled = true))
        assertFalse(HeroTrailerPolicy.offered(slide(HomeHeroKind.LIVE, vod = vod()), enabled = true))
    }
}
