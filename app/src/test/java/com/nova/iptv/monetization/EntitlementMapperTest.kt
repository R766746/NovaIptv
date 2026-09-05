package com.nova.iptv.monetization

import com.nova.iptv.data.billing.EntitlementMapper
import com.nova.iptv.data.billing.OfflineEntitlementWindow
import com.nova.iptv.data.billing.PremiumEntitlementSnapshot
import com.nova.iptv.data.billing.PurchaseVerification
import com.nova.iptv.domain.monetization.BillingUnavailableReason
import com.nova.iptv.domain.monetization.EntitlementState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntitlementMapperTest {
    private val now = 1_000_000L

    @Test
    fun mapsTrial() {
        assertEquals(
            EntitlementState.Trial(now + 10_000, "annual"),
            map(snapshot(isTrial = true, expiresAt = now + 10_000)),
        )
    }

    @Test
    fun mapsActiveGraceEvenWhenRevenueCatMarksEntitlementActive() {
        assertEquals(
            EntitlementState.GracePeriod(now + 5_000, "annual"),
            map(
                snapshot(
                    billingIssue = true,
                    graceExpiry = now + 5_000,
                    expiresAt = now + 20_000,
                ),
            ),
        )
    }

    @Test
    fun mapsHoldPauseExpiryAndNonRenewingActive() {
        assertEquals(
            EntitlementState.OnHold("annual"),
            map(snapshot(isActive = false, billingIssue = true)),
        )
        assertEquals(
            EntitlementState.Paused(now + 4_000),
            map(snapshot(isActive = false, billingIssue = true, autoResume = now + 4_000)),
        )
        assertEquals(
            EntitlementState.Expired(now - 1),
            map(snapshot(isActive = false, expiresAt = now - 1)),
        )
        assertEquals(
            EntitlementState.Active(now + 10_000, "annual", willRenew = false),
            map(snapshot(expiresAt = now + 10_000, willRenew = false)),
        )
        assertEquals(
            EntitlementState.Active(now + 10_000, "annual", willRenew = true),
            map(snapshot(expiresAt = now + 10_000, autoResume = now + 4_000)),
        )
    }

    @Test
    fun neverTrustsAnActiveFlagPastStoreExpiry() {
        assertEquals(
            EntitlementState.Expired(now),
            map(snapshot(isActive = true, expiresAt = now)),
        )
    }

    @Test
    fun failedOrMissingVerificationIsRecoverableButDoesNotGrantPremium() {
        val failed = map(snapshot(verification = PurchaseVerification.FAILED))
        val notRequested = map(snapshot(verification = PurchaseVerification.NOT_REQUESTED))

        listOf(failed, notRequested).forEach { state ->
            assertEquals(
                BillingUnavailableReason.VERIFICATION_FAILED,
                (state as EntitlementState.BillingUnavailable).reason,
            )
        }
    }

    @Test
    fun mapsMissingEntitlementToFree() {
        assertEquals(
            EntitlementState.Free,
            EntitlementMapper.map(PurchaseVerification.VERIFIED, null, now),
        )
    }

    @Test
    fun offlineWindowIsBoundedByWindowAndStoreExpiryAndNeverExtendsOnFailure() {
        val window = OfflineEntitlementWindow(paidWindowMillis = 100, trialWindowMillis = 20)
        window.recordVerified(EntitlementState.Active(now + 1_000, "annual", true), now)

        assertEquals(EntitlementState.OfflineTemporary(now + 100), window.fallback(now + 1))
        assertNull(window.fallback(now + 100))

        window.recordVerified(EntitlementState.Trial(now + 1_000, "annual"), now)
        assertEquals(EntitlementState.OfflineTemporary(now + 20), window.fallback(now + 1))

        window.recordVerified(EntitlementState.Active(now + 5, "annual", true), now)
        assertEquals(EntitlementState.OfflineTemporary(now + 5), window.fallback(now + 1))
        assertNull(window.fallback(now + 5))
    }

    private fun map(snapshot: PremiumEntitlementSnapshot): EntitlementState =
        EntitlementMapper.map(PurchaseVerification.VERIFIED, snapshot, now)

    private fun snapshot(
        verification: PurchaseVerification = PurchaseVerification.VERIFIED,
        isActive: Boolean = true,
        expiresAt: Long? = now + 10_000,
        isTrial: Boolean = false,
        willRenew: Boolean = true,
        billingIssue: Boolean = false,
        graceExpiry: Long? = null,
        autoResume: Long? = null,
    ) = PremiumEntitlementSnapshot(
        verification = verification,
        productId = "annual",
        isActive = isActive,
        expiresAtEpochMillis = expiresAt,
        isTrial = isTrial,
        willRenew = willRenew,
        billingIssueDetected = billingIssue,
        gracePeriodExpiresAtEpochMillis = graceExpiry,
        autoResumeAtEpochMillis = autoResume,
    )
}
