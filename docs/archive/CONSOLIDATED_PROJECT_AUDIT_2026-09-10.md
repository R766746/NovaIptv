# Vesper consolidated project audit — 2026-09-10

## Purpose

This report replaces the repository's overlapping status checklists as the current reconciliation
point. It is intended for an independent cloud-agent review before more implementation starts.

The central question is not whether an old Markdown checkbox is unchecked. The question is whether
the behavior exists in the canonical tree, which commit supplied it, what verification exists, and
whether later commits changed the relevant code enough to require a targeted regression test.

Status vocabulary used below:

- **CLOSED** — implemented in `origin/main`; do not implement again.
- **VALIDATE** — implementation is present; only the stated targeted test remains.
- **OPEN** — current-tree work is genuinely missing or not proven.
- **DEFERRED** — deliberately outside the current release scope.
- **EXCLUDED** — historical branch work that is not part of the current product and must not be
  merged wholesale.

## 1. Canonical state audited

| Item | Audited value |
|---|---|
| Repository | `R766746/NovaIptv` |
| Fetch | `git fetch --all`, completed 2026-09-10 |
| Canonical remote | `origin/main` |
| Canonical commit | `0e85116cd0a1ff914c4745c9e61140fb12097cc0` |
| Commit count on main | 230 |
| Current checked-out branch | `baseline-profile-seeded` |
| Checked-out HEAD | `0e85116`, identical to `origin/main` |
| Product/package | Vesper / `studio.vesper.player` |
| Kotlin namespace | `com.nova.iptv` |
| Version | `1.0.5` (`versionCode` 5) |
| SDK | min 26, target/compile 36 |
| Room schema | 14; schemas 1 through 14 are committed |
| Monetization enforcement | Disabled unless explicitly enabled by uncommitted local configuration |

The worktree had one pre-existing user edit before this report was created:

```text
gradle.properties: org.gradle.tooling.parallel=true
```

That property is unrelated to the audit and was not changed, staged, or treated as product work.
The local `main` branch pointer is older than `origin/main`; all conclusions in this report are
pinned to `origin/main`/`0e85116`, not the stale local branch pointer.

## 2. Executive conclusions

1. **No active implementation branch is missing from main.** Thirty-six of the 43 fetched remote
   refs are ancestors of `origin/main`, including every September feature/fix branch that was being
   promoted: monetization foundation, Play identity, Watch Next, all DVR slices, audit hardening,
   smoke validation, indexed search, provider refresh integrity, recording lifecycle/storage/
   retention/retry, security redaction, accessibility labels, string resources, and baseline
   profiles.
2. **Seven remote refs diverge from main.** Five are historical review/site branches whose useful
   conclusions were either patch-equivalent to commits already on main or superseded by later work.
   Two contain the abandoned/unpromoted “For You” implementation. None is safe to merge wholesale.
3. **Old unchecked lists overstate the backlog.** Baseline profiles, remaining string extraction,
   provider-preserving catalog sorts, playlist-scoped EPG sources, credential-safe backup behavior,
   substantial recording test coverage, release R8 assembly, hosted policy pages, and store artwork
   already exist. Some still deserve narrow regression tests; they do not need reimplementation.
4. **The current tree is build-green.** A forced run executed all 242 unit tests with zero failures,
   errors, or skips. Release lint, minified/R8 release assembly, benchmark assembly, package/version/
   signer verification, and profile packaging also pass at `0e85116`.
5. **The most important remaining product validation is the recent recording reliability stack.**
   Manual, recurring, series, and simultaneous recordings were field-tested earlier, but commits
   `dc4f75d` through `b7eeef9` substantially changed lifecycle, orphan recovery, storage failure,
   retention, retry, and interruption notification behavior afterward. Test only those deltas; do
   not repeat the feature implementations.
6. **The main external release gate is Play Console work.** The app, policy text, website, signed
   artifact pipeline, and store graphics exist; first internal AAB upload, package reservation,
   Console declarations, license testing, and any later subscription configuration remain external.

## 3. Fresh verification at `0e85116`

### 3.1 Reproduced in this audit

| Check | Result |
|---|---|
| Forced `:app:testDebugUnitTest --rerun-tasks` | **PASS** — 242 tests, 0 failures, 0 errors, 0 skipped; all 31 task actions executed |
| `:app:lintRelease` | **PASS** — report contains 0 `<issue>` entries |
| `:app:assembleRelease` | **PASS** — R8/resource-shrunk APK produced |
| `:app:assembleBenchmark` | **PASS** |
| Release verifier | **PASS** — package `studio.vesper.player`, version `1.0.5 (5)`, expected signer |
| Release APK | 7,035,086 bytes; SHA-256 `471aa26b0177e499a5a80934178c3bd780a72273f27fe9f710ea5b635ceb5302` |
| Baseline source profile | 30,834 lines; 3,166,801 bytes |
| Startup source profile | 25,417 lines; 2,585,962 bytes |
| APK profile assets | `assets/dexopt/baseline.prof` and `assets/dexopt/baseline.profm` present |
| Seed receiver isolation | present in benchmark/benchmarkRelease/nonMinifiedRelease; absent from debug/smoke/release |

The first audit build invocations stopped before source compilation because the managed shell mapped
Gradle/Android preferences to unwritable `C:\.gradle` and `C:\.android`. The successful invocation
used the real Windows user home, installed SDK, and project-local Gradle cache. Those setup failures
are not test failures.

Non-blocking build warnings remain: deprecated AndroidX Security encrypted-preferences APIs,
deprecated trim-memory constants, three unchecked casts in `HomeViewModel`, Media3 `UnstableApi`
annotation warnings, and Moshi kapt deprecation. These are maintenance debt, not fresh regressions.

### 3.2 Previously verified on commits that are ancestors of main

- Disposable-emulator app instrumentation reached 28 passing tests at the recording-lifecycle
  checkpoint. Earlier checkpoints recorded 18 and 23 passing tests.
- `generateReleaseBaselineProfile` passed on the disposable `Television_720p` AVD at `0e85116`.
  Startup and Home/Player profiles were generated and committed.
- `connectedBenchmarkReleaseAndroidTest` passed at `0e85116` with the AndroidX emulator warning
  explicitly suppressed. It proved wiring and the seeded 10,000-channel journey; emulator timing
  was not accepted as real-device performance evidence.
- The minified `smoke` package was installed separately and HLS playback was field-confirmed. It
  did not replace production-package data.
- No connected Android test was run on a configured field TV during the baseline-profile work.

Standard application instrumentation was not rerun during this report because no disposable AVD
was running. This is recorded as a current-candidate regression gap, not hidden as a pass.

## 4. Remote branch and commit comparison

### 4.1 Reachability result

After fetching all remotes:

```text
Remote refs audited: 43
Tips contained in origin/main: 36
Divergent tips: 7
```

The following feature/recovery refs are fully contained in main and are historical checkpoints,
not pending merges:

```text
origin/baseline-profile-seeded
origin/ui-string-resources
origin/accessibility-control-labels
origin/security-error-redaction
origin/recording-stream-retry
origin/recording-retention-policy
origin/recording-storage-resilience
origin/recording-lifecycle-integrity
origin/provider-refresh-integrity
origin/search-index-v13
origin/release-smoke-validation
origin/audit-hardening-2026-09-07
origin/app-improvement-dvr-failure-recovery
origin/app-improvement-dvr-manual
origin/app-improvement-dvr-recurring
origin/app-improvement-dvr-series
origin/app-improvement-watch-next
origin/monetization-foundation
origin/play-store-foundation
origin/play-store-foundation-v1.0.4-safe
origin/play-store-foundation-v1.0.5-watch-next-safe
origin/play-store-foundation-v1.0.5-dvr-recurring-safe
origin/play-store-foundation-v1.0.5-dvr-series-safe
origin/arena/01a017bb-novaiptv
origin/arena/01a01aa3-novaiptv
```

The `origin/stable/main-before-*` refs are also all ancestors of main. They are rollback markers,
not alternate sources of newer work.

### 4.2 The seven divergent refs

| Remote ref | Unique history | Audit decision |
|---|---:|---|
| `origin/arena/01a043a2-novaiptv` | 24 commits | **EXCLUDED.** Contains the old “For You” implementation and an incompatible historical toolchain/schema line. It was never compiled in its originating agent environment, uses the pre-Play package/history, and is absent from current main. Do not merge. If the product wants this later, write a new design against schema 14/current Home. |
| `origin/feature/home-recommendations` | 3 commits | **EXCLUDED.** Early subset of the same old “For You” experiment. Do not merge. |
| `origin/arena/01a043cb-novaiptv` | 4 commits | **SUPERSEDED.** Old website files/setup material for manual transfer. The separate `vesper-website` repository and deployed Vesper policy site replaced it. |
| `origin/arena/01a0684a-novaiptv` | 19 non-main commits, including merge history | **HISTORICAL REVIEW.** Its monetization review patch is already on main under another hash. Its provider-limit implementation was independently superseded by main commit `41c75a8`, whose current policy treats reported limits as advisory and only enforces a user override. Remaining unique content is old audit documentation. Do not merge the branch. |
| `origin/arena/01a072dd-novaiptv` | 2 commits | **PATCH-EQUIVALENT.** Both review-response patches already exist on main as `3c2afcd` and `8fb530b`. |
| `origin/arena/review-play-store-foundation-2026-09-06` | 1 commit | **PATCH-EQUIVALENT.** Already on main as `66da1f5`; follow-up gaps were closed by `914befc` and `2284cc9`. |
| `origin/arena/watch-next-second-opinion` | 1 document commit | **REVIEW EVIDENCE ONLY.** The Watch Next implementation is already on main and was field-verified on a standard Android TV device. The carrier-launcher limitation is documented and accepted. Do not merge this review branch wholesale. |

`git cherry -v origin/main <branch>` was used to distinguish patch-equivalent review commits from
truly unique changes. A different hash is not automatically missing work.

### 4.3 Mainline change ledger since preserved baseline `5248d4d`

There are 43 commits after `5248d4d`. Every commit below is reachable from `origin/main`:

| Phase | Commits | Current result |
|---|---|---|
| Monetization design/foundation | `de77f8b`, `afca674`, `3c2afcd`, `29c418c`, `8fb530b`, `583b34d`, `a50a5c7` | Billing abstraction, RevenueCat adapter, entitlement state and Premium gates exist. Enforcement intentionally remains off. Console products/testing remain external. |
| Permanent Play identity/policy | `00b362e`, `66da1f5`, `914befc`, `2284cc9` | Vesper identity and `studio.vesper.player` are current. Policy/site copy and support address were corrected. |
| Android TV Watch Next | `c33cdf3`, `c6a8d24`, `73b160a`, `6b5e7a4` | Implemented and field-verified on standard Android TV; Verizon carrier launcher accepts provider rows but does not render them. |
| Manual/recurring/series DVR | `fef3918`, `becd135`, `85654ba`, `aaf8472`, `6961de6` | Implemented. Manual, daily/weekly recurring, and EPG series flows have documented field evidence. |
| Failure UX/audit/smoke/multi-playlist | `6e33828`, `ace9f61`, `c3d8419`, `fba3c82`, `a911b1f`, `0390f26`, `250795b`, `d195b77` | Safe failure reasons/retry UI, backup bounds, audit hardening, isolated smoke build, multi-playlist selection/concurrent recording fixes, and future merge roadmap. The playlist/concurrent-recording fix was field-confirmed. |
| Indexed search/provider/recording integrity | `febb911`, `6143f30`, `dc4f75d`, `87cba38`, `fa76902`, `9d539ba`, `4d951af`, `420fe2c`, `b7eeef9` | FTS4 prefix indexes/schema 13, provider snapshot cleanup, schema-14 recording ownership/heartbeat, deadlines, storage failures, retention, bounded retry, and interruption/recovery notifications. Automated verification is strong; the recent recording delta still needs field validation. |
| Security/UI/performance closure | `0d43477`, `94ec3e8`, `bdd1476`, `6d0324e`, `18b850f`, `0e85116` | Credential-safe errors/logs, provider-rejection guidance and restrictive-panel compatibility, accessibility semantics, remaining string resources, and real committed baseline/startup profiles. |

## 5. Functional source-of-truth matrix

| Area | Status | Evidence and next action |
|---|---|---|
| M3U/Xtream import and credential-free Xtream Room URLs | **CLOSED** | Implemented before the preserved baseline and retained in current code. Passwords are injected from the vault at request time. Do not rewrite import architecture. |
| Atomic import/delete and provider snapshot semantics | **VALIDATE** | Atomicity and cleanup are implemented; `6143f30` adds successful-empty/failure distinction and episode reconciliation. Run only provider-loss/empty/removed-series field regressions. |
| Multiple playlists and concurrent recording | **CLOSED** | `250795b`; field-confirmed in `MULTI_PLAYLIST_AND_RECORDING_FIX_2026-09-07.md`. Do not reimplement. A restart-persistence smoke check can remain in final QA. |
| Provider-preserving/title/newest catalog sorting | **CLOSED** | Current `CatalogSort` is `PROVIDER`, `TITLE`, `NEWEST`; provider mode orders channels by user/provider order and VOD by insertion/provider order. Old audit wording that this is missing is stale. Dedicated import-order tests are still useful. |
| Indexed catalog search | **CLOSED** | `febb911`, schema 13, FTS4 Unicode/prefix indexes and query tests. FTS5 was consciously deferred because Room 3 migration cost was not justified. Real 50k/100k measurements remain open. |
| Genre handling | **OPEN** | Semantic metadata genres are split for similarity, but provider `genresCsv` folder grouping can still treat a multi-genre string as one folder. Decide whether this is intentional or normalize provider categories. |
| TV Guide/EPG/catch-up/reminders | **VALIDATE** | Core guide shipped and remains implemented; playlist-scoped EPG source rows and time shifts exist. Reminder delivery was field-tested. Still test multi-source ownership/deletion, failed-refresh last-good cache, and cancellation/progress UX on the current candidate. |
| Global/per-source EPG shift | **CLOSED** | Global and EPG-source shifts exist. The separately requested **per-channel** EPG offset does not. |
| Per-channel EPG offset and programme artwork/matching improvement | **OPEN** | Explicitly listed as the next product improvement in `STATUS.md`; not supplied by another branch. |
| Home/Paging/focus restoration | **VALIDATE** | Extensive focus/ANR fixes and UI tests exist. Do not rewrite Home. Test invalidation after refresh/delete/favorite/hide/watchlist and exact-ID focus restoration. |
| Player, preview/fullscreen handoff, headers, tracks, AFR, seek, retry | **VALIDATE** | Implemented with unit tests and prior field evidence. Only run the focused control/lifecycle regression matrix; do not recreate player architecture. |
| Multi-view 2/4, quality matching, audio focus, advisory provider limits | **CLOSED** | Implemented and field-confirmed. Current main contains `41c75a8` advisory-limit behavior and policy tests. Do not import divergent `789d238`. |
| Watch Next/Continue Watching | **CLOSED** | Implemented and verified on a standard Android TV device. Verizon launcher non-rendering is an external launcher limitation, not pending app code. |
| Manual, daily/weekly recurring, and EPG series recording | **CLOSED** | Feature flows implemented and documented as field-tested. Do not recreate scheduling/rule UI. |
| Recording lifecycle, storage, retention, retry, notifications | **VALIDATE** | Implemented with many pure-policy and DAO tests. This is the highest-priority field delta because it changed after the earlier recording feature tests. |
| Backup/restore and password omission | **CLOSED** | Bounded/versioned restore and password-free export exist; tests cover payload compatibility. Validate one schema-6 vault migration/fallback and second-device restore, but do not reimplement backup. |
| Error/log credential redaction | **CLOSED** | `0d43477` through `bdd1476`; tests inject credential-like URLs/tokens and current field evidence includes restrictive Xtream provider import success. Do not expose raw exceptions while testing. |
| Accessibility descriptions and UI string resources | **CLOSED** for implementation; **VALIDATE** visually | `6d0324e` and `18b850f`. Remaining work is TalkBack/focus-target/contrast/RTL/large-font QA, not another mechanical string pass. |
| Baseline/startup profile and 10k seed | **CLOSED** | `0e85116`; profiles are committed, packaged, and receiver-isolated. Do not generate another profile unless relevant startup/hot-path code changes. Real low-RAM performance measurement remains open. |
| Smoke build isolation | **CLOSED** | `studio.vesper.player.smoke` exists and minified HLS playback was field-confirmed without replacing production data. |
| Play identity, signed release pipeline, art, policy website | **CLOSED** locally | Release verifier passes; art and policy/site work exist. Console submission steps remain external. |
| RevenueCat/Premium code | **CLOSED** as disabled foundation | Do not enable enforcement or redo the adapter. Products, offerings, purchase lifecycle tests, and rollout are **OPEN external work**. |
| “For You” TMDB shelves | **EXCLUDED** | Only on an outdated divergent branch and never promoted. Not a missing regression. Treat as a future product proposal requiring a new implementation if selected. |
| Local live ring-buffer timeshift | **DEFERRED** | Catch-up/provider archive exists; local timeshift storage does not. It requires a separate quota/crash/removable-storage/resource design. |
| Translation | **DEFERRED** | English strings are resource-backed; no translated `values-xx` directory exists yet. |
| Playlist Merge, QR setup, encrypted sync, Stalker/MAC | **DEFERRED** | Roadmap/design work only. Do not infer these are release blockers. |

## 6. Test inventory and real gaps

### 6.1 What exists now

- 60 JVM test source files producing 242 passing tests.
- 20 Android-test support/test source files, including Home/navigation, Guide, Settings D-pad,
  reminder, recording lifecycle DAO, catalog search DAO, episode refresh, channel bulk edit, and
  migrations.
- Migration tests exist for 4→5, 5→6, 6→7, 7→8, 8→9, 11→12, 12→13, and 13→14.
- Pure tests cover search query construction, catalog refresh decisions, recording failure/storage/
  lifecycle/retention/retry policies, recurring and series rules, provider connection limits,
  headers, seek, Watch Next, billing entitlement behavior, and backup compatibility.

### 6.2 Tests genuinely still missing or incomplete

1. Migration test classes for 1→2, 2→3, 3→4, 9→10, and 10→11, plus a chained 1→14 upgrade.
2. Explicit import-order tests proving M3U order and Xtream category/item order survive refresh.
3. Paging invalidation/focus tests for refresh, delete, favorite/hide, watchlist, and sort changes.
4. Local fake-server integration coverage for M3U, Xtream, HLS, direct MPEG-TS, XMLTV, timeouts,
   partial reads, provider errors, and retry recovery.
5. Route inventory and intent-to-route tests, including standalone Movies/Series reachability.
6. Compose tests specifically covering recording Stop/Cancel and more overlay Back/focus cases.
7. Security tests for exported component invocation, notification PendingIntents, content/file URIs,
   and provider header isolation from another app.
8. Real-device database/query-plan measurements at 10k, 50k, and 100k items.
9. Real low-RAM frame/recomposition/memory measurement; emulator macrobenchmark timing is not valid
   product evidence.

### 6.3 How to interpret old manual checklists

`TEST_TODO.md` has 19 unchecked scenarios, and `TV_GUIDE_RELEASE_READINESS.md` has 14 unchecked
scenarios. They are not 33 untouched features:

- Basic live/VOD/series playback, M3U/Xtream use, multiple playlists, recordings, reminders,
  Continue Watching, Guide, search, D-pad navigation, and several focus flows have prior field or
  instrumentation evidence.
- The files were not updated when those tests happened on feature branches.
- Repeating every old scenario after every commit wastes time and still misses the risky delta.

Use them once as a **final release regression suite**, with device/build/result fields filled in.
Before that final pass, test only subsystems modified since their last field evidence:

1. Recording lifecycle/storage/retention/network recovery.
2. Provider refresh empty/failure/removed-series behavior.
3. Paging invalidation and focus preservation.
4. EPG multi-source failure/ownership behavior.
5. Accessibility/string smoke paths after the UI-only commits.
6. Baseline-profile performance on real low-RAM hardware.

## 7. Reconciliation of existing planning documents

| Document | Current use | Corrections required |
|---|---|---|
| `TODOS.md` | Historical completion ledger | Its items are all checked and generally agree with current main. The old benchmark receiver path is stale after `0e85116` moved the fixture to `baselineFixtures`. |
| `STATUS.md` | Product priorities and field-evidence summary | “Recording failure explanations and safe retry are being implemented” is stale; implementation is complete and field validation remains. Branch/version baseline text is also stale. |
| `PROJECT_AUDIT_TODO.md` | Useful issue catalogue, not binary truth | Raw unchecked count is 51, but strings and profile generation are closed; catalog sort, EPG ownership, vault/backup, test coverage, and release verification are partly or substantially implemented. Rewrite after independent review. |
| `TEST_TODO.md` | Final manual regression template | Only item 01 is checked even though later documents contain broad field evidence. Consolidate evidence rather than restarting from item 02 as if nothing was tested. |
| `TV_GUIDE_RELEASE_READINESS.md` | Final Guide regression template | Its unchecked boxes predate the shipped/field-tested Guide. Use for current-candidate regression, not implementation planning. |
| `RELEASE_PLAN.md` | Historical v1 plan | Contains superseded branch instructions and unchecked website/listing items already completed. Console actions remain useful. |
| `PRE_RELEASE_REVIEW.md` | Historical audit context | Contains NOVA branding, mediaPlayback FGS, backup, art, and policy-hosting statements superseded by Vesper/current code. Do not use its unchecked count. |
| `AGENT_HANDOFF.md` | Rich historical evidence | Release/version/current-slice sections are stale and conflict with main. Preserve until this audit is reviewed, then replace its live-status section. |

## 8. Consolidated remaining work — no duplicates

### P0 — before more feature implementation

1. Have an independent cloud agent verify this report against `origin/main` at `0e85116` and the
   seven divergent branches. Ask it to report discrepancies, not create another independent backlog.
2. Field-test the recording delta:
   - normal HLS and direct/TS recordings;
   - concurrent Stop versus Cancel;
   - app navigation during recording;
   - removable-storage loss/recovery;
   - network interruption/resume notification;
   - exhausted retry with playable partial output;
   - watched-completed deletion on/off while failed/partial files remain retained;
   - reboot/orphan reconciliation.
3. Run the current `1.0.5` candidate on a disposable/clean Google TV device and a low-RAM Play-
   compatible device. Verify install, launch, Home, Guide, one live stream, one VOD/episode, and
   current-package Watch Next. Do not use `connectedDebugAndroidTest` on a configured field TV.
4. After review, replace stale live-status/checklist text with one status document referencing this
   report so future agents do not reopen closed work.

### P1 — targeted product hardening

1. Add the missing migration and fake-provider integration tests listed in §6.2.
2. Verify/fix Paging invalidation and exact focus restoration only where a reproducible failure exists.
3. Verify EPG source ownership, failed-refresh preservation, progress phases, and cancellation;
   implement missing progress/cancellation behavior after the test exposes the gap.
4. Add per-channel EPG offsets and improve programme artwork/matching as the next chosen feature.
5. Complete route/Back/player-control/SurfaceView/PiP lifecycle regression coverage.
6. Complete exported-component and cleartext-policy security testing.
7. Measure catalog/database/image/frame behavior on actual 1.5 GB-class hardware before optimizing.
8. Address current maintenance warnings deliberately: AndroidX Security deprecation, Moshi kapt,
   trim-memory constants, and unchecked Home state casts. Do not mix these into field-failure fixes.

### P1 — Play Console/external release work

1. Confirm the website feedback form reaches `vesper_player@proton.me`.
2. Create the Play app as Free and upload the signed `1.0.5 (5)` AAB to Internal testing.
3. Stop if Play does not accept `studio.vesper.player`; do not configure RevenueCat under another
   package accidentally.
4. Complete Data Safety, privacy/terms links, Data Sync FGS video/declaration, exact-alarm
   declaration, App Access legal M3U, content rating, audience, category, TV declarations, and
   copyright/takedown contact.
5. Upload current graphics and R8 mapping, then test through Play on Google TV and low-RAM hardware.
6. Complete the tester count/duration required by the actual Play account before production access.
7. Only when paid access resumes: configure monthly/annual trial offers and RevenueCat, run license-
   tester purchase/restore/renewal/cancel/expiry/offline/trial tests, then review enabling enforcement.

### P2 — deliberate future scope

- Normalize multi-genre provider categories.
- Finish empty/loading/error states and full TalkBack/contrast/RTL/large-font QA.
- Improve source management and design virtual Playlist Merge conflict rules.
- Design secure local QR/short-code setup with a threat model.
- Design local live timeshift as a separate storage subsystem.
- Add the first translated language.
- Evaluate encrypted user-controlled sync and Stalker/MAC only after demand/support research.
- Reconsider “For You” only as a fresh product decision; do not resurrect its old branch.

## 9. Explicit do-not-redo list

Unless a reproducible regression is found, do not reimplement:

- baseline/startup profiles or the deterministic 10k catalog;
- string-resource extraction or basic control accessibility semantics;
- FTS prefix search/schema 13;
- provider snapshot/episode reconciliation;
- recording heartbeat/orphan, storage, retention, retry, or notification architecture;
- manual, recurring, or series recording scheduling;
- credential redaction and restrictive Xtream 403 fallback;
- atomic import/delete, password-free backup, or Xtream credential vault injection;
- Watch Next because a Verizon carrier launcher does not render accepted rows;
- multi-view connection-limit policy from the divergent audit branch;
- smoke-build isolation;
- Play identity/package rename;
- RevenueCat foundation while enforcement is intentionally disabled.

Do not merge any divergent historical branch as a shortcut. Cherry-pick only a specifically reviewed
file/idea if an independent audit proves it is absent and still appropriate for the current schema,
package, APIs, and UX.

## 10. Instructions for the independent cloud reviewer

Review read-only first. Use `origin/main` at `0e85116`, not a local stale `main` pointer.

1. Re-run reachability for all `refs/remotes/origin/*` and reproduce the 36-contained/7-divergent
   classification.
2. Use `git cherry -v origin/main <divergent-ref>` to confirm patch equivalence before calling a
   differently hashed commit “missing.”
3. Inspect the current implementation and tests for every **CLOSED** row in §5. Report only rows
   whose status is contradicted by source.
4. Check that each **VALIDATE** row requires testing rather than another implementation.
5. Review the nine concrete test gaps in §6.2 and identify any existing test that already closes one.
6. Review P0/P1 ordering for risk. Keep external Play/RevenueCat actions separate from code changes.
7. Do not edit code or planning files during the verification pass. Return a discrepancy report with
   commit hashes, file paths, and evidence. We will update the living status only after agreement.

Suggested Git commands:

```powershell
git fetch --all
git rev-parse origin/main
git rev-list --count origin/main
git for-each-ref refs/remotes/origin --format='%(refname:short)|%(objectname:short)|%(subject)'
git merge-base --is-ancestor <remote-ref> origin/main
git rev-list --left-right --count origin/main...<remote-ref>
git cherry -v origin/main <divergent-ref>
git log --reverse --oneline 5248d4d..origin/main
```

## 11. Audit boundary

This report proves Git reachability, current-tree implementation evidence, automated build/test
health, manifest/profile packaging, and documented prior field observations. It cannot independently
prove unrecorded manual tests, current Play Console state, RevenueCat dashboard state, physical-TV
behavior, or the live GitHub Actions result for the latest push. Those remain external evidence and
are labeled accordingly instead of being assumed complete.
