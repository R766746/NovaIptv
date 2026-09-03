package com.nova.iptv.data.local.entity

import org.junit.Assert.assertFalse
import org.junit.Test

class PlaylistEntityTest {
    @Test
    fun roomEntityCannotRepresentAPlaylistPassword() {
        assertFalse(PlaylistEntity::class.java.declaredFields.any { it.name == "passwordEnc" })
    }
}
