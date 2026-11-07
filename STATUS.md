# Current Project Status

Last verified: **2026-11-07**. This is the current snapshot; inspect source and tests before making implementation decisions.

> **Audit scope:** exclude `docs/archive/**` from current audits, status summaries, and TODO discovery. Its contents are historical only; the checked-out source, tests, and this status supersede those reports. Do not reopen archived findings unless explicitly asked for a historical review.

## Release & Active Branch Verification (`arena/c75e8cc5-novaiptv`)

- **Baseline Release on `main`:** **Vesper 1.0.8**, `versionCode 8`, package `studio.vesper.player` (`6eb9768` / PR #8 `df14578`). Free release; Premium is coming soon.
- **v1.0.9 Master Hardening & Feature Plan (`IMP-01`..`IMP-22` on `arena/c75e8cc5-novaiptv`):** All **6 batches (22 workstreams)** implemented and verified **100% PASS** across:
  - `python3 tools/static_checks.py` (353 files, 0 hard findings / 0 missing imports).
  - Gradle `:core-domain:test`, `:core-import:test`, `testTvDebugUnitTest`, `testPhoneDebugUnitTest`, `lintTvDebug`, `lintPhoneDebug`, `compileTvDebugAndroidTestKotlin`, `compilePhoneDebugAndroidTestKotlin`, `assembleTvDebug`, and `assemblePhoneDebug`.
  - Physical hardware testing on **Onn 4K Android TV** (`GUSA2329011748`) and **Samsung Galaxy S22** (`R5CT63BSE3J`, Android 14).
  - Room schema remains at **v18** with zero destructive migrations; see [`IMPLEMENTATION_PLAN.md`](IMPLEMENTATION_PLAN.md) for the complete batch-by-batch verification matrix (`IMP-01`..`IMP-22`).
- Play Console upload/publication status is not recorded here; verify it in Play Console rather than inferring it from the build or device tests.

## Product and engineering guardrails

- Vesper is a player; it does not provide IPTV channels or media.
- TV is the primary experience. Keep TV and phone flavor behavior explicit.
- `:core-domain` remains pure Kotlin/JVM with no Android or Compose dependencies.
- Preserve `PlayerManager`'s decoder lifecycle and `PlayerBudget` limits; do not release the shared decoder from `PlayerViewModel.onCleared()`.
- Playlist URLs, credentials, PINs, and tokens stay private and must never be written to logs.
- Provider HTTP URLs are intentionally supported. Unknown free space does not block recording; an actual write failure is authoritative.
- Room schema changes require a migration and committed schema JSON.

## Verification reference

Use the flavor-explicit Gradle commands in `AGENTS.md`. A static-check run is only a pre-filter, not a substitute for Gradle/CI verification. Update this file when release or verification state changes; do not treat historical reports as current status.
