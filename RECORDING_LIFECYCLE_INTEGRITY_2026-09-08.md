# Recording Lifecycle Integrity — 2026-09-08

**Branch:** `recording-lifecycle-integrity`

**Baseline:** `main` at `6143f30`

**Status:** implemented and locally verified; not merged into `main`

## Fixed behavior

- Recording progress updates apply only while the row is Scheduled or Recording.
- Completion and failure are conditional terminal transitions, never an upsert.
- A late service callback cannot recreate a recording deleted by Cancel.
- A late progress callback cannot turn Completed or Failed back into Recording.
- Cancel deletes the database row first, interrupts the writer, and discards the output after the stream closes.
- Cancel has priority if Stop and Cancel arrive together.
- Stop interrupts the network read but preserves and validates the flushed output.
- Short vendor HLS snapshots that contain `#EXT-X-ENDLIST` no longer end a live recording early; the scheduled programme deadline remains authoritative.
- Reconciliation cannot finalize a recording owned by a live service session.
- A persisted progress heartbeat gives service startup 30 seconds to claim a row after process recreation; only an unowned stale row is treated as an orphan.
- Opening the Recordings screen now refreshes permissions/reminders without running recording-orphan recovery.
- Natural deadline completion validates the closed file before marking Completed.
- Zero-byte output becomes `STREAM_EMPTY`; missing or inaccessible output becomes `OUTPUT_MISSING`.
- Startup reconciliation applies the same validation to recordings left active by process or device shutdown.
- Play performs a final existence/readability/size check before opening the player.
- If removable or SAF storage is unavailable, the row exposes **Check file**. Reconnecting storage can restore it to Completed; Delete remains available.

Room schema 14 adds `recordings.lastProgressAtMs`. Migration 13→14 preserves existing rows and initializes the heartbeat to zero so recordings left behind by an older killed process are immediately recoverable. `OUTPUT_MISSING` remains a stable enum value stored in the existing `failureReason` text column.

## Regression coverage

- Pure tests cover missing, inaccessible, empty, known-size, and unknown-SAF-size output classification.
- Pure tests pin Stop, Cancel, deadline, and provider-failure terminal actions.
- Pure tests pin active-session, fresh-heartbeat, and stale-orphan decisions.
- Room tests prove late progress cannot revive Completed, completion cannot recreate a deleted row, heartbeat writes persist, and an unavailable output can be restored when storage returns.
- Migration instrumentation proves schema 13→14 adds the heartbeat without losing an active recording row.

## Verification

- `:app:testDebugUnitTest` — **216 tests passed**
- emulator instrumentation — **28 tests passed** on `emulator-5554`
- `:app:lintDebug` — **passed**
- Debug, Smoke/R8, Benchmark, Release/R8 — **all built successfully**
- signed/minified Release APK verification — **passed** (`studio.vesper.player`, version `1.0.5 (5)`)

## Field test

1. Start a recording, wait for its byte count to increase, choose **Stop recording**, then play the saved file.
2. Start another recording and choose **Cancel/Delete**. Its row and output must remain gone after waiting and after reopening Vesper.
3. Start two simultaneous recordings, Stop one and Cancel the other; the remaining result must match each chosen action.
4. For a Completed recording on removable storage, disconnect the storage and press Play. Vesper must show the unavailable message instead of opening a broken player.
5. Reconnect the storage and choose **Check file**; the recording should return to Completed and play.
6. Restart the TV during an active recording. On reopening Vesper, a valid partial file should be Completed; a missing/empty file should be Failed.
