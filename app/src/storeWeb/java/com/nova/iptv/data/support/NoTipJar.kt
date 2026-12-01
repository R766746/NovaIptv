package com.nova.iptv.data.support

import android.app.Activity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Web/GitHub build: no Google Play Billing. Support goes through Ko-fi / GitHub Sponsors links. */
@Singleton
class NoTipJar @Inject constructor() : TipJar {
    override val supported: Boolean = false
    override val state: StateFlow<TipJarState> = MutableStateFlow(TipJarState.Unavailable)
    override val events: SharedFlow<TipEvent> = MutableSharedFlow()
    override fun connect() = Unit
    override fun tip(activity: Activity, productId: String) = Unit
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TipJarModule {
    @Binds
    @Singleton
    abstract fun tipJar(impl: NoTipJar): TipJar
}
