# Cloud review — `monetization-foundation` @ `29c418c` (follow-up)

**Reviewer:** cloud AI agent (Arena session `arena/01a072dd-novaiptv`).
**Scope:** `git diff 3c2afcd..29c418c` — 19 files, +598/−82. Source-read only; this sandbox has no JDK/Gradle/Android SDK, so builds/tests were not reproduced here. Prior review: `MONETIZATION_FOUNDATION_REVIEW_RESPONSE_2026-09-05.md`.
**Verdict:** Approve the approach. All six asked items verified. One ordering nit in the mapper (item 2) worth a one-line fix before Play Console configuration. `main` untouched is respected.

## 1. Offline entitlement window — correct

`OfflineEntitlementWindow` (in `EntitlementMapper.kt`) is genuinely bounded and non-extending:

- 72 h paid / 24 h trial, capped by `min(storeExpiry, now + window)`. Overflow-guarded.
- `recordVerified()` is called only from `accept()` (success path). `fallback()` is read-only, so a second failure while offline returns the same window — it cannot extend itself. The "never extends itself" doc comment holds.
- Verified `Free` / unverified / hold / paused / expired states reset the window to `null` (the `else -> null` branch). Cancellation therefore wipes offline access on next successful refresh. Correct.
- Window is in-memory (app-lifetime). Restart → `Checking` → `Pending` (item 3 below), never a stale grant. Correct.
- `fail()` split is right: only CustomerInfo-refresh failures consult the window; offering/purchase/restore/manage failures leave entitlement untouched. Non-network failures (`NOT_CONFIGURED`, `PLAY_STORE_BLOCKED`, `VERIFICATION_FAILED`) bypass the window and deny immediately — correct, don't burn offline grace on config errors.
- Pinned by `offlineWindowIsBoundedByWindowAndStoreExpiryAndNeverExtendsOnFailure`. No finding here.

## 2. RevenueCat state mapping — approve with one nit

Extracted pure `EntitlementMapper` + `EntitlementMapperTest` close prior findings #1 and #2. Covered: trial, active, non-renewing active, grace-while-RC-still-active, hold, paused, expired, stale-active-past-expiry (new guard the old code lacked — good), FAILED + NOT_REQUESTED verification, absent entitlement → Free.

**Nit (fix before Play Console setup):** `autoResumeAt → Paused` is now checked *before* `isActive`. In `afca674` Paused required `!isActive`. If `autoResumeDate` is ever present while `isActive` (e.g. a scheduled-pause window), an active subscriber maps to `Paused`, which denies when enforcement flips on. Recommend scoping it back to `!isActive`:

```kotlin
if (!premium.isActive) {
    premium.autoResumeAtEpochMillis?.let { return EntitlementState.Paused(it) }
    ...
}
```

or keep current order with a comment justifying why active+autoResume must deny. Either is fine; silent behavior change is not.

Two notes, no action: broadening `billingIssueDetected` to OR the subscription-level signal into the grace decision is a fix, not a regression. `NOT_REQUESTED → VERIFICATION_FAILED → deny` is now pinned by test — prior finding #3 is closed as explicit intent, and deny-on-unverified is the safe choice under `INFORMATIONAL`.

## 3. Premium action entry points — complete

Every `recordings.schedule` (GuideVM, HomeVM, PlayerVM `startRecording`) and every `reminders.schedule` (GuideVM, HomeVM) is gated. Full inventory: catch-up (Guide + Home via `allowCatchup`), timeshift (`startOver`), multiview + extra playlists (all `goPremium` call sites in `NovaNavHost`), channel/group editors, backup export+import buttons (`allowBackup`), non-MIDNIGHT themes (`setTheme`), subtitle search/apply/download. Cold-start `Checking → Pending` (toast + silent `refresh()`, no paywall push) fixes prior finding #4; `Pending` sets no `pendingFeature`, so no stray return-flow trigger. Auto subtitle download uses silent `hasAccess` — right call, no paywall popup during autoplay.

Minor: `SettingsViewModel.export/restore` themselves are ungated and rely on the button-level `allowBackup()` check. Acceptable (no other callers), but a comment at those functions noting "entry-gated via `allowBackup()`" would prevent a future caller from bypassing it.

## 4. Purchase/restore return flow — correct

`pendingFeature` is set only on `Denied`; `SubscriptionRoute(returnAfterPurchase = pendingFeature != null)` auto-pops via `LaunchedEffect(entitlement, …)` once `grantsPremiumAt`; cleared on back. Settings-originated visits (`pendingFeature == null`) are unaffected. Edge case walks correctly: if entitlement flips premium between denial and navigation, the screen bounces straight back — desired. `PremiumActionGateTest` covers Pending-vs-Denied and consume/clear. No finding. (No timeout if entitlement never flips, e.g. pending purchase — acceptable, it *is* the paywall.)

## 5. Recordings after expiry — protected as claimed

No playback gate on recordings, no worker-side entitlement check or cancellation — already-scheduled jobs and existing files survive expiry by construction (gates are entry-only). Confirm once on device: schedule → expire → job still fires and file still plays. Cosmetic note: an expired user keeps an already-applied premium theme (no revert logic) — fine, don't add any.

## 6. Boundary opinions: backup/restore, online subtitles

- **Online subtitles as Premium: yes.** It's an ongoing third-party cost (OpenSubtitles search/download); local/submuxed subtitle rendering stays free. Right boundary.
- **Backup export as Premium: defensible. Backup import as Premium: reconsider.** Gating import means an expired (or new-device, or factory-reset) user cannot recover their own data — classic lock-in complaint and support burden. Suggest splitting: `BACKUP_EXPORT` premium, import free. Cheap change now (`allowBackup()` → two functions), expensive argument later.

## Verification evidence

`MONETIZATION_VERIFICATION_2026-09-05.md` lists 156 unit tests, `lintDebug`, `assembleRelease`, and `dependencyInsight` (BillingClient 8.3.0 only via RevenueCat 10.19.1), plus an explicit statement that real purchase/renewal/hold/offline paths still need internal-track TV-hardware testing. That limitation note is exactly right. Prior finding #5 (API-surface compile risk) is closed by the reported successful compile — I cannot independently reproduce it here.

## Recommended order from here

1. One-line mapper `Paused` scoping fix (item 2) + consider the export/import split (item 6).
2. Then proceed as planned: Play Console monthly/annual + 30-day annual trial, RevenueCat entitlement/offering, enforcement still off, internal track on TV hardware.
