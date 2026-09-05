package com.nova.iptv.monetization

import com.nova.iptv.domain.monetization.AccessDenialReason
import com.nova.iptv.domain.monetization.EntitlementState
import com.nova.iptv.domain.monetization.FeatureAccess
import com.nova.iptv.domain.monetization.FeatureAccessPolicy
import com.nova.iptv.domain.monetization.PremiumFeature
import org.junit.Assert.assertEquals
import org.junit.Test

class FeatureAccessPolicyTest {
    private val now = 1_000_000L

    @Test
    fun disabledEnforcementPreservesEveryExistingFeature() {
        val policy = FeatureAccessPolicy(enforcementEnabled = false)

        PremiumFeature.entries.forEach { feature ->
            assertEquals(FeatureAccess.Allowed, policy.access(feature, EntitlementState.Free, now))
        }
    }

    @Test
    fun activeTrialSubscriptionGraceAndBoundedOfflineStateGrantPremium() {
        val policy = FeatureAccessPolicy(enforcementEnabled = true)
        val allowedStates = listOf(
            EntitlementState.Trial(now + 1, "annual"),
            EntitlementState.Active(now + 1, "annual", willRenew = true),
            EntitlementState.Active(null, "lifetime", willRenew = false),
            EntitlementState.GracePeriod(now + 1, "annual"),
            EntitlementState.OfflineTemporary(now + 1),
        )

        allowedStates.forEach { state ->
            assertEquals(
                FeatureAccess.Allowed,
                policy.access(PremiumFeature.MULTIVIEW, state, now),
            )
        }
    }

    @Test
    fun expiredTrialGraceAndOfflineCacheDoNotGrantPremium() {
        val policy = FeatureAccessPolicy(enforcementEnabled = true)
        val expiredStates = listOf(
            EntitlementState.Trial(now, "annual"),
            EntitlementState.Active(now, "annual", willRenew = false),
            EntitlementState.GracePeriod(now, "annual"),
            EntitlementState.OfflineTemporary(now),
            EntitlementState.Expired(now),
        )

        expiredStates.forEach { state ->
            assertEquals(
                FeatureAccess.Denied(AccessDenialReason.PREMIUM_REQUIRED),
                policy.access(PremiumFeature.SCHEDULED_RECORDING, state, now),
            )
        }
    }

    @Test
    fun transitionalStatesReturnSpecificRecoverableReasons() {
        val policy = FeatureAccessPolicy(enforcementEnabled = true)

        assertEquals(
            FeatureAccess.Denied(AccessDenialReason.CHECKING),
            policy.access(PremiumFeature.MULTIVIEW, EntitlementState.Checking, now),
        )
        assertEquals(
            FeatureAccess.Denied(AccessDenialReason.PAYMENT_ON_HOLD),
            policy.access(PremiumFeature.MULTIVIEW, EntitlementState.OnHold("annual"), now),
        )
        assertEquals(
            FeatureAccess.Denied(AccessDenialReason.PAUSED),
            policy.access(PremiumFeature.MULTIVIEW, EntitlementState.Paused(now + 10), now),
        )
    }
}
