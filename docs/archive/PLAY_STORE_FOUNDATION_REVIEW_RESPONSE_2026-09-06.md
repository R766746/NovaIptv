# Play Store foundation review response — 2026-09-06

Reviewed `PLAY_STORE_FOUNDATION_REVIEW_2026-09-06.md` from cloud commit
`aecace4` against Android checkpoint `00b362e`.

## Decision

Accepted the review. `studio.vesper.player` is frozen as Vesper's permanent
Google Play application ID, subject only to Play accepting the first internal
AAB. The Kotlin namespace remains `com.nova.iptv` intentionally.

## Findings closed

- Corrected `store/CONSOLE.md` to declare **Data Sync** only. Vesper does not
  currently ship a `mediaPlayback` foreground service.
- Added the exact-alarm Console justification for user-scheduled EPG reminders
  and recordings, including the WorkManager fallback.
- Updated both repository privacy-policy copies with Google Play Billing and
  RevenueCat purchase-history processing, purposes, encryption, payment-card
  boundary, subscription management, and server-side deletion contact.
- Updated both terms copies with trial, recurring billing, cancellation,
  uninstall, and refund wording without hard-coding a price or promising trial
  eligibility.
- Updated `store/DATA_SAFETY.md` with Financial information → Purchase history,
  App functionality + Analytics purposes, non-ephemeral processing, encryption,
  and deletion instructions.
- Corrected stale `RELEASE_PLAN.md` TV-only language. Vesper intentionally keeps
  both `LEANBACK_LAUNCHER` and `LAUNCHER`.
- Synchronized and deployed the separate public website repository at commit
  `57f6da5`. Its current package, developer email, privacy, terms, changelog,
  release checklist, and feedback form now use the Vesper identity.
- Retired website downloads for tags `v1.0.0` through `v1.0.4`, which belong to
  the legacy `com.nova.iptv` test identity. Downloads remain disabled until a
  newer `studio.vesper.player` APK is deliberately verified and published.

## Verification

- Website JavaScript syntax check: passed.
- Website `html-validate` across all HTML files: passed.
- GitHub Pages deployment for website commit `57f6da5`: passed.
- Website Lighthouse CI for commit `57f6da5`: passed.
- Android `:app:assembleBenchmark`: passed.
- Android `:baselineprofile:compileBenchmarkBenchmarkKotlin`: passed.
- Benchmark APK metadata reports `studio.vesper.player.benchmark`.
- The earlier Android checkpoint remains green: 158 unit tests, lint with no
  errors, debug/release APKs, release AAB, and release signature verification.

## User/Console steps still open

1. Submit a website feedback test and confirm it arrives at
   `vesper_player@proton.me`. This accessible Proton address replaced the
   blocked `play.vesper@gmail.com` address everywhere after this response was
   first written.
2. Create the Play app as Free and upload the release AAB to Internal testing.
3. Stop if Play reports `studio.vesper.player` is unavailable.
4. Create monthly and annual subscription products and eligible 30-day trial
   offers in Play Console.
5. Create/link the RevenueCat Google app using the exact package
   `studio.vesper.player`, then map both plans to the `premium` entitlement and
   current offering.
6. Complete the Play Data safety, Data Sync foreground-service, exact-alarm,
   content-rating, target-audience, and other App content forms using the living
   files under `store/`.
7. Test purchase, restore, cancellation, expiry, trial eligibility, and offline
   windows with Play license testers before enabling enforcement.
8. Start the required Closed test only after those checks pass; maintain at
   least the tester count and duration shown by this Personal Play account.

No public APK or production Play release was published by this remediation.
