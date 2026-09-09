# Recording retention policy — 2026-09-09

**Branch:** `recording-retention-policy`

**Baseline:** `main` at `9d539ba`

## Policy

- Vesper does not delete recordings based on age and does not silently reclaim recording storage.
- Completed recordings remain until the user explicitly deletes them.
- The opt-in **Delete completed after watching** setting deletes a recording only after the internal player reaches its natural end and the database row is a valid, non-empty `COMPLETED` output.
- Stopping playback early, a playback failure, or handing playback to an external player does not trigger automatic deletion.
- Readable partial recordings remain after storage/provider failure even when the setting is enabled.
- Failed rows without output remain visible for diagnosis or retry until explicitly deleted.
- Missing or disconnected outputs remain represented by `OUTPUT_MISSING`, retain their URI, and can be checked again after storage is reconnected.
- Scheduled and actively recording rows can never be removed by the playback-completion rule.

Every explicit delete continues to show the existing confirmation and removes both the database row and its owned output when present.

## Verification

- `:app:testDebugUnitTest`: passed, 222 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `FF06BDDD664F62BE86705FDC8692532A3C51D4B88C8C6B554FBA6A7E92237AD7`.

## Field test

1. Leave **Delete completed after watching** off, play a completed recording to the end, and confirm it remains.
2. Turn the setting on, play a completed recording to the end, return to Recordings, and confirm that recording and its file are removed.
3. Play a partial failed recording to the end and confirm it remains.
4. Start a recording and play another item; confirm the active recording remains untouched.
