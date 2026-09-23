package com.nova.iptv.data.cast

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.nova.iptv.R

/**
 * Which Cast receiver the app talks to.
 *
 * Blank (the default) means the **Default Media Receiver**, which needs no Cast Developer Console
 * registration. Setting `cast_receiver_app_id` to an id from the console switches both halves at once —
 * device discovery and the media load — to a Web Receiver the app controls, which is the only way to get
 * a clean teardown signal from a Google TV that backgrounds the receiver without reporting anything.
 *
 * Both halves must agree: discovery filters routes by the receiver's app id, so a custom id that only
 * reached the load call would simply find no devices.
 */
object CastReceiverConfig {

    fun appId(context: Context): String =
        runCatching { context.getString(R.string.cast_receiver_app_id).trim() }
            .getOrDefault("")
            .ifBlank { CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID }

    /** True when the app is talking to its own receiver rather than the built-in one. */
    fun usesCustomReceiver(context: Context): Boolean =
        appId(context) != CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
}
