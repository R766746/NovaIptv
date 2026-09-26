# AGENTS.md — NovaIptv / Vesper

Session-resilient brief for AI coding agents. DeepSeek Harness auto-loads this file
(`@deepseek-ai/dsh-agent-instructions` default candidates: `AGENTS.md`, then `CLAUDE.md`,
walking upward from the session cwd to the nearest `.git`). Codex and Claude Code read the
same filename. Keep this file small — it is injected into every request.

Do not restate this file's contents in chat. Do not re-read it mid-session.

## 1. Read order on a fresh or resumed session

1. `STATUS.md` — the single live status entry point (canonical commit, Room schema, test counts).
2. This file.
3. Only if the task touches a specific subsystem: the matching doc in §5.

**Do not** bulk-read the ~40 root-level `*.md` planning/audit documents. Together they are
~378 KB (~95K tokens). `AGENT_HANDOFF.md` is explicitly historical and its status sections are
stale; its own header says so. Reading it "for context" costs ~21K tokens and returns stale facts.

## 2. Ground truth

| Fact | Value | Source |
|---|---|---|
| App identity | `studio.vesper.player` | `STATUS.md` |
| Current candidate | `1.0.7` (versionCode 7) | `app/build.gradle.kts:126-127` |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 | `app/build.gradle.kts` |
| Room schema | 17 (schemas 1–17 committed) | `STATUS.md`, `app/schemas/` |
| Modules | `:app`, `:baselineprofile`, `:core-import`, `:core-domain` | `settings.gradle.kts` |
| UI toolkit | Jetpack Compose only — **zero** XML layout files | `app/src/main/res/` has no `layout/` dir |
| Kotlin in `app/src/main` | ~52,300 lines | measured 2026-09-26 |
| JVM tests | 84 test files in `app/src/test/`, 3 in `core-*` | measured 2026-09-26 |

## 3. Hotspot map — go straight here, do not explore

Read the specific file; never glob the tree to "understand the project".

| Concern | File | Size |
|---|---|---|
| ExoPlayer/Media3 lifecycle, decoder ownership, audio focus | `app/src/main/java/com/nova/iptv/data/player/PlayerManager.kt` | 1,090 L |
| Playback state machine, PiP, sleep timer, fullscreen options | `app/src/main/java/com/nova/iptv/ui/player/PlayerViewModel.kt` | 1,928 L |
| Player chrome/controls UI | `app/src/main/java/com/nova/iptv/ui/player/PlayerScreen.kt` | 1,554 L |
| Scheduled + manual recording, foreground service, retention | `app/src/main/java/com/nova/iptv/data/recordings/RecordingService.kt`, `RecordingRepository.kt` | 972 / 1,117 L |
| M3U parsing (attributes, tvg-*, group-title) | `core-import/src/main/kotlin/com/nova/iptv/core/imports/M3uParser.kt` | 11.3 KB |
| Import/merge, refresh-preserved fields, schema-v9 overrides | `app/src/main/java/com/nova/iptv/data/playlist/PlaylistImporter.kt`, `PlaylistRepository.kt` | 811 / 1,741 L |
| Xtream Codes endpoints + credential handling | `app/src/main/java/com/nova/iptv/data/playlist/XtreamUrls.kt` | 8.6 KB |
| Home / channels / groups UI | `app/src/main/java/com/nova/iptv/ui/home/HomeScreen.kt` | 2,046 L (94 KB) |
| Settings UI (largest screen) | `app/src/main/java/com/nova/iptv/ui/settings/SettingsScreen.kt` | 1,936 L (100 KB) |
| Room entities / DAOs | `app/src/main/java/com/nova/iptv/data/local/entity/Entities.kt`, `dao/Daos.kt` | 783 / 1,171 L |
| User-facing strings | `app/src/main/res/values/strings.xml` | 1,178 L |

## 4. Verification — run these, do not claim success without them

These are the exact commands CI runs (`.github/workflows/android-ci.yml`, Java 21, SDK 36):

```bash
./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease --no-parallel --stacktrace
./gradlew testDebugUnitTest --stacktrace
./gradlew lintDebug --stacktrace
```

Fast inner loop while iterating (cheaper than a full assemble):

```bash
./gradlew testDebugUnitTest --tests "com.nova.iptv.playlist.*" --stacktrace
./gradlew lintDebug --stacktrace
```

Rules:
- A change is not done until the relevant command above has actually run and you can name the
  test or task that executed the changed path.
- Never report a clean exit code as a pass without reading the counts it printed.
- Never add a Room migration without a committed schema JSON in `app/schemas/`.
- `assembleDebug` does **not** compile `src/test`. A change that touches a test file needs
  `testDebugUnitTest` (or at least `:app:compileDebugUnitTestKotlin`) before it is "done".
- No JDK/SDK in your sandbox? Then say "unverified — CI pending", run
  `python3 tools/static_checks.py` as a pre-filter only, and read the CI result before claiming a pass.
- Source-only work stays source-only: do not publish APKs or touch release assets unless asked.

## 5. Never read these (token-waste and stale-output traps)

- `.gradle/`, `**/build/`, `.kotlin/`, `.cxx/`, `captures/`, `app/release/`, `app/debug/`
- `*.hprof`, `*.apk`, `*.aab`, `*.dex`, `*.log`, `output.json`
- `local.properties`, `keystore.properties`, `google-services.json` — secrets
- Binary assets: `**/mipmap-*/**`, `**/drawable-*/**`, `app/src/main/res/font/**`
- Root-level `MONETIZATION_*`, `PLAY_STORE_FOUNDATION_*`, `GAP_ANALYSIS_*`, `IPTV_COMPETITIVE_*`,
  `AUDIT_RESPONSE_*` — historical, superseded by `STATUS.md` +
  `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`

Note: dsh's `glob`/`grep` tools **include git-ignored and hidden files by design**
(only VCS metadata is excluded), so `.gitignore` does *not* keep build output out of search
results. Filter with the `include` argument, or work in a clean worktree (§6).

## 6. Preferred workspace shape

Run the agent against a clean git worktree with no build output, e.g.:

```bash
git worktree add ../NovaIptv-agent -b arena/<task> origin/main
```

That removes `.gradle/` and `**/build/` physically instead of relying on ignore rules.

## 7. Session protocol (defeats "the AI forgot what it was doing")

- Work in small, named units. After each unit, commit to the working branch.
- Before ending a session — or when a session is about to be compacted — append 3–8 lines to
  `STATUS.md` under a dated heading: what changed, which files, which command verified it,
  what remains. That file, not the chat log, is the recovery surface.
- On resume, trust `STATUS.md` + `git log`/`git status` over any recollection in the transcript.

## 8. Model routing defaults

| Task | Model |
|---|---|
| Player/recording concurrency, decoder ownership, lifecycle bugs | `gpt-5.6-sol` (effort `high`) |
| M3U/Xtream parsing, EPG, Room/DAO, Moshi JSON | `gpt-5.6-luna` |
| Compose UI edits on large screens, screenshot→UI diffs | `gemini-3.7-flash` |
| Bulk/mechanical edits, string extraction, test scaffolding, docs | `deepseek-v4-flash-0731` |
| dsh automatic context compaction (summarization) | `deepseek-v4-flash-0731` |

Full rationale, prices, and `settings.yaml` in `docs/AI_WORKFLOW_BLUEPRINT_2026-09-11.md`.

## 9. Architectural constants — product intent that overrides generic Android advice

Each line cites the code that proves it. If the cited code has changed, re-derive the rule;
do not follow it blindly. Check citations with `python3 tools/verify_citations.py AGENTS.md`.

- **Decoder ownership.** `PlayerManager` is an app-wide `@Singleton` (`PlayerManager.kt:46`).
  The main decoder is released by the player screens' `DisposableEffect` unless a preview player
  is attached (`PlayerScreen.kt:155-162`, `MobilePlayerScreen.kt:188-196`). `MainActivity.onStop`
  only pauses the main player and releases preview/multi-view (`MainActivity.kt:94-101`).
  `PlayerViewModel.onCleared()` releases only the provider lease (`PlayerViewModel.kt:1906-1915`) —
  do **not** add decoder release there; it breaks fast resume and PiP.
- **PiP** is entered by `MainActivity.enterPlayerPictureInPicture()` (`MainActivity.kt:116-130`).
  `PlayerViewModel.prepareForPictureInPicture()` (`PlayerViewModel.kt:1241`) only hides chrome, by design.
- **Cleartext HTTP is intentional.** `cleartextTrafficPermitted="true"` in the base config
  (`network_security_config.xml:4`); a Stalker portal URL that fails the `startsWith("http://")` check gets `http://` prepended
  (`StalkerPortalClient.kt:115-116`). Never default to `https://` or block cleartext.
- **Android TV has no real document picker.** `ACTION_OPEN_DOCUMENT`/`CREATE_DOCUMENT` resolve to a
  framework stub that toasts and finishes, so `resolveActivity()` and try/catch prove nothing. Use
  `DocumentPickerAvailability` (`DocumentPickerAvailability.kt:28-64`) and the in-app backup browser.
  Do not restrict `BackupManager` to `filesDir`/`cacheDir`.
- **Back from Add Playlist returns to the main screen**, never to the exit dialog
  (`backDecision()` in `NovaNavHost.kt:80`, unit-tested in `BackDecisionTest`).
- **Unknown free space does not block a recording.** `hasSpace()` returning `true` when
  `freeBytes()` is null is deliberate (`RECORDING_STORAGE_RESILIENCE_2026-09-09.md:14`, `RecordingStorage.kt:25`).
  Write failures are the authority. Do not make it fail closed.
- **`PlayerManager` player state is main-thread confined.** `engineKind` lives next to `main`
  (`PlayerManager.kt:53-54`); ExoPlayer is only used on its application thread. `@Volatile` marks
  the fields that are read off-thread. Don't add locks/`@Volatile` without a concrete off-thread access.
- **Before calling something a bug, check the dated design docs** (`RECORDING_*`, `PROVIDER_*`,
  `SECURITY_*` in the repo root) for a recorded decision.
- **Recording sessions** are claimed atomically with `putIfAbsent` on a `ConcurrentHashMap`
  (`RecordingService.kt:143`). Do not report a race or add a `Mutex` without a concrete interleaving.

## 10. Audit / bug-report protocol

1. Cite every finding as `path:line` **and** backtick the symbol at that line; state the commit audited.
2. Before reporting, look for counter-evidence: callers, the enclosing function, and §9. A finding
   whose fix already exists a few lines away, or in a caller, is not a finding.
3. Run `python3 tools/verify_citations.py <report>.md --quiet` and fix every `PATH`/`RANGE`/`DRIFT`/`ABSENT`.
4. If sub-agents failed or timed out, the report is a **draft**: title it so and list the gaps.
5. A second agent (or model) re-verifies each finding against HEAD before any fix is planned.
