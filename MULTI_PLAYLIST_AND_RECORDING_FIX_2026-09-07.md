# Multi-playlist selection and concurrent recording fix — 2026-09-07

## Reported behavior

1. Adding more than one playlist made the newest import active, but there was no way to select an
   older playlist. Deleting the active playlist could leave Home attached to the deleted ID and
   showing an indexing/saving state instead of loading the remaining playlist.
2. Any recording whose time overlapped another scheduled or active recording was rejected.

## Root causes

- `HomeViewModel` copied `lastPlaylistId` once during initialization. It did not observe later
  settings or playlist-table changes, so Settings and Home could disagree about the active ID.
- The Settings playlist pane exposed update/delete/editor actions but no active marker or select
  action.
- A refresh and delete could race, and playlist import converted coroutine cancellation into a
  normal import error.
- Recording was deliberately one-at-a-time: `RecordingRepository` rejected every overlap and
  `RecordingService` held one global job, HTTP call, header set, and active recording ID.

## Implemented behavior

- Settings marks the active playlist and provides **Use** on every inactive playlist.
- Selection persists immediately, clears playlist-specific channel/group restoration, and Home
  switches without requiring an app restart.
- Home continuously reconciles the saved choice against available playlists. If the active
  playlist is deleted, the first remaining playlist is selected and persisted automatically.
- Deleting a playlist cancels its Settings-triggered refresh first; cancellation no longer leaves
  progress marked active.
- Vesper now permits up to **two** recordings at the same time. Capacity is evaluated over the
  actual time windows, so back-to-back or separate recordings are not mistaken for conflicts.
- Each active recording owns its own coroutine, HTTP call, request headers, output stream, and
  cancellation/stop lifecycle. Stopping one no longer stops the other.
- The foreground notification reports the number of active recording sessions.
- A third simultaneous recording remains blocked. Recording performs full-bandwidth network and
  storage writes; a small bound protects low-end TVs and prevents accidental connection storms.

## Provider limitation

Android does not impose a one-recording limit. IPTV providers often impose connection limits,
however. Two recordings use two provider connections; watching another live channel at the same
time can use a third. If an account only permits one connection, the second stream may buffer or
fail even though Vesper now permits it. Testing one recording from each of two playlists/providers
is the cleanest first concurrent test.

## Automated verification

- `:app:testDebugUnitTest`: 197 tests, 0 failures, including four active-playlist fallback tests
  and four concurrent-window capacity tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed with release-equivalent R8 and resource shrinking.
- Updated `studio.vesper.player.smoke` installed successfully over the existing isolated Mi TV
  test installation; the Play-installed production package was not touched.

## Field verification

The owner tested the updated Vesper Smoke build on the Mi TV and confirmed that playlist
selection/deletion fallback and concurrent recording work. The two reported issues are closed.
