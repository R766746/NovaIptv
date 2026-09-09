# Recording stream retry and backoff — 2026-09-09

**Branch:** `recording-stream-retry`

**Baseline:** field-tested `main` at `4d951af`

## Behavior

- Temporary connection resets, HTTP 408/425/429, server 5xx responses, empty responses, and stalled HLS windows retry automatically.
- Consecutive failures wait 1, 2, 4, 8, 15, and 30 seconds. A seventh failure ends the session, so a dead provider cannot hold the recording service indefinitely.
- Any successful direct read or HLS segment resets the failure counter.
- HTTP 400/401/403/404, encrypted streams, storage failures, output failures, explicit Stop/Cancel, and invalid database lifecycle state do not retry. HLS segment 404/410 is the narrow exception because rolling live windows routinely expire old segments; it skips the failed segment and remains bounded by the same consecutive-failure limit.
- Initial connection failures, rotating direct transport-stream sockets, HLS playlist refreshes, and HLS segment failures use the same policy.
- A failed segment is not appended twice. Bytes written before a read interruption are accounted for before the next segment or reconnect.
- Output-write exceptions are separated from network-read exceptions, preventing storage failures from entering the network retry loop.
- If automatic recovery is exhausted, the existing failure alert and partial-file preservation run. The Recordings screen exposes **Retry** while the original programme window is still open.

## Safety boundaries

- The programme deadline remains authoritative; no delay extends a recording beyond its scheduled end.
- Stop and Cancel interrupt an active HTTP call and bypass retry immediately.
- Provider URLs and exception messages remain absent from Room and user notifications.
- A valid partial file is retained after exhausted network recovery.

## Verification

- `:app:testDebugUnitTest`: passed, 227 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `C7CB2C74D670B15EF432BBB9956DAC156BAF2DD4EE25C2F403FD814E02BC019D`.

## Field test

1. Record an HLS channel for at least five minutes and confirm the file continues growing and completes normally.
2. Record a direct/TS channel, if available, and confirm socket rotation does not end it early.
3. During recording, interrupt the TV's network for 5–10 seconds, restore it, and confirm recording resumes.
4. Use Stop during a network interruption and confirm it finishes promptly rather than waiting through backoff.
5. If recovery is exhausted, confirm the failure alert appears, a non-empty partial file remains playable, and **Retry** appears before the programme deadline.
