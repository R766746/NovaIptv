package com.nova.iptv.data.cast

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider

/**
 * Sender-side Cast configuration, declared in the manifest as
 * `com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME`.
 *
 * The receiver application id comes from [CastReceiverConfig]: blank `cast_receiver_app_id` means the
 * **Default Media Receiver** (no Google Cast Developer Console registration), and setting it to a
 * registered Web Receiver switches the app over. The optional self-hosted page is kept at
 * `docs/cast-receiver/index.html`.
 */
class NovaCastOptionsProvider : OptionsProvider {

    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastReceiverConfig.appId(context))
        .setStopReceiverApplicationWhenEndingSession(true)
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
