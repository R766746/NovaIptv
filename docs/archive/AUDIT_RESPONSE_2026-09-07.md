# Vesper audit response — 2026-09-07

## Scope and baseline

The cloud report audited `5248d4d`. This response checks its findings against the newer
`audit-hardening-2026-09-07` work, based on `ace9f61`. The audit was useful, but several
statements describe the older tree and must not be treated as current release status.

The last preserved pre-audit line remains `play-store-foundation` at `6961de6`. The audit
hardening work is isolated on its own branch and is stacked above the still-field-test-pending
DVR failure/retry work (`6e33828` / `ace9f61`).

## Implemented from the audit

1. **Parental settings are always protected once a PIN exists.** The previous optional
   `lockSettings` gate is no longer used by the UI. A valid PIN is required before entering
   the Parental section, so disabling controls, changing the PIN, and editing locked groups
   cannot bypass the existing PIN.
2. **Settings writes are atomic and based on persisted state.** `SettingsRepository.update()`
   now performs the read-modify-write inside the DataStore transaction and serializes complete
   settings writes with a dedicated mutex. It never transforms the placeholder `AppSettings()`
   exposed while DataStore is loading.
3. **Backup restore is bounded and version checked.** Restore input is capped at 16 MiB,
   unsupported future versions are rejected before playlist changes, and favorites,
   watchlist, hidden state, and locked state are reconciled in both directions for current
   backups. Legacy backups remain readable. Export always omits passwords; the old plaintext
   export branch is no longer representable. File and restore work runs on `Dispatchers.IO`,
   and export/restore now show success/failure feedback.
4. **Explicit external-player launch reports failure.** The player displays a message when no
   matching app can handle the request. Log output records only the selected package, never
   the stream URL because it may contain Xtream credentials.
5. **Reminder receiver lifecycle is bounded.** Its `goAsync()` coroutine scope is cancelled
   after the pending broadcast is finished.
6. **Dead Home state was removed.** `contentFlow` and the permanently empty `channels` / `vod`
   fields were deleted from `HomeUiState`; the Paging flows remain the single catalog source.
7. **Release shrinking was restored.** Blanket keep rules for Media3, Moshi, Retrofit, Hilt,
   `javax.inject`, and Tink were removed while targeted app/reflection rules and dependency
   consumer rules remain. Three unused runtime dependencies and their catalog entries were
   removed: Media3 Transformer, Media3 Leanback UI, and legacy `androidx.media`. The unused
   LeakCanary catalog entry was also removed.
8. **CI now preserves evidence and runs device tests.** Lint/unit reports are uploaded, and
   pull requests plus pushes to `main` run `connectedDebugAndroidTest` on a disposable API 30
   emulator. Field TVs must never be used for this task because Android test installation can
   uninstall/reset the target debug package.
9. **Redundant cleartext manifest metadata was removed.** The network security configuration
   remains authoritative: user IPTV/LAN sources may use HTTP, while listed first-party hosts
   require HTTPS.
10. **Release verification was updated for the current app version.** The script still expected
    `1.0.4` / version code 4 while the build produces `1.0.5` / version code 5.

## Findings that were already fixed or stale

- The database is now schema **v12**, not v9. Its newer migration work was compiled and the
  v11-to-v12 migration instrumentation test previously passed on a real Android TV device.
- Debug Xtream request logging had already been removed. No `HttpLoggingInterceptor` remains
  in production source.
- Settings already shows a loading screen until DataStore emits. The report correctly identified
  a separate repository write hazard, which is fixed above.
- Monetization is no longer "entirely unimplemented." The RevenueCat foundation and feature
  gates exist, but enforcement intentionally remains disabled until Play products and the
  RevenueCat entitlement are configured.
- Exact-alarm and notification guidance already exists in the recording/reminder UI.
- The local `compileSdk 36` release build produced no AGP unsupported-SDK warning with the
  current toolchain.

## Findings not accepted as defects

- The two remaining `id~index` keys are used on materialized, non-Paging lists. The documented
  crash involved a Paging placeholder key changing identity when `peek()` became non-null.
  The current non-Paging keys cannot make that transition and also disambiguate duplicate
  provider IDs. Replacing them with index-only keys would reduce identity quality. They can be
  benchmarked later, but they are not the reported crash defect.
- No crash-reporting SDK is a deliberate privacy choice for the first release, not a code bug.
  Adding one would require product consent, Data Safety, and privacy-policy changes.
- Unreferenced resources are removed from release by resource shrinking. Translation cleanup
  is useful housekeeping but not a release blocker.

## Deliberately deferred to dedicated work

1. **FTS5 and indexed search** require a Room v13 schema, migration, FTS rebuild, query changes,
   query-plan tests, and 50k-catalog measurement. This should not be mixed into a security and
   reliability patch.
2. **Baseline profile generation** needs the deterministic benchmark catalog and a disposable
   emulator/device run. The module being present does not by itself create a committed profile.
3. **Accessibility and remaining hardcoded strings** need a screen-by-screen TV focus and
   TalkBack pass rather than mechanically assigning descriptions to decorative images.
4. **Large-screen file splitting** remains maintainability work and should follow behavior
   stabilization.

## Verification performed locally

- `:app:testDebugUnitTest`: **189 tests, 0 failures, 0 errors, 0 skipped**.
- `:app:lintDebug`: **passed**.
- `:app:assembleRelease`: **passed**, including R8 and release lint.
- Android TV emulator instrumentation: **18 tests passed, 0 failures**.
- `scripts/verify-release.ps1`: **passed** for package `studio.vesper.player`, both launcher
  declarations, version `1.0.5` (5), and the expected signing certificate.
- Release APK after dependency/R8 cleanup: **6,771,105 bytes**. The locally cached pre-change
  release APK was 8,421,256 bytes, a reduction of 1,650,151 bytes (about 19.6%).
- No connected instrumentation command was run on a field TV during this audit work.

## Second-opinion follow-up

The cloud reviewer correctly noted that this branch is a stack, not a one-commit patch: at
`c3d8419` it was 23 commits ahead of the old `main` baseline and includes the application ID, monetization
foundation, Watch Next, and DVR work. That is intentional and disclosed above, but the stack
must not be promoted wholesale until its remaining field tests pass.

The Media3 shrinker concern was checked against the actual minified release outputs rather than
assumed from a successful build. `mapping.txt` contains both
`androidx.media3.exoplayer.hls.HlsMediaSource$Factory` and
`androidx.media3.exoplayer.dash.DashMediaSource$Factory` under their original reflective names,
including their `DataSource.Factory` constructors. R8 did not remove or rename the reflective
entry points, so restoring the 1.65 MB blanket Media3 keep rule would be counterproductive. A
real minified-build `.m3u8` playback check remains a sensible final field test. A dedicated
`smoke` variant now provides release-equivalent R8/resource shrinking under the isolated
`studio.vesper.player.smoke` package with a debug signature, so that check cannot overwrite the
Play/internal installation or its data. The existing non-minified `benchmark` variant remains
unchanged because Baseline Profile generation requires unobfuscated method signatures.

`:app:assembleSmoke` passed with R8, resource shrinking, and release lint. The resulting APK is
6,734,862 bytes and was independently inspected as package `studio.vesper.player.smoke`, label
`Vesper Smoke`, version `1.0.5-smoke` (5), and Android debug-signed. It installed and launched on
the Mi TV without replacing `studio.vesper.player`; its process and foreground activity remained
alive after startup. The owner then imported an M3U8 playlist into this isolated install and
confirmed that live playback worked. This field-clears the Media3/R8 HLS concern.

The review's three smaller findings were corrected:

- `lockSettings` was removed from `AppSettings`, UI resources, and normal persistence. Its one
  remaining preference key is explicitly legacy-only and is deleted on the next settings write.
- External-player launch failures now use `Timber.e`, which is retained by the release logging
  policy; stream URLs are still never logged.
- Instrumentation CI now runs on pull requests as well as pushes to `main`, and supports manual
  dispatch after the workflow reaches the default branch.

Local instrumentation also uncovered and fixed two stale test call sites plus an asynchronous
notification-observation race. All **18 instrumentation tests passed** on the disposable
`Television_720p` Android TV emulator. The test APKs were installed with explicit
`adb -s emulator-5554` commands; no physical TV package or data was touched.

## Recommended next plan

1. Field-test the pending DVR failure/retry behavior and this audit-hardening branch before
   promoting either to the preserved Play foundation.
2. Run the new emulator instrumentation job after promotion to `main`; fix any test that has
   silently drifted.
3. Implement FTS5 as an isolated v13 migration branch with query-plan and large-catalog tests.
4. Generate and commit a baseline profile using the deterministic benchmark catalog.
5. Complete the accessibility/content-description pass and remaining string extraction.
6. Design the unified source-import hub and secure mobile-assisted TV login recorded in
   `PROJECT_AUDIT_TODO.md`; do not copy another product's branding or visual design.
7. Configure RevenueCat/Play products only after the application foundation is stable; keep
   monetization enforcement off until the paywall, restore-purchase, and entitlement tests pass.
