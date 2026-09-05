package com.nova.iptv.data.billing

import android.app.Activity
import android.content.Context
import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.BillingUnavailableReason
import com.nova.iptv.domain.monetization.EntitlementState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Safe no-op used until a RevenueCat public SDK key is supplied. */
class DisabledBillingGateway : BillingGateway {
    private val _entitlement = MutableStateFlow<EntitlementState>(
        EntitlementState.BillingUnavailable(BillingUnavailableReason.NOT_CONFIGURED),
    )
    override val entitlement: StateFlow<EntitlementState> = _entitlement.asStateFlow()

    private val _offering = MutableStateFlow<BillingOffering?>(null)
    override val offering: StateFlow<BillingOffering?> = _offering.asStateFlow()

    override fun initialize() = Unit

    override suspend fun refresh(): BillingActionResult = notConfigured()

    override suspend fun purchase(activity: Activity, packageId: String): BillingActionResult = notConfigured()

    override suspend fun restoreFromUserAction(): BillingActionResult = notConfigured()

    override suspend fun openManageSubscriptions(context: Context): BillingActionResult = notConfigured()

    private fun notConfigured() = BillingActionResult.Failure(
        BillingUnavailableReason.NOT_CONFIGURED,
        "Purchases are not configured for this build.",
    )
}
