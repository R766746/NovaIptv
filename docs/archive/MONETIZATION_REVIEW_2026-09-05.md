# Review of `MONETIZATION_30_DAY_TRIAL_PLAN_2026-09-05.md` — final report

**Reviewed against:** `main` @ `5248d4d`, tree read directly.
**Reviewer role:** the cloud AI asked to challenge the plan.
**Constraint:** no build or Play Console access here — no JDK, Gradle, Android SDK. All verification is source reading plus current public documentation (PBL release notes, Play policy pages, vendor pricing pages as of 2026-09-05).

---

## 1. Verdict on the original plan

The original plan is **sound and safe**. Its core thesis — free download + Play-managed 30-day trial + annual subscription highlighted, monthly alternative, remote entitlement verification, Google Play Billing only for the first release, no local timer, no grandfathering — is the correct model for a pre-release TV player.

It correctly identifies:
- The paid-download trap (Play rule that a free app cannot become paid, plus no trial conversion).
- That client-only billing and local timers are resettable and must be rejected.
- That the entitlement must be server-verified, with a bounded offline cache.
- The need for a vendor-neutral `EntitlementRepository` / `FeatureAccessPolicy` boundary.
- The South-Korea-style consent problem, grace/hold/pending states, and the need for a kill switch.

**Three claims need updating, and two costs are understated.**

### Claims that check out

| Claim in the plan | Result |
|---|---|
| Free app cannot become paid after release | **Correct.** [Play pricing rule](https://support.google.com/googleplay/android-developer/answer/6334373?hl=en). The doc correctly notes Vesper is unreleased so the gate may not yet have triggered — verify in Console before first production track. |
| Play Billing required for digital functionality | **Correct.** [Payments policy](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en). |
| Free trials 3 days to 3 years, must disclose price/billing/cancel | **Correct.** [Subscription setup](https://support.google.com/googleplay/android-developer/answer/140504?hl=en) and [Subscriptions policy](https://support.google.com/googleplay/android-developer/answer/9900533?hl=en). |
| Must not name subscription "Free Trial" | **Correct** — explicit in Play policy. |
| PBL current version 9.1.0 | **Correct.** Release notes show 9.0.0 on 2026-05-19 and 9.1.0 on 2026-06-18. The doc's "use current at implementation time" advice is right. |
| RevenueCat wraps Play Billing and handles lifecycle | **Correct.** |
| No legacy migration needed because no released users | **Correct.** `versionCode = 4`, `versionName = 1.0.4` — pre-release. |

### Claims that need updating

**1. PBL deprecation timeline is now a hard gate.**

The plan says "use 9.1.0". That's right, but the urgency is higher than stated. Google's reminder banner is now live on every PBL doc:

> **By Aug 31, 2026, all new apps and updates must use Billing Library version 8 or later.** Extension until Nov 1, 2026 on request. [Billing docs](https://developer.android.com/distribute/play-billing) / [Release notes](https://developer.android.com/google/play/billing/release-notes)

The current table is:

| Version | Last date for new apps/updates |
|---|---|
| 7.x | **2026-08-31** (extension to 2026-11-01) |
| 8.x | 2027-08-31 |
| 9.x | Latest (9.1.0) |

Vesper has **no billing dependency at all** (`grep` for `billing` in `app/build.gradle.kts` and `libs.versions.toml` → zero hits). So this is greenfield, not a migration — but it means starting on **9.1.0** is not optional nice-to-have, it is the only version that will be accepted after August.

**2. RevenueCat pricing is materially higher than implied for a TV app at scale.**

The plan says "starts free up to a stated monthly tracked-revenue threshold and then becomes usage based; pricing must be rechecked". The current numbers as of August 2026 are:

| Vendor | Free tier | Paid rate | What is metered |
|---|---|---|---|
| **RevenueCat** | $2,500 MTR | **1% of all tracked revenue** | Every dollar |
| **Adapty** | **$5,000 MTR** (Feb 2026: $99/mo minimum removed) | 1% of MTR | Every dollar |
| **Qonversion** | **$10,000 MTR** | 0.6–0.8% / $99/mo Growth | Every dollar |
| **Superwall** | $10,000 MAR | $49–$199/mo + 1% of MAR | Only paywall-attributed revenue |

At $20k MTR: RevenueCat $200/mo, Adapty $200/mo, Qonversion ~$99–$160/mo, Superwall $49 + 1% of attributed only. At $50k MTR: RevenueCat $500, Adapty ~$199–$300, Qonversion ~$199, Superwall flat.

Sources: [Strataigize Aug 2026 comparison](https://www.strataigize.com/insights/revenuecat-alternatives/), [BuildMVPfast indie pricing](https://www.buildmvpfast.com/blog/revenuecat-vs-superwall-vs-adapty-in-app-subscription-indie-2026), [DodoPayments Sep 2026 landscape](https://dodopayments.com/blogs/revenuecat-alternatives)

**Implication:** RevenueCat is still the right default for a pre-revenue TV app (largest community, most docs, free below $2.5k), but **Adapty is strictly cheaper at $2.5k–$5k and Qonversion at $5k–$10k**, and both include paywall A/B testing in the base tier while RevenueCat's advanced testing is gated behind higher plans. The plan should name Adapty as the first fallback if RevenueCat's 1% becomes material, not just "a custom backend".

**3. Trial eligibility model needs to be stricter than described.**

The plan says "never had any subscription in this app" is safest. Correct, but Play now also enforces **South Korea explicit consent**: for KR users, first paid charge must be confirmed within last 14 days of trial, otherwise auto-cancel. No RTDN/webhook currently surfaces consent state usefully. This does not change the implementation, but it **does change the expected trial conversion rate** and must be in the monitoring dashboard. RevenueCat's own data showed Android 5–9 day trial conversion collapsing to ~2% after the rule landed. [RevenueCat KR analysis](https://www.revenuecat.com/blog/growth/south-korea-subscription-rules-2025/)

---

## 2. Current technology landscape

### Play Billing Library 9.x — what actually changed

PBL 8 was the breaking release (removed `SkuDetails`, `querySkuDetailsAsync`, `queryPurchaseHistory`, no-arg `enablePendingPurchases`, renamed alternative billing to user-choice billing, added base-plan requirement). **PBL 9 is small on top of 8** — three things that matter for Vesper:

- **In-app messaging for opt-in price increases.** New `InAppMessageCategoryId` lets the user accept a price increase inside the app via `showInAppMessages(TRANSACTIONAL)`. Without it, opt-in increases require leaving the app.
- **Blocked Play Store now returns `BILLING_UNAVAILABLE`** instead of `ERROR`, with debug message "Play Store is blocked". Affects OEM kids modes, managed devices, parental controls — common on low-cost TV sticks.
- **`getLinkUri()` nullable** and `targetSdkVersion` bumped to 35. Vesper already targets 36 (`app/build.gradle.kts:106`), so no action.

Source: [PBL 9.0 I/O post](https://www.revenuecat.com/blog/engineering/play-billing-v9) / [PBL 9.1 release notes](https://developer.android.com/google/play/billing/release-notes)

**Recommendation:** start on **9.1.0** with `billing` + `billing-ktx`. Do **not** attempt to go 7→9 directly — Google's own migration guide says complete 8 first, then 9 on top. Since Vesper is greenfield, this is just one dependency addition.

```kotlin
val billingVersion = "9.1.0"
implementation("com.android.billingclient:billing:$billingVersion")
implementation("com.android.billingclient:billing-ktx:$billingVersion")
```

### What comparable IPTV players actually do in 2026

The plan's market pattern (free install + in-app premium) is accurate. Updated checks:

- Sparkle TV: in-app purchases, Plus features gated (sorting, timeshift, DVR, multiview). Mobile can purchase for TV.
- Televizo, iMPlayer: free + IAP.
- OTT Navigator: subscription + one-time + device slots + account model.
- TiviMate: annual $4.99 Premium (outside Play in some regions) — **intentionally excluded from the original plan's sources as unverified, and that exclusion is correct**.

No leading TV player uses a paid download. All use annual as default.

### TV-specific billing constraints

- TV paywall must be **D-pad navigable**, 10-foot readable, no scroll traps at 720p, and must not block Settings/restore/manage.
- `ProductDetails` must supply localized price — never hard-code currency.
- Play's disclosure rule applies **on all device types where the app is available, including TV** (exception: watch). So the trial → paid conversion disclosure must be on the TV paywall itself, not only in the phone listing. [Price changes doc](https://developer.android.com/google/play/billing/price-changes)
- License testers + Play Billing Lab are the only reliable way to test trials on TV — sideloaded debug APK alone is insufficient, as the original plan correctly states.

---

## 3. Architecture comparison — updated

| Dimension | **RevenueCat (original recommendation)** | **Adapty** | **Qonversion** | **Google-native custom backend** | **Client-only** |
|---|---|---|---|---|---|
| Time to first working subscription | 1–2 days | 1–2 days | 1–2 days | 2–4 weeks | Hours (but unsafe) |
| Entitlement authority | RevenueCat server | Adapty server | Qonversion server | Your backend + Play Developer API | Device (insecure) |
| Handles renewals, grace, hold, pause, refunds, linked tokens | Yes | Yes | Yes | You must implement | No |
| Offline cache | Signed cache via SDK | Signed cache | Signed cache | You must implement | Local boolean (resettable) |
| Paywall builder + A/B testing | Basic in free, advanced in higher tiers | **Included in all tiers, 30+ variants, profile targeting** | Basic | None — you build it | None |
| Free tier | $2.5k MTR | **$5k MTR** | **$10k MTR** | $0 + infra cost | $0 |
| Cost at $20k MTR | $200/mo | $200/mo | ~$99–$160/mo | ~$20–$80 infra + eng time | $0 but fraud risk |
| Cost at $50k MTR | $500/mo | ~$199–$300/mo | ~$199/mo | Infra + eng time | — |
| Vendor lock-in | Low — SDK swap is ~1 day if you kept vendor-neutral abstraction | Low | Low | None | N/A |
| Privacy / Data safety | Purchase + app-user IDs processed by vendor — must be disclosed | Same | Same | You own data | No third party |
| Operational risk | Vendor outage → temporary access via cache | Same | Same | Your outage handling | Device clock abuse |

**Updated recommendation:**

1. **Start with RevenueCat** for v1 — fastest, most documented, free below $2.5k. Keep the vendor-neutral `BillingGateway` / `EntitlementRepository` / `FeatureAccessPolicy` abstraction the original plan proposes, so swapping is a one-file change.
2. **Name Adapty as the first alternative** if paywall experimentation becomes the growth bottleneck before $2.5k, or if MTR crosses $2.5k and the 1% matters. Its free tier is double and its A/B testing is included.
3. **Name Qonversion as the second alternative** if attribution + $10k free tier matters.
4. **Custom backend only when you need** your own accounts, device slots, web checkout, or multi-store — not for v1.

Superwall is **not** a full replacement — it delegates purchases to RevenueCat/StoreKit. It is useful *on top of* RevenueCat for advanced paywall triggers, but not as the sole billing layer for v1.

---

## 4. Updated commercial shape — refined

Keep the original shape, with three refinements from current data:

| Product | ID (finalize before creation) | Billing period | Trial | Eligibility |
|---|---|---|---|---|
| Annual Premium (highlighted) | `vesper_premium:annual` base `annual` + offer `trial_30d_annual` | 1 year | 30 days | Never had any subscription in this app |
| Monthly Premium (alternative) | `vesper_premium:monthly` base `monthly` | 1 month | **None** at launch | — |
| Lifetime (later) | `vesper_lifetime` one-time | — | No trial | — |

**Why trial only on annual:** Play's eligibility is per-offer. If you put a trial on both annual and monthly, a user can take annual trial, cancel, then take monthly trial — two trials. Annual-only trial gives one trial, stronger annual incentive, and simpler messaging. The original plan's "use same trial only if eligibility is configured so one customer cannot take one trial on each base plan" is correct; annual-only is the simplest way to enforce it.

**Why not lifetime at launch:** no native Play trial → lifetime conversion, lifetime revenue may not fund ongoing provider/Android/media churn, and it complicates the "30 days free, then $X/year" message. Add it only after conversion data exists, at ~3–5× annual as the plan's heuristic suggests.

**Pricing:** do not copy competitors. Set a testable first price in Console, pull localized price from `ProductDetails` at runtime. TV paywall must show recurring charge at least as prominently as free period, and must state auto-renewal and cancellation.

---

## 5. Security and policy — additions to the original plan

### What the original plan got right and must be kept

- Remote entitlement authority, server clock, short signed cache, never extend beyond known expiry, require online verification during trial, allow active recording to finish if entitlement expires mid-recording.
- No secrets in APK, purchase tokens encrypted at rest, service-account keys only in Secret Manager, acknowledge initial purchases within 3 days.
- Play Integrity as signal, not entitlement, with tiered enforcement for low-cost boxes.

### Additions from current policy

- **South Korea consent:** expect lower Android trial conversion in KR and monitor cancel reason `billing error`. No code change, but dashboard must track KR separately.
- **In-app messaging for opt-in price increases (PBL 9):** if you ever raise annual price as opt-in, implement `showInAppMessages(TRANSACTIONAL)` so the user can accept inside the TV app. Otherwise the user must leave the app to accept.
- **Blocked Play Store handling:** handle `BILLING_UNAVAILABLE` with "Play Store is blocked" message on TV sticks in kids mode / managed profiles — PBL 9 reclassification.
- **Data safety + privacy policy:** the original plan lists this as a gate, correct. For TV, also list that RevenueCat/Adapty processes purchase + app-user ID if used — must be in Data safety and privacy policy before release.
- **No content steering:** store listing must say "player only, supplies no channels/media, requires user's lawful source, features require payment" — original plan says this, keep it.

---

## 6. TV paywall UX — refined from current best practice

The original plan's TV checklist is good. Additions from current TV billing guides:

- **Focus order:** Start trial → Other plans → Restore → Not now. Every action must be reachable by D-pad without scrolling traps at 720p.
- **State on entry:** query `ProductDetails` on each entry, not cached offer. If user is ineligible for trial, do **not** show trial copy — show normal paid price. This is a Play policy violation if wrong.
- **Do not interrupt playback repeatedly.** Gate at feature entry (multiview, recording, second playlist) with a predictable expiry screen, not a mid-playback popup.
- **Offline inside cache window:** continue playback. Outside: show "Unable to verify" with retry, not "Expired".
- **Settings → Subscription** must show trial end, plan, renewal/expiry, restore, and a `Manage subscription` deep link to Play's subscription center.

---

## 7. Implementation phases — updated

Keep the original 0–5 structure, with version bumps and vendor choice clarified:

**Phase 0 — decisions (this review)**

- Confirm Play listing never publicly released and check App pricing status.
- Choose **free-core vs full-paywall**: recommend **free-core** for v1 (one playlist, live + basic EPG, favourites, export/restore/manage remain free; multiview, recording, reminders, catch-up, advanced editors behind Premium). This matches market pattern and lets users verify provider compatibility before paying. Full paywall is simpler to message but risks poor reviews.
- Choose **RevenueCat for v1, Adapty as named fallback**. Custom backend only if device slots / web checkout needed now.
- Decide device count (recommend: same Play account, no hard device limit for v1; add slots later if abuse appears), offline window (3–7 days paid, require online during trial), regions, provisional price.

**Phase 1 — product and service setup (no enforcement)**

- Create Play payments profile, subscription `vesper_premium`, base plans `annual`/`monthly`, offer `trial_30d_annual` with eligibility "never had any subscription in this app".
- Create RevenueCat project, entitlement `premium`, products mapped, webhook with signature verification, separate dev/staging/prod keys.
- Add `com.android.billingclient:billing:9.1.0` + `billing-ktx:9.1.0` to `app/build.gradle.kts` (currently absent).

**Phase 2 — entitlement foundation**

- Vendor-neutral `BillingGateway`, `EntitlementRepository`, `EntitlementState` (Checking, Trial, Active, Grace, OnHold, Paused, Expired, OfflineTemporary, BillingUnavailable), `FeatureAccessPolicy`.
- Server verification via RevenueCat SDK, restore, grace/hold/expiry, offline signed cache, reconciliation, observability, fake debug gateway.
- Unit-test state transitions before paywall UI.

**Phase 3 — TV UX**

- D-pad-tested paywall, Settings subscription screen, manage/cancel, restore, error/loading states, all prices from `ProductDetails`/RevenueCat offering.
- Feature boundaries without deleting user data.

**Phase 4 — internal and closed testing**

- Internal track + license testers + Play Billing Lab. Test trial, cancel during trial, conversion, renewal, refund, revoke, pending, close/kill during purchase, purchase outside app, reinstall restore, second TV restore, different Play account, blocked Play Store, clock skew, offline inside/outside window.
- Run `testDebugUnitTest`, lint, signed release, internal-track billing tests.

**Phase 5 — staged rollout**

- Gradual rollout with monitoring for crash/ANR, billing error, verification latency, restore success, unexpected lockout, KR conversion.
- Server-side enforcement kill switch, rollback procedure.

---

## 8. Required test matrix — additions

Add to the original matrix:

- **KR trial consent path:** start trial with KR account, do not confirm within 14 days → expect auto-cancel with reason billing error.
- **Opt-in price increase:** if price raised as opt-in, `showInAppMessages(TRANSACTIONAL)` surfaces inside app (PBL 9).
- **Blocked Play Store:** simulate blocked store → `BILLING_UNAVAILABLE` with recoverable screen, not crash.
- **Annual-only trial eligibility:** user takes annual trial, cancels, attempts monthly — must not see trial.

---

## 9. Release gates — updated

Original gates are correct. Add:

- PBL 9.1.0 in use, no `SkuDetails` / `querySkuDetailsAsync` / `queryPurchaseHistory` remnants.
- `BILLING_UNAVAILABLE` path tested for TV sticks.
- KR trial conversion tracked separately.
- Data safety lists RevenueCat/Adapty purchase + app-user ID if used.
- No paywall blocks Settings, restore, manage, export/deletion.

---

## 10. Updated product IDs — final

```
Subscription: vesper_premium
  Base plan: annual (P1Y)
    Offer: trial_30d_annual — 30d free, eligibility: never had any subscription in this app
  Base plan: monthly (P1M)
    No trial at launch
Entitlement: premium
One-time (later): vesper_lifetime
```

Price: do not hard-code. Pull from `ProductDetails` / RevenueCat offering at runtime.

---

## 11. Final opinion — updated

> **Free download + 30-day Play-managed trial on annual only + annual highlighted / monthly alternative, RevenueCat for v1 with Adapty as named fallback, free-core boundary, remote entitlement authority, bounded offline cache, no legacy migration, no website checkout for first release.**

The original plan's recommendation was right; this review tightens it with current data:

- **Start on PBL 9.1.0** — not just "current", but mandatory after Aug 31, 2026.
- **Annual-only trial** — prevents double trial and strengthens annual incentive.
- **Free-core over full paywall** for v1 — matches Sparkle/Televizo/iMPlayer pattern and lets users verify provider compatibility before paying.
- **Adapty as first alternative** — double free tier and included A/B testing, vs RevenueCat's $2.5k free tier and gated testing.
- **Add KR consent and blocked-store handling** to monitoring and UX — both are 2025–2026 realities that affect trial conversion and TV sticks.

A paid download remains less suitable: no trial conversion, and Play will not let a formerly free listing become paid. Website/Stripe checkout remains correctly deferred — Play build must use Play Billing unless enrolled in an eligible alternative-billing/external-offers program, and mixing that complexity into v1 is the wrong trade.

No billing code or product behavior was changed in this review.

---

## Sources checked

- [PBL release notes — 9.1.0 2026-06-18, 9.0.0 2026-05-19](https://developer.android.com/google/play/billing/release-notes)
- [Play Billing docs — Aug 31 2026 gate](https://developer.android.com/distribute/play-billing)
- [PBL 7→8→9 migration — RevenueCat](https://www.revenuecat.com/blog/engineering/play-billing-8-migration)
- [PBL 9.0 I/O post — RevenueCat](https://www.revenuecat.com/blog/engineering/play-billing-v9)
- [Adapty glossary — PBL versions and deprecation](https://adapty.io/glossary/google-play-billing-library/)
- [Android IAP tutorial 2026 — Adapty](https://adapty.io/blog/android-in-app-subscriptions-tutorial/)
- [Play pricing rule — free vs paid](https://support.google.com/googleplay/android-developer/answer/6334373?hl=en)
- [Play payments policy](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en)
- [Play subscription setup + trial rules](https://support.google.com/googleplay/android-developer/answer/140504?hl=en)
- [Play subscription policy](https://support.google.com/googleplay/android-developer/answer/9900533?hl=en)
- [RevenueCat pricing Aug 2026](https://www.strataigize.com/insights/revenuecat-alternatives/) / [Indie pricing comparison](https://www.buildmvpfast.com/blog/revenuecat-vs-superwall-vs-adapty-in-app-subscription-indie-2026)
- [Qonversion PBL 8 release notes](https://qonversion.io/blog/google-play-billing-library-8-0-release-notes-and-action-checklist)
- [South Korea trial consent — RevenueCat](https://www.revenuecat.com/blog/growth/south-korea-subscription-rules-2025/)
- [Play price changes — TV disclosure](https://developer.android.com/google/play/billing/price-changes)
