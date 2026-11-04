# Current Project Status

Last verified: **2026-10-22**. This is the current snapshot; inspect source and tests before making implementation decisions.

> **Audit scope:** exclude `docs/archive/**` from current audits, status summaries, and TODO discovery. Its contents are historical only; the checked-out source, tests, and this status supersede those reports. Do not reopen archived findings unless explicitly asked for a historical review.

## Release

- **Vesper 1.0.8**, `versionCode 8`, package `studio.vesper.player`; release PR #8 is merged to `main` at `df145783aa843de25651b5f4074077a8c16da10e`.
- Product state: free release; Premium is coming soon. Do not imply that subscriptions or purchases are available in 1.0.8.
- The user completed 1.0.8 device verification on an Onn 4K box (Android 14), a soundbar device (Android 10), and a Motorola Razr 2025 (Android 15). No blocking defects were reported.
- GitHub Actions run `39836633885` passed `verify`, instrumentation tests, and lint on the merged PR head. The instrumentation suite passed 54 tests.
- User-provided release artifact hashes:
  - TV APK: `75E6B9F8F20E2B8A7D13C02F03CBAEB84B6F8E90CCB03C5783C52B45E74B90F2`
  - Phone APK: `9DCFD0644F70CF271D3283F9A826EE4DE15C0A2C53FA1E1FC2E5463D9C73BD38`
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
