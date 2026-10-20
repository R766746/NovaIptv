# Play Store foundation review — `play-store-foundation` @ `00b362e` vs `a50a5c7`

**Reviewer:** cloud AI (Arena session, read-only source inspection). No JDK / Android SDK / Gradle in this sandbox, so `:app:*` tasks were **not** re-executed here; build claims cite `PLAY_STORE_FOUNDATION_2026-09-06.md`. Live site reached via `vesper-website` git clone (direct HTTPS fetch failed with TLS error).

**Scope:** `git diff a50a5c7..00b362e` — 22 files, `+116/−32`. Application-ID change + benchmark intent / docs sweep. No `AndroidManifest.xml` diff; both commits share the same manifest source (both already `LAUNCHER`+`LEANBACK_LAUNCHER`). `main` untouched (`5248d4d`).

> **The one-line answer you asked for:** **Yes — keep `studio.vesper.player`.** It is a good permanent ID. Do **not** switch to `com.vesperdigitalstudio.player`. Upload the first AAB as `studio.vesper.player` and treat that choice as final. Details in §1.

---

## 1) Is `studio.vesper.player` a good permanent ID?

**Approve.**

| Criterion | `studio.vesper.player` | `com.vesperdigitalstudio.player` |
|---|---|---|
| Play uniqueness | Hierarchical, plausibly free; only Play can confirm on first AAB upload (correctly noted in `PLAY_STORE_FOUNDATION_…` line 57). | Also likely free, but longer and clumsier. |
| Branding | Matches declared developer **Vesper Digital Studio** (`studio.*`) and product **Vesper**. Users never see the ID. | Encodes the full legal-style string; no user benefit. |
| Typo / length | 19 chars, easy to dictate / type in RevenueCat. | 30 chars, extra syllable, punishes every later product. |
| Future namespace | Leaves `studio.vesper.*` for companion apps without implying `com.*` ownership. | Locks you into `com.vesperdigitalstudio.*`. |
| Policy risk | `studio` TLD-style is conventional on Play and accepted (same form as `com.*`). No Play rule prefers `com.*`. | None, but verbosity is a liability, not a safety gain. |

Re-argument against `com.*`: Play treats every `applicationId` as opaque; there is no inheritance or SEO benefit from mirroring a DNS you control. A shorter, owned prefix you can keep pronouncing beats a 30-char hedge.

**Recommendation:** freeze `studio.vesper.player`. The only open question is availability — resolved the moment Play accepts the first internal AAB. The doc's stop-condition ("if `studio.vesper.player` is taken, pick a new ID before configuring RevenueCat/products") is exactly right.

**Before first upload:** eyeball `play-store-foundation` `app/build.gradle.kts:123` is `studio.vesper.player`, not `…debug`/`…benchmark`. It is.

---

## 2) Keep Kotlin namespace `com.nova.iptv`?

**Correct. Do not migrate source.**

- Since AGP 7, `android.namespace` (source / `R` / `BuildConfig` package) is independent of `applicationId` (Play/OS identity). Many shipped apps diverge.
- Moving ~200 files, Hilt components, Room entities/migrations, ProGuard keeps, `NovaTestRunner`, benchmark packages would churn history for zero runtime effect.
- Authorities already use `${applicationId}` placeholders (`AndroidManifest.xml:109` → `…androidx-startup`), so startup / WorkManager pick up `studio.vesper.player.*` at merge time. No code hard-codes a provider authority.

**Keep the comment on `app/build.gradle.kts:121-122`.** It prevents the next contributor from "fixing" it.

---

## 3) Every remaining `com.nova.iptv` occurrence

`git grep -n com.nova.iptv` on `00b362e` after the diff: only the categories below. Nothing is an incorrect runtime application identifier.

### Correct internal source/class namespace (do not change)

- `app/build.gradle.kts:117` `namespace = "com.nova.iptv"` and `:129` `testInstrumentationRunner = "com.nova.iptv.NovaTestRunner"`.
- `baselineprofile/build.gradle.kts:8` `namespace = "com.nova.iptv.baselineprofile"` — allowed; test-module namespace need not match `applicationId`. Renaming to `studio.vesper.player.baselineprofile` is optional.
- All `package com.nova.iptv.*` declarations + `import com.nova.iptv.*` lines in `app/src/main`, `app/src/androidTest`, `app/src/benchmark`, `baselineprofile/src/main`. These are Kotlin packages, not Play IDs.
- ProGuard: `-keep class com.nova.iptv.domain.model.**` / `nav.PlayTarget` — correct, they reference class packages.
- Benchmark class reference `SEED_RECEIVER = "com.nova.iptv.benchmark.BenchmarkCatalogReceiver"` (`ChannelScrollBenchmark.kt:48`) — class FQN, not package ID. Correct to keep `com.nova.*`.
- Fully-qualified references in `BackupManager.kt`, `Entities.kt`, `PlayerManager.kt`, etc. — style debt only (un-imported FQN), not identity.
- Internal intent actions `com.nova.iptv.action.START_RECORDING` / `CANCEL_RECORDING` / `STOP_RECORDING` / `PROGRAM_REMINDER` / `FIRE_REMINDER` — **private** actions on non-exported `RecordingService` / `ReminderReceiver` / `ReminderWorker`. Since they are not `<intent-filter>` exported actions and are delivered via explicit `Intent` / `PendingIntent.getForegroundService` / `setAction`, remapping is not required for correctness. For hygiene you may migrate them to `studio.vesper.player.action.*` later; no breakage if left.

### Historical documentation (expected, leave annotated)

- `AGENT_HANDOFF.md:286-287` describing v1.0.2 device smoke tests as `com.nova.iptv` / `com.nova.iptv.debug` — historical fact about that artifact. Keep but consider a parenthetical "(pre-Vesper `com.nova.iptv`)" so reviewers don't think the doc is stale.
- `GAP_ANALYSIS_REVIEW_2026-09-04.md:64` / `IPTV_COMPETITIVE_GAP_ANALYSIS_2026-09-04.md:56` quoting old `com.nova.iptv.benchmark` — archival docs, not live config.

### Incorrect runtime application identifier still needing change

**None found.** No `applicationId`, no manifest `package`, no `authorities="com.nova.iptv.*"`, no billing config referencing the old ID. The diff correctly touched every place a runtime ID would leak: `app/build.gradle.kts`, `BenchmarkCatalogReceiver.ACTION_SEED`, `BaselineProfileGenerator.PACKAGE_NAME`, `ChannelScrollBenchmark.SEED_ACTION`.

One near-miss verified correct: `app/src/main/java/com/nova/iptv/data/recordings/RecordingRepository.kt:91` builds the exact-alarm settings intent with `Uri.parse("package:${context.packageName}")` — runtime, so it tracks `studio.vesper.player` automatically.

---

## 4) Merged manifest inspection (source + merge logic)

**No `AndroidManifest.xml` change in this diff.** Both `a50a5c7` and `00b362e` share the same source manifest. The following is source-manifest + `${applicationId}` substitution reasoning; full merged manifests were not produced here (no `assemble*`).

### Permissions — correct

`INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM` — all used (player/network, WorkManager, boot reschedule, reminder/recording notifications, exact alarms). `RECORD_AUDIO` intentionally absent (comment). No extraneous permissions.

### Features — correct for TV-first, phone-compatible

- `android.software.leanback required=false`, `touchscreen required=false`, `microphone required=false`, `wifi required=false` — declares TV without excluding phones/tablets that sideload. Paired with banner assets.

### Application — correct

- `allowBackup=false`, `dataExtractionRules=@xml/data_extraction_rules` (excludes `root/file/database/sharedpref/external` from both cloud backup and device transfer), `fullBackupContent=@xml/backup_rules` (defense-in-depth excludes `nova_vault*`, `nova_pin`, `nova.db`, `datastore/`), `usesCleartextTraffic=true` with a tightened `network_security_config` (first-party TMDB/OpenSubtitles/iTunes/Wikipedia/TVMaze/OMDb/YouTube pinned to HTTPS; user IPTV hosts intentionally left cleartext-tolerant), `largeHeap=false`, `hardwareAccelerated=true`, `theme=Theme.NovaIptv`, `tools:targetApi="36"`.

### Components

- **Single activity** `.MainActivity` (=> `com.nova.iptv.MainActivity`) `exported=true`, `singleTask`, `resizeableActivity=true`, `supportsPictureInPicture=true`, `banner/logo` — correct. It carries **two** MAIN filters (see §14).
- **Service** `.data.recordings.RecordingService` `exported=false` `foregroundServiceType="dataSync"` — single foreground service for recordings.
- **WorkManager** `SystemForegroundService` merged via `tools:node="merge"` with `foregroundServiceType="dataSync"` — correct.
- **Receivers** `RecordingRescheduleReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`) `exported=false`; `ReminderReceiver` `exported=false` (explicit `PendingIntent`, no filter) — correct.
- **Provider** `androidx.startup.InitializationProvider` `authorities="${applicationId}.androidx-startup"` `exported=false` `tools:node="merge"` with `WorkManagerInitializer` removed — correct; merges to `studio.vesper.player.androidx-startup`.

### Exported-component rules — sound

Only `MainActivity` exported; no exported receiver/service/provider. No implicit `android:exported` warnings expected. Receivers needing system broadcasts use the right permission-gated actions.

### Attention — foregroundServiceType

Source advertises **only** `dataSync` (both service and WorkManager). `store/CONSOLE.md` instructs to declare `mediaPlayback` **and** `dataSync` and to demo mediaPlayback. The player (`PlayerManager`/`Media3`) is not a foreground service in this build — recording is the only foreground service. If Play's foreground-service declaration questionnaire asks for `mediaPlayback`, you'd be attesting without a service of that type. **Don't add `mediaPlayback` unless you actually introduce a playback foreground service.** Either update `store/CONSOLE.md` line 23 to `dataSync` only, or document why `mediaPlayback` is deferred. Not an upload blocker (Play infers from manifest), but mismatched Console answers trigger rejections.

### Exact-alarm receivers — correct

`SCHEDULE_EXACT_ALARM` + `RECORDING_RESCHEDULE_RECEIVER` + `ReminderWorker` `setExact`/`canScheduleExactAlarms` path + `exactAlarmPermissionIntent()` with `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` — correct and justified (recordings/reminders must fire at EPG time). Must complete the Console "Alarm & reminder" justification ("user-scheduled recordings/reminders").

### Notification intents — correct

`RecordingService.notif()` via `NotificationCompat`, `RecordingRepository.recordingAlarm()` via `PendingIntent.getForegroundService(FLAG_IMMUTABLE|FLAG_ONE_SHOT|FLAG_UPDATE_CURRENT)` with recording ID in `Intent.data` for identity — sound. `PendingIntent` mutability correct for target 36.

### Providers / authorities / WorkManager — correct

No hard-coded authority; Hilt/Moshi/Room keeps match namespace; WorkManager `Configuration.Provider` via `NovaApplication:55-58` with `HiltWorkerFactory`; DataStore `nova_settings` not exported.

Baselineprofile manifest (`WRITE_EXTERNAL_STORAGE`) only affects baseline-generation builds, not release.

---

## 5) Identity matrix

| Build type | Expected (report) | `app/build.gradle.kts` source | Assessment |
|---|---|---|---|
| `release` | `studio.vesper.player` | `defaultConfig.applicationId = "studio.vesper.player"` | ✅ |
| `debug` | `studio.vesper.player.debug` | `debug.applicationIdSuffix=".debug"` | ✅ |
| `benchmark` | `studio.vesper.player.benchmark` | `create("benchmark").applicationIdSuffix=".benchmark"` | ✅ |
| Launcher activity class | `com.nova.iptv.MainActivity` | `AndroidManifest <activity android:name=".MainActivity">` under `namespace com.nova.iptv` | ✅ (class name, not package) |

`scripts/verify-release.ps1` correctly updated: `$expectedPackage=studio.vesper.player`, `$expectedLauncherActivity=com.nova.iptv.MainActivity`, matching `aapt dump badging` `launchable-activity:` / `leanback-launchable-activity:` checks. `lintDebug` / `verify-release` would otherwise catch a drift.

`versionCode 4 / versionName 1.0.4` unchanged — acceptable for first Play upload under a fresh ID; see §8.

---

## 6) Benchmark & baseline-profile

| Item | Before | After | Verdict |
|---|---|---|---|
| `BenchmarkCatalogReceiver.ACTION_SEED` | `com.nova.iptv.action.SEED_BENCHMARK_CATALOG` | `studio.vesper.player.action.SEED_BENCHMARK_CATALOG` | ✅ must track `applicationId` (broadcast action is global) |
| `BaselineProfileGenerator.PACKAGE_NAME` | `com.nova.iptv.benchmark` | `studio.vesper.player.benchmark` | ✅ must equal benchmark `applicationId` |
| `ChannelScrollBenchmark.SEED_ACTION` | `com.nova.iptv.action…` | `studio.vesper.player.action…` | ✅ mirrors receiver |
| `SEED_RECEIVER` | `com.nova.iptv.benchmark.BenchmarkCatalogReceiver` | unchanged | ✅ class FQN, stays `com.nova.*` |
| `baselineprofile` module `namespace` | `com.nova.iptv.baselineprofile` | unchanged | ⚠️ cosmetic — test-module namespace need not match appId; leaving avoids churn. Optional: rename to `studio.vesper.player.baselineprofile` if you want every `namespace` to read Vesper. |
| Macro call `am broadcast -n $PACKAGE_NAME/$SEED_RECEIVER` | — | `studio.vesper.player.benchmark/com.nova.iptv.benchmark.BenchmarkCatalogReceiver` | ✅ correct hybrid |

Shell contract verified: `BenchmarkCatalogReceiver.onReceive` gates on `intent.action != ACTION_SEED`; `ChannelScrollBenchmark.setupBlock` asserts `result=-1` (RESULT_OK). No other hard-coded `com.nova.iptv.*` consumer.

**Could not execute** `:app:assembleBenchmark` or `collectBaselineProfile` here (no JDK/SDK). Source contract looks correct; re-run `assembleBenchmark` + connected benchmark on Windows before claiming it green. If you renamed only namespace but forgot this action/package, the benchmark would silently seed nothing.

---

## 7) Requested Gradle tasks

Not executable in this sandbox (`java: command not found`, no `/usr/lib/jvm`, no `ANDROID_SDK_ROOT`). The verification claims in `PLAY_STORE_FOUNDATION_2026-09-06.md:71-77` are therefore cited, not re-observed:

- `testDebugUnitTest`: 158 pass.
- `lintDebug`: 0 errors (304 pre-existing non-blocking warnings).
- `assembleDebug` reports `studio.vesper.player.debug`.
- `assembleRelease` + `bundleRelease` signed with shrinking.

Commit `00b362e` leaves code in a statically-consistent state (no unresolved `studio.*` import, no manifest `package` mismatch). A Windows re-run is still required before pushing the AAB — do not skip `lintDebug` and `bundleRelease` even though the diff is docs-heavy.

---

## 8) APK / AAB metadata & signing

| Field | Value | Play impact |
|---|---|---|
| `package` | `studio.vesper.player` (and `.debug`/`.benchmark` variants) | First Play upload reserves this. Never upload an old `com.nova.iptv` build to the same Play app. |
| `versionCode` | `4` | Acceptable for first upload under a new ID. Play only requires monotonically increasing ints per track; starting at 4 (after sideload-only 1-3) is not penalised. A reset to `1` would also be valid, but keep `4` to avoid confusion with sideload lineage. |
| `versionName` | `1.0.4` | User-facing only. |
| `minSdk 26 / targetSdk 36 / compileSdk 36` | — | `targetSdk 36` (Android 16) satisfies the 31-Aug-2026 gate (see §13). |
| `applicationId` suffixes | `.debug` / `.benchmark` isolated | Can sit beside release on one device — safe for dog-fooding. |
| Launcher | `com.nova.iptv.MainActivity` exported | Resolves on both phone (`LAUNCHER`) and TV (`LEANBACK_LAUNCHER`) — see §14. |

**Play App Signing:** the repo provisions reproducible signing via `keystore.properties` / `VESPER_*` env and `enableV1..V4Signing=true`. The documented SHA-256 `1f7ab4e6…` is the upload key. On first Play upload, enrol this key as **upload key** and let Play generate/manage the app signing key (recommended). Back up the keystore regardless — rotation is possible but painful. The SHA-256 cited in `PLAY_STORE_FOUNDATION_…:78` (`5628aa61…`) is the **AAB** hash, not the cert hash; don't confuse the two in Console.

---

## 9) RevenueCat & Google Play coupling

**Both sides must name `studio.vesper.player`. No old ID leaks.**

- `app/build.gradle.kts` owns the single `applicationId` line; every downstream consumer reads `BuildConfig`/`Context.packageName`/`Purchases.configure(…)` from that. No hard-coded `com.nova.iptv` reaches Play Billing.
- Distribution comment at `app/build.gradle.kts:305-307` correctly warns not to add a direct `com.android.billingclient:billing` dependency — RevenueCat 10.19.1 carries its transitive `billing:8.x` (Bisecting Play Billing 7→8 migrations mid-stream would foul verification).
- `MonetizationConfig` + `di/Modules.kt:205-225` inject `REVENUECAT_GOOGLE_API_KEY` + `PREMIUM_ENTITLEMENT_ID=premium` at build time; enforcement off unless the key is present. No billing code branches on `BuildConfig.APPLICATION_ID` literally.
- No `<queries>` / `<meta-data>` / `strings.xml` / `network_security_config` references `com.nova.iptv`.

**Console setup still TODO (must match new ID):**

1. Create the Play app **before** touching RevenueCat — the package is the join key.
2. In RevenueCat → App Settings → Google → link the Play app / service credentials for `studio.vesper.player`.
3. Create base plans / offers under that app; attach them to entitlement `premium` and the "current" offering. The legacy `com.nova.iptv` app (if ever created) stays empty.
4. Map both Play packages (`vesper_monthly`, `vesper_annual` or whatever you name them) into the one RevenueCat offering. The plan IDs themselves are arbitrary; only the applicationId anchor matters.
5. If the package were taken, all three bindings must be torn down — hence the doc's halt condition.

---

## 10) Monetization disabled until end-to-end test — confirmed

- `app/build.gradle.kts:92-93` `VESPER_MONETIZATION_ENFORCEMENT` defaults `false`; `check(!enforcement || apiKey.isNotBlank())` prevents shipping an enforced-but-unkeyed build.
- `BuildConfig.MONETIZATION_ENFORCEMENT_ENABLED` feeds `MonetizationConfig.enforcementEnabled` → `FeatureAccessPolicy` / `BillingGateway` selection. Current default resolves to `DisabledBillingGateway` returning `BillingUnavailable(NOT_CONFIGURED)`.
- `PLAY_STORE_FOUNDATION_…:25` reiterates the gate: don't flip until monthly + annual base plans, 30-day trial offers on **both**, RevenueCat entitlement/offering, license testers, purchase/restore/cancel/expiry/offline entitlement are exercised.
- Any sideloaded purchase attempt today would fail fast via NOT_CONFIGURED rather than "look" paid — the right safe default.

**Leave the flag off through internal track seeding.** Flip only after you can demonstrate a paid restore on a second account.

---

## 11) Privacy / Terms / Data Safety — **needs work before the AAB is useful**

The local `docs/` + `store/` copies at `00b362e` were updated to `studio.vesper.player` / `Vesper Digital Studio / play.vesper@gmail.com` / 6-Sep-2026, but they are **thin** and **omit billing**. The hosted Live site is **still on the old package and omits billing entirely** (see §12). The local `DATA_SAFETY.md` is the only file that acknowledges subscriptions, and even it is incomplete per current Google guidance.

### What the local files say today

| File (`00b362e`) | Package | Billing / purchases mention | RevenueCat mention | Deletion / account |
|---|---|---|---|---|
| `docs/privacy.html` | `studio.vesper.player` ✅ | ❌ none | ❌ none | Only "uninstall / delete playlist" — no Play Data Safety data-deletion contact. |
| `store/privacy.html` | `studio.vesper.player` ✅ | ❌ same as `docs/` | ❌ | Same |
| `docs/terms.html` / `store/terms.html` | `studio.vesper.player` ✅ | ❌ no subscription terms (payment, renewal, trial eligibility, cancellation, refunds) | ❌ | n/a |
| `store/DATA_SAFETY.md` | `studio.vesper.player` ✅ "no in-app Vesper account · no ads · Google Play subscriptions" | Partial — row for "Financial info" **missing**; passwords correctly on-device, but nothing for `Purchase history`. | ❌ not named | Says "uninstall / delete playlist" — OK for local data, but Data Safety also asks about a deletion request mechanism for SDK-held data. |

### What Google + RevenueCat currently require you to disclose

Per RevenueCat's Data Safety guide (checked Sep 2026 via search):

- **Must declare** `Financial Info → Purchase history`: collected = Yes, shared = depends (RevenueCat itself is a service provider; don't mark "shared with third parties" unless you forward to non-service-provider integrations), processing ephemerally = No, required = Yes, purposes = **`App functionality` + `Analytics`** (RevenueCat's own instruction). Encrypted in transit = Yes. Deletion = Yes (you can delete a customer via RevenueCat dashboard / API; disclose a contact email).
- **Device or other identifiers**: only if using advertising-adjacent integrations (e.g., `gpsAdId`, `androidId`). Vesper today does not — mark No and keep it that way unless you add attribution.
- No location / personal info collection via RevenueCat unless you use `customer attributes` (you don't).

Translate that into Play Console → App content → Data safety **exactly** before first release; a mismatch between the declaration and the locally-hoisted privacy page is a common rejection vector.

### Minimal doc fixes (do these before meaningful testing — they're not `main` merges)

1. **Add to `docs/privacy.html` + `store/privacy.html` a subscriptions section:**

   > **Subscriptions.** Vesper offers optional auto-renewing Google Play subscriptions (monthly and annual, each with a new-customer 30-day free trial). Payment is charged through Google Play Billing. Purchase tokens / order status are processed via **RevenueCat** on behalf of Vesper to validate entitlements. Consult Google's and RevenueCat's policies for how they handle that data. Manage, cancel, or refund subscriptions in Google Play.

2. **Fix `store/DATA_SAFETY.md`** to match Console: add a `Financial Info — Purchase history` row (Collected = Yes via Play Billing / RevenueCat; Shared = No unless you add a non-service-provider destination; purposes = App functionality + Analytics; encrypted = Yes; deletable = Yes via `play.vesper@gmail.com` / uninstall + RevenueCat deletion).

3. **Add to privacy policy** the deletion path for RevenueCat-held purchase data: "To request deletion of server-side purchase records, email `play.vesper@gmail.com` with the Google Play order ID." Plus the existing "uninstall to delete on-device data."

4. **Hold the price/trial disclosure for the listing** (not the privacy page): Play will ask for base-plan price, trial length, renewal interval, and auto-renew disclaimer in the subscription console, not just the prose description. Prepare that copy even though it doesn't live in this repo.

5. **Terms:** add a cancellations/refunds paragraph referencing Google Play Billing (you don't handle money; Play does). You don't need a bespoke EULA.

Not legal advice — but these are the mechanical gaps that cause Data Safety rejections after an otherwise-healthy AAB upload.

---

## 12) Live website `https://r766746.github.io/vesper-website/`

**Not yet updated. Do not ship the app with the current hosted copy.**

Fetched via `vesper-website` git clone `8200166` (direct Pages TLS failed; `git ls-remote` is the stable proxy). Fresh local `docs/` at `00b362e` is `6-Sep-2026 / studio.vesper.player / play.vesper@gmail.com`; live Pages is `3-Sep-2026 / com.nova.iptv / vesper_player@proton.me`.

| Page | Live (Pages) | Local `docs/` (`00b362e`) | Fix |
|---|---|---|---|
| `privacy.html` | `com.nova.iptv` · 3 Sep · "No ads. **No in-app purchases.**" · `vesper_player@proton.me` | `studio.vesper.player` · 6 Sep · `play.vesper@gmail.com` · still no billing clause | Push live; then add billing/RevCat clause per §11. Contacts currently **diverge** — pick one canonical support email and unify `strings.xml:privacy_url` target. |
| `terms.html` | `com.nova.iptv` · 25 Aug · no subscription terms | `studio.vesper.player` · 6 Sep · no subscription terms | Push live; add subscription/refund paragraph. |
| `index.html` | `Package com.nova.iptv · Pending version` | `studio.vesper.player` | Push live; at least bump the package code. |
| `changelog.html` | kicker `com.nova.iptv` | not in `docs/` (website-only) | Update kicker / verified-package lines when you publish `studio.vesper.player` artifacts. |
| `privacy.html` live extra sections | Rich CSP, feedback FormSubmit, GitHub-Pages analytics caveat, download `api.github.com` fetch | Stripped local copy (minimal) | Local `docs/` is intentionally lean — keep live richer, but re-unify after pushing the `studio.` package. |

**Action:** `vesper-website` is a separate repo. The `00b362e` change did not (and should not) auto-deploy it. Open a PR on `R766746/vesper-website` that mirrors `docs/*.html` + updates changelog/package kicks. Don't block the first internal AAB on Pages deploy, but **do block any public / closed-track listing that links `privacy_url`/`terms_url`** on it — those URLs are literally `strings.xml:482-483`.

Also: the two privacy copies (`docs/privacy.html` for Pages short-path + `store/privacy.html` for Play submission) are now identical; ensure both stay in sync or consolidate one as the canonical source.

---

## 13) Google Play requirements (checked Sep 2026)

Used official docs via web search (RevenueCat + target-API + closed-testing sources dated Jun-Aug 2026).

### New personal-account closed testing

- **Door:** personal accounts created **after 13 Nov 2023** must run a **closed test ≥14 continuous days with ≥12 opt-in testers** before the "Apply for production access" questionnaire appears [1-2](https://www.testerscommunity.com/blog/google-play-closed-testing-requirements-2026). Organization accounts and older personal accounts exempt.
- **2026 tightening:** engagement is now verified; ghost installs don't count.
- `store/CONSOLE.md` states the rule correctly ("12 testers … 14 days before production"). `PLAY_STORE_FOUNDATION_…` correctly says "Complete the personal-account closed-test requirement shown in Play Console." **Next step:** after first internal AAB, create the Closed testing track, add a testers list (Google Groups / email list), generate the opt-in link, and don't count days until testers truly opt in. Internal testing does **not** substitute for closed.

### Target API 36

- New apps and updates must target **API 36 (Android 16)** from **31 Aug 2026** (extensions to 1 Nov 2026 on request) [3](https://ecorpit.com/android-target-api-36-play-store-deadline-migration-2026/). **Vesper already targets 36** (compileSdk 36 / targetSdk 36) — compliant on both dates. No extension needed.
- Baselineprofile already targets 36; TV skips the 36 gate but Vesper declares `target 36` anyway, which is fine.

### Android TV quality

- Leanback is declared (`required=false`) but the banner (`@drawable/tv_banner` 320×180 tier + `store/tv_banner.png` 1280×720) and `LEANBACK_LAUNCHER` cover the TV bar. No `RECORD_AUDIO` keeps TV review clean. Large-heap stays false (good). Everything else TV reviews check (D-pad nav, overscan safety, banner, no phone-only permissions) is in `AGENT_HANDOFF`/`MANUAL_QA` domain, not in this diff.

### Exact-alarm permission

- `SCHEDULE_EXACT_ALARM` added for recordings/reminders. Play flags this as a Special Permission; the Console declaration must justify "user-scheduled TV recordings and program reminders" and confirm graceful fallback via `WorkManager` when `canScheduleExactAlarms()==false` (already coded in `ReminderWorker`/`RecordingRepository`). Mismatch between declaration prose and manifest/usage is a rejection vector — rehearse the wording.
- The `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` receiver keeps rescheduling after the user toggles the permission — correct.

### Foreground-service declarations (managed by Play: "Data safety / App category → Foreground Services")

- Vesper declares one service type: `dataSync` (RecordingService + WorkManager `SystemForegroundService`). The Console prompt will ask you to pick types; pick **Data Sync** and explain recordings / playlist sync. **Don't claim `mediaPlayback`** unless you promote the player to a `MediaSession`-backed foreground service — `store/CONSOLE.md` line 23 currently over-declares this; fix the doc rather than the manifest.

### Subscriptions & free-trial disclosures

- Offer a 30-day new-customer trial on **both** base plans (the `a50a5c7` change to trial-on-monthly+annual is already captured in `MONETIZATION_30_DAY_TRIAL_PLAN` → `PLAY_STORE_FOUNDATION` step 4). In Play Console, configure eligibility as "new-customer, one trial per subscription" so the Play Billing entitlement (and RevenueCat) naturally treat the subscription as trial-eligible once.
- Play now renders trial/price/renewal intervals from the product definition; no bespoke disclaimer in the APK is required, but the store description must not contradict them. Avoid promising "free forever" or hiding auto-renewal.

### Data Safety

See §11. Must add `Financial info → Purchase history` + RevenueCat as processor before the first **public** release. Incomplete Data Safety blocks uploads/reviews.

### Account / data-deletion requirements

Vesper runs no developer-hosted account; Data Safety's "data deletion" answer can be "Yes — uninstall the app to delete on-device data; email `play.vesper@gmail.com` to request deletion of server-side purchase records via RevenueCat." That satisfies Console without inventing an in-app delete button. Ensure the privacy policy (§11) matches the Console checkbox.

---

## 14) Keep both `LAUNCHER` and `LEANBACK_LAUNCHER`?

**Keep both. Fix the docs.**

- `app/src/main/AndroidManifest.xml:65-79` carries two `<intent-filter>` blocks: one `LEANBACK_LAUNCHER` (TV) and one `LAUNCHER` (phone/tablet). This was true at `a50a5c7` and unchanged at `00b362e`.
- `RELEASE_PLAN.md:D3` and `Batch 1` still claim "TV-only — phone `LAUNCHER` removed" — **stale**. The hand-off verification on `v1.0.3` explicitly exercised **both** filters (Razr on `LAUNCHER`, Mi TV on `LEANBACK_LAUNCHER`) and `store/CONSOLE.md:15` ships both icon/banner assets.
- Keeping both is appropriate for Vesper's posture: leanback-first (three-pane Home, EPG, hardware budget), but not hostile to a phone sideload/demo. It does not jeopardise TV review; Play accepts dual launchers if the TV banner is present. Phone/tablet reach may even help closed-test recruitment.

**Resolution:** update `RELEASE_PLAN.md` D3/Batch 1 to "TV-first, **phone-launchable** (both categories retained; TV banner required)" and leave the manifest alone. If you truly want TV-only, remove the `LAUNCHER` filter — but that's a product decision, not a Play health decision.

---

## 15) Separate installation (no migration)

**Already correctly documented; restating so testers aren't surprised.**

- Android treats each `applicationId` as a separate sandbox: `/data/data/studio.vesper.player` vs `/data/data/com.nova.iptv`. They can be installed side-by-side; neither overwrites nor auto-migrates the other's Room DB, DataStore, vault, or recordings/SAF grants.
- After this change, old devices hold `com.nova.iptv` (and `.debug`) installs with local playlists/settings that **stay put**. `studio.vesper.player` starts empty (first-run picker). This is the intended payoff for renaming **before** any Play upload.
- `PLAY_STORE_FOUNDATION_…:24-26` gives the right procedure: leave both installed until test data is exported/disposable, then uninstall the old package. Document this in tester instructions — diagnosing "where are my channels?" from a `com.nova.*` tester pollutes the 14-day signal.

---

## Consolidated findings

### Blockers before the first **internal** AAB upload

*None.* `studio.vesper.player` is coherent and shippable. No incorrect runtime `com.nova.iptv` remains reachable. If you want zero-risk, fix the one doc nit (§4's `store/CONSOLE.md` foreground type) before writing Console answers — but it doesn't block bundling.

### Required before **closed testing** (12 testers · 14 days)

1. **Re-run builds on Windows** (`testDebugUnitTest`, `lintDebug`, `assembleRelease`, `bundleRelease`, `assembleBenchmark`) — unobserved here; do not count days until a green `bundleRelease` is in Closed.
2. **Wire Play ↔ RevenueCat against `studio.vesper.player`** (§9). Any dashboard still pointing at `com.nova.iptv` will silently fail entitlement checks.
3. **Deploy `vesper-website` to match `studio.vesper.player`** (§12). Closed track still surfaces Privacy/Terms URLs.
4. **Amend privacy + `DATA_SAFETY.md` for billing/RevCat** (§11) and fill Play Console → Data safety (`Purchase history`, purposes `App functionality`+`Analytics`, encrypted Yes, deletable Yes). A Data Safety mismatch blocks release to Closed as easily as to Production.

### Required before **production**

- All of the above, plus the Console App content questionnaires at 100% (Data safety + deletion, Ads = No, Content rating, Target audience, Government apps = No, Foreground services = Data Sync, Alarm & reminder justification, Encryption export = No, Privacy policy links live), subscription base plans/offers with 30-day new-customer trial on both, license-tester purchase/restore/cancellation/expiry/offline verified, and the production-access application after 14 engaged tester-days.

### Optional improvements (do opportunistically, not gating)

- DRY: `baselineprofile` namespace `studio.vesper.player.baselineprofile` (cosmetic).
- Standardise support email (`play.vesper@gmail.com` vs legacy `vesper_player@proton.me`) everywhere.
- Migrate private action strings to `studio.vesper.player.action.*` for tidiness.
- Deduplicate `docs/privacy.html` vs `store/privacy.html` (single canonical).
- Collapse `RELEASE_PLAN.md` D3/Batch 1 "TV-only" wording to match the dual-launcher reality (§14).

---

## What was actually verified here

- `git diff a50a5c7..00b362e` line-by-line (22 files); `app/build.gradle.kts` + `app/src/benchmark/*` + `baselineprofile/*` + `AndroidManifest.xml` + `scripts/verify-release.ps1` + all `*.html`/`*.md`.
- No merged `AndroidManifest` or `bundleRelease` exists in this repo checkout to inspect; no `assemble*` metrics were generated here.
- Live site sampled via `vesper-website` git checkout `8200166` (Pages domain TLS failed); `api.github.com` not probed.
- No secrets extracted — keystore path/passwords remain in ignored `keystore.properties` / env. No signing key material logged.

## Appendix — evidence pointers

- Reviewed commit: `00b362e chore: establish permanent Vesper Play identity` on `origin/play-store-foundation` (diff base `a50a5c7`).
- Identity: `app/build.gradle.kts:123` / `162` / `178`; launcher `com.nova.iptv.MainActivity` via manifest `.MainActivity`.
- Benchmark contract: `BenchmarkCatalogReceiver.kt:112` / `BaselineProfileGenerator.kt:33` / `ChannelScrollBenchmark.kt:47-48`.
- Authorities / WorkManager: `AndroidManifest.xml:107-116`; `NovaApplication.kt:55-62`.
- Package refs: `git grep com.nova.iptv` — all correctly namespaced; `git grep studio.vesper.player` — three build contracts + two benchmark actions only.

---

*This review does not replace Play Console's own package-availability check. Treat it as a pre-flight; final confirmation is Play accepting the first `studio.vesper.player` AAB on the Internal track.*
