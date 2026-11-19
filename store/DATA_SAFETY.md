# Play Console — Data Safety working draft

**Not legal advice.** Match every answer to the current release, app behavior, and [published privacy policy](https://r766746.github.io/vesper-website/privacy.html). This draft records optional future subscription disclosures as well as the free release; it is **not** a submission checklist without release-specific review. Archived audits and review findings are excluded from current release decisions unless explicitly requested.

App: **Vesper** · `studio.vesper.player` · no in-app Vesper account · no ads. Version 1.0.9 is free; subscription support is not available in that release. Do not claim that purchase data is collected for 1.0.9.

## Data handling

| Type | Handling | Purpose |
|---|---|---|
| Watch history and favorites | On device only; not shared | App functionality |
| Playlist URLs and Xtream username | On device; sent to the user's provider when they connect/play/import | App functionality |
| Xtream / optional OpenSubtitles passwords | On device (vault when possible); sent to the relevant provider only when used | App functionality |
| Purchase history and anonymous app user identifier | Not applicable to free 1.0.9. If subscription support is enabled, review the current Google Play Billing and RevenueCat data flows before submission | Future subscription functionality |
| Device or other IDs | Not collected by Vesper | — |
| Crash logs | No third-party crash reporter in v1 | — |

Optional, only when a user uses artwork, trailers, or subtitles, metadata lookups may send titles, TMDB IDs, and IP address to TMDB, iTunes Search, Wikipedia, TVMaze, OMDb, OpenSubtitles, or YouTube. User IPTV hosts may use HTTP; this is disclosed in the privacy policy.

Recordings remain in the folder the user selects. In-app backup export omits passwords by default. Android Auto Backup of the library is disabled.

## Permissions & Flavor Scope

| Permission | Flavor | Purpose & Scope |
|---|---|---|
| `MANAGE_EXTERNAL_STORAGE` | `tv` only | Android TV devices lack the system `DocumentsUI` document picker. The TV flavor provides an in-app file browser so users can export and restore backup JSON files to/from local storage or connected USB drives. On Android 11+ (API 30+), direct file access requires `MANAGE_EXTERNAL_STORAGE`. It is requested at runtime only within the backup/restore dialogs when no system picker is present. |
| Standard Storage / SAF | `phone` | The phone flavor relies strictly on the Android Storage Access Framework (SAF) system document picker (`ACTION_OPEN_DOCUMENT`, `ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`). It does not declare or request `MANAGE_EXTERNAL_STORAGE`. |
| `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` | All (Android 13+) | The Local Media screen lists the user's own video and audio files on the device or a connected USB drive so they can be played in Vesper. Requested at runtime only when the user opens Local Media. Files are read on the device for playback only; nothing is uploaded or shared. Android 12 and lower use `READ_EXTERNAL_STORAGE` (max SDK 32) for the same screen. |
| Unused permissions removed | All | `WRITE_EPG_DATA` is not declared. |

## Future subscription review

If subscriptions become available, re-check the live SDK configuration and Play Console form. The privacy policy describes Google Play and RevenueCat processing when subscription support is enabled. Verify collection, sharing/service-provider status, purposes, retention/deletion, and payment-data handling from current integrations; do not reuse old answers without validation.

## PIN

The household lock uses a salted hash. Do not describe it as an encrypted identity.
