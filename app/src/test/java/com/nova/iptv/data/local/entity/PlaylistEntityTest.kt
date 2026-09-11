package com.nova.iptv.data.local.entity

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistEntityTest {
    @Test
    fun roomEntityCannotRepresentAPlaylistPassword() {
        assertFalse(PlaylistEntity::class.java.declaredFields.any { it.name == "passwordEnc" })
    }

    @Test
    fun sourceManagementFieldsRoundTripThroughRoomEntity() {
        val playlist = Playlist(
            id = "source",
            name = "Source",
            type = PlaylistType.M3U,
            enabled = false,
            autoUpdate = false,
            updateIntervalHours = 48,
            sortOrder = 4,
        )

        val restored = PlaylistEntity.from(playlist).toModel()

        assertFalse(restored.enabled)
        assertFalse(restored.autoUpdate)
        assertEquals(48, restored.updateIntervalHours)
        assertEquals(4, restored.sortOrder)
        assertTrue(restored.resolvedPassword.isEmpty())
    }
}
