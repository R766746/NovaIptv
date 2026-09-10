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

- `:app:testDebugUnitTest`: passed, 242 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `D4F92A1C7D3605886F27467D86CDAAC1333977441F32C5F29A77A5F129690E70`.
- Tests inject URLs containing user-info, password, username, token, path, query, and fragment data and assert none reaches safe UI/log output.

## Field test

1. Open **Settings → Playlists**. Each source should show its type and host/port only—not its playlist path, username, password, or query token.
2. Enter a deliberately invalid M3U address containing a fake `password=` or `token=` value. The failure should be a useful generic/network message and must not echo the entered URL.
3. Enter invalid Xtream credentials. The screen should say the provider rejected the credentials without showing either value.
4. Open **Provider status** while offline. It should show a safe network/host/timeout message rather than a raw exception.
5. Try a movie or episode whose provider request returns 401/403. The player should explain that the provider rejected the stream and suggest checking the credentials, subscription, and connection limit; it must never show the stream URL.

## Field diagnosis

The connected Mi TV reproduced a movie playback failure. Sanitized Android Media3 logs identified HTTP 403 from the provider. The security branch did not change URL construction, credential injection, request headers, or Media3 configuration, so this was a provider/account rejection rather than a playback regression. The generic playback dialog was improved to classify this response without exposing its URL.

The same credentials then succeeded in another IPTV application while Vesper's Xtream import returned HTTP 403. Vesper was using a browser-style request profile, which some panels reject. Xtream API and stream requests now retry that specific 403 once with a conventional media-client profile. HTTP 401 is never retried, unrelated requests are excluded, and the retry cannot loop. Full `get.php` and `player_api.php` inputs are also normalized to the portal root. Import succeeded on the connected Mi TV after this change.
