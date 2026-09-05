package com.nova.iptv.domain.monetization

/** Features selected for the first Premium boundary. Unlisted features remain free. */
enum class PremiumFeature {
    ADDITIONAL_PLAYLISTS,
    MULTIVIEW,
    SCHEDULED_RECORDING,
    PROGRAM_REMINDERS,
    CATCH_UP,
    TIMESHIFT,
    CHANNEL_EDITOR,
    GROUP_EDITOR,
    BACKUP_RESTORE,
    PREMIUM_THEMES,
    ADVANCED_VOD,
}

enum class AccessDenialReason {
    CHECKING,
    PREMIUM_REQUIRED,
    BILLING_UNAVAILABLE,
    PAYMENT_ON_HOLD,
    PAUSED,
}

sealed interface FeatureAccess {
    data object Allowed : FeatureAccess
    data class Denied(val reason: AccessDenialReason) : FeatureAccess
}

/**
 * The only policy that should decide whether a Premium feature can open.
 * Enforcement defaults off so foundation work cannot regress the working app.
 */
class FeatureAccessPolicy(
    private val enforcementEnabled: Boolean,
) {
    @Suppress("UNUSED_PARAMETER")
    fun access(
        feature: PremiumFeature,
        entitlement: EntitlementState,
        nowEpochMillis: Long,
    ): FeatureAccess {
        if (!enforcementEnabled) return FeatureAccess.Allowed
        if (entitlement.grantsPremiumAt(nowEpochMillis)) return FeatureAccess.Allowed

        val reason = when (entitlement) {
            EntitlementState.Checking -> AccessDenialReason.CHECKING
            is EntitlementState.BillingUnavailable -> AccessDenialReason.BILLING_UNAVAILABLE
            is EntitlementState.OnHold -> AccessDenialReason.PAYMENT_ON_HOLD
            is EntitlementState.Paused -> AccessDenialReason.PAUSED
            else -> AccessDenialReason.PREMIUM_REQUIRED
        }
        return FeatureAccess.Denied(reason)
    }
}
