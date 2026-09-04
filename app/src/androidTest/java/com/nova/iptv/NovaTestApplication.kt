package com.nova.iptv

import android.app.Application
import androidx.work.Configuration
import dagger.hilt.android.testing.CustomTestApplication

/** Keeps WorkManager's on-demand initialization valid under instrumentation. */
open class NovaTestApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}

@CustomTestApplication(NovaTestApplication::class)
interface NovaHiltTestApplication
