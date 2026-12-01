package com.nova.iptv.data.support

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * Google Play tips as consumable one-time products. A tip is consumed as soon as Play
 * reports it purchased, so it can be given again; it never unlocks anything.
 * Purchase tokens are never logged.
 */
@Singleton
class PlayTipJar @Inject constructor(
    @ApplicationContext context: Context,
) : TipJar, PurchasesUpdatedListener {
    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val details = ConcurrentHashMap<String, ProductDetails>()
    private val _state = MutableStateFlow<TipJarState>(TipJarState.Loading)
    private val _events = MutableSharedFlow<TipEvent>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val supported: Boolean = true
    override val state: StateFlow<TipJarState> = _state.asStateFlow()
    override val events: SharedFlow<TipEvent> = _events.asSharedFlow()

    override fun connect() {
        _state.value = TipJarState.Loading
        if (client.isReady) {
            loadProducts()
            finishLeftovers()
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    loadProducts()
                    finishLeftovers()
                } else {
                    Timber.i("Play Billing unavailable (code %d)", result.responseCode)
                    _state.value = TipJarState.Unavailable
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private fun loadProducts() {
        val products = TipProducts.all.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        client.queryProductDetailsAsync(params) { result, queried ->
            val list = queried.productDetailsList
            if (result.responseCode != BillingClient.BillingResponseCode.OK || list.isEmpty()) {
                Timber.i("Tip products unavailable (code %d)", result.responseCode)
                _state.value = TipJarState.Unavailable
                return@queryProductDetailsAsync
            }
            list.forEach { details[it.productId] = it }
            val options = TipProducts.all.mapNotNull { id ->
                val price = details[id]?.oneTimePurchaseOfferDetails?.formattedPrice ?: return@mapNotNull null
                TipOption(id, price)
            }
            _state.value = if (options.isEmpty()) TipJarState.Unavailable else TipJarState.Ready(options)
        }
    }

    override fun tip(activity: Activity, productId: String) {
        val product = details[productId]
        if (product == null || !client.isReady) {
            _events.tryEmit(TipEvent.FAILED)
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()),
            )
            .build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            Timber.i("Tip flow did not start (code %d)", result.responseCode)
            _events.tryEmit(TipEvent.FAILED)
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach { handle(it, notify = true) }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> finishLeftovers()
            else -> _events.tryEmit(TipEvent.FAILED)
        }
    }

    /** A tip paid later (pending) or interrupted before consumption is finished here. */
    private fun finishLeftovers() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.forEach { handle(it, notify = false) }
            }
        }
    }

    private fun handle(purchase: Purchase, notify: Boolean) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                val consume = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                client.consumeAsync(consume) { consumed, _ ->
                    if (consumed.responseCode != BillingClient.BillingResponseCode.OK) {
                        Timber.w("Tip consume failed (code %d); retried on next connect", consumed.responseCode)
                    }
                }
                if (notify) _events.tryEmit(TipEvent.THANKS)
            }
            Purchase.PurchaseState.PENDING -> if (notify) _events.tryEmit(TipEvent.PENDING)
            else -> Unit
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TipJarModule {
    @Binds
    @Singleton
    abstract fun tipJar(impl: PlayTipJar): TipJar
}
