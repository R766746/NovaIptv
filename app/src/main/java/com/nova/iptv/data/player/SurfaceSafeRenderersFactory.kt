@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.data.player

import android.content.Context
import android.os.Handler
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * Default renderers, except that the video renderer re-creates an Amlogic decoder when the output
 * surface changes instead of calling MediaCodec.setOutputSurface().
 *
 * One player moves between the Home/Guide preview view and the fullscreen view. Each hand-off
 * swaps the decoder's output surface (through a placeholder surface). On the Onn 4K,
 * c2.amlogic.avc.decoder intermittently stops producing frames after such a swap: the player
 * stays in BUFFERING with 25-45 s buffered, no error is raised, and only re-creating the decoder
 * recovers it. Media3's own workaround hook does exactly that for listed devices.
 */
internal class SurfaceSafeRenderersFactory(context: Context) : DefaultRenderersFactory(context) {

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        val start = out.size
        super.buildVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        )
        for (i in start until out.size) {
            if (out[i].javaClass == MediaCodecVideoRenderer::class.java) {
                out[i] = ReinitOnSurfaceChangeVideoRenderer(
                    context,
                    mediaCodecSelector,
                    allowedVideoJoiningTimeMs,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
                )
            }
        }
    }
}

private class ReinitOnSurfaceChangeVideoRenderer(
    context: Context,
    mediaCodecSelector: MediaCodecSelector,
    allowedJoiningTimeMs: Long,
    enableDecoderFallback: Boolean,
    eventHandler: Handler,
    eventListener: VideoRendererEventListener,
    maxDroppedFramesToNotify: Int,
) : MediaCodecVideoRenderer(
    context,
    mediaCodecSelector,
    allowedJoiningTimeMs,
    enableDecoderFallback,
    eventHandler,
    eventListener,
    maxDroppedFramesToNotify,
) {
    override fun codecNeedsSetOutputSurfaceWorkaround(name: String): Boolean =
        SurfaceSafeDecoders.needsReinitOnSurfaceChange(name) ||
            super.codecNeedsSetOutputSurfaceWorkaround(name)
}

/** Decoders that must be re-created rather than given a new output surface. */
internal object SurfaceSafeDecoders {
    fun needsReinitOnSurfaceChange(codecName: String): Boolean {
        val name = codecName.lowercase()
        return name.startsWith("c2.amlogic.") || name.startsWith("omx.amlogic.")
    }
}
