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
- While a recording is active, loss of the device's default network posts a **Recording interrupted** alert immediately. A retryable provider/read failure also posts the same alert, covering outages where Android does not report a network transition.
- **Recording resumed** replaces the interruption alert only after new bytes have been persisted. Repeated retry attempts do not spam duplicate alerts, and Stop/Cancel/completion clears the transient alert.

## Safety boundaries

- The programme deadline remains authoritative; no delay extends a recording beyond its scheduled end.
- Stop and Cancel interrupt an active HTTP call and bypass retry immediately.
- Provider URLs and exception messages remain absent from Room and user notifications.
- A valid partial file is retained after exhausted network recovery.

## Verification

- `:app:testDebugUnitTest`: passed, 230 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `47521DEED4B7C41C4A53F0F8AFEDED26D4DC80BE0178706589B7AE32405F069C`.

## Field test

1. Record an HLS channel for at least five minutes and confirm the file continues growing and completes normally.
2. Record a direct/TS channel, if available, and confirm socket rotation does not end it early.
3. During recording, interrupt the TV's network for 5–10 seconds and confirm a **Recording interrupted** notification appears.
4. Restore the network and confirm **Recording resumed** appears only after the file begins growing again.
5. Use Stop during a network interruption and confirm it finishes promptly, saves the partial recording, and clears the interruption alert.
6. If recovery is exhausted, confirm the failure alert appears, a non-empty partial file remains playable, and **Retry** appears before the programme deadline.
