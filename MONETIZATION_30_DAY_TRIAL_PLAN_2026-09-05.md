# Vesper paid product and 30-day trial plan

**Research date:** 2026-09-05  
**Status:** proposal for review only; no billing or paywall implementation has been started  
**Current app:** `studio.vesper.player`, version 1.0.4, Android/Google TV first, Google Play distribution

## Executive recommendation

Keep Vesper **free to download** and sell a **Vesper Premium auto-renewing subscription through Google Play**, with a Play-managed 30-day free trial for eligible new subscribers.

The recommended launch offer is:

- One entitlement: `vesper_premium`.
- Annual subscription as the highlighted plan, with a 30-day free trial.
- Monthly subscription as a lower-commitment alternative. Use the same trial only if Play eligibility is configured so one customer cannot take one trial on each base plan.
- Consider a lifetime non-consumable purchase only after subscription conversion and support costs are understood.
- There is no legacy-user migration: Vesper has not been released and its only user is the owner/tester.
- Use RevenueCat initially for entitlement and lifecycle handling, or build the Google-native backend described below if full control is worth the extra operational work.
- Keep the first release Google Play-only. Do not add Stripe or website purchase links to the Play build.
- Keep Vesper clearly positioned as a player that supplies no IPTV content. Customers pay for the player features and ongoing development, not channels or media.

This is safer than an app-download price, a device-local trial timer, or a client-only purchase check.

## Important constraint: paid download versus paid subscription

Google Play says that after an app has ever been offered for free, it cannot be changed to paid. Charging for the download would then require a new app and a new package name. Vesper has not been released to users, so this restriction may not yet have been triggered; confirm the current App pricing status in Play Console.

Regardless, a paid download does not provide the desired normal 30-day trial-to-renewal experience. A free download plus a Play-managed in-app subscription remains the coherent path. Here, “paid app” means that use after the trial requires Premium, not that Play charges before installation.

Source: [Google Play Console Help — set up app prices](https://support.google.com/googleplay/android-developer/answer/6334373?hl=en)

## Why Google Play Billing is required

Vesper is charging for digital app functionality. A Play-distributed build must use Google Play Billing for this unless it is enrolled in a specific eligible alternative-billing or external-offers program. The app and Play listing must not steer users to Stripe, PayPal, a website checkout, or another payment method unless the developer has enrolled in and complies with the applicable regional program.

Source: [Google Play payments policy](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en)

This plan assumes the ordinary and lowest-risk route: Google Play Billing everywhere the Play build is distributed.

## What comparable IPTV players indicate

The current market pattern is not a paid download. It is a free installation with premium access sold inside the app:

- [Sparkle TV Player](https://play.google.com/store/apps/details?id=se.hedekonsult.sparkle&hl=en-US) uses in-app purchases. Its Play listing marks sorting, hide/show, timeshift, DVR, multiview, VOD, and multiple sources as Plus features. It also says that the mobile app can purchase Plus for compatible devices.
- [Televizo](https://play.google.com/store/apps/details?id=com.ottplay.ottplay&hl=en-US) is free to install, contains ads, and has in-app purchases.
- [iMPlayer](https://play.google.com/store/apps/details?id=com.myiptvonline.implayer&hl=en-US) is free to install with in-app purchases.
- [OTT Navigator's official FAQ](https://ottnav.github.io/faq.html) documents subscriptions, one-time purchase, device slots, and a companion/account model.

The useful lesson is the model, not their exact prices: low-friction install, honest player-only positioning, then a premium entitlement. Vesper should not copy another app's pricing blindly, and this report intentionally does not rely on unofficial TiviMate websites or unverified pricing claims.

## Product model options

### Option A — full app after trial, then subscription

Users receive all features for 30 days and playback becomes locked when the trial or paid entitlement ends.

Advantages:

- Simple message and implementation boundary.
- Every trial user experiences the whole product.
- Strongest short-term conversion pressure.

Risks:

- A hard wall can generate poor reviews and support load.
- A subscription must continue to provide ongoing value, not just unlock a static app once.

If this model is chosen, expiration must not delete playlists, credentials, recordings, favourites, or history. Settings, export/backup, purchase restoration, privacy information, and subscription management must remain accessible.

### Option B — free core plus Premium trial (recommended product model)

Keep a useful basic player free and place advanced capabilities behind Premium. A reasonable boundary for review is:

**Free core**

- One playlist/provider.
- Live TV playback and basic EPG.
- Basic favourites and recent history.
- Purchase/restore/manage-subscription and data export.

**Premium**

- Multiple playlists/providers.
- Multiview.
- Scheduled recording/DVR and reminders.
- Catch-up and timeshift.
- Advanced channel/category editors, backup/restore, themes, and richer VOD features.

Advantages:

- Closest to the established IPTV-player model.
- Users can verify provider compatibility before paying.
- Lets prospective customers verify that their particular provider works before subscribing.
- Gives a clear ongoing Premium story as compatibility, guide, player, and DVR capabilities improve.

Risk: the exact boundary needs product testing. Live playback should remain useful enough that the free tier is real, not a disguised unusable demo.

### Option C — 30-day trial followed by a lifetime purchase

Google Play one-time products can implement a permanent Premium unlock. However, a normal Play-managed free trial that automatically converts to a lifetime charge is not the subscription model. A custom 30-day trial would need a backend, server time, identity, and abuse prevention.

Advantages:

- No recurring-payment concern for customers.
- A good fit if Vesper does not intend to provide ongoing subscription value.

Risks:

- No native automatic trial conversion to a lifetime purchase.
- A local-only trial is resettable by reinstall, clearing data, clock manipulation, or changing devices.
- Lifetime revenue may not fund long-term support for constantly changing providers and Android/media stacks.

Source: [Google Play one-time products](https://developer.android.com/google/play/billing/one-time-products)

### Option D — new paid app/package

Not recommended. It fragments users, creates a separate listing, complicates data migration, and does not solve the desired trial flow well.

## Recommended commercial shape

Start with:

| Product | Role | Trial |
|---|---|---|
| Annual Premium | Highlighted/default choice | 30 days |
| Monthly Premium | Lower commitment | None, or the same one-time-per-app trial eligibility |
| Lifetime Premium | Optional later | No automatic trial conversion |

Do not choose final prices from competitor anecdotes. Set a testable first price in Play Console, review local purchasing power, service fees, taxes, expected support cost, and conversion. The TV paywall must display the localized price returned by `ProductDetails`; it must never hard-code a currency or amount.

If lifetime is offered later, a starting business heuristic is roughly three to five annual payments, but that is a commercial experiment, not a technical rule.

Google ended product pricing-template management in October 2025, so product prices now need individual management or the relevant API workflow. Source: [Play Console app/product pricing](https://support.google.com/googleplay/android-developer/answer/6334373?hl=en)

## Play Console product design

Proposed stable identifiers (finalize before creating them because IDs cannot be reused freely):

```text
Subscription product: vesper_premium
Base plan:            monthly
Base plan:            annual
Offer:                trial_30d_annual
Offer:                trial_30d_monthly
One-time product:     vesper_lifetime
Entitlement:          premium
```

Owner decision, 2026-09-06: both monthly and annual base plans receive a 30-day trial offer. Configure both with the broadest Play new-customer eligibility that means **never had any subscription in this app**, not merely “never had this base plan.” This prevents a user from taking the annual trial and later taking a second monthly trial. If Play Console cannot enforce that shared eligibility for both offers, do not publish both trials until license testing proves a second trial is rejected.

Google Play supports free-trial phases between 3 days and 3 years. It requires clear disclosure of the offer, recurring price, billing frequency, whether a subscription is required, auto-renewal, and how to cancel. The subscription itself must not be named “Free Trial,” because trial eligibility is not universal.

Source: [Create and manage Play subscriptions](https://support.google.com/googleplay/android-developer/answer/140504?hl=en)

## Safest technical architecture

### Non-negotiable security rule

The app must never be the authority for whether a user is Premium. Do not store `trialStartedAt`, `isPremium`, or an expiry timestamp locally and trust it. Local values can be edited, rolled back, reset, or copied.

The authoritative entitlement must come from a trusted service that verifies the Google purchase token against the Google Play Developer API. The device may keep a short-lived cached entitlement only for offline use.

### Architecture choice 1 — RevenueCat managed entitlements (recommended for Vesper v1)

RevenueCat can wrap Play Billing, verify transactions, maintain subscription state, and send lifecycle webhooks. This removes much of the custom state-machine and receipt-verification code from a project that currently has no backend or account system.

Advantages:

- Fastest route with the smallest billing-specific backend surface.
- Mature handling for renewals, cancellation, grace periods, billing issues, restore, and product changes.
- Dashboard and webhook visibility reduce support and diagnosis risk.
- Current public pricing starts free up to a stated monthly tracked-revenue threshold and then becomes usage based; pricing must be rechecked before committing.

Costs/risks:

- Third-party dependency and ongoing cost.
- Purchase and app-user identifiers are processed by another service, which must be documented in the privacy policy and Play Data safety form.
- Vendor configuration is still security-sensitive. Webhook signatures/authentication, API-key separation, and least privilege remain required.
- Play policy, paywall disclosure, tests, and app behavior remain Vesper's responsibility.

Sources: [RevenueCat Android/Google Play documentation](https://www.revenuecat.com/docs/getting-started/installation/android), [RevenueCat webhook event flows](https://www.revenuecat.com/docs/integrations/webhooks/event-flows), [RevenueCat pricing](https://www.revenuecat.com/pricing)

### Architecture choice 2 — Google-native custom backend

Use Google Play Billing Library in the app, a backend service, Google Play Developer API, Cloud Pub/Sub RTDN, and a small entitlement database. A sensible Google Cloud stack is Cloud Run plus Pub/Sub, Secret Manager, and PostgreSQL/Cloud SQL or Firestore.

Advantages:

- Full ownership of data and lifecycle rules.
- No subscription-management vendor fee.
- Best foundation if Vesper later supports several stores, its own accounts, device limits, or a web product.

Costs/risks:

- Considerably more engineering and operations.
- Vesper becomes responsible for idempotency, out-of-order events, purchase-token replacement, acknowledgements, refunds, grace period, hold, pause, restore, outages, monitoring, and credential rotation.
- A small mistake can wrongly lock paying customers out or grant unpaid access.

Google explicitly recommends a secure backend, Developer API verification, and Real-time Developer Notifications. RTDN messages are signals only; after receiving one, the backend must query Google for the complete current status. Duplicate Pub/Sub `messageId` values must be ignored.

Sources: [Integrate Play Billing with a backend](https://developer.android.com/google/play/billing/backend), [purchase lifecycle and RTDN](https://developer.android.com/google/play/billing/lifecycle), [RTDN reference](https://developer.android.com/google/play/billing/rtdn-reference)

### Architecture choice 3 — client-only Play Billing

Not recommended for a paid product. It has fewer components but creates avoidable fraud, lifecycle, recovery, and customer-support failures. It should exist only as a fake/local debug implementation for UI development, never as the release entitlement authority.

## Project-specific application design

If RevenueCat is selected, its customer/entitlement API replaces most of the custom remote verification below. The app-facing structure should remain vendor-neutral so Vesper can change later.

```text
BillingGateway
  - connect / query products / purchase / restore

EntitlementRepository                 <- single app source of truth
  - combines trusted remote state, Play refresh, and bounded offline cache

EntitlementState
  - Checking
  - Trial(endTime)
  - Active(expiryTime, plan)
  - GracePeriod(expiryTime)
  - OnHold
  - Paused
  - Expired
  - OfflineTemporary(validUntil)
  - BillingUnavailable

FeatureAccessPolicy
  - maps entitlement + selected product model to individual features
```

No screen should read BillingClient or RevenueCat directly. Screens consume `EntitlementRepository`; `FeatureAccessPolicy` decides access. This prevents slightly different paywall rules appearing in Live TV, multiview, recordings, VOD, and Settings.

For a direct Google implementation, suggested backend responsibilities are:

```text
POST /v1/billing/google/verify
GET  /v1/entitlements/current
POST /v1/play/rtdn                    (authenticated Pub/Sub delivery)
```

Store purchase tokens encrypted at rest because the backend may need to query Google with them later. Enforce uniqueness on purchase token and package/product relationship. Keep Google service-account credentials only in backend Secret Manager; never ship them in the APK. Link replacement tokens and retain an auditable status history without retaining IPTV provider data.

Use the server clock for entitlement decisions. The client clock is display-only.

## Correct purchase flow

1. Connect to billing and query current `ProductDetails`; do not rely on cached offer/pricing objects.
2. Present only offers for which Google returns an eligible offer token.
3. Launch the Play purchase UI from the foreground Activity.
4. Treat `PENDING` as pending; do not grant Premium.
5. When Play reports `PURCHASED`, send the purchase token and package/product context to the trusted entitlement service.
6. The service verifies the token with Google (or RevenueCat verifies it), writes the entitlement durably, and only then acknowledges a new purchase.
7. Initial subscription purchases must be acknowledged within Google's deadline or they can be refunded/revoked. Normal subscription renewals do not need another acknowledgement, while new tokens from resubscribe or plan changes must be handled.
8. Refresh purchases/entitlement on foreground, after a purchase callback, after restore, and when the service receives lifecycle events.

Google's current setup documentation uses Play Billing Library **9.1.0**. Use the current supported release at implementation time rather than copying an old version from this document.

Sources: [Play Billing integration](https://developer.android.com/google/play/billing/integrate), [getting ready / current library](https://developer.android.com/google/play/billing/getting-ready), [subscription lifecycle](https://developer.android.com/google/play/billing/lifecycle/subscriptions)

## Subscription state behavior

| Trusted state | Vesper behavior |
|---|---|
| Trial | Premium enabled; show exact end date and next recurring price |
| Active | Premium enabled |
| Cancelled but not expired | Premium stays enabled through paid/trial end |
| Grace period | Keep Premium enabled; show a gentle payment warning |
| Account hold | Block Premium and provide Play payment-fix/manage action |
| Paused | Follow Google's effective entitlement dates; explain state |
| Pending purchase | Do not unlock; show pending payment status |
| Expired | Apply free tier or paywall; retain all user data |
| Revoked/refunded | Remove Premium after authoritative refresh |
| Backend unavailable | Use a short signed cached entitlement; never start a new trial locally |
| Billing unavailable | Keep data/settings accessible and offer retry; do not crash or spin |

An already-running scheduled recording needs an explicit policy. Recommended: allow the active recording to finish if entitlement expires during it, but do not start new Premium recordings afterward. This avoids corrupting a user's recording at an arbitrary second.

## Play Integrity: useful signal, not the entitlement

Play Integrity standard requests can help verify that entitlement requests come from the recognized Play build on a legitimate device. Bind the attestation to the entitlement request using `requestHash`, and evaluate the app-recognition, licensing, and device-integrity verdicts on the backend.

For inexpensive Android TV boxes, use tiered enforcement. Do not require the strongest device-integrity tier for every playback request: that may reject legitimate users on older or unusual certified hardware. A sensible response is:

- Recognized + licensed: normal entitlement behavior.
- Recognized but weaker device signal: allow paid access but increase verification frequency or device-management scrutiny.
- Unrecognized/tampered package or invalid request binding: refuse activation and provide an official-Play-install message.

Play Integrity must not replace purchase-token verification.

Sources: [Play Integrity overview](https://developer.android.com/google/play/integrity/overview), [standard requests](https://developer.android.com/google/play/integrity/standard)

## Identity and device policy

Vesper currently has no product account. There are two viable approaches:

### No Vesper account initially (recommended for the first Play-only release)

- Restore through Google Play on devices using the purchasing Play account.
- Use a randomly generated installation identifier/key for diagnostics and backend correlation.
- Never use an Xtream username, playlist URL, MAC address, Android ID, email, or raw Play identifier as Vesper's user identity.
- If RevenueCat is used anonymously, document its restore/alias behavior and test reinstall plus a second TV carefully.

This has less personal data and simpler support, but limited cross-store/device-management control.

### Add a Vesper account

Use a privacy-preserving sign-in such as an email magic link or supported federated sign-in. This enables device slots, cross-platform restoration, and future website/other-store purchases.

It also creates password/account recovery, account deletion, privacy, breach-response, and customer-support obligations. Do this only if Vesper truly needs device management or multi-store entitlement.

If an account exists, any Billing `obfuscatedAccountId` must be an opaque irreversible/HMAC-derived identifier, never a raw email or IPTV-provider credential.

## Pre-release advantage

Vesper has no external users and therefore needs no grandfather entitlement, bridge release, legacy migration, or compatibility promise for a previous free edition. Build and test the real product boundary before public launch. This avoids carrying a permanent `Legacy` state and makes reinstall/restore behavior identical for every future customer.

The owner/tester should be a Play license tester and must not receive a hard-coded Premium bypass in the release app. Internal convenience should come from license testing, Play Billing Lab, and a debug-only fake billing gateway. Keep a remote kill switch capable of temporarily disabling enforcement if billing fails after launch. The safe failure mode during a widespread service outage is temporary access, not locking every paying customer out.

## TV paywall and trust requirements

The TV experience should be remote-first and readable at 10 feet:

- State “30 days free, then [localized Play price] per [period], auto-renews until cancelled.”
- Display the recurring charge at least as prominently as the free period.
- Explain what remains free and which features require Premium.
- Provide `Start 30-day trial`, `Other plans`, `Restore purchase`, and `Not now` where a free tier exists.
- Show an entitlement/status page in Settings with trial end, plan, renewal/expiry, restore, and `Manage subscription`.
- Link to Google's subscription-management page through an allowed, easy-to-use cancellation action.
- Never advertise a trial when the returned Play offer says the user is ineligible.
- Do not begin a local trial just because billing is unavailable.
- Do not repeatedly interrupt live playback. Use predictable feature gates and a respectful expiry screen.

The store listing must clearly say that Vesper is a player only, provides no channels/media, requires the user's lawful source, and has features that require payment.

Sources: [Play subscription policy](https://support.google.com/googleplay/android-developer/answer/9900533?hl=en), [subscription configuration and disclosures](https://support.google.com/googleplay/android-developer/answer/140504?hl=en)

## Offline policy

Recommended Vesper policy (a product choice, not a Google mandate):

- Cache only a signed/server-issued entitlement snapshot and its verification time.
- Allow an active paid subscription a short offline window, for example 3–7 days, after a successful server verification.
- Never extend beyond a trusted known expiry.
- Require periodic online verification during the free trial to reduce reinstall/clock abuse.
- If the user is legitimately offline and within the bounded cache window, playback should continue.
- If no trusted state has ever been obtained, show `Unable to verify` rather than incorrectly claiming `Expired`.

This balance avoids punishing short internet/DNS outages while not creating a permanent offline bypass.

## Website and sideloading

Vesper is not currently distributing its APK from the website. Keep that decision for the first paid release.

Google Play Billing belongs to Play-distributed installs. If a website/Fire TV/other-store build is sold later, create a separate distribution flavor and a central account-based entitlement service. A hosted checkout such as Stripe may be suitable for that separate channel, but:

- Stripe secret keys and webhook secrets stay server-side.
- Purchases need verified signed webhooks and an account/device binding.
- The Play build must not link or steer to that payment route unless enrolled in the applicable Google program and compliant in the user's region.
- Multi-store refunds, taxes, support, identity, and device activation become Vesper's responsibility.

Do not mix this complexity into the first Play subscription release.

## Privacy and IPTV-specific safeguards

- Purchase/entitlement telemetry must never contain playlist URLs, Xtream credentials, channel names, EPG content, viewing history, or recording filenames.
- Log only non-secret product ID, result category, entitlement state, coarse device/app version, and a privacy-safe correlation ID.
- Never log a purchase token or RevenueCat/API secret.
- Update the privacy policy and Play Data safety declaration before release.
- If an account is added, provide account deletion and data deletion.
- Update Terms to explain recurring billing, trial conversion, cancellation, refunds, Premium access, device limits, and that Vesper supplies no content.
- Do not sell or bundle IPTV subscriptions, recommend providers, preload streams, or imply affiliation with content providers.

## Implementation phases — only after approval

### Phase 0 — decisions and external review

- Cloud AI reviews this document and current Google/RevenueCat documentation.
- Confirm that the Play listing has never been publicly released and check its current App pricing status.
- Choose full-paywall versus free-core Premium.
- Choose RevenueCat versus a Google-native backend.
- Decide device count, offline window, plans, regions, and provisional price.
- Review privacy/terms and merchant/tax setup with an appropriate professional where necessary.

### Phase 1 — product and service setup (no enforcement)

- Configure the Play payments profile.
- Create subscription/base-plan/offer identifiers as drafts.
- Create RevenueCat project and entitlement, or provision the Google-native backend, Pub/Sub RTDN, database, secrets, and monitoring.
- Establish development, staging, and production separation. Never reuse production private keys in debug builds.

### Phase 2 — entitlement foundation

- Add the vendor-neutral `BillingGateway`, `EntitlementRepository`, state model, and access policy.
- Implement server verification/managed entitlement refresh.
- Implement restore, account hold/grace/expiry, offline cache, reconciliation, observability, and a fake debug gateway.
- Unit-test state transitions before building a paywall.

### Phase 3 — TV user experience

- Add D-pad-tested paywall, Settings subscription screen, manage/cancel, restore, and clear error/loading states.
- Pull all prices and eligibility from Play `ProductDetails`/the managed offering.
- Add feature boundaries without deleting or corrupting user data.

### Phase 4 — internal and closed testing

- Publish to an internal track; Play Billing products cannot be tested correctly from an arbitrary sideloaded debug APK alone.
- Use license testers and Play Billing Lab to repeat trial and lifecycle scenarios.
- Run automated unit/integration tests and TV manual tests.
- Move to closed testing with real TV devices and low-cost Chromecast/Google TV hardware.

Source: [Test a Google Play Billing integration](https://developer.android.com/google/play/billing/test)

### Phase 5 — staged rollout

- Activate only after policy/store copy/privacy/terms/support material are ready.
- Roll out gradually with crash/ANR, billing error, verification latency, restore success, and unexpected-lockout monitoring.
- Keep a server-side enforcement kill switch and a documented rollback procedure.
- Do not promise an APK website release as part of this launch.

## Required test matrix

### Purchase and trial

- Eligible new account sees exactly one 30-day trial and correct post-trial localized price.
- Ineligible account sees the normal paid base plan, not false trial copy.
- Successful trial purchase, cancel during trial, conversion, renewal, refund, revoke.
- Pending cash/payment flow does not unlock until it becomes purchased.
- User closes/kills app during purchase; next launch reconciles correctly.
- Purchase made/redeemed outside the running app is discovered.
- Initial purchase is acknowledged after durable entitlement grant.

### Lifecycle

- Active, cancelled-until-expiry, grace, recovered-from-grace, account hold, pause, expired, revoked.
- Monthly/annual plan replacement and linked purchase tokens.
- Duplicate and out-of-order RTDN/webhook events are idempotent.
- Backend/RevenueCat outage, Play outage, timeout, and stale response.

### Device and identity

- Restore on same TV after reinstall.
- Restore on a second TV using the purchasing Play account.
- Different Play account on the same TV.
- Device/account limit if one is introduced.
- Fresh install, reinstall, data clear, and device replacement.
- Recognized Play build, sideloaded build, tampered build, and low-integrity-but-legitimate TV hardware.

### Offline and UI

- Offline inside and outside the permitted cache window.
- Device clock moved forward/backward.
- Billing unavailable/old Play Store/unsupported device shows a recoverable screen, not a crash.
- D-pad focus reaches every purchase, restore, manage, decline, and retry action.
- Paywall fits 720p/1080p without scrolling traps and works with screen readers.
- Expiry never deletes playlists, favourites, history, recordings, or credentials.
- Recording already active at expiry follows the chosen finish-current-recording policy.

## Release gates

Do not ship enforcement until all are true:

- No secret, service account, purchase token, or vendor private key exists in the APK or logs.
- Purchase authority is remote-verified, not a local Boolean or timestamp.
- Trial eligibility and pricing come from the store response.
- Restore works after reinstall and on the supported second-device scenario.
- Grace, hold, pending, cancellation, expiry, refund, and outage paths are tested.
- The initial purchase acknowledgement path is monitored.
- Paywall and cancellation disclosures have been policy-reviewed.
- Privacy policy, Data safety form, Terms, support/refund instructions, and player-only listing text are updated.
- Fresh-install, reinstall, and restore paths are tested and the kill switch is ready.
- `testDebugUnitTest`, Android tests, lint, signed release build, and internal-track billing tests pass.
- No paywall code can block Settings, restore, subscription management, or personal-data export/deletion.

## Decisions needed from the owner after review

1. Free core plus Premium, or a complete playback paywall after 30 days?
2. **Decided:** annual and monthly at launch, each with a 30-day trial for eligible new customers.
3. Is lifetime purchase wanted now, later, or never?
4. How many TVs/devices should one purchase cover?
5. Is Google Play-only acceptable for the first paid release?
6. RevenueCat managed entitlements, or budget/time for a custom backend?
7. Is a Vesper account needed, or should restoration rely on the purchasing Play account initially?
8. What offline verification window is acceptable?
9. Which features belong to the free core and which to Premium?
10. Which countries launch first, and what provisional monthly/annual prices should be tested?
11. Who owns billing support, refunds, privacy requests, and outage response?

## Final opinion

The lowest-risk business and engineering choice for Vesper is:

> **Free download + one 30-day Play-managed Premium trial available through either the monthly or annual subscription, RevenueCat-managed entitlements for the first release, no legacy-user migration, and no website checkout yet.**

RevenueCat is recommended here because Vesper currently has no backend/account layer and subscription lifecycle mistakes directly harm paying users. A well-built Google-native backend is equally valid and gives more control, but it should be chosen only with a commitment to operate and monitor it. Client-only billing or a local trial counter should be rejected.

Because the app is genuinely pre-release, a complete subscription requirement after the trial now matches the stated product goal without taking anything from public users. A useful free core remains a commercial alternative if easier provider-compatibility testing is preferred.

Before any code change, Cloud AI should specifically challenge: account/restore behavior across two TVs, the full-paywall versus free-core boundary, RevenueCat privacy/vendor implications, and the outage/offline policy.

## Primary references

- [Google Play — free versus paid app rule](https://support.google.com/googleplay/android-developer/answer/6334373?hl=en)
- [Google Play — payments policy](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en)
- [Google Play — subscription configuration and trial rules](https://support.google.com/googleplay/android-developer/answer/140504?hl=en)
- [Google Play — subscription policy](https://support.google.com/googleplay/android-developer/answer/9900533?hl=en)
- [Android Developers — Play Billing integration](https://developer.android.com/google/play/billing/integrate)
- [Android Developers — secure backend integration](https://developer.android.com/google/play/billing/backend)
- [Android Developers — subscription lifecycle](https://developer.android.com/google/play/billing/lifecycle/subscriptions)
- [Android Developers — RTDN reference](https://developer.android.com/google/play/billing/rtdn-reference)
- [Android Developers — billing tests and Play Billing Lab](https://developer.android.com/google/play/billing/test)
- [Android Developers — Play Integrity](https://developer.android.com/google/play/integrity/overview)
- [RevenueCat — Android installation](https://www.revenuecat.com/docs/getting-started/installation/android)
- [RevenueCat — webhook event flows](https://www.revenuecat.com/docs/integrations/webhooks/event-flows)
- [RevenueCat — current pricing](https://www.revenuecat.com/pricing)
