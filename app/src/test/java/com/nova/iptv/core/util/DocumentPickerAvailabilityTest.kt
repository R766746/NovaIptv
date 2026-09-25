package com.nova.iptv.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android TV resolves ACTION_OPEN_DOCUMENT / ACTION_CREATE_DOCUMENT to framework stubs that only
 * raise the "You don't have an app that can do this" toast, so the stub must be recognised before
 * the intent is sent.
 */
class DocumentPickerAvailabilityTest {

    @Test
    fun `tv framework documents stub is rejected`() {
        assertTrue(
            DocumentPickerAvailability.isStubHandler(
                "com.google.android.tv.frameworkpackagestubs",
                "com.google.android.tv.frameworkpackagestubs.Stubs\$DocumentsStub",
            ),
        )
    }

    @Test
    fun `real documents ui is accepted`() {
        assertFalse(
            DocumentPickerAvailability.isStubHandler(
                "com.google.android.documentsui",
                "com.google.android.documentsui.DocumentsActivity",
            ),
        )
    }

    @Test
    fun `third party file manager is accepted`() {
        assertFalse(
            DocumentPickerAvailability.isStubHandler(
                "com.estrongs.android.pop",
                "com.estrongs.android.pop.app.FilePickerActivity",
            ),
        )
    }

    @Test
    fun `stub markers are matched case insensitively`() {
        assertTrue(DocumentPickerAvailability.isStubHandler("com.oem.FrameworkPackageStubs", "a.b.C"))
        assertTrue(DocumentPickerAvailability.isStubHandler("com.oem.tv", "com.oem.tv.Stubs\$DocumentsStub"))
    }

    @Test
    fun `normal package names are not mistaken for stubs`() {
        // "stubs" as a substring check is deliberately broad, but ordinary app names must survive.
        assertFalse(DocumentPickerAvailability.isStubHandler("studio.vesper.player", "com.nova.iptv.MainActivity"))
        assertFalse(DocumentPickerAvailability.isStubHandler("com.android.documentsui", "com.android.documentsui.FilesActivity"))
    }
}
