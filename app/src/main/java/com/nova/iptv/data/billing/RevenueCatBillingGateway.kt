package com.nova.iptv.data.billing

import android.app.Activity
import android.content.Context
import com.nova.iptv.BuildConfig
import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.BillingPlan
import com.nova.iptv.domain.monetization.BillingUnavailableReason
import com.nova.iptv.domain.monetization.EntitlementState
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.EntitlementInfo
import com.revenuecat.purchases.EntitlementVerificationMode
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Offering
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PeriodType
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.PurchasesException
import com.revenuecat.purchases.PurchasesTransactionException
import com.revenuecat.purchases.VerificationResult
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import com.revenuecat.purchases.awaitShowManageSubscriptions
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * RevenueCat adapter. RevenueCat owns BillingClient, purchase acknowledgement,
 * receipt verification, and its signed local CustomerInfo cache.
 */
class RevenueCatBillingGateway(
    private val appContext: Context,
    private val config: MonetizationConfig,
) : BillingGateway {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initializationLock = Any()
    private val offlineWindow = OfflineEntitlementWindow()
    private var initialized = false
    private var packagesById: Map<String, Package> = emptyMap()

    private val _entitlement = MutableStateFlow<EntitlementState>(EntitlementState.Checking)
    override val entitlement: StateFlow<EntitlementState> = _entitlement.asStateFlow()

    private val _offering = MutableStateFlow<BillingOffering?>(null)
    override val offering: StateFlow<BillingOffering?> = _offering.asStateFlow()

    override fun initialize() {
        synchronized(initializationLock) {
            if (initialized) return
            check(config.revenueCatConfigured) { "RevenueCat public SDK key is missing" }

            if (!Purchases.isConfigured) {
                Purchases.logLevel = if (BuildConfig.DEBUG) LogLevel.INFO else LogLevel.WARN
                Purchases.configure(
                    PurchasesConfiguration.Builder(appContext, config.revenueCatGoogleApiKey)
                        .entitlementVerificationMode(EntitlementVerificationMode.INFORMATIONAL)
                        .automaticDeviceIdentifierCollectionEnabled(false)
                        .diagnosticsEnabled(false)
                        .build(),
                )
            }
            Purchases.sharedInstance.updatedCustomerInfoListener = UpdatedCustomerInfoListener(::accept)
            initialized = true
        }

        scope.launch { refresh() }
    }

    override suspend fun refresh(): BillingActionResult {
        ensureInitialized()
        val purchases = Purchases.sharedInstance
        try {
            accept(purchases.awaitCustomerInfo())
        } catch (error: PurchasesException) {
            return fail(error, updateEntitlement = true)
        } catch (error: Throwable) {
            return failUnexpected(error, updateEntitlement = true)
        }
        return try {
            accept(purchases.awaitOfferings().current)
            BillingActionResult.Success
        } catch (error: PurchasesException) {
            // An offering outage must not downgrade customer access that was
            // successfully refreshed immediately above.
            fail(error, updateEntitlement = false)
        } catch (error: Throwable) {
            failUnexpected(error, updateEntitlement = false)
        }
    }

    override suspend fun purchase(activity: Activity, packageId: String): BillingActionResult {
        ensureInitialized()
        val selected = packagesById[packageId] ?: return BillingActionResult.Failure(
            BillingUnavailableReason.SERVICE_ERROR,
            "That plan is no longer available. Refresh plans and try again.",
        )
        return try {
            val result = Purchases.sharedInstance.awaitPurchase(
                PurchaseParams.Builder(activity, selected).build(),
            )
            accept(result.customerInfo)
            BillingActionResult.Success
        } catch (error: PurchasesTransactionException) {
            if (error.userCancelled) BillingActionResult.Cancelled else fail(error, updateEntitlement = false)
        } catch (error: PurchasesException) {
            fail(error, updateEntitlement = false)
        } catch (error: Throwable) {
            failUnexpected(error, updateEntitlement = false)
        }
    }

    override suspend fun restoreFromUserAction(): BillingActionResult {
        ensureInitialized()
        return try {
            accept(Purchases.sharedInstance.awaitRestore())
            BillingActionResult.Success
        } catch (error: PurchasesException) {
            fail(error, updateEntitlement = false)
        } catch (error: Throwable) {
            failUnexpected(error, updateEntitlement = false)
        }
    }

    override suspend fun openManageSubscriptions(context: Context): BillingActionResult {
        ensureInitialized()
        return try {
            Purchases.sharedInstance.awaitShowManageSubscriptions(context)
            BillingActionResult.Success
        } catch (error: PurchasesException) {
            fail(error, updateEntitlement = false)
        } catch (error: Throwable) {
            failUnexpected(error, updateEntitlement = false)
        }
    }

    private fun ensureInitialized() {
        if (!initialized) initialize()
    }

    private fun accept(customerInfo: CustomerInfo) {
        val premium = customerInfo.entitlements[config.premiumEntitlementId]
        val next = EntitlementMapper.map(
            containerVerification = customerInfo.entitlements.verification.toDomainVerification(),
            premium = premium?.toSnapshot(customerInfo),
            nowEpochMillis = System.currentTimeMillis(),
        )
        offlineWindow.recordVerified(next, System.currentTimeMillis())
        _entitlement.value = next
    }

    private fun EntitlementInfo.toSnapshot(customerInfo: CustomerInfo): PremiumEntitlementSnapshot {
        val product = productPlanIdentifier ?: productIdentifier
        val subscription = customerInfo.subscriptionsByProductIdentifier[productIdentifier]
        return PremiumEntitlementSnapshot(
            verification = verification.toDomainVerification(),
            productId = product,
            isActive = isActive,
            expiresAtEpochMillis = expirationDate?.time,
            isTrial = periodType == PeriodType.TRIAL,
            willRenew = willRenew,
            billingIssueDetected = billingIssueDetectedAt != null || subscription?.billingIssuesDetectedAt != null,
            gracePeriodExpiresAtEpochMillis = subscription?.gracePeriodExpiresDate?.time,
            autoResumeAtEpochMillis = subscription?.autoResumeDate?.time,
        )
    }

    private fun VerificationResult.toDomainVerification(): PurchaseVerification = when (this) {
        VerificationResult.FAILED -> PurchaseVerification.FAILED
        VerificationResult.NOT_REQUESTED -> PurchaseVerification.NOT_REQUESTED
        else -> PurchaseVerification.VERIFIED
    }

    private fun accept(current: Offering?) {
        if (current == null) {
            packagesById = emptyMap()
            _offering.value = null
            return
        }
        packagesById = current.availablePackages.associateBy(Package::identifier)
        _offering.value = BillingOffering(
            identifier = current.identifier,
            plans = current.availablePackages.map { pkg ->
                val product = pkg.product
                val option = product.defaultOption
                val recurring = option?.fullPricePhase
                BillingPlan(
                    packageId = pkg.identifier,
                    productId = product.id,
                    title = product.title,
                    formattedPrice = recurring?.price?.formatted ?: product.price.formatted,
                    billingPeriodIso8601 = recurring?.billingPeriod?.iso8601 ?: product.period?.iso8601,
                    freeTrialPeriodIso8601 = option?.freePhase?.billingPeriod?.iso8601,
                )
            }.sortedBy { plan ->
                when (plan.billingPeriodIso8601) {
                    "P1Y" -> 0
                    "P1M" -> 1
                    else -> 2
                }
            },
        )
    }

    private fun fail(error: PurchasesException, updateEntitlement: Boolean): BillingActionResult.Failure {
        val reason = classify(error.code, error.message)
        val safeMessage = when (reason) {
            BillingUnavailableReason.PLAY_STORE_BLOCKED ->
                "Google Play is unavailable or blocked on this profile. Check device restrictions and try again."
            BillingUnavailableReason.NETWORK -> "Cannot reach the purchase service. Check the connection and try again."
            BillingUnavailableReason.VERIFICATION_FAILED -> "The purchase response could not be verified."
            BillingUnavailableReason.NOT_CONFIGURED -> "Purchases are not configured for this build."
            BillingUnavailableReason.SERVICE_ERROR -> "The purchase service is temporarily unavailable."
        }
        if (updateEntitlement) {
            _entitlement.value = if (reason == BillingUnavailableReason.NETWORK || reason == BillingUnavailableReason.SERVICE_ERROR) {
                offlineWindow.fallback(System.currentTimeMillis())
                    ?: EntitlementState.BillingUnavailable(reason, safeMessage)
            } else {
                EntitlementState.BillingUnavailable(reason, safeMessage)
            }
        }
        Timber.w(error, "RevenueCat operation failed: %s", error.code)
        return BillingActionResult.Failure(reason, safeMessage)
    }

    private fun failUnexpected(error: Throwable, updateEntitlement: Boolean): BillingActionResult.Failure {
        Timber.e(error, "Unexpected RevenueCat operation failure")
        val safeMessage = "The purchase service is temporarily unavailable."
        if (updateEntitlement) {
            _entitlement.value = offlineWindow.fallback(System.currentTimeMillis())
                ?: EntitlementState.BillingUnavailable(BillingUnavailableReason.SERVICE_ERROR, safeMessage)
        }
        return BillingActionResult.Failure(
            BillingUnavailableReason.SERVICE_ERROR,
            safeMessage,
        )
    }

    private fun classify(code: PurchasesErrorCode, message: String?): BillingUnavailableReason = when {
        code == PurchasesErrorCode.SignatureVerificationError -> BillingUnavailableReason.VERIFICATION_FAILED
        code == PurchasesErrorCode.NetworkError -> BillingUnavailableReason.NETWORK
        code == PurchasesErrorCode.ConfigurationError || code == PurchasesErrorCode.InvalidCredentialsError ->
            BillingUnavailableReason.NOT_CONFIGURED
        code == PurchasesErrorCode.StoreProblemError && message.orEmpty().contains("blocked", ignoreCase = true) ->
            BillingUnavailableReason.PLAY_STORE_BLOCKED
        code == PurchasesErrorCode.PurchaseNotAllowedError -> BillingUnavailableReason.PLAY_STORE_BLOCKED
        else -> BillingUnavailableReason.SERVICE_ERROR
    }
}
