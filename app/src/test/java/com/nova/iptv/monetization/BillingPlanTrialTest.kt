package com.nova.iptv.monetization

import com.nova.iptv.domain.monetization.BillingPlan
import com.nova.iptv.domain.monetization.hasThirtyDayTrial
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingPlanTrialTest {
    @Test
    fun monthlyAndAnnualBothShowEligibleThirtyDayTrial() {
        assertTrue(plan("P1M", "P30D").hasThirtyDayTrial)
        assertTrue(plan("P1Y", "P30D").hasThirtyDayTrial)
    }

    @Test
    fun planNeverClaimsTrialWhenPlayReturnsNoEligibleThirtyDayOffer() {
        assertFalse(plan("P1M", null).hasThirtyDayTrial)
        assertFalse(plan("P1Y", "P14D").hasThirtyDayTrial)
    }

    private fun plan(period: String, trial: String?) = BillingPlan(
        packageId = period,
        productId = "vesper_premium",
        title = "Premium",
        formattedPrice = "$0.00",
        billingPeriodIso8601 = period,
        freeTrialPeriodIso8601 = trial,
    )
}
