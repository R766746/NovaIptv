package com.nova.iptv.domain.monetization

/**
 * Trusted premium access as understood by the app.
 *
 * Timestamps must come from the store/entitlement service. A device clock may
 * be passed only to decide whether a previously trusted expiry has elapsed.
 */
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

    /** A bounded, previously verified entitlement used during a service outage. */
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
