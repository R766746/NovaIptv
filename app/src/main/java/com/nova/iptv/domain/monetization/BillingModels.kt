package com.nova.iptv.domain.monetization

data class BillingPlan(
    /** RevenueCat package identifier, retained as an opaque value. */
    val packageId: String,
    val productId: String,
    val title: String,
    val formattedPrice: String,
    val billingPeriodIso8601: String?,
    val freeTrialPeriodIso8601: String?,
)

/** Trial visibility follows the eligible Play offer, regardless of monthly/annual billing period. */
val BillingPlan.hasThirtyDayTrial: Boolean
    get() = freeTrialPeriodIso8601 == "P30D"

data class BillingOffering(
    val identifier: String,
    val plans: List<BillingPlan>,
)

sealed interface BillingActionResult {
    data object Success : BillingActionResult
    data object Cancelled : BillingActionResult
    data class Failure(
        val reason: BillingUnavailableReason,
        val message: String,
    ) : BillingActionResult
}
