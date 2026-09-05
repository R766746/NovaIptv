package com.nova.iptv.data.billing

import com.nova.iptv.domain.monetization.BillingUnavailableReason
import com.nova.iptv.domain.monetization.EntitlementState

internal enum class PurchaseVerification {
    VERIFIED,
    FAILED,
    NOT_REQUESTED,
}

internal data class PremiumEntitlementSnapshot(
    val verification: PurchaseVerification,
    val productId: String,
    val isActive: Boolean,
    val expiresAtEpochMillis: Long?,
    val isTrial: Boolean,
    val willRenew: Boolean,
    val billingIssueDetected: Boolean,
    val gracePeriodExpiresAtEpochMillis: Long?,
    val autoResumeAtEpochMillis: Long?,
)

/** Pure mapping kept separate from RevenueCat so every purchase state is unit-testable. */
internal object EntitlementMapper {
    fun map(
        containerVerification: PurchaseVerification,
        premium: PremiumEntitlementSnapshot?,
        nowEpochMillis: Long,
    ): EntitlementState {
        if (containerVerification == PurchaseVerification.FAILED) return verificationFailure()
        if (premium == null) return EntitlementState.Free
        if (premium.verification != PurchaseVerification.VERIFIED) return verificationFailure()

        if (!premium.isActive) {
            premium.autoResumeAtEpochMillis?.let { return EntitlementState.Paused(it) }
            return if (premium.billingIssueDetected) {
                EntitlementState.OnHold(premium.productId)
            } else {
                EntitlementState.Expired(premium.expiresAtEpochMillis)
            }
        }

        val expiry = premium.expiresAtEpochMillis
        if (expiry != null && expiry <= nowEpochMillis) return EntitlementState.Expired(expiry)

        val graceExpiry = premium.gracePeriodExpiresAtEpochMillis
        if (premium.billingIssueDetected && graceExpiry != null) {
            return if (graceExpiry > nowEpochMillis) {
                EntitlementState.GracePeriod(graceExpiry, premium.productId)
            } else {
                EntitlementState.OnHold(premium.productId)
            }
        }
        if (premium.isTrial && expiry != null) {
            return EntitlementState.Trial(expiry, premium.productId)
        }
        return EntitlementState.Active(expiry, premium.productId, premium.willRenew)
    }

    private fun verificationFailure() = EntitlementState.BillingUnavailable(
        BillingUnavailableReason.VERIFICATION_FAILED,
        "Premium access could not be verified. Check the connection, then retry or restore purchases.",
    )
}

/**
 * App-lifetime fallback for a previously verified grant when RevenueCat cannot refresh.
 * It never extends itself: another failure cannot move [validUntilEpochMillis] forward.
 */
internal class OfflineEntitlementWindow(
    private val paidWindowMillis: Long = 72L * 60L * 60L * 1_000L,
    private val trialWindowMillis: Long = 24L * 60L * 60L * 1_000L,
) {
    private var validUntilEpochMillis: Long? = null

    fun recordVerified(state: EntitlementState, nowEpochMillis: Long) {
        validUntilEpochMillis = when (state) {
            is EntitlementState.Trial -> boundedUntil(state.expiresAtEpochMillis, nowEpochMillis, trialWindowMillis)
            is EntitlementState.Active -> boundedUntil(state.expiresAtEpochMillis, nowEpochMillis, paidWindowMillis)
            is EntitlementState.GracePeriod -> boundedUntil(state.expiresAtEpochMillis, nowEpochMillis, paidWindowMillis)
            else -> null
        }
    }

    fun fallback(nowEpochMillis: Long): EntitlementState.OfflineTemporary? =
        validUntilEpochMillis
            ?.takeIf { it > nowEpochMillis }
            ?.let(EntitlementState::OfflineTemporary)

    private fun boundedUntil(storeExpiry: Long?, now: Long, window: Long): Long {
        val windowEnd = if (Long.MAX_VALUE - now < window) Long.MAX_VALUE else now + window
        return minOf(storeExpiry ?: Long.MAX_VALUE, windowEnd)
    }
}
