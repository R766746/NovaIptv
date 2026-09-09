# Credential-safe errors and source labels — 2026-09-09

**Branch:** `security-error-redaction`

**Baseline:** field-tested `main` at `b7eeef9`

## What changed

- Throwable messages no longer flow directly into playlist progress, import errors, provider-status dialogs, poster status, or playback errors.
- Failures are classified into a fixed safe vocabulary: invalid credentials, unknown host, TLS, timeout, network, file access, empty content, provider unavailable, cancelled, or generic failure.
- The Playlists and EPG-source lists show only a host/port label. URL user-info, paths, queries, fragments, passwords, and tokens are not rendered.
- Xtream account status is allow-listed, output formats are restricted to known values, and suspicious timezone text is discarded instead of displaying untrusted provider response text.
- Debug Timber output passes through a final redaction layer. HTTP/content URIs and standalone credential-like fields are replaced before Logcat output.
- User-entered URLs remain visible only inside the edit field where the user is actively entering them.

## Verification

- `:app:testDebugUnitTest`: passed, 237 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `6E9BF7CE30572E6E9566534ACD7B1C6DB07FB813B010F28CEAF6ABE0E5F86F44`.
- Tests inject URLs containing user-info, password, username, token, path, query, and fragment data and assert none reaches safe UI/log output.

## Field test

1. Open **Settings → Playlists**. Each source should show its type and host/port only—not its playlist path, username, password, or query token.
2. Enter a deliberately invalid M3U address containing a fake `password=` or `token=` value. The failure should be a useful generic/network message and must not echo the entered URL.
3. Enter invalid Xtream credentials. The screen should say the provider rejected the credentials without showing either value.
4. Open **Provider status** while offline. It should show a safe network/host/timeout message rather than a raw exception.
5. Try an unavailable movie or episode. The player should show **Playback failed**, never the stream URL.

