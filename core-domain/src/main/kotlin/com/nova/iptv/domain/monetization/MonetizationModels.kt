package com.nova.iptv.domain.monetization

data class BillingPlan(
    val packageId: String,
    val productId: String,
    val title: String,
    val formattedPrice: String,
    val billingPeriodIso8601: String?,
    val freeTrialPeriodIso8601: String?,
)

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

sealed interface EntitlementState {
    data object Checking : EntitlementState
    data object Free : EntitlementState

    data class Trial(
        val expiresAtEpochMillis: Long,
        val productId: String,
    ) : EntitlementState

    data class Active(
        val expiresAtEpochMillis: Long?,
        val productId: String,
        val willRenew: Boolean,
    ) : EntitlementState

    data class GracePeriod(
        val expiresAtEpochMillis: Long,
        val productId: String,
    ) : EntitlementState

    data class OnHold(val productId: String?) : EntitlementState
    data class Paused(val resumesAtEpochMillis: Long?) : EntitlementState
    data class Expired(val expiredAtEpochMillis: Long?) : EntitlementState

    data class OfflineTemporary(val validUntilEpochMillis: Long) : EntitlementState

    data class BillingUnavailable(
        val reason: BillingUnavailableReason,
        val message: String? = null,
    ) : EntitlementState
}

enum class BillingUnavailableReason {
    NOT_CONFIGURED,
    PLAY_STORE_BLOCKED,
    NETWORK,
    VERIFICATION_FAILED,
    SERVICE_ERROR,
}

fun EntitlementState.grantsPremiumAt(nowEpochMillis: Long): Boolean = when (this) {
    is EntitlementState.Trial -> nowEpochMillis < expiresAtEpochMillis
    is EntitlementState.Active -> expiresAtEpochMillis == null || nowEpochMillis < expiresAtEpochMillis
    is EntitlementState.GracePeriod -> nowEpochMillis < expiresAtEpochMillis
    is EntitlementState.OfflineTemporary -> nowEpochMillis < validUntilEpochMillis
    EntitlementState.Checking,
    EntitlementState.Free,
    is EntitlementState.OnHold,
    is EntitlementState.Paused,
    is EntitlementState.Expired,
    is EntitlementState.BillingUnavailable,
    -> false
}
