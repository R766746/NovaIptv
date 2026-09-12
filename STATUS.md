# Vesper current status — 2026-09-10

This is the single live project-status entry point. Do not derive current work from unchecked boxes
in older audit/release documents.

The complete reconciliation is in `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`. An independent cloud
review reproduced its Git reachability, patch-equivalence, feature-status, and test-gap findings with
zero discrepancies; see `CONSOLIDATED_PROJECT_AUDIT_VERIFICATION_2026-09-10.md`.

## Canonical state

- Canonical source audited: `origin/main` at `0e85116`.
- Audit report commit: `1f15895` on `consolidated-project-audit` before promotion.
- Play identity: `studio.vesper.player`.
- Current candidate: `1.0.5 (5)`.
- Room schema: 14, with schemas 1–14 committed.
- Monetization foundation exists; enforcement remains disabled.
- Baseline and startup profiles are committed and packaged.

## Verification state

At `0e85116`:

- Forced JVM test run: 242 passed, 0 failed/errors/skipped.
- Release lint: passed with zero reported issues.
- Minified/R8 release APK and benchmark APK: assembled successfully.
- Release verification: package, version, launchers, signer, and checksum passed.
- Release baseline-profile generation and benchmark wiring passed on a disposable TV emulator.
- Benchmark seed receiver is absent from shipping debug/smoke/release manifests.

Never run `connectedDebugAndroidTest` on a configured field TV. It may remove/reset the debug
package during cleanup. Use a disposable emulator or test device.

## Work that is implemented — do not redo

- Atomic M3U/Xtream import/delete, credential-safe Xtream URLs, password vault, and bounded
  password-free backup/restore.
- Provider snapshot/episode reconciliation and schema-13 indexed catalog search.
- Provider/title/newest catalog sorts.
- Guide, playlist-scoped EPG sources, catch-up, reminders, preview/fullscreen playback, tracks, AFR,
  headers, and player retry.
- 2/4 multi-view, quality matching, audio focus, and advisory provider connection limits.
- Watch Next/Continue Watching. Verizon carrier-launcher non-rendering is an external limitation.
- Manual, recurring, series, and simultaneous recording features.
- Recording heartbeat/orphan recovery, deadlines, storage failure handling, retention, bounded
  retry, and interruption/recovery notifications.
- Safe user errors/log redaction and restrictive-Xtream-provider compatibility.
- UI string-resource extraction, control accessibility semantics, smoke-build isolation, and
  deterministic 10k baseline-profile generation.
- Play identity, signed artifact pipeline, policy/site copy, store art, and disabled RevenueCat
  foundation.

## Current work, in order

1. Field-validate only the recent recording reliability delta: lifecycle, Stop/Cancel, removable
   storage failure/recovery, network interruption/resume, exhausted retry/partial playback,
   retention, and reboot/orphan recovery.
2. Run a compact current-candidate smoke pass on a clean Google TV device and a low-RAM
   Play-compatible device: install/launch, Home, Guide, live, VOD/episode, and Watch Next.
3. Add missing high-value automated coverage: migrations 1→2, 2→3, 3→4, 9→10, 10→11 and chained
   1→14; import ordering; Paging invalidation/focus; local fake-provider integration; route
   inventory; recording Stop/Cancel Compose behavior; exported-component security.
4. Verify provider refresh failure/empty/removed-series behavior, Paging focus preservation, and
   EPG multi-source failure/ownership/cancellation/progress behavior before changing those systems.
5. Add per-channel EPG offsets and improve programme artwork/matching when the validation gates are
   complete.
6. Measure startup, catalog/database, image, frame, and memory behavior on real 1.5 GB-class TV
   hardware before further performance tuning.
7. Complete Play Console internal-test setup and declarations when a release upload is requested.

## External Play work

- Confirm the website feedback form reaches `vesper_player@proton.me`.
- Create the Play app as Free and upload the signed `1.0.5 (5)` AAB to Internal testing.
- Confirm Play accepts `studio.vesper.player` before configuring RevenueCat.
- Complete Data Safety, policy links, Data Sync FGS video/declaration, exact alarm, App Access legal
  M3U, content rating/audience/category/TV declarations, and takedown contact.
- Test through Play on Google TV and low-RAM hardware and complete the account's required closed
  testing period.
- Configure subscriptions/RevenueCat and consider enabling enforcement only when paid access work
  explicitly resumes.

## Deferred product scope

- Provider multi-genre normalization.
- Unified source management, virtual Playlist Merge, and secure QR/short-code setup.
- Local live ring-buffer timeshift.
- First translated language.
- Encrypted user-controlled sync and Stalker/MAC evaluation.
- “For You” shelves. The old implementation exists only on an incompatible divergent branch and
  must not be merged; reconsider it as a fresh product decision.

## Document authority

- `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`: detailed evidence and no-repeat map.
- `CONSOLIDATED_PROJECT_AUDIT_VERIFICATION_2026-09-10.md`: independent verification result.
- `STATUS.md`: live prioritized work list.
- `TEST_TODO.md` and `TV_GUIDE_RELEASE_READINESS.md`: final regression templates, not evidence that
  every unchecked feature is unimplemented.
- `AGENT_HANDOFF.md`, `PROJECT_AUDIT_TODO.md`, `RELEASE_PLAN.md`, and `PRE_RELEASE_REVIEW.md`:
  historical evidence only where they conflict with this status/audit.

## 2026-09-11: Playlist Source Management & Smarters-Style Multi-Tile UI

- Added Stalker/MAG portal integration (`StalkerPortalClient.kt`), 1Stream panel integration (`ONE_STREAM`), Play Single Stream direct launcher, and Local Audio/Video data document picker.
- Redesigned `AddPlaylistScreen.kt` with modern 6-card TV grid, D-pad focus, and List Playlists navigation.
- Files changed/added: `AddPlaylistScreen.kt`, `StalkerPortalClient.kt`, `PlaylistImporter.kt`, `PlaylistRepository.kt`, `Models.kt`, `Destinations.kt`, `NovaNavHost.kt`, `PlayerViewModel.kt`, `SettingsScreen.kt`, `SettingsComponents.kt`, `strings.xml`, `StalkerPortalClientTest.kt`.
- Verified: `compileDebugKotlin` / `compileDebugUnitTestKotlin` green, `testDebugUnitTest` 33/33 playlist tests passed, `lintDebug` 0 errors, `:app:assembleDebug` passed.

## 2026-09-12: Playlist Source Defect Fixes

- Fixed `ONE_STREAM` persistence through Xtream import and M3U+ fallback, duplicate matching, Room round-trip portal handling, and all Xtream-like gates.
- Hardened Stalker HTTP calls with IO dispatching, response validation, response closing, local timezone cookies, `ffrt2` parsing, cleaned `create_link`, and disabled unsupported archive affordance.
- Added lazy Stalker stream resolution at playback with ViewModel session caching; added MAC redaction, route IDs, WatchKind values, radio semantics, extracted UI strings, and mobile-login placeholder labeling.
- Follow-up `a7bb9eb`: Stalker bind failures now surface a localized error without playback, Retry invalidates and re-resolves links/tokens, sessions have bounded TTL and one re-authentication attempt, profile `js:null` is rejected, and resolved URLs require a non-local host.
- Verification tied to `a7bb9eb`: `compileDebugKotlin`, playlist-scoped `testDebugUnitTest`, `lintDebug`, and `:app:assembleDebug` passed.

## 2026-09-12: Retry target identity and loopback validation follow-up

- Retry selects the requested target's channel/source, not the last successful UI channel; first-bind failures and cross-source switches can re-authenticate correctly.
- Added cancellable retry jobs and bind-generation checks so stale lookups cannot override a newer bind or reopen a dismissed player; authentication Result failures preserve cancellation.
- Added OkHttp-based final-link validation for IPv6/mapped loopback, IPv4 127/8, trailing-dot localhost, wildcard placeholders and ambiguous numeric hosts, while allowing private-LAN providers without DNS lookups.
- Added 11 retry-policy and 6 URL-policy regression tests. Targeted local Gradle execution is blocked before compilation: JAVA_HOME/java unavailable; Maven/Android SDK download hosts are inaccessible here. No local build/test pass is claimed.
- Implementation and verification details: `docs/PLAYLIST_RETRY_LOOPBACK_FIX_2026-09-12.md`. Cloud results are recorded below; no Room schema, credentials, APKs or release assets changed.
- Cloud run `34715831602` reached Android runners but both jobs stopped before Gradle with exit 126: the inherited `gradlew` file was not executable. Corrected its Git executable bit; rerun required.
- Cloud run `34715996990` compiled the updated debug Kotlin sources but hit an inherited benchmark fixture error: missing `PlaylistEntity.enabled` / `sortOrder`. Added explicit seeded-source values in `BenchmarkCatalogReceiver`; no schema change. Full checks must rerun.
- Final cloud verification for code commit `7a76f59`, run `34716602357`: debug/benchmark/release assembly, `testDebugUnitTest`, and `lintDebug` all succeeded. Emulator instrumentation ran 31 tests with 5 Guide/Home/Settings UI failures; overall CI is NOT green. See the handoff for exact failures and evidence.
