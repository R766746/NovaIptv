# UI string-resource cleanup — 2026-09-09

## Scope

This change moves remaining fixed, user-visible English text from Kotlin into Android string
resources without changing navigation, playback, layout, or data behavior.

Covered surfaces:

- Player transport controls, buffering/status messages, subtitle results, recording messages,
  options headings, track labels, aspect and video-quality labels.
- Home live preview, programme fallbacks, guide actions, group names, VOD sort options, artwork
  status, and catalog load errors.
- TV Guide and EPG refresh/source status messages.
- Add/update playlist progress and source labels.
- Search result headings, VOD episode/loading labels, Diagnostics labels, and subscription restore
  confirmation.

Runtime identifiers (route names, content types, test tags, animation labels, provider values, and
stream-kind constants) deliberately remain Kotlin strings because they are not displayed text.

## Verification

- `:app:compileDebugKotlin` — passed.
- `:app:testDebugUnitTest` — 242 tests, 0 failures, 0 errors.
- `:app:lintDebug` — passed.
- `:app:assembleSmoke` — passed with R8/resource shrinking enabled.
- Smoke APK: `app/build/outputs/apk/smoke/app-smoke.apk`.

## Field smoke checklist

1. Open Home and move between Live TV, Movies, and Series; verify group and sort labels appear.
2. Play a live channel; open player controls and Options, Audio, Subtitles, and Video quality.
3. Open Settings → Playlists and Settings → Diagnostics.
4. Open the TV Guide and confirm programme and refresh labels render normally.
