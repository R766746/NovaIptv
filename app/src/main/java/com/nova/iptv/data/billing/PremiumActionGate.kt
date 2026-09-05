package com.nova.iptv.data.billing

import com.nova.iptv.domain.monetization.FeatureAccess
import com.nova.iptv.domain.monetization.FeatureAccessPolicy
import com.nova.iptv.domain.monetization.PremiumFeature
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PremiumActionRequest(
    val id: Long,
    val feature: PremiumFeature,
    val access: FeatureAccess,
)

/**
 * Single entry point for Premium action checks. It keeps screens independent
 * from RevenueCat and lets the root navigator handle a denial consistently.
 */
@Singleton
class PremiumActionGate @Inject constructor(
    private val billing: BillingGateway,
    private val policy: FeatureAccessPolicy,
) {
    private val nextId = AtomicLong()
    private val _request = MutableStateFlow<PremiumActionRequest?>(null)
    val request: StateFlow<PremiumActionRequest?> = _request.asStateFlow()
    private val _pendingFeature = MutableStateFlow<PremiumFeature?>(null)
    val pendingFeature: StateFlow<PremiumFeature?> = _pendingFeature.asStateFlow()

    fun hasAccess(feature: PremiumFeature, nowEpochMillis: Long = System.currentTimeMillis()): Boolean =
        policy.access(feature, billing.entitlement.value, nowEpochMillis) == FeatureAccess.Allowed

    fun allow(feature: PremiumFeature, nowEpochMillis: Long = System.currentTimeMillis()): Boolean {
        val access = policy.access(feature, billing.entitlement.value, nowEpochMillis)
        if (access == FeatureAccess.Allowed) return true
        if (access is FeatureAccess.Denied) _pendingFeature.value = feature
        _request.value = PremiumActionRequest(nextId.incrementAndGet(), feature, access)
        return false
    }

    fun consume(requestId: Long) {
        if (_request.value?.id == requestId) _request.value = null
    }

    fun clearPendingFeature() {
        _pendingFeature.value = null
    }
}
