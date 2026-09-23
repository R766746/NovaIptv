# Chromecast Integration Status Report

This document outlines the progress, fixes, known bugs, and pending work for the Google Cast / Chromecast feature integration in NovaIptv.

## 1. Accomplishments & Fixes

### A. Stream Rejection ("device could not play this stream")
* **Bug:** The Google TV Default Media Receiver instantly rejected the stream with an error.
* **Fix:** The receiver relies on file extensions to route internally to Shaka Player or HTML5. Modified the local `CastStreamGateway` to forcefully append `.m3u8` or `.mp4` to the generated proxy URLs (`585fdfb`).

### B. Main Thread Deadlock (Cast connection timeout)
* **Bug:** Casting timed out instantly because `CastMediaGateway.load()` was using a blocking `PendingResult.await()` call inside an IO coroutine, which deadlocked the Cast SDK's internal state machine.
* **Fix:** Rewrote the `load()` function to use a non-blocking `suspendCancellableCoroutine` with `setResultCallback` (`eb76043`, `6566ead`).

### C. First-Tap Failure (Cold Boot Crash)
* **Bug:** When tapping Cast for the very first time, the TV would sometimes error out. A second tap worked perfectly.
* **Fix:** The Google Cast Default Media Receiver app requires a moment to initialize its media element after a cold launch. Implemented a 1.5-second stabilization delay specifically for cold starts before firing the `load()` command (`70faf4c`).

### D. Resume Phone Playback on Disconnect
* **Bug:** When casting stopped, the phone required the user to manually seek and press play.
* **Fix:** Modified `PlayerViewModel` to snapshot the TV's exact position (`approximatePositionMs`) milliseconds before the session dies, and automatically resume local Exoplayer playback from that spot (`6566ead`).

## 2. Current Known Bugs & Pending Work

### The "Ghost Session" Teardown Bug (In Progress)
* **The Issue:** When a user presses "Cancel / Stop / Back" on the physical TV remote, Google TV gracefully backgrounds the Default Media Receiver app, but it **does not** send a standard `PLAYER_STATE_IDLE` message to the phone, nor does it cleanly sever the Cast Session socket. 
* **The Result:** The phone stays in "Casting..." mode permanently until the user clicks "Stop Casting" manually. If the user picks a new movie on the phone during this ghost state, the phone silently sends it to the backgrounded TV, causing background audio on the TV for a few seconds before the TV OS kills it.
* **Attempted Fixes:**
  1. Added a persistent `RemoteMediaClient.Listener` to catch TV-side cancellations (`a659599`). *Result: Failed because the TV OS never sends the IDLE state when backgrounding the app.*
  2. Implemented a continuous 3-second watchdog to ping the TV (`client.requestStatus()`) and manually drop the connection if the TV stops responding (`6dcd69c`, `671b841`). *Result: Despite resolving threading constraints, the ghost session persists, suggesting the Cast SDK is catching and hiding the status ping timeouts from our callbacks.*
* **Next Steps for Next Agent:** The standard Google Cast SDK `Default Media Receiver` is clearly flawed for our edge-case (or Samsung/Motorola specific network states). The next agent should investigate implementing a **Custom Web Receiver** instead of relying on the Default Receiver, or look for alternative lifecycle callbacks within `SessionManagerListener` that fire on socket suspension.

### Video Playback Crash on TV
* **The Issue:** The app crashes on the user's Android TV device when clicking the full view player of Live TV or movies.
* **Next Steps:** Pull a fresh `adb logcat` directly from the user's TV while reproducing the crash to pinpoint the stack trace.

---

*Addendum 2026-09-23:* the ghost session has a phone-side fix — the relay sees whether the receiver is
still fetching, so the phone no longer waits on a teardown message the TV never sends. See the follow-up
section in `docs/CASTING_2026-09-22.md`, plus `docs/cast-receiver/index.html` for the optional Web
Receiver that reports teardown before Google TV freezes it.
