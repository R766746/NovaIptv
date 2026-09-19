package com.nova.iptv.domain.contract

import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.EntitlementState
import kotlinx.coroutines.flow.StateFlow

/**
 * Pure domain contract for querying entitlements and observing billing offerings.
 * Activity/Context-bound operations (e.g. launching Google Play billing flow) remain
 * implemented in the application layer adapter.
 */
interface EntitlementAccess {
    val entitlement: StateFlow<EntitlementState>
    val offering: StateFlow<BillingOffering?>

    suspend fun refresh(): BillingActionResult
    suspend fun restoreFromUserAction(): BillingActionResult
}
