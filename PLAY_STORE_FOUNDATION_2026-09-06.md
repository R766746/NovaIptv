# Play Store foundation — 2026-09-06

## Final identity

- Public developer: **Vesper Digital Studio**
- Public developer/support email: **vesper_player@proton.me**
- Store listing title: **Vesper – IPTV Player**
- Launcher label: **Vesper**
- Production application ID: `studio.vesper.player`
- Debug application ID: `studio.vesper.player.debug`
- Benchmark application ID: `studio.vesper.player.benchmark`
- Internal Kotlin namespace: `com.nova.iptv`

The Kotlin namespace and source folders intentionally remain under
`com.nova.iptv`. Android's source namespace does not need to match the Play
application ID. Keeping it avoids a large, unnecessary refactor of imports,
Hilt-generated types, Room tests, ProGuard rules, and instrumentation classes.

## Why this change is safe now

Vesper has not been released and has no users. No AAB with the old application
ID has been uploaded to the production app. The separate
`monetization-foundation` branch at `a50a5c7` remains the last tested baseline.

Changing the application ID makes Android treat this as a new application.
Existing local test installs using `com.nova.iptv` or `com.nova.iptv.debug` do
not upgrade into the Vesper package and their local playlists/settings are not
migrated. During device testing, uninstall the old package after confirming
that no local test data is needed, or leave both installed temporarily.

## Play and RevenueCat invariants

1. The first AAB uploaded to Play Console must report
   `studio.vesper.player`. Do not upload an older AAB.
2. Configure the RevenueCat Google app with the exact same application ID.
3. Google Play subscription products and the RevenueCat entitlement belong to
   this application ID and must not be configured against the old Nova ID.
4. The release verification script rejects an APK with any other package.
5. Do not enable monetization enforcement until Play products, RevenueCat
   offering/package mappings, license testers, purchase, restore, cancellation,
   expiry, and offline entitlement behavior have been verified.

## Next Console sequence

1. Create the Play app as an **App**, default language **English (United
   States)**, and **Free** (subscriptions are in-app purchases).
2. Upload a signed release AAB to Internal testing so Play reserves and verifies
   `studio.vesper.player`.
3. Complete App content, Data safety, privacy-policy, foreground-service, and TV
   declarations before wider testing.
4. Create monthly and annual subscription base plans. Attach a 30-day
   new-customer trial offer to both plans; Google Play eligibility must ensure
   one trial per customer for the subscription.
5. Connect the Play app to RevenueCat, then map both packages to the `premium`
   entitlement and current offering.
6. Test with Play license-test accounts. Purchases cannot be validated reliably
   from a sideloaded APK.
7. Complete the personal-account closed-test requirement shown in Play Console
   before applying for production access.

Package-name availability is finally confirmed only when Play accepts the first
artifact. If Play reports that `studio.vesper.player` is already registered,
stop and choose a new ID before configuring RevenueCat or subscription products.

## Local verification

Completed on 2026-09-06:

- `:app:testDebugUnitTest`: 158 tests, 0 failures, 0 errors, 0 skipped.
- `:app:lintDebug`: passed with no errors (existing informational/warning debt
  remains non-blocking).
- `:app:assembleDebug`: passed; artifact reports
  `studio.vesper.player.debug`.
- `:app:assembleRelease`: passed with R8/resource shrinking.
- Release APK verifier: package, phone launcher, TV launcher, version, signing
  certificate, and checksum passed.
- `:app:bundleRelease`: passed and produced a signed release AAB.
- Release AAB SHA-256:
  `5628aa61a3e343f0c638314d3210c74c8a45e84d7affd0a027004cea0bb4c44e`.
