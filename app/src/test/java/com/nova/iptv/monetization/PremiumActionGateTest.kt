package com.nova.iptv.monetization

import android.app.Activity
import android.content.Context
import com.nova.iptv.data.billing.BillingGateway
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.EntitlementState
import com.nova.iptv.domain.monetization.FeatureAccess
import com.nova.iptv.domain.monetization.FeatureAccessPolicy
import com.nova.iptv.domain.monetization.PremiumFeature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumActionGateTest {
    @Test
    fun disabledEnforcementAllowsActionWithoutRequest() {
        val billing = FakeBilling(EntitlementState.Free)
        val gate = PremiumActionGate(billing, FeatureAccessPolicy(false))

        assertTrue(gate.allow(PremiumFeature.SCHEDULED_RECORDING, nowEpochMillis = 1))
        assertNull(gate.request.value)
    }

    @Test
    fun checkingRequestsRefreshWithoutPretendingPremiumIsRequired() {
        val billing = FakeBilling(EntitlementState.Checking)
        val gate = PremiumActionGate(billing, FeatureAccessPolicy(true))

        assertFalse(gate.allow(PremiumFeature.MULTIVIEW, nowEpochMillis = 1))
        assertEquals(FeatureAccess.Pending, gate.request.value?.access)
        assertNull(gate.pendingFeature.value)
    }

    @Test
    fun denialIncludesFeatureAndCanBeConsumedOnce() {
        val billing = FakeBilling(EntitlementState.Free)
        val gate = PremiumActionGate(billing, FeatureAccessPolicy(true))

        assertFalse(gate.allow(PremiumFeature.PROGRAM_REMINDERS, nowEpochMillis = 1))
        val request = requireNotNull(gate.request.value)
        assertEquals(PremiumFeature.PROGRAM_REMINDERS, request.feature)
        assertTrue(request.access is FeatureAccess.Denied)
        assertEquals(PremiumFeature.PROGRAM_REMINDERS, gate.pendingFeature.value)

        gate.consume(request.id)
        assertNull(gate.request.value)
        gate.clearPendingFeature()
        assertNull(gate.pendingFeature.value)
    }

    @Test
    fun silentAccessCheckNeverCreatesNavigationRequest() {
        val billing = FakeBilling(EntitlementState.Free)
        val gate = PremiumActionGate(billing, FeatureAccessPolicy(true))

        assertFalse(gate.hasAccess(PremiumFeature.ADVANCED_VOD, nowEpochMillis = 1))
        assertNull(gate.request.value)
    }

    private class FakeBilling(initial: EntitlementState) : BillingGateway {
        override val entitlement: StateFlow<EntitlementState> = MutableStateFlow(initial)
        override val offering: StateFlow<BillingOffering?> = MutableStateFlow(null)
        override fun initialize() = Unit
        override suspend fun refresh() = BillingActionResult.Success
        override suspend fun purchase(activity: Activity, packageId: String) = BillingActionResult.Success
        override suspend fun restoreFromUserAction() = BillingActionResult.Success
        override suspend fun openManageSubscriptions(context: Context) = BillingActionResult.Success
    }
}
