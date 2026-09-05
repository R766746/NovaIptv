package com.nova.iptv.data.billing

data class MonetizationConfig(
    val enforcementEnabled: Boolean,
    val revenueCatGoogleApiKey: String,
    val premiumEntitlementId: String,
) {
    val revenueCatConfigured: Boolean
        get() = revenueCatGoogleApiKey.isNotBlank()
}
