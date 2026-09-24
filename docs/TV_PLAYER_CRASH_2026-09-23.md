# TV player crash on full-screen playback — analysis and the evidence still needed

Reported: *"the app crashes on the Android TV device when clicking the full view player of Live TV or
movies."* No stack trace was available, so this is what a code read found, plus exactly how to confirm it.

## Prime suspect: the decoder budget was enforced by throwing

`PlayerManager` guards how many decoders are in use (`PlayerBudget`). Two places turned a *refusal* into
an exception:

| Site | Path | Why it can refuse |
|---|---|---|
| `mainPlayer(kind)` | Home → tap a channel/movie → full-screen player | `acquireFullscreen()` refuses while MultiView is active; the retry after `releaseMultiView()` can still fail |
| `tryPromotePreview()` | Live preview pane → "full view" handoff | same refusal, and it happened **after** the preview player had already been adopted as the main one |

```kotlin
// before
releaseMultiView()
check(budget.acquireFullscreen()) { "Fullscreen decoder budget unavailable" }   // throws IllegalStateException
```

Both are now soft: the refusal is logged and playback continues with the player that exists. The budget is
a resource guard, and one decoder too many is a better outcome than a hard crash. In the promotion path
the preview player has already been re-parented, so "continue" is also the consistent state.

The same reasoning applies to every `acquire*()` call in the app — `acquireFullscreen()`, `acquirePreview()`,
`acquireMultiView()` and `TileLease` acquisition all return "no" as a normal answer when the device is busy.
`tools/static_checks.py` now enforces this (rule 6, with a self-test case): `check`/`require`/`error`/
`checkNotNull` around an `acquire*()` call is reported as a hard finding, so the crash cannot quietly come
back in a later edit. Run `python3 tools/static_checks.py` before a build; `--selftest` proves the rule
still detects the pattern.

**This fits the report exactly:** MultiView (up to four decoders) or a fresh preview is the state that
makes the budget refuse, and MultiView is a *TV-only* feature — which is why the phone never sees it.

## How to confirm (any one of these)

1. **Play Console** (fastest, if the build came from an internal-testing track): *Quality → Crashes &
   ANRs → select the TV device model*. The stack trace is already there, no cable needed.
2. **adb from a computer on the same network:**
   ```bash
   adb connect <TV-IP>:5555          # once, with "Network debugging" enabled on the TV
   adb logcat -c                     # clear
   # reproduce: open MultiView, then tap a channel for full screen
   adb logcat -d > tv_crash.txt
   adb logcat -d *:E | grep -A 30 "FATAL EXCEPTION"
   ```
   `IllegalStateException: Fullscreen decoder budget unavailable` in that output confirms this exact bug
   (the build with the fix must not be installed yet for that test).
3. **No adb, no Play track:** reproduce it twice, note the exact sequence (which screen, was MultiView
   open, was the Live preview visible), and send that. The sequence alone narrows it to the budget path.

## If it is something else

The crash report form that matters here: `FATAL EXCEPTION` block, the `Caused by:` chain, the app version
and the device model. With those, the next candidate paths to look at are, in order:

1. `PlayerManager.attachMainListener` / `detachPreviewListener` — a player detached twice during the
   preview→main handoff (this class of bug is why `runCatching` wraps the release calls).
2. `PlayerScreen` surface attach: `PlayerView` binding a player that was released between composition and
   attach.
3. The MultiView tile set coming back to the foreground (`releaseMultiViewInternal` keeping a budget).

## What is *not* suspected

The Cast work is unlikely to be involved: every Cast entry point is wrapped in `runCatching`, the Cast
singleton degrades to `null` when Play Services or the SDK is unavailable, and the liveness watchdog only
runs while a cast session exists (never on the TV). The TV crash predates the receiver-switch work in this
branch.
