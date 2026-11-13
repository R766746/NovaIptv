package com.nova.iptv.data.player

import kotlin.math.abs
import kotlin.math.roundToInt

/** The parts of an android.view.Display.Mode that frame-rate matching needs. */
internal data class DisplayModeSpec(
    val id: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
)

/**
 * Chooses the display mode for auto frame rate.
 *
 * A mode is a match when its refresh rate is a whole multiple of the content rate (25 fps on
 * 50 Hz, 23.976 fps on 24 Hz). Picking the numerically nearest rate instead sent 25 fps channels
 * to 24 Hz, and ignoring resolution could drop a 4K panel to 1080p.
 */
internal object AfrModePolicy {
    /** Window attribute value meaning "let the system choose". */
    const val NO_PREFERENCE = 0

    private const val MAX_ERROR_HZ_PER_FRAME = 0.05f

    fun pick(modes: List<DisplayModeSpec>, currentModeId: Int, contentFps: Float): Int {
        if (contentFps !in 10f..130f) return NO_PREFERENCE
        val current = modes.firstOrNull { it.id == currentModeId } ?: return NO_PREFERENCE
        // Never switch when the display already shows this content without judder.
        if (isMultiple(current.refreshRate, contentFps)) return current.id
        return modes
            .filter { it.width == current.width && it.height == current.height }
            .filter { isMultiple(it.refreshRate, contentFps) }
            .maxByOrNull { it.refreshRate }
            ?.id
            ?: NO_PREFERENCE
    }

    fun isMultiple(refreshRate: Float, contentFps: Float): Boolean {
        if (contentFps <= 0f) return false
        val frames = (refreshRate / contentFps).roundToInt()
        if (frames < 1) return false
        return abs(refreshRate - frames * contentFps) / frames <= MAX_ERROR_HZ_PER_FRAME
    }
}
