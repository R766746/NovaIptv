package com.nova.iptv.ui.playlist

import org.junit.Assert.assertEquals
import org.junit.Test

class AddPlaylistBackPolicyTest {

    @Test
    fun `sub-modes return to chooser first and chooser delegates to outer back`() {
        assertEquals(
            AddPlaylistBackAction.RETURN_TO_CHOOSER,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.SMART,
                initialMode = AddMode.PICK,
                isInSubfolder = false,
                isBusy = false,
            ),
        )
        assertEquals(
            AddPlaylistBackAction.RETURN_TO_CHOOSER,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.MOBILE_LOGIN,
                initialMode = AddMode.PICK,
                isInSubfolder = false,
                isBusy = false,
            ),
        )
        assertEquals(
            AddPlaylistBackAction.DELEGATE_OUTER_BACK,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.PICK,
                initialMode = AddMode.PICK,
                isInSubfolder = false,
                isBusy = false,
            ),
        )
    }

    @Test
    fun `local media subfolder navigates up folder before returning to chooser`() {
        assertEquals(
            AddPlaylistBackAction.NAVIGATE_UP_FOLDER,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.LOCAL_MEDIA,
                initialMode = AddMode.PICK,
                isInSubfolder = true,
                isBusy = false,
            ),
        )
        assertEquals(
            AddPlaylistBackAction.RETURN_TO_CHOOSER,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.LOCAL_MEDIA,
                initialMode = AddMode.PICK,
                isInSubfolder = false,
                isBusy = false,
            ),
        )
    }

    @Test
    fun `direct sub-mode launch or busy import delegates to outer back`() {
        assertEquals(
            AddPlaylistBackAction.DELEGATE_OUTER_BACK,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.SMART,
                initialMode = AddMode.SMART,
                isInSubfolder = false,
                isBusy = false,
            ),
        )
        assertEquals(
            AddPlaylistBackAction.DELEGATE_OUTER_BACK,
            AddPlaylistBackPolicy.resolve(
                currentMode = AddMode.SMART,
                initialMode = AddMode.PICK,
                isInSubfolder = false,
                isBusy = true,
            ),
        )
    }
}
