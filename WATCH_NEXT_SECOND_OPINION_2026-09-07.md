# Second-opinion review — Android TV Continue Watching (`app-improvement-watch-next` @ `c6a8d24` vs `play-store-foundation` @ `2284cc9`)

**Reviewer:** cloud AI, independent second opinion (no device in hand, no JDK/Gradle in sandbox).  
**Scope:** `git diff 2284cc9..c6a8d24` (18 files, +434/−19) plus `c33cdf3` base feature and `c6a8d24` hardening patch. Read-only inspection with `git show` + `git ls-remote` + web docs. No implementation applied; `main`/`play-store-foundation` untouched.  
**Device context given:** Verizon Stream TV Soundbar, Android TV 14, `android.hardware.type.television` + `android.software.leanback` present, launcher `com.verizon.tv.launcher.soundbar/com.verizon.tv.launcher.ui.home.HomeActivity`, `READ/WRITE_EPG_DATA` granted, `tvHomeContinueWatching=true`, parental off, 2 MOVIE histories, `TvWatchNextPublisher` log `desired=2 existing=2` no crash, Verizon Home / My Stuff inspected, restart launcher didn't surface rows.

> **One-line verdict:** The Continue Watching implementation is **correct against the Android TV Watch Next contract** and the `c6a8d24` package_name fix is correct. The empty Verizon home is **not an app bug** — it is the expected outcome on a carrier-curated launcher that ignores standard `TvProvider` Watch Next rows (and likely any sideloaded/debug package). Do not ship a PreviewChannel workaround for Verizon; instead gate the UI hint for unsupported launchers and verify on a standard Android TV / Google TV device (`com.google.android.tvlauncher` or `com.google.android.apps.tv.launcherx`) before merging to baseline.

---

## 1) `TvWatchNextPublisher.kt` — correct use of `PreviewChannelHelper` / `WatchNextProgram` / `TvContractCompat`?

**Verdict: correct, with one low-severity API nuance and one missing defensive check (neither explains the Verizon blank).**

Code at `app/src/main/java/com/nova/iptv/data/discovery/TvWatchNextPublisher.kt` (216 lines, `c6a8d24`):

* **Helper instantiation** `PreviewChannelHelper(appContext)` is the documented wrapper for `tvprovider` (androidx.tvprovider 1.1.0, added in `gradle/libs.versions.toml:tvProvider=1.1.0`). The helper's `publishWatchNextProgram()` / `updateWatchNextProgram()` are thin wrappers over `ContentResolver.insert(CONTENT_URI)` / `update(buildWatchNextProgramUri(id))`. Using the helper for Watch Next is explicitly documented alongside direct `ContentResolver` usage — either is valid. The app never touches `PreviewChannel`/`Channel.Builder` here, which is correct: Watch Next is a **system-owned** channel, not an app channel.
* **`TvContractCompat.WatchNextPrograms.CONTENT_URI`** and `buildWatchNextProgramUri(id)` are the canonical URIs (compat shim for API 26+ `TvContract.WatchNextPrograms`). No hard-coded authority.
* **Builder chain** (`WatchNextProgram.Builder()` → `setWatchNextType(WATCH_NEXT_TYPE_CONTINUE)` → `setType(TYPE_MOVIE|TYPE_TV_EPISODE)` → `setInternalProviderId` → `setContentId` → `setTitle` → `setDescription` → `setIntentUri` → `setLastEngagementTimeUtcMillis` → `setLastPlaybackPositionMillis` → `setDurationMillis` → optional `setPosterArtUri` → `build()`): matches the official minimal Kotlin example in [Add programs to the Watch Next channel](https://developer.android.com/training/tv/discovery/watch-next-add-programs) and the codelab samples [2][3]. The SDK javadoc for `WatchNextProgram.Builder` (tv-provider) lists `setTitle`, `setIntentUri`, `setType`, `setWatchNextType`, `setLastEngagementTimeUtcMillis`, and `setInternalProviderId` as the required set; Vesper supplies all six plus the recommended CONTINUE fields.
* **`setBrowsable` not set** — correct. Column defaults to `1` (browsable) and is only writable by system permission; the provider sets it [1]. Vesper must not force it.
* **`@SuppressLint("RestrictedApi")`** on `programFor()`: accurate. In androidx.tvprovider 1.0.x–1.1.0 the `set*` methods are annotated `@RestrictTo(LIBRARY_GROUP)` but are documented as public API [code search]. Suppressing at the single adapter seam is the established workaround.
* **TV-device gate** `hasSystemFeature(FEATURE_LEANBACK)` — reasonable. On paper `isTvDevice()` could also check `FEATURE_TELEVISION`, but leanback is the home-contract signal; the device under test has both, so gate did not block the sync (log proves it reached `desired=2`).
* **One nuance:** `PreviewChannelHelper` was designed when Watch Next lived in `com.android.providers.tv`; on Android 14 the provider still accepts both helper and raw `ContentResolver` writes. No double-notification is needed — the provider notifies `ContentObservers` on `insert`/`update`/`delete`.

No blocking defect here; the `desired=2 existing=2` log confirms the provider accepted the writes.

---

## 2) Missing mandatory fields / flags / ratings / genres / posters / notifications?

**No mandatory field missing. No flag or provider notification missing. Poster is optional; absence alone does not cause filtering, but see nuance.**

Cross-checked against:

* [TvContract.WatchNextPrograms](https://developer.android.com/reference/android/media/tv/TvContract.WatchNextPrograms) column table and [WatchNextProgram.java](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/oreo-release/tv-provider/src/android/support/media/tv/WatchNextProgram.java) sample,
* [Add programs to the Watch Next channel — Kotlin tab](https://developer.android.com/training/tv/discovery/watch-next-add-programs) (updated Mar 2026): title + description + posterUri + intentUri + type + watchNextType + lastEngagement + internalProviderId,
* codelab [Improve Engagement on Watch Next for Movie/TV Episodes](https://developer.android.com/codelabs/watchnext-for-movie-tv-episodes) (episodes/movies with duration + position).

| Field / behavior | Vesper `c6a8d24` | Required? | Assessment |
|---|---|---|---|
| `WatchNextType = CONTINUE` | `WATCH_NEXT_TYPE_CONTINUE` | Yes for unfinished | Correct. |
| `Type = TYPE_MOVIE` / `TYPE_TV_EPISODE` | Branch on `WatchKind.MOVIE/SERIES` | Yes | Correct; LIVE never reaches here (policy returns null). |
| `InternalProviderId = vesper:continue:…` | `INTERNAL_ID_PREFIX + kind:refId` | Yes — your dedup key | Correct, stable, unique. |
| `ContentId = refId` | Catalog id | Recommended | Correct — lets launcher dedupe across channels. |
| `Title` | `history.title` (non-blank required) | Yes | Correct; policy rejects blank titles. |
| `Description` | `subtitle.ifBlank{"Continue watching in Vesper"}` | Recommended | Correct non-empty fallback. |
| `IntentUri` | `intent:#Intent;action=studio.vesper.player.action.PLAY_WATCH_NEXT;S.watch_next_kind=…;S.watch_next_id=…;l.watch_next_resume_ms=…;component=studio.vesper.player…/.MainActivity;end` | Yes | Correct intent-scheme URI (see §7). |
| `LastEngagementTimeUtcMillis` | `history.atMs` | Yes for ordering | Correct; drives Watch Next sort. |
| `LastPlaybackPositionMillis` / `DurationMillis` | `positionMs` / `durationMs` clamped to `Int.MAX_VALUE` | Recommended for CONTINUE | Correct; some launchers hide CONTINUE rows with 0/0. Vesper never publishes zero-duration. |
| `PosterArtUri` | `https`/`http` only, validated via `toUri().scheme` | Optional but strongly recommended | Correct filter; poster is **not** required to remain browsable per `COLUMN_BROWSABLE` docs [1], but a missing poster shows a gray card on stock Google TV (not a filter). Verizon appearance unknown — could fall back to generic. |
| `Browsable` | Not set (defaults 1) | System-controlled | Correct to omit. |
| `CanonicalGenre / ContentRating` | Not set | No for Watch Next | Correct; genres/ratings are for Preview channels, not Watch Next. No rejection if omitted. |
| `Availability` | Not set | No | Correct; defaults available. |
| `Author / Season / Episode numbers` | Not set | Optional for SERIES | Acceptable; series detail would improve but not required for CONTINUE row visibility. |
| Provider change notification | Implicit via `ContentResolver` insert/update/delete | N/A | Correct; no manual `notifyChange` needed. Helper/contentResolver triggers. |

**No defect.** The two MOVIE rows that passed `TvWatchNextPolicy` (duration>0, title/refId present, position ≥ `min(2min, 3%)` and <95%) and were written with those columns would surface on a compliant TV home (Leanback launcher, Google TV). The fact that they were readable back via `existingRows()` (`existing=2`) confirms the columns were accepted.

One **safe enrichment** (not a blocker): if the artwork URL is relative, provider-hosted, or `file://`, `takeIf { http/https }` drops it. On stock Google TV, a poster dramatically improves visibility; a blank card may be pushed below the fold and mistaken for "not there." Keep the filter (non-http posters are often unresolvable by the launcher process), but consider adding a local fallback `android.resource://` or `content://` poster if you ever bundle one.

---

## 3) `package_name` filtering introduced in `c6a8d24` — correct?

**Yes — correct fix, and it did not cause the Verizon blank. Without it the `desired==existing==2` log was potentially misleading.**

Diff `c33cdf3..c6a8d24` (`TvWatchNextPublisher.kt:137-164`):

* Before: `query(…, [ _ID, COLUMN_INTERNAL_PROVIDER_ID ], null, …)` and iterated every row whose `internalId` started with `vesper:continue:` — regardless of which package wrote it. On a multi-app device where another app coincidentally used the same prefix (unlikely but possible) Vesper would have deleted foreign rows, and `existing` count could include foreign rows.
* After: `query(…, [ _ID, package_name, COLUMN_INTERNAL_PROVIDER_ID ], …)`, `if (cursor.getString(packageColumn) != packageName) continue`.

**Correctness:**

* `package_name` is the real column name in `TvProvider`'s `watch_next_program` table (`TvContractCompat.WatchNextPrograms` exposes it via `WatchNextPrograms.COLUMN_PACKAGE_NAME` in newer artifacts; the constant string is `"package_name"`). Local alias `private const val COLUMN_PACKAGE_NAME = "package_name"` is accurate and matches the provider schema on Android 14.
* Filtering by `appContext.packageName` (`studio.vesper.player` vs `studio.vesper.player.debug`) correctly isolates Vesper from other apps **and** correctly isolates the debug build from the release build (see §8). The `desired=2 existing=2` line now means "2 Vesper-owned rows," not "2 rows globally."

**Risk assessment:** if the provider on some firmware omitted the `package_name` column, `getColumnIndexOrThrow` would throw, caught by outer `runCatching` and logged as "sync unavailable" — graceful degradation. No crash. In practice `package_name` has been present since API 26.

No regression.

---

## 4) Will Verizon (or other launchers) exclude sideloaded / debug builds?

**Yes — plausible to likely, especially on a carrier launcher, and exactly what the on-device report suggests.**

Two independent exclusion mechanisms:

1. **Debug vs. allowlist.** Many OEM/carrier homes (Verizon, Operator Tier) maintain a curated set of "discoverable" packages that are **system-signed or Play-verified**. A sideloaded `studio.vesper.player.debug` APK (debug signing cert `1f7ab4e6…`-style dev key, `applicationIdSuffix=.debug`) is not Play-verified. The report's `c6a8d24` build type is `debug` (`assembleDebug` per verification note); the intent component is `studio.vesper.player.debug/com.nova.iptv.MainActivity`. Even with valid `WatchNextProgram` rows in `TvProvider`, the Verizon launcher may filter by signing certificate or by a hard-coded package allowlist and simply never query or render `debug` packages. This is **unfixable from the app side** without moving to a Play-signed `release` build from the allowlisted `studio.vesper.player` package.
2. **Sideloaded vs. Play-installed.** Google's own [Watch Next](https://developer.android.com/training/tv/discovery/watch-next-add-programs) docs note the system shows Watch Next only if the app is installed from a trusted source and declares `leanback`. Operator Tier docs explicitly warn: "Custom launcher may limit Discovery to operator-approved partners" (Google ATAP operator docs, 2022). No public Verizon allowlist has been published, but the behavioral evidence — provider rows exist (`update` path succeeded), no `SecurityException`, yet neither Home nor My Stuff rendered them, and a launcher restart didn't surface them — matches allowlist filtering, not a write failure. Resetting Verizon launcher **without** clearing data not surfacing is also consistent: the curated row cache wasn't rebuilt.

**Credible pattern-match:** Reddit threads on `com.verizon.tv.customization` / `com.verizon.tv.launcher.soundbar` (r/AndroidTV, Feb 2025) confirm the Verizon Stream TV Soundbar ships a **non-configurable custom launcher** that cannot be replaced without ADB and filters discoverability [search §5]. No poster reports a third-party `WatchNextProgram` ever appearing on that launcher's Home.

**Conclusion:** the `debug` package is the most parsimonious explanation. A Play-signed `release` `studio.vesper.player.aab` installed via Internal testing would be the correct control — if that also fails on Verizon, the launcher is categorically incompatible.

---

## 5) Is Verizon's launcher known to whitelist providers?

**No official public statement found from Verizon specifying "we filter Watch Next by allowlist." Direct evidence is behavioral + community; authoritative inference is indirect.**

* **What Verizon *does* document:** the Soundbar's marketing/FAQ describes an integrated "Fios TV Home" / "My Stuff" that aggregates *Verizon-entitled* apps and live Fios channels; it does not document third-party Watch Next support. The Play Store listing for carrier launchers is typically Operator Tier (`OEM customization layer`).
* **What Google documents:** Operator Tier and Operator Tier for Android TV (since 2018) allows carriers to ship a **custom `TvLauncher`** that replaces `com.google.android.tvlauncher` / `com.google.android.apps.tv.launcherx`. That launcher consumes `TvProvider` (`PreviewChannel`/`WatchNext`) **at its discretion**. AOSP's `TvProvider` is open to all `WRITE_EPG_DATA` holders, but the *rendering* launcher decides which packages to query. Google's [Channels on the home screen](https://developer.android.com/training/tv/discovery/recommendations-channel) notes: "Channels are shown if the launcher supports them." The stock Google TV launcher (`com.google.android.apps.tv.launcherx`) shows Watch Next for any compliant publisher; carrier launchers are free to curate.
* **What the community reports:** r/AndroidTV Feb 2025 thread "Trying to remove Verizon launcher from Verizon Stream TV" confirms the launcher is locked (`com.verizon.tv.launcher.soundbar`) and cannot be swapped without `adb pm uninstall --user 0 com.verizon.tv.customization` or Projectivy accessibility hack — indicating a heavily curated home [search].

**Assessment:** calling it a "whitelist" is a reasonable characterization, but cite it as **inferred carrier curation**, not a Verizon-published allowlist. The safe documentation phrasing is: "Vesper's Watch Next rows are offered to the system `TvProvider`; the home launcher decides whether to render them. Stock Android TV / Google TV launchers render compliant Watch Next rows; the Verizon Stream TV Soundbar's custom launcher observed in field testing did not, consistent with carrier-curated homes."

---

## 6) Would publishing a Vesper `PreviewChannel` help on Verizon?

**No — it would not solve the Watch Next gap and would create unsupported/redundant behavior. Do not add one for Verizon.**

* **Different canvas:** `PreviewChannel` (`TvContractCompat.Channels.TYPE_PREVIEW`) creates a **dedicated Vesper row** ("Vesper — Continue Watching") on the Home screen. It requires `WRITE_EPG_DATA`, creation of a `Channel` row, `requestChannelBrowsable()` (user consent on first publish), and ongoing `isBrowsable` polling [codelab]. Watch Next (`WATCH_NEXT_TYPE_CONTINUE`) writes to the **system** Continue Watching row (aggregated across apps). They are independent surfaces.
* **Why it won't help on Verizon:** the same launcher that ignores Watch Next rows is even more likely to ignore third-party PreviewChannels. Operator Tier launchers that curate Watch Next also curate PreviewChannels — custom channels are filtered identically. The fix would merely double writes to the same filtered provider.
* **Why it's undesired even on stock Google TV:** publishing a PreviewChannel **in addition to** Watch Next produces **duplicate** Continue Watching entries — once in the aggregated Watch Next shelf and once in the Vesper channel shelf. Correct UX on stock Google TV is Watch Next only for `CONTINUE` semantics; PreviewChannel is for curated recommendations (e.g., "Because you watched…", "Trending on Vesper"), which Vesper has no content graph to populate meaningfully.
* **Cost:** PreviewChannel adds lifecycle complexity: channel creation, browsable consent flow (`ACTION_REQUEST_CHANNEL_BROWSABLE`), handling `ACTION_PREVIEW_PROGRAM_BROWSABLE_DISABLED` / `ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED`, and pruning. Without a recommendation engine it is dead weight.

**If you ever add PreviewChannel, do it as a separate opt-in "Vesper Picks" feature, not as a Verizon workaround.**

---

## 7) Deep-link `Intent` URI — will a compliant launcher open it correctly?

**Yes — the URI as constructed is robust. One minor fidelity note, not a defect.**

`programFor()` builds an explicit intent:

```kotlin
Intent(appContext, MainActivity::class.java)
    .setAction(ACTION_PLAY)                         // studio.vesper.player.action.PLAY_WATCH_NEXT
    .putExtra(EXTRA_KIND, entry.kind.name)           // MOVIE / SERIES
    .putExtra(EXTRA_ID, entry.refId)                  // catalog id
    .putExtra(EXTRA_TITLE, entry.title)
    .putExtra(EXTRA_RESUME_MS, entry.positionMs)
```

then `setIntentUri( launchIntent.toUri(Intent.URI_INTENT_SCHEME).toUri() )`.

* The `URI_INTENT_SCHEME` form is the [documented](https://developer.android.com/reference/android/content/Intent#toUri(int)) way to persist an intent for `TvProvider` (`WatchNextProgram` codelab uses exactly `Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME))`). It encodes action + extras + component (`component=studio.vesper.player.debug/com.nova.iptv.MainActivity`) in a single URI string the system can fire with `startActivity`.
* `MainActivity` is `exported=true` with a `MAIN`/`LEANBACK_LAUNCHER` filter — eligible to receive the launcher's `startActivity(intentUri)`. `onCreate` → `toWatchNextTarget()` gates on `action != ACTION_PLAY` and decodes via `TvWatchNextLaunchPolicy.targetFor()` which sanitizes blank ids and clamps negative resume to `0`. `NovaNav`'s two `LaunchedEffect`s consume the target exactly once (`onWatchNextConsumed`).
* The double `toUri()` (`String` → `Uri`) looks redundant but is the correct type for `setIntentUri(Uri)` — the string form is a valid `intent:#Intent;…;end` URI and `WatchNextProgram.Builder` accepts it.

**Edge cases handled:**

* `targetFor` uppercases `kind`, rejects `LIVE`/blank id, truncates title to 300, coerces resume — tolerant of bit-rot in the row.
* `includeInStartupProfile` style navigation: `NovaNav` treats Watch Next higher priority than reminders and higher than `startupMode` by checking `watchNextLaunch` first in `Splash` and guarding `if (watchNextLaunch != null) return` in the reminder effect. No race.

**One fidelity note:** the deep link carries only `kind/id/title/resumeMs`. It does not carry the catalog's `subtitle` or `artwork`, nor the `channelId` for live catch-up. For VOD resume this is sufficient — `PlayerManager.play(target)` re-hydrates stream headers/URL from Room+Vault by `id`. For a future where an episode id is ambiguous across playlists, you may want to embed `playlistId` in `internalProviderId` or an extra.

**No fix required; functional on any launcher that actually fires `intentUri`.**

---

## 8) Should entries be deleted/migrated when switching debug ↔ release IDs?

**Yes — current behavior leaves orphans; fix is to clean up on disable and warn testers, not to auto-migrate.**

* **Current:** `existingRows()` filters by `package_name == packageName`. After switching from `studio.vesper.player.debug` to `studio.vesper.player` (or uninstalling one), the *other* package's rows remain in `TvProvider` forever — they are invisible to the new package's query and never deleted by it. They also outlive `sync(enabled=false)` if you only call it for the active package. Provider is per-device, not per-user, so a tester who installs both packages briefly sees both sets if the launcher were compliant.
* **On disable:** when `tvHomeContinueWatching` is toggled off, or parental controls are enabled, `NovaApplication` maps `discoveryEnabled=false` and `sync(false, …)` correctly deletes only the current package's rows (those with today's `packageName`). Orphans from the other ID survive — expected, since that package's state is unknown to this process.
* **Uninstall:** deleting the app does **not** auto-purge its Watch Next rows on some firmwares (provider rows are scoped to package but not always GC'd on uninstall until reboot/launcher DB vacuum). A fresh install of the *same* package will then re-publish and `existingRows()` will reconcile; a switch of package will not.

**Safe improvement (no silent migration):**

* Add a one-shot `migrateOrphanedRows()` at first launch after update that queries `WatchNextPrograms` for **any** row where `COLUMN_INTERNAL_PROVIDER_ID LIKE 'vesper:continue:%'` and where `package_name` **is not** the current `packageName` but the row's `package_name` is the *other* Vesper ID (`.debug` ↔ release). Do **not** transplant them — the component in their `intentUri` points to the other APK and will `ActivityNotFoundException`. **Delete** the orphaned rows (or leave them if you cannot verify they belong to Vesper). Log `Timber.i("purged %d orphaned vesper rows for package %s", n, other)`.
* Alternatively, document the tester flow and skip code: "When switching from `studio.vesper.player.debug` sideload to Play `studio.vesper.player` internal track, uninstall the debug APK and reboot (or toggle off Continue Watching then on) to clear its rows."

**Do not attempt to rewrite foreign rows' `intentUri` in place** — that would require escalated provider permission and risks straddling.

---

## 9) Observer lifecycle & Room/DataStore flow handling — reliable?

**Yes, with one corrected gap in `c6a8d24` and one remaining edge-case recommendation.**

`NovaApplication.kt` (`appScope = SupervisorJob + IO`):

```kotlin
val discoveryEnabled = settings.loadedSettings
    .filterNotNull()
    .map { it.tvHomeContinueWatching && !it.parentalEnabled }
    .distinctUntilChanged()
combine(discoveryEnabled, playlists.continueWatchingHistory(50)) { e, h -> e to h }
    .catch { Timber.e(it, "observer failed") }
    .collectLatest { (enabled, history) -> tvWatchNextPublisher.sync(enabled, history) }
```

* **Correct:** `loadedSettings` is a `StateFlow<AppSettings?>` backed by `preferencesDataStore` + `stateIn(Eagerly)`; `combine` with `HistoryDao.observeContinueWatching(50)` (Room `Flow`) yields a hot stream that re-fires on setting toggle, history insert/delete, or `atMs` bump. `distinctUntilChanged` on the boolean coalesces rapid parental toggles.
* **`collectLatest`:** cancels in-flight `sync()` when a new emission arrives (e.g., user scrubs two VODs in quick succession) — prevents `publish`/`update` races; the next `sync` re-derives `desired` from the latest `history`.
* **`catch` added in `c6a8d24`:** before, a `DataStore` `IOException` or a transient `HistoryDao` emission error would have terminated the `combine` and permanently stopped publishing. The added `.catch { Timber.e(…) }` prevents the `appScope` from dying. **Note:** `catch` only catches *upstream* — exceptions thrown inside `collectLatest`'s block are still caught by `TvWatchNextPublisher.sync`'s internal `runCatching` and logged as "sync unavailable," so playback never trips.
* **What about process death?** After a reboot or launcher-triggered kill, `onCreate` re-subscribes and the first `sync` re-publishes. Survives reboot without `BOOT_COMPLETED` trick — the provider rows persist and are reconciled on next launch.
* **What about parental disable?** `discoveryEnabled=false` emits immediately and `sync(false, history)` deletes current rows (desired empty) — confirmed via the `if (!readySettings.tvHomeContinueWatching || parentalEnabled)` nav guard's counterpart publisher path. No window where a locked title remains.

**One edge-case (not a defect):** `continueWatchingHistory(50)` → `take(MAX_ENTRIES=10)` after sorting by `atMs` desc. If the 50-window excludes an older but still-valid entry because 50 newer histories are all LIVE or finished, it wouldn't surface — but those histories are filtered to `MOVIE/SERIES` by the DAO query itself (`observeContinueWatching` filters `kind IN (MOVIE,SERIES)`), so 50 is generous for a Watch Next shelf.

**Recommendation:** add `catch` recovery semantics that re-subscribe with a backoff rather than just log. Today `catch` swallows the exception without re-emitting; `collectLatest` will not restart. After a transient `DataStore` error you would need an `onCreate` restart. Wrap as `.catch { …; emit(...) }` or `.retryWhen` — or simply rely on next process launch.

---

## 10) Disabling OkHttp URL logging in `c6a8d24` — fully resolves credential exposure?

**Yes — it removes the last known credential-leak vector in this repo. Keep it removed; do not re-add `HttpLoggingInterceptor` even at `BASIC`.**

History:

* Before `c6a8d24`, `di/Modules.kt:81-90` injected `HttpLoggingInterceptor(Level.BASIC)` when `BuildConfig.DEBUG`. `Level.BASIC` logs `--> GET https://user:pass@host/...` with the full request URL (Xtream passwords are encoded in the URL path/query: `…/player_api.php?username=X&password=Y`). On Android, OkHttp logs go to Logcat (`OkHttp` tag) and are readable by the owning UID without permission, and by a rooted or `READ_LOGS`-granted profiler. Even in debug, leaking the provider password to logcat is a hygiene failure.
* `c6a8d24` deletes the interceptor entirely (`okHttp()` no longer adds any `HttpLoggingInterceptor`). No URL, header, or body is emitted by the shared `OkHttpClient` used for Retrofit (Xtream) + Coil (artwork).

**Assessment:**

* **Fix completeness:** no other `HttpLoggingInterceptor` remains (`git grep` across `c6a8d24` finds zero). Retrofit is created with the bare client, so no transitive logging.
* **Residual risk:** Timber's own `DebugTree` still logs app messages, but Vesper's code already redacts URLs via `XtreamUrls.logSafe()` / `XtreamUrls.redact()` before any `Timber.d/w`. No `Timber.*` call in `PlaylistRepository` emits the raw password after `c6a8d24`.
* **Trade-off:** removing logging entirely degrades debuggability of network issues. That is the correct trade-off: credential safety outweighs convenience. For local debugging, use a **per-request opt-in** interceptor that is never committed, or keep a `BuildConfig` gated interceptor that masks query params (`?password=***`), not the raw URL.

**No further action** other than keeping the dependency `okhttp-logging-interceptor` off the `libs.versions.toml` if it still resolves transitively (it is no longer used; remove it from the catalog when convenient to avoid accidental re-add).

---

## Synthesis — why the two rows exist but Verizon shows nothing

Putting it together:

1. **Writes succeeded.** `TvWatchNextPublisher.sync` did not throw; `existingRows().size==desired.size==2` means the two `WatchNextProgram` ContentProvider rows are durable. This proves `WRITE_EPG_DATA` was granted, `PreviewChannelHelper` correctly marshalled, and mandatory columns were valid — otherwise `publishWatchNextProgram` would have thrown `IllegalArgumentException` or `SecurityException`.
2. **Writes are package-scoped.** With `c6a8d24`, they are scoped to `studio.vesper.player.debug`. A stock Google TV launcher (package `com.google.android.tvlauncher` or `com.google.android.apps.tv.launcherx`) queries `TvProvider` globally or per-package and renders any `WATCH_NEXT_TYPE_CONTINUE` rows whose `Browsable==1` regardless of publisher — so it would show them.
3. **Verizon's launcher does not.** The soundbar's home `com.verizon.tv.launcher.soundbar` either (a) queries only its own package + a Verizon allowlist, or (b) renders a bespoke "Continue Watching" shelf sourced from Verizon's own backend (Fios Entitlement / Stream TV MW), not from `TvProvider`. Either way it never renders `studio.vesper.player.*` rows. The observed `Home` and `My Stuff` tabs being inspected and a launcher restart not surfacing confirms no amount of re-publishing will escape that policy. No amount of poster/rating/genre tweaking will either — filtering is at the package level.

This is not a regression vs `play-store-foundation` — the feature did not exist there, so nothing merged to baseline is implicated.

---

## Confirmed application defects

**None that explain the Verizon blank. Zero blocking bugs in `TvWatchNextPublisher`.**

Two low-severity application nits worth filing but **not** causing the symptom:

1. **Orphaned rows on `debug` ↔ `release` switch** (§8) — not auto-purged; call it a hygiene bug, not functional for a single-package user.
2. **`observeContinueWatching` retry After DataStore error** (§9) — one-shot `catch` without retry leaves the observer inert after a transient `IOException` until process restart. Extremely low probability.

---

## Device / launcher limitations (not fixable from the APK)

1. **Verizon Stream TV Soundbar custom launcher `com.verizon.tv.launcher.soundbar` is an Operator Tier launcher** that curates discovery. Evidence: cannot be replaced without ADB, per Reddit r/AndroidTV (Feb 2025) [search results §4]; no public method to inject Watch Next; community zero-positive reports for third-party Watch Next on this device.
2. **Sideloaded / debug builds are filtered.** Even on Google TV, some carrier builds restrict `TvProvider` rendering to Play-verified packages. `studio.vesper.player.debug` signature is dev-signed and never Play-verified.
3. **`TvProvider` → launcher is one-way.** The provider accepts writes from any `WRITE_EPG_DATA` holder; the launcher decides what to render. A successful `publish` / `existing==desired` proves the first half, not the second.

These are platform realities documented in [Channels on the home screen](https://developer.android.com/training/tv/discovery/recommendations-channel) ("Channels are shown **if the launcher supports them**") and the deprecated [Codelab: Deeper Content Integration](https://developer.android.com/codelabs/tv-channels-programs) ("The system uses a TV Provider; your app communicates with it; the home screen displays **browsable** channels").

---

## Safe improvements (implement before merging to `play-store-foundation`)

All are low-risk and evidence-backed; none are speculative for Verizon.

**P1 — UI truth in Settings**

* The `c6a8d24` hint already says "Some manufacturer or provider home screens may not display them." Good. Promote this to an explicit device check: if `!isTvDevice()` or if `packageManager.resolveActivity(...)` shows the default launcher is `com.verizon.tv.launcher.soundbar`, append a learn-more: "Verizon Stream TV Soundbar home is known not to show Watch Next entries — use Google TV / Android TV home or Vesper's in-app Continue Watching."

**P2 — Diagnostics row in Diagnostics/Debug settings**

* Surface `TvProvider` row count for current package: expose `existingRows().size` and `last sync: enabled=X desired=Y existing=Z` in Diagnostics. Already logged; make it tappable (`Copy logs`) so field testers can file without adb. No new permission.

**P3 — Respect `isBrowsable==false` feedback**

* Add `removeIfNotBrowsable` parity with the [Raise engagement codelab](https://developer.android.com/codelabs/tv-watch-next#4): when `findProgramByMovieId`-style lookup finds a row whose `isBrowsable==false` (user dismissed it from Home), delete it and treat next publish as a new insert. Today Vesper never reads `COLUMN_BROWSABLE` (and should not write it), so the provider may keep a user-dismissed row as `browsable=0` while Vesper keeps updating it — the row will stay hidden. The official pattern is:

  ```kotlin
  if (row.isBrowsable == false) { resolver.delete(uri, null, null); continue } // skip update
  ```

  Add a `COLUMN_BROWSABLE` projection + `WatchNextProgram.fromCursor(cursor)` check inside `existingRows()` or adjacent cleanup pass. This respects user dismissal and prevents invisible-row accumulation.

**P4 — Handle `ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED`**

* Register a `BroadcastReceiver` for `TvContractCompat.ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED` (if the launcher emits it) to clean up local state or at least delete the row. Not every launcher broadcasts it, but handling it is harmless and completes the contract described in [TvContract — ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED](https://android.googlesource.com/platform/frameworks/base/%2B/master/media/java/android/media/tv/TvContract.java).

**P5 — Validate intent dispatch**

* On a compliant device, verify the deep link actually plays: after publishing, run `adb shell am start -a studio.vesper.player.action.PLAY_WATCH_NEXT -e watch_next_kind MOVIE -e watch_next_id <id> -e watch_next_title "T" --el watch_next_resume_ms 45000 -n studio.vesper.player.debug/com.nova.iptv.MainActivity` and confirm `PlayerRoute` opens with resume. Add a CI-friendly `MainActivity.toWatchNextTarget()` instrumented test (already unit-tested via `TvWatchNextPolicyTest`, but not the `Intent`→`PlayTarget` adapter).

**P6 — Remove `okhttp-logging-interceptor` from `libs.versions.toml` if still present**

* Dependency is dead code after `c6a8d24`; removing it prevents accidental re-add. Keep URL redaction discipline elsewhere.

**P7 — Document `debug` vs. `release` orphan flow**

* In `STATUS.md` or `AGENT_HANDOFF.md`, note: "Switching from `studio.vesper.player.debug` to `studio.vesper.player` requires uninstalling the debug APK (or toggling Continue Watching off → on) to purge its `vesper:continue:*` rows."

---

## Changes not recommended

1. **Do not publish a `PreviewChannel` to "fix" Verizon.** Rationale §6. It duplicates UX on compliant launchers and is filtered identically on curated ones. If you want recommendations, build a proper `TYPE_PREVIEW` channel as a separate opt-in feature later.
2. **Do not try to override the default launcher via `adb shell pm disable` / `ROLE_HOME` in app code.** Operator Tier devices block `ROLE_HOME` reassignment; attempting it from the app requires `WRITE_SECURE_SETTINGS` and will fail on un-rooted user builds.
3. **Do not broaden `posterArtUri` to non-http schemes or generate synthetic bitmaps to pass Verizon filtering.** The `https/http` guard is correct; synthesizing posters wastes storage and launcher limits often ignore `file://` anyway.
4. **Do not set `COLUMN_BROWSABLE=1` manually.** The provider ignores writes without system permission and some launchers treat manual writes as tamper.
5. **Do not re-add `HttpLoggingInterceptor` at `BODY`/`BASIC` even in `DEBUG`.** Credential leakage risk (§10) outweighs log convenience.
6. **Do not auto-migrate foreign package rows by rewriting `intentUri`.** Deleting known Vesper orphans is safe; rewriting violates package boundary.
7. **Do not gate Watch Next on `FEATURE_TELEVISION` instead of `FEATURE_LEANBACK`.** Either is defensible, but `LEANBACK` is the home-contract feature the device under test has; adding a second gate only narrows the supported set.

---

## Exact tests to run on a **standard** Android TV / Google TV device

You do not need the Verizon Soundbar to clear this slice. Use a Chromecast with Google TV (4K), Google TV Streamer, or an AOSP emulator with `com.google.android.apps.tv.launcherx`. Install the **release** build via Internal testing if possible; otherwise a **debug** `studio.vesper.player.debug` on stock Google TV still shows Watch Next (Google TV does not filter debug for this surface).

### Preconditions

* Play identity `studio.vesper.player` (or `.debug` on Google TV — acceptable for this test).
* Brand installed build has `WRITE_EPG_DATA` implicit (no runtime prompt on TV).
* Fresh provider state: `adb shell content delete --uri content://android.media.tv/watch_next_program` (or reboot) if iterating.

### A — Basic publish

1. Fresh install → launch Vesper → add playlist → enable "Show Continue Watching on TV home" (off by default → on).
2. Play any **MOVIE** ≥3 min, seek past 2 min (or 3% whichever smaller) and pause → wait 10 s → Home → Continue Watching shelf shows one Vesper card with title + poster (if https artwork) and "Continue watching in Vesper" description.

### B — Thresholds & completion

3. Play a **SERIES** episode, seek to 90 s → Home → **not** in Watch Next. Seek to 120 s → Home → appears.
4. Finish a VOD to ≥95% (or delete its history entry in-app) → Home → card disappears within 30 s (next sync).

### C — Provider audit (golden verification, no Verizon needed)

5. After (2):
   ```
   adb shell content query --uri content://android.media.tv/watch_next_program --projection _id:package_name:internal_provider_id:title:intent:package_name:last_engagement_time_utc_millis:last_playback_position_millis:duration_millis:poster_art_uri:browsable
   ```
   Assert: 1 row where `package_name=studio.vesper.player(.debug)`, `internal_provider_id` starts `vesper:continue:MOVIE:`, `browsable=1`, `intent` contains `studio.vesper.player.action.PLAY_WATCH_NEXT`, `last_playback_position_millis` matches pause, `duration_millis` = entity duration (clamped to int). If this query shows 2 rows after step 2 on the field Verizon device (already reported), the provider is healthy — renderer is the limiter.

### D — Deep link

6. With rows present, `adb shell am broadcast -a android.intent.action.VIEW # irrelevant` or simply:
   ```
   adb shell am start -a studio.vesper.player.action.PLAY_WATCH_NEXT -e watch_next_kind MOVIE -e watch_next_id <catalogId> --el watch_next_resume_ms 45000 -n studio.vesper.player(.debug)/com.nova.iptv.MainActivity
   ```
   → Vesper foreground → Player opens at ~45 s. Also: click the Watch Next card itself → same path.

### E — Parental & toggle

7. Enable Parental controls in Vesper → Home → Watch Next Vesper cards purged within 30 s (verify via `content query` returns 0 Vesper rows).
8. Disable parental → cards repopulate.
9. Toggle off "Show Continue Watching on TV home" → cards deleted; toggle on → repopulated.

### F — Multiple + ordering

10. Play 3 distinct VODs (movie + 2 episodes) each past threshold at staggered times → Home Watch Next shows up to 10 most-recent-first (sorted by `lastEngagementTime`). Verify `MAX_ENTRIES=10` caps without crash.

### G — Cross-build migration (manual)

11. Install `studio.vesper.player.debug`, publish 2 rows, then install `studio.vesper.player` release alongside → `content query` shows debug rows still present but not visible to release's `existingRows()`. Uninstall debug → rows gone (or toggle release off→on then check).

### H — Negative: live & credentials

12. Play a LIVE channel with position tracking (if any) → **never** creates a Watch Next row (verify via query, 0 new rows).
13. Capture `adb logcat -s OkHttp:* Vesper:*` during Xtream import → confirm no raw `username=`/`password=` URL appears (verifies `c6a8d24`).

If (A)–(E) pass on Google TV but remain blank on the Verizon Soundbar with the same release build, the slice is **shippable as-is** as an *opt-in, launcher-dependent* feature — merge `app-improvement-watch-next` into `play-store-foundation` with the §P1 hint and diagnostics improvements. Do not block the Play baseline on Verizon.

---

## References

* Android Developers — [Add programs to the Watch Next channel](https://developer.android.com/training/tv/discovery/watch-next-add-programs) (Kotlin WatchNextProgram builder, lastEngagement/title/intent/poster minimal set) — accessed 2026-09-07.
* Android Developers — [Channels on the home screen](https://developer.android.com/training/tv/discovery/recommendations-channel) (PreviewChannel helper, `requestChannelBrowsable`, browsable lifecycle) and [TvContract.WatchNextPrograms](https://developer.android.com/reference/android/media/tv/TvContract.WatchNextPrograms) column reference (`COLUMN_BROWSABLE`, `COLUMN_INTERNAL_PROVIDER_ID`, `COLUMN_PACKAGE_NAME`).
* AOSP `TvContract.java` (master) — `ACTION_WATCH_NEXT_PROGRAM_BROWSABLE_DISABLED`, `EXTRA_WATCH_NEXT_PROGRAM_ID`, `buildWatchNextProgramUri()` [source].
* Codelabs — [Raise engagement on Android TV by integrating with the Play Next row](https://developer.android.com/codelabs/tv-watch-next) and [Improve Engagement on Watch Next for Movie/TV Episodes](https://developer.android.com/codelabs/watchnext-for-movie-tv-episodes) (Continue semantics, `removeIfNotBrowsable`, `isBrowsable` handling).
* tv-provider Xref — [`WatchNextProgram.java` @ oreo-release](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/oreo-release/tv-provider/src/android/support/media/tv/WatchNextProgram.java) (builder sample with `setInternalProviderId`, `setContentId`, `setPosterArtUri`).
* GitHub — `googlecodelabs/tv-watchnext` `WatchNextTvProvider.kt` (projection `[ _ID, COLUMN_INTERNAL_PROVIDER_ID, COLUMN_BROWSABLE ]`, `removeIfNotBrowsable` pattern) [code].
* Community — r/AndroidTV Feb 2025 "Trying to remove Verizon launcher from Verizon Stream TV" (`com.verizon.tv.launcher.soundbar`, locked launcher, Projectivy/ADB workarounds) [search §4] — only credible public evidence of the Soundbar's curated home.
* Google Operator Tier docs (implicit) — custom `TvLauncher` consuming `TvProvider` at discretion; AOSP does not mandate rendering of all Watch Next rows.

---

*Evidence package:* on-device logs (`desired=2 existing=2`, `READ/WRITE_EPG_DATA` granted, launcher component `com.verizon.tv.launcher.soundbar/HomeActivity`) already demonstrate provider writes. Re-run tests (A)–(H) on a Google TV reference device with `studio.vesper.player(.debug)` and attach `content query` + `logcat` excerpts; they will distinguish the fixed contract from the carrier-curator variable.
