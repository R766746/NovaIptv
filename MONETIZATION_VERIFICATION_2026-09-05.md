# Monetization verification — 2026-09-05

**Branch:** `monetization-foundation`  
**Protected baseline:** `main` at `5248d4d`  
**Environment:** Windows, JBR 21, local Android SDK and Gradle wrapper

## Commands run locally

```text
./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL
158 tests, 0 failures, 0 errors

./gradlew :app:compileDebugKotlin
successful

./gradlew :app:lintDebug :app:assembleRelease
successful (exit 0)

./gradlew :app:dependencyInsight \
  --dependency com.android.billingclient \
  --configuration releaseRuntimeClasspath
BUILD SUCCESSFUL
```

Resolved billing path:

```text
com.android.billingclient:billing:8.3.0
\--- com.revenuecat.purchases:purchases:10.19.1
     \--- releaseRuntimeClasspath
```

There is no direct `billing` or `billing-ktx` dependency in Vesper. Compilation also confirms that the RevenueCat 10.19.1 listener, `awaitPurchase(PurchaseParams)`, transaction exception, restore, and manage-subscription APIs used by the adapter resolve successfully.

## Added state-machine coverage

- trial;
- active and non-renewing active;
- grace period while RevenueCat still reports the entitlement active;
- payment hold;
- pause/auto-resume;
- active entitlements that also carry a future auto-resume date remain active;
- expired and stale-active-past-expiry;
- failed and not-requested verification;
- absent Premium entitlement/free state;
- bounded offline windows capped by store expiry;
- `Checking` as pending rather than paywall denial;
- enforcement-off compatibility and one-shot action-gate requests.
- pending-action state is retained only for a real denial and cleared after the return flow.
- monthly and annual plans both advertise a 30-day trial only when the eligible Play offer contains `P30D`.

## Important limitation

This verifies compilation, unit behavior, lint, release assembly, and the dependency graph. Real purchase, trial eligibility, renewal, cancellation, grace/hold, restore, blocked Play Store, and offline behavior still require a Play internal-track license tester on actual TV hardware after Play Console and RevenueCat are configured.
