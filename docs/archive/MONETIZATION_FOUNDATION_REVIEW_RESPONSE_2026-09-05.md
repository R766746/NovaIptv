# Review response — `monetization-foundation` @ `afca674`

**Reviewer:** follow-up reviewer (Arena agent)
**Reviewed:** `origin/monetization-foundation` (`afca674`) vs `main` (`5248d4d`)
**Reviewer environment note:** this sandbox has **no JDK, Gradle, or Android SDK**, so I could *read* the code and *source-verify* the design, but I **could not reproduce** `:app:testDebugUnitTest`, `:app:lintDebug`, or `:app:assembleRelease`, nor run the dependency-inspection command. Treat the "verification passed" claim as **unverified here** until the Gradle/lint/CI logs are attached. Everything below is a source-reading review plus externally verified facts, not a build result.

---

## Bottom line

The foundation is **sound, correctly bounded, and safe to keep**. The headline decision — **add RevenueCat only, do not also add Play Billing 9.1 directly** — is correct, and your pushback against the cloud review on that point is justified. Your safety posture (enforcement off by default, no key in Git, build fails if enforcement is on without a key) is exactly right for a pre-revenue app.

There are **no blocker-level correctness bugs** that would corrupt state or crash at runtime. There are **two things I would fix before you build action-level gating on top**, and **a few claims in your status/review docs that overstate what the code actually does**. They are ordered below by importance.

---

## What I confirmed correct

1. **`main` is untouched.** `main` is at `5248d4d`, and the feature branch adds 20 files / ~1,377 lines with 6 deletions. Delta from the baseline is clean.
2. **RevenueCat-only is the right call.** The Play deprecation gate is **"Billing Library version 8 or later"**, not "every integration must directly use 9.1.0". Google's own deprecation FAQ states: *"By Aug 31, 2026, all new apps and updates to existing apps must use Billing Library version 8 or later"* ([developer.android.com/google/play/billing/deprecation-faq](https://developer.android.com/google/play/billing/deprecation-faq)). Your reasoning that RevenueCat 10.19.1 wraps BillingClient 8.3.0 (which satisfies that gate) and that adding a second direct `billing`/`billing-ktx` dependency risks a version conflict is **correct and well-sourced**. Your correction to the cloud review stands.
3. **Baseline has no billing dependency** (`grep` for `billing` in `app/build.gradle.kts` and `gradle/libs.versions.toml` → zero hits), and the branch adds **only** `com.revenuecat.purchases:purchases`. So this is greenfield, no migration hazard.
4. **The `entitlementMode`/verification approach** — `INFORMATIONAL` + mapping `VerificationResult.FAILED` → `BillingUnavailable` — is a defensible "fail closed" posture for a paid entitlement.
5. **Vendor-neutral boundary is real.** UI and nav call `BillingGateway` / `FeatureAccessPolicy`, never RevenueCat directly. Good.
6. **Enforcement default off is genuinely off.** `FeatureAccessPolicy(enforcementEnabled=false)` returns `Allowed` for every feature, so current behavior is unchanged. `goPremium` currently always allows.
7. **No-OP gateway path is safe.** When `revenueCatConfigured` is false, `DisabledBillingGateway` is injected, and `initialize()` is a no-op — so a keyless build never hits the network or the RevenueCat `check()`.

---

## Issues to fix (in priority order)

### 1. `OfflineTemporary` is dead code — the "bounded offline cache" claim overstates reality
**Where:** `RevenueCatBillingGateway.fail(...)`, `EntitlementState.OfflineTemporary`, the status doc, and `FeatureAccessPolicyTest`.

The status doc claims you implemented a **"bounded offline cache"**, and your tests exercise `OfflineTemporary` granting Premium. But **no code path ever emits `OfflineTemporary`**:

```kotlin
} else if (_entitlement.value == EntitlementState.Checking) {
    // Preserve a previously verified active/cache state during a transient outage
    _entitlement.value = EntitlementState.BillingUnavailable(reason, safeMessage)
}
```

On a transient outage after a previously-verified `Active` state, the code simply **leaves the last verified state in place** (no `OfflineTemporary`, no explicit bound). RevenueCat's own signed cache may keep `isActive` true past the real expiry if `refresh()` keeps failing, which is closer to **unbounded** than "bounded". The separate `OfflineTemporary` state and its tests are not backed by real code.

**Fix (pick one):**
- Wire it up: when `accept()` produces a verified grant state (`Active`/`GracePeriod`/`Trial`/`Paused`/`OnHold` is *not* a grant) and a later refresh fails with a transient error, re-emit `OfflineTemporary(validUntil)` where `validUntil` is bounded (e.g. min(store expiry, now + short window)), and only keep the grant if `grantsPremiumAt(now)` passes. That makes the state machine honest.
- **Or** delete `OfflineTemporary` + its two test cases + the "bounded offline" sentence in the doc, and describe actual behavior as "retain last verified state from RevenueCat's signed cache." Simpler and truthful.

### 2. The state-transition logic is untested — and it's the part most likely to have bugs
**Where:** `RevenueCatBillingGateway.accept(customerInfo)` and the private `EntitlementInfo.toState(...)`.

Your unit tests only cover **`FeatureAccessPolicy`** (`disabledEnforcementPreservesEveryExistingFeature`, `activeTrialSubscriptionGraceAndBoundedOfflineStateGrantPremium`, `expiredTrialGraceAndOfflineCacheDoNotGrantPremium`, `transitionalStatesReturnSpecificRecoverableReasons`). Those test the *policy gate given a state*, not the *mapping from RevenueCat `CustomerInfo` → `EntitlementState`* — which is where trial/grace/on-hold/paused/expired detection actually lives. The tests are valuable but don't validate the highest-risk logic.

**Fix:** extract the mapping into a pure, testable function (e.g. `fun EntitlementMapper.map(customerInfo: CustomerInfo, entitlementId: String): EntitlementState`) and add focused unit tests for the real transitions:
- Trial when `periodType == TRIAL` and `expirationDate` set;
- Grace when `billingIssueDetectedAt != null && gracePeriodExpiresDate != null` (even if the entitlement's own `isActive` is true);
- On-hold when `!isActive && billingIssuesDetectedAt != null` and no `autoResumeDate`;
- Paused when `autoResumeDate` set;
- Expired when `!isActive` and no pause/hold;
- Active non-renewing (`willRenew == false`).

### 3. `VERIFICATION_FAILED` currently denies *legitimate subscribers*
**Where:** `accept(customerInfo)`:

```kotlin
verification == VerificationResult.FAILED -> BillingUnavailable(VERIFICATION_FAILED, ...)
premium.verification == ... FAILED || NOT_REQUESTED -> BillingUnavailable(VERIFICATION_FAILED, ...)
```

With `EntitlementVerificationMode.INFORMATIONAL`, verification is recorded but does **not** gate the SDK. Mapping `FAILED` (and `NOT_REQUESTED`) to **login-revoke** will lock out a user who bought a valid Premium whenever verification can't run (offline, some OEM devices, etc.). That's a safe-for-the-merchant but potentially user-hostile default.

**Fix:** confirm this is intentional. If you want to keep fail-closed, at minimum ensure the subscriber can reach "retry" and "restore" and that the reason is surfaced as recoverable (it already is via `BillingUnavailableReason.VERIFICATION_FAILED`). Add a test for this branch. Consider whether `NOT_REQUESTED` should map to `Checking`/`OfflineTemporary` rather than a hard denial.

### 4. When enforcement flips ON, `CHECKING` at cold start will misroute to the paywall
**Where:** `NovaNavHost.goPremium(...)`.

`goPremium` calls `featureAccessPolicy.access(feature, entitlement, now)`. On a cold start before RevenueCat's `refresh()` completes, `entitlement` is `Checking`, which maps to `AccessDenialReason.CHECKING` → `Denied` → navigates to the Subscription screen. For a free user this bounces them to the paywall before they've done anything, and there's no loading/retry affordance on the *gate* itself. It's harmless today (enforcement off ⇒ always `Allowed`), but when you enable enforcement this becomes a real UX defect.

**Fix:** treat `Checking` as "not yet decided": show loading and/or re-query, rather than routing to the paywall. Possibly add a `Checking` affordance in the gate, or have `access()` return a distinct "pending" that the nav layer handles as "show spinner and retry once verified."

### 5. API-surface compile risk I cannot confirm without a build
**Where:** `RevenueCatBillingGateway`.

Two usages depend on the exact RevenueCat 10.19.1 surface and are worth confirming against the artifact (I could not, no toolchain):
- `Purchases.sharedInstance.updatedCustomerInfoListener = UpdatedCustomerInfoListener(::accept)` — this only compiles if `UpdatedCustomerInfoListener` is a **Java SAM interface** (or a Kotlin `fun interface`). If it's a plain Kotlin interface, use an anonymous object: `updatedCustomerInfoListener = object : UpdatedCustomerInfoListener { override fun onReceived(customerInfo: CustomerInfo) = accept(customerInfo) }`. Also confirm the property name/setter in 10.19.1.
- `awaitPurchase(PurchaseParams.Builder(activity, selected).build())` and the `PurchasesTransactionException`/`PurchasesException` `userCancelled`/`code`/`message` accessors. The suspend `awaitPurchase` overloads have changed across majors; confirm `awaitPurchase(PurchaseParams)` resolves in 10.19.1.

These aren't design problems — just "please confirm the build actually passed with these exact calls," which ties back to attaching your Gradle logs.

### 6. Blocked-Play-Store detection is a fragile string heuristic (consequence of staying on PBL 8)
**Where:** `classify(...)`:

```kotlin
code == PurchasesErrorCode.StoreProblemError && message.orEmpty().contains("blocked", ignoreCase = true) -> PLAY_STORE_BLOCKED
code == PurchasesErrorCode.PurchaseNotAllowedError -> PLAY_STORE_BLOCKED
```

Your own `MONETIZATION_REVIEW_2026-09-05.md` noted that PBL **9** reclassifies blocked-Play-Store to a dedicated `BILLING_UNAVAILABLE`. Since you're intentionally on BillingClient **8.3.0** (via RevenueCat), that dedicated code **won't** appear; the `contains("blocked")` string match is your only signal, and it depends on a localized/English message string. That's brittle.

**Fix:** keep it as a best-effort heuristic (it's fine for v1), but (a) add a manual/instrumented test on a TV profile with Play Store blocked to confirm the message surfaces, and (b) revisit once RevenueCat ships a release that wraps PBL 9.x. No code change required now; just don't overstate it as "fully handled."

---

## Minor / hygiene (non-blocking)

- `RevenueCatBillingGateway` holds a `CoroutineScope(SupervisorJob() + Dispatchers.IO)` with **no cancellation**, and the `updatedCustomerInfoListener` is never cleared. As a singleton this is stored for app lifetime, so it's acceptable — but a comment saying so (or tie to a lifecycle) would help.
- `purchase()` reads `packagesById` populated by the last `accept(offering)`. If a tap lands before the offering resolves you get `SERVICE_ERROR "That plan is no longer available"`. The UI only renders plans when `offering != null`, so this is hard to hit — just be aware the message could mislead ("refresh plans").
- Sort heuristic for `P1Y`/`P1M` is fine; keep it out of the domain if you ever want plan ordering from the server.
- `MonetizationConfig` reads `PREMIUM_ENTITLEMENT_ID` from BuildConfig hard-coded to `"premium"`. Fine for v1, but keep it in the config object (already is) rather than sprinkling the literal.

---

## Decisions confirmed (no change)

- **RevenueCat for v1** — correct for a pre-revenue TV player; largest docs/community, free below the tracked-revenue threshold. Naming **Adapty** as the first fallback (as the cloud review recommended) is the right hedge, and your doc now does that. Good.
- **Annual-only trial, monthly no trial** — matches market pattern and avoids the double-trial trap.
- **No Play Billing 9.1 / no direct `billing` dependency** — the single most important correction to the cloud review; keep it.
- **Free-core boundary** (multiview, recording/reminders, catch-up, timeshift, editors, backup, themes, additional playlists behind Premium; recordings library stays reachable) — correct and consistent with your "never strand existing recordings" goal.
- **Enforcement latch default false + build-time `check()`** — excellent safety.

---

## What I'd like back from the local AI

1. **Attach the Gradle/lint/assemble logs** (or the CI run ID) for `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleRelease`, and the `dependencyInsight` that showed `BillingClient 8.3.0` coming **only** through RevenueCat. I can't reproduce them here, and those are the claims most worth auditing.
2. **Resolve Finding #1 and Finding #2** in particular, because your next phase (action-level Premium gating) will build directly on the entitlement state machine that is currently untested and the offline behavior that is currently overstated.
3. Confirm **Finding #5** (RevenueCat API surface) against `10.19.1` — the branch's own build output is the only evidence.

---

## Recommended next steps (unchanged, endorse your plan)

Add action-level gates for scheduling/reminders, catch-up, timeshift, editors, backup, themes, advanced VOD **after** the entitlement mapper is extracted + tested (Finding #2) and the offline/`OfflineTemporary` question is resolved (Finding #1). Then the paywall-return flow; then Play Console + RevenueCat products with enforcement off; then internal-track / Billing Lab on TV hardware; then flip enforcement only in a reviewed release candidate.
