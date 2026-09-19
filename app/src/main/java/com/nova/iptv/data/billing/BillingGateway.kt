package com.nova.iptv.data.billing

import android.app.Activity
import android.content.Context
import com.nova.iptv.domain.contract.EntitlementAccess
import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.EntitlementState
import kotlinx.coroutines.flow.StateFlow

/** Vendor-neutral boundary. UI and feature gates must not call RevenueCat directly. */
interface BillingGateway : EntitlementAccess {
    override val entitlement: StateFlow<EntitlementState>
    override val offering: StateFlow<BillingOffering?>

    fun initialize()
    override suspend fun refresh(): BillingActionResult
    suspend fun purchase(activity: Activity, packageId: String): BillingActionResult
    override suspend fun restoreFromUserAction(): BillingActionResult
    suspend fun openManageSubscriptions(context: Context): BillingActionResult
}
