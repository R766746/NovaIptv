package com.nova.iptv.data.local.entity

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistEntityTest {
    @Test
    fun domainPasswordCanNeverBeWrittenToRoomEntity() {
        val playlist = Playlist(
            id = "playlist",
            name = "Provider",
            type = PlaylistType.XTREAM,
            passwordEnc = "plaintext-secret",
        )

        assertEquals("", PlaylistEntity.from(playlist).passwordEnc)
    }
}
