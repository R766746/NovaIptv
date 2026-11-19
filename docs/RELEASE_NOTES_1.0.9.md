> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.0.9`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.0.9

**Package:** `studio.vesper.player`  
**versionCode:** 9  
**Date:** 2026-11-18

## Highlights

- **CI & Build Integrity:** Full blocking CI verification across TV and Phone flavors with reproducible compilation and static analysis.
- **Security & Privacy Hardening:**
  - Authenticated and encrypted mobile setup pairing with ephemeral X25519 key exchange, AES-256-GCM authenticated payloads, single-use codes, and per-client IP rate limiting.
  - Clean transaction rollback on database migrations (v6→v7) with zero plaintext credential fallback writes.
  - Hardened Cast media gateway with strict slow-header timeout guards, request-size limits, and local origin binding.
  - Trailer webview security sandbox disabling arbitrary file access and third-party content execution.
- **Playback & Decoder Lifecycle:**
  - Fine-grained background and foreground playback lifecycle distinguishing manual user pause from system background pause while preserving PiP and Chromecast sessions.
  - Artwork enrichment queue eviction preventing dropped items from blocking future artwork lookups.
  - Unified memory barriers on artwork rate limiting for multicore ARM architectures.
  - Automatic backup live channel failover that preserves navigation recall and recent channel history.
  - Automatic external player enablement for on-demand movies and TV series.
- **Parser & Catalogue Hardening:**
  - Robust M3U parsing supporting UTF-8 byte order marks (BOM) without breaking streaming parser throughput.
  - Enforced parental PIN protection across all direct VOD stream playback boundaries.
  - Bounded Paging 3 query limits and cached scope resolution eliminating pagination churn and memory exhaustion on Android TV hardware.
  - Multi-genre token matching and filtering of disabled playlists in Android TV global search.
- **Settings & Backup Scope:**
  - Settings schema versioning for backup exports and imports, clarifying that portable preferences are restored while device storage folders and passwords stay local.
  - Safe `resetAllSettings()` retaining recording storage trees, active playlists, and third-party provider credentials.
  - Stream info stats overlay layout adjusting padding dynamically to prevent collision with the options sheet.
  - Permissions audit removing unused `WRITE_EPG_DATA`, `READ_MEDIA_VIDEO`, and `READ_MEDIA_AUDIO` declarations.

## Install

1. Prefer uninstall only if switching signing keys; otherwise update in place.
2. Verify APK SHA-256 against the release page.
3. First launch may rebuild the library index after an upgrade.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
