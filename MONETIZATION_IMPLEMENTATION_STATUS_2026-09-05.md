# Monetization implementation status

**Working branch:** `monetization-foundation`  
**Protected tested baseline:** `main` at `5248d4d`  
**Cloud review imported:** `d368f7c` as `de77f8b`  
**Foundation response imported:** `a749826` as `3c2afcd`
**Follow-up response imported:** `07310be` as `8fb530b`
**Enforcement:** disabled by default; existing app behavior remains available

## Decision after reviewing the cloud report

Proceed with:

- RevenueCat for the first release.
- One `premium` entitlement.
- Annual plan highlighted with a 30-day trial when Play reports the user eligible.
- Monthly plan also offers a 30-day trial when Play reports the user eligible.
- Both offers must use app-wide new-customer eligibility so one Play account cannot claim two trials by switching plans.
- Free-core feature boundary when enforcement is eventually enabled.
- No lifetime product, website checkout, Vesper account, device-slot limit, or custom billing backend in v1.
- No legacy migration because Vesper has no released users.

RevenueCat remains the first choice even though Adapty and Qonversion currently have larger free tiers. Vesper is pre-revenue; reducing purchase-lifecycle and support risk is more important than optimizing a vendor bill that does not yet exist. The vendor-neutral boundary makes a later change possible.

## Corrections to the cloud review

The review's central recommendation is good, but its dependency instruction should not be implemented literally:

1. Google Play's current gate is **Billing Library 8 or later**, not “every integration must directly use 9.1.0.”
2. RevenueCat wraps BillingClient internally and advises against adding or forcing a second direct BillingClient version.
3. The current RevenueCat Android artifact selected here is `10.19.1`. Its dependency graph supplies BillingClient `8.3.0`, which satisfies the current Play requirement.
4. Consequently Vesper adds `com.revenuecat.purchases:purchases` only. It does not add `billing` or `billing-ktx` directly and does not use RevenueCat's phone-oriented paywall UI module.

References: [RevenueCat Android installation](https://www.revenuecat.com/docs/getting-started/installation/android), [RevenueCat SDK architecture](https://www.revenuecat.com/guides/revenuecat-android-sdk), [Maven Central RevenueCat artifact](https://central.sonatype.com/artifact/com.revenuecat.purchases/purchases), [Play Billing release/deprecation information](https://developer.android.com/google/play/billing/release-notes).

## Implemented in the foundation branch

- Added RevenueCat Android SDK through the version catalog.
- Added external build configuration for the RevenueCat Google public SDK key.
- Added a separate `monetizationEnforcementEnabled` safety latch, default `false`.
- The build fails if enforcement is enabled without an SDK key.
- Added vendor-neutral `BillingGateway`, billing plans/offering models, entitlement states, and `FeatureAccessPolicy`.
- Added a no-op gateway for builds without RevenueCat configuration.
- Added the RevenueCat gateway with:
  - idempotent initialization;
  - automatic device-identifier collection disabled;
  - trusted-entitlement response verification enabled;
  - customer status and eligible offering refresh;
  - purchase, explicit user-initiated restore, and manage-subscription actions;
  - trial display derived only from the eligible store offer;
  - localized price derived only from store product data;
  - safe handling for network, verification, configuration, and blocked/unavailable Play Store errors;
  - no purchase-token logging.
- Added a custom Compose TV Premium screen instead of a vendor paywall:
  - D-pad focusable actions;
  - two-plan layout without a vertical scroll trap;
  - status, restore, manage, retry/error, and billing disclosure content;
  - no hard-coded price or currency;
  - no trial claim unless the eligible returned offer contains `P30D`.
- Added Subscription to Settings.
- Added central navigation gates for a second playlist and multiview. They currently allow access because enforcement is disabled. The recordings library deliberately stays reachable so expiry never strands existing files; only scheduling a new recording will be gated.
- Added unit tests proving disabled enforcement preserves every current Premium feature and that trial, active, grace, expiry, hold, pause, and bounded-offline states are handled distinctly.
- Extracted RevenueCat entitlement mapping into pure, unit-tested state logic covering trial, active, grace, hold, pause, expiry, non-renewing access, and verification failure.
- Replaced the implicit retained-state behavior with an explicit offline fallback: 24 hours for a verified trial and 72 hours for paid/grace access, always capped by the store expiry and never extended by repeated failures.
- A cached entitlement is never trusted past the expiry timestamp returned by the store, even if its cached `isActive` flag is stale.
- Split entitlement refresh from offering refresh so a paywall/catalog outage cannot downgrade successfully refreshed customer access.
- Added one app-wide `PremiumActionGate`. `Checking` is now pending, triggers a refresh, and does not falsely route the user to the paywall.
- Added action-level gates for scheduling recordings, reminders, catch-up, start-over/timeshift, channel/group editors, backup export, non-default themes, multiview, and additional playlists. Backup import remains free so users can always recover their own data.
- Premium opened from a denied action returns automatically to the originating screen after purchase/restore. It does not auto-run the original action, preventing unintended recordings or data changes.
- Existing recordings, stopping an active recording, previously scheduled reminder delivery, playlists, favourites, history, credentials, and an already-selected theme are never deleted or forcibly removed on expiry.

## Deliberately not enabled or completed

- No Play Console subscription/base plan/offer exists in this working copy.
- No RevenueCat project/API key is stored in Git.
- No production paywall enforcement is active.
- `ADVANCED_VOD` is narrowly defined as online subtitle discovery/download. Core VOD browsing, playback, episode navigation, autoplay, and embedded subtitles remain free. Automatic online subtitle lookup skips silently without Premium so playback is never interrupted by a paywall.
- Recording policy is explicit: a schedule created while Premium was valid is honored and may start later; expiry prevents new schedules but never cancels a queued or running recording.
- Remote kill-switch service and production monitoring are not configured.
- Store listing, privacy policy, Data safety, terms, pricing, regions, refunds, and billing support material are not updated yet.
- Play license tester, Billing Lab, internal-track purchase, restore, renewal, hold, refund, blocked-store, and Korean consent scenarios are not yet exercised.

## Safety and rollback

- `main` remains the last tested product baseline at `5248d4d`.
- All implementation work stays on `monetization-foundation` until review and device testing pass.
- Default enforcement is false, so a missing offering, key, RevenueCat outage, or Play Store problem cannot lock the current app.
- Do not merge the feature branch to `main` or enable enforcement until the full release gates in `MONETIZATION_30_DAY_TRIAL_PLAN_2026-09-05.md` pass.

## Next implementation order

1. Configure Play Console and RevenueCat development/Test Store products outside Git.
2. Add the public development SDK key locally and test offering eligibility and purchase UI with enforcement still off.
3. Complete privacy/terms/store copy and monitoring.
4. Test through Play internal track and Billing Lab on TV hardware.
5. Enable enforcement only in a reviewed release candidate, then stage the first public launch.
