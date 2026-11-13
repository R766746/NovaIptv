package com.nova.iptv.player

import com.nova.iptv.data.player.SurfaceSafeDecoders
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceSafeDecodersTest {

    @Test
    fun `amlogic decoders are re-created on surface change`() {
        assertTrue(SurfaceSafeDecoders.needsReinitOnSurfaceChange("c2.amlogic.avc.decoder"))
        assertTrue(SurfaceSafeDecoders.needsReinitOnSurfaceChange("c2.amlogic.hevc.decoder"))
        assertTrue(SurfaceSafeDecoders.needsReinitOnSurfaceChange("OMX.amlogic.avc.decoder.awesome2"))
    }

    @Test
    fun `other decoders keep the seamless surface swap`() {
        assertFalse(SurfaceSafeDecoders.needsReinitOnSurfaceChange("c2.android.avc.decoder"))
        assertFalse(SurfaceSafeDecoders.needsReinitOnSurfaceChange("c2.qti.avc.decoder"))
        assertFalse(SurfaceSafeDecoders.needsReinitOnSurfaceChange("c2.exynos.h264.decoder"))
        assertFalse(SurfaceSafeDecoders.needsReinitOnSurfaceChange("OMX.MTK.VIDEO.DECODER.AVC"))
    }
}
