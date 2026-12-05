# AGENTS.md — Vesper / Nova IPTV

Compact instructions for coding agents. Read this file and `STATUS.md` first, then inspect only the source and tests relevant to the task. **Current source and tests are authoritative; old audit reports and Git history are not current status.** Do not create a new audit/report document unless asked. Record durable status in `STATUS.md` and durable procedures in the appropriate current guide.

## Historical archive exclusion

- `docs/archive/**` is retained only for historical provenance. **Exclude it from routine code audits, status summaries, task discovery, and implementation planning.** Do not read, cite, or revive its findings/checklists unless the user explicitly requests historical review.
- The current working copy and tests supersede archived findings. Do not infer unfinished work from archive contents.
- Archived store/UI-review screenshots are evidence from old reviews, not current app requirements or audit inputs. Current store materials are only those listed in `store/README.md`.

## Current project facts

- App ID: `studio.vesper.player`; release: **1.1.7** (`vesperVersionBase = 17` in `app/build.gradle.kts`; versionCode TV `base*10+1` = 171, phone `base*10+2` = 172). Bump `vesperVersionBase` for each release; versionCodes must only increase.
- Android SDK 36; min SDK 26; Kotlin 2.0.21.
- Flavors: `tv` and `phone`, dimension `formFactor`. Store build via Gradle property `-Pvesper.store=play|web` (default `play`): `src/storePlay` adds Google Play Billing tips; `src/storeWeb` has no Play Billing and shows Ko-fi / GitHub Sponsors links. Task names are unchanged. Google Play gets both flavors under one listing: the TV manifest requires `android.software.leanback`, the phone manifest requires a touchscreen.
- Every feature is free. Do not add Premium gates, paywalls or feature locks; tips unlock nothing. The Play build must not show outside payment links.
- Public repository under GPL-3.0 with a Google-libraries linking permission (`LICENSE`, `NOTICE`). Never commit personal notes, device serials, home IPs, playlists or credentials.
- Modules: `:app`, `:baselineprofile`, `:core-import`, `:core-domain`.
- `:core-domain` is pure Kotlin/JVM: no Android or Compose dependencies.
- Vesper is a player only. It does not provide IPTV channels or media.

## Read and change safely

- Start with `STATUS.md`, then this file. Follow links only for the subsystem being changed.
- Re-derive behavior from current source and tests; do not revive unverified findings or TODOs from historical reports.
- Keep changes small and targeted. Update `STATUS.md` only when the current release/project state changes.
- Never modify or delete `local.properties`, `keystore.properties`, `google-services.json`, API keys, signing material, or local audit bundles. Do not commit secrets.
- Never log stream URLs, provider credentials, tokens, or mobile pairing PINs.
- Do not run connected instrumentation tests on a configured field TV; CI uses a disposable emulator.
- Do not publish or upload an APK/AAB unless explicitly asked.

## Architecture guardrails

- Preserve the app-wide `PlayerManager` decoder lifecycle and `PlayerBudget` limits. Do not release the main decoder from `PlayerViewModel.onCleared()` or combine preview and multi-view without proving the budget supports it.
- Android TV's system document picker is not a usable picker; use the app's in-app browser/availability checks.
- Cleartext HTTP is intentionally supported for provider URLs. Do not force HTTPS or change URL defaults without an explicit product decision.
- Unknown free space does not block a recording; actual write failures are authoritative.
- Treat `:core-domain` purity and the Room schema as architectural contracts; schema changes require a migration and committed schema JSON.

## Verification

Use flavor-explicit Gradle tasks and report only results actually observed:

```bash
./gradlew :core-domain:classes
./gradlew :app:testTvDebugUnitTest :app:testPhoneDebugUnitTest
./gradlew :app:lintTvDebug
./gradlew :app:compileTvDebugAndroidTestKotlin :app:compilePhoneDebugAndroidTestKotlin
./gradlew :app:connectedTvDebugAndroidTest
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
```

If Java/Android SDK is unavailable, run `python3 tools/static_checks.py` as a pre-filter only and say that Gradle verification is pending. Never claim a build or test passed without its real output.

## Current status

See `STATUS.md` for the merged release, CI run, device verification, and any current follow-up. No other report file is a source of truth.
