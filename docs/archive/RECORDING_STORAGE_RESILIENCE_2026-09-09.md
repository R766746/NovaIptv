# Recording Storage Resilience — 2026-09-09

**Branch:** `recording-storage-resilience`

**Baseline:** field-tested `main` at `fa76902`

**Status:** implemented for isolated verification; not merged into `main`

## Behavior

- Scheduling now reserves at least 128 MiB even for short recordings.
- While a recording is active, the writer checks known local/SAF volume capacity with every throttled progress update (at most five seconds or two MiB apart).
- If known capacity reaches the reserve, recording stops before filling the volume and persists `STORAGE_FULL`.
- Unknown SAF/provider capacity does not block recording; actual write failures remain authoritative.
- Full-volume errors (`ENOSPC`, `no space left`, `disk full`) and permission/read-only failures are classified separately from provider/network interruptions.
- A readable non-empty partial file is retained after a failure and exposes **Play partial** in Recordings.
- Each real terminal failure posts a non-ongoing alert on the normal-importance **Recording alerts** channel. Text is generated from stable failure codes and never includes provider URLs or exception messages.
- The existing quiet foreground notification remains on the low-importance **Recordings** channel.

## Safety boundaries

- Stop and Cancel semantics from `fa76902` are unchanged.
- A manual Stop still completes a valid partial output even if the reserve is reached at the same moment.
- Cancel still deletes the row and output.
- Storage checks run on the recording IO coroutine; they do not block the UI thread.
- Notification delivery still depends on the user granting Android notification permission.

## Verification

- `:app:testDebugUnitTest`: passed, 218 tests.
- `:app:lintDebug`: passed.
- `:app:assembleDebug`, `assembleSmoke`, `assembleBenchmark`, and `assembleRelease`: passed.
- Release verification: passed for `studio.vesper.player`, version `1.0.5 (5)`.
- Minified Smoke APK SHA-256: `67077B4E07BA47EB980BD33537679A606AA58C80B3429F75ACD5B838B1ED7FD0`.

## Field test

Field test:

1. Start a normal five-minute recording and confirm it keeps growing, completes, and plays.
2. While recording, open Recordings and navigate elsewhere; recording must continue.
3. If a removable test drive is available, remove or revoke it while recording. Vesper should show a Recording alert and retain a partial entry when bytes were written.
4. Select **Play partial**; readable output should open, while unavailable output should show the existing safe unavailable message.
5. Free/reconnect storage and retry only while the original programme window is still open.
