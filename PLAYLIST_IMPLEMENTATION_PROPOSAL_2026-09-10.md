# Playlist implementation proposal — 2026-09-10

Status: researched proposal; Stage A is implemented in the current working tree. Application baseline: `0e85116`; documentation
baseline: `1867a7d`. This supplements the verified consolidated audit; it does not reopen completed
playlist work. Online references were consulted on 2026-09-10. Product decisions below are proposed
Vesper behavior, not claims about another application's internal implementation.

Implementation progress on 2026-09-10:

- Completed in the current working tree: per-source refresh intervals, bounded failure retries,
  separate remote/local scheduling constraints, and startup retry coordination.
- Completed in the current working tree: source rename and endpoint editing, browsing inclusion,
  automatic-update controls, ordering, Room schema 15 migration, and backup version 6 support.
- Pending: the virtual combined-library / Playlist Merge stage and phone-assisted setup prototype.

The baseline hashes above remain the last committed reference points; this progress list describes
uncommitted implementation work and must be replaced with commit hashes when the slice is committed.

## 1. Direction

Build source management first, a virtual combined library second, and phone-assisted setup third.
Reuse Kotlin, Compose for TV, Room 2.7.2, Paging 3, DataStore, WorkManager, OkHttp/Retrofit, the
existing password vault, and Media3. No framework upgrade is required for these first two stages.

The useful product pattern is a source list with clear identity and management actions. iMPlayer's
official site demonstrates the separate convenience of managing playlists and settings from another
device. Its cloud dashboard does not establish how Vesper should store or transport credentials;
our initial source manager stays local. [iMPlayer](https://implayer.tv/)

Use Vesper's existing TV components and explicit remote focus behavior. Android's TV Compose
documentation supports using TV-specific controls rather than assuming phone widgets behave well
on a remote. [Compose for TV](https://developer.android.com/training/tv/playback/compose)

## 2. Existing functionality to reuse

Source inspection for this proposal:

| File | Existing behavior / consequence |
|---|---|
| `ui/playlist/AddPlaylistScreen.kt` | M3U URL, Xtream, and file chooser already exist. URL/account forms retain values while displayed. File selection imports immediately with a default name. |
| `ui/settings/SettingsComponents.kt`, `PlaylistsPane` | Source name/type/host/last-update, active marker, Use, channel editor, provider status, refresh, delete already exist. |
| `data/playlist/PlaylistImporter.kt`, `importXtream` | Matches an existing normalized portal + username and reuses its playlist ID. M3U/file creation normally generates a new ID. |
| `data/playlist/M3uParser.kt` | M3U item IDs include the playlist ID and a key derived from URL/name. Changing URLs/names can change identity. |
| `data/playlist/PlaylistRepository.kt`, `saveImported` | Preserves state using existing IDs and stream/name matching; performs catalog writes in a Room transaction. Vault writes precede that transaction. |
| `data/playlist/PlaylistUpdateWorker.kt` | One global 12-hour schedule; `updateIntervalHours` is not used here. `runCatching { importer.refresh(pl) }` wraps a returned `Result`, so an ordinary returned failure is not handled by its outer `onFailure`; the worker returns success. |
| `data/local/dao/Daos.kt` | Playlist list sorts by name; raw paging queries observe specific tables. Playlist upsert uses `OnConflictStrategy.REPLACE`. |
| `domain/model/Models.kt` | Source types are M3U, XTREAM, FILE. `autoUpdate` already exists; it is not a source-visibility switch. |
| `data/backup/BackupManager.kt` | Backup format version 5. New source preferences and saved libraries require a compatible extension and restore mapping. |

The worker observations are newly detailed static findings within the audit's background-worker
validation gap. Reproduce them with targeted tests before applying a fix. They do not invalidate
earlier manual import/refresh verification.

## 3. Stage A: source management

### User flow

Settings → Sources shows a focused list. Selecting a source opens a detail panel with name, source
type, host, content counts, last successful refresh, and current refresh status.

Actions: Use, Edit, Refresh, Include in browsing, Automatic refresh, Move up/down, Replace file/source,
and Delete. Move up/down must work with a D-pad; drag-and-drop is optional. Restore focus to the
source ID after an action. On narrow screens use a vertical layout rather than a row of many buttons.

Adding a source uses: choose type → enter details/select file → validate → review → save.
Local playlist files receive an editable name, initially suggested from document metadata.
Show import counts and useful fixed error messages. Keep a failed form open with entered values.
Mask password fields and keep newly entered secrets in memory rather than saved instance state.
Suppress duplicate submissions while validation/save is running.

### Data and behavior

- Keep existing playlist IDs stable for edits to the same provider/account. Add source ordering,
  browsing inclusion, and configuration revision fields through a migration after schema 14.
  Default existing sources to included; initialize order from the existing displayed order.
- Preserve existing automatic-refresh preference and interval; do not conflate them with inclusion.
- Label the browsing toggle clearly: excluded sources disappear from Home/search/Guide/combined
  libraries and stop routine catalog refresh, while existing recordings and their files remain
  accessible. Existing scheduled/running recordings remain honored. Changing this recording policy
  would require a separate explicit action.
- If every source is excluded, show a Manage Sources empty state; do not silently enable one.
- A name-only change is local metadata work and must not fetch or replace the catalog.
- Endpoint/account edits validate before becoming active. Defer source credential/endpoint changes
  while that source has an active recording, with a clear explanation.

### Safe edits and replacement

Refactor import into fetch/parse candidate and commit candidate operations while preserving existing
parser, snapshot, redaction, and state-reconciliation policies. Store large candidates in bounded
app-private staging storage if necessary. Do not hold a database transaction open during network IO.

Use a per-source coordinator plus a persisted configuration revision. Before committing, verify the
source still exists and the revision matches. Stale refreshes must not restore a deleted source or
overwrite a newer edit. Manual refresh and scheduled refresh must share this coordination path.

Room and the password vault cannot participate in one shared transaction. For credential edits,
write and verify a new versioned vault entry first, then atomically switch the source's credential
reference with its catalog/configuration. Retain the old reference until success; clean unused
staged secrets after recovery. Adapt credential readers to use that reference and invalidate their
cached credentials after a successful change. Do not simply overwrite the active password before
a potentially failing database transaction.

Distinguish updating the same source from changing to a different provider. Xtream stream IDs
belong to an account/provider, so coincidentally equal numeric IDs are not evidence of a match.
M3U URL changes can also change item IDs. For a different provider, initially add it as a new source
and retain the old source until the user removes it. Offer state transfer only after an explicit,
reviewable mapping exists. Never promise full favorite/history/recording preservation by name alone.

### Duplicate detection

Reuse current Xtream matching, with a visible choice to update the existing source or cancel.
For M3U URLs compare a carefully normalized URL without stripping token/query parameters or changing
case-sensitive path components. For files compare document URIs; filename equality alone is not
identity. Detection is advisory: allow an explicit separate copy if the user wants one.

### Background work

Use named work per source and a single coordinated execution path for manual/scheduled refresh.
Use network constraints only for network sources; local documents may come from cloud document
providers and need a useful unavailable/retry path. Apply per-source update intervals, bounded
retry for transient failures, and non-retryable handling for invalid credentials/invalid input.
Inspect the importer's returned `Result` directly; propagate coroutine cancellation and cancel
active HTTP calls. Work cancellation alone cannot guarantee that a late database write stops.
Android documents both unique work and best-effort cancellation, which is why the revision guard
above is necessary. [WorkManager](https://developer.android.com/reference/androidx/work/WorkManager.html),
[Managing work](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work)

Keep the previous worker class compatible long enough to reconcile/cancel old global jobs on upgrade.
Do not launch duplicate refreshes from periodic work and an unrelated startup request.

## 4. Stage B: Playlist Merge as a saved library

User flow: Sources → Create combined library → select sources → arrange source priority → name → save.
Home offers the saved library alongside individual sources. Inside it, a source filter can show All
selected sources or one member. Start with Live/Movies/Series; include Guide/search/favorites/history
integration in acceptance criteria before declaring this feature complete.

Proposed entities:

```text
Library(id, name)
LibrarySource(libraryId, playlistId, position)
BrowsingScope = SingleSource(id) | CombinedLibrary(id)
```

Keep content rows owned by their original playlist. Membership expresses which sources are visible;
it does not copy streams, credentials, or full catalogs. Room supports a cross-reference table for
many-to-many relationships and explicit SQL joins when needed.
[Room relationships](https://developer.android.com/training/data-storage/room/relationships/many-to-many)

Use parameterized Room queries and PagingSource for merged results. Avoid loading every source's
catalog into Kotlin and concatenating lists. Include membership/source tables in raw-query
invalidation dependencies, or rebuild the Pager when scope membership changes. Keep FTS search,
hidden filters, parental rules, and deterministic tie-breakers active in every scope.
[Room RawQuery](https://developer.android.com/reference/androidx/room/RawQuery)

Before introducing membership foreign keys, replace the current playlist `INSERT OR REPLACE`
upsert with an update-preserving operation. A replace deletes/reinserts the parent; cascading
membership deletion would silently empty saved libraries during refresh. Test that exact case.
Restrict cascades to membership metadata; never cascade source deletion into recorded files.
[Room foreign keys](https://developer.android.com/reference/androidx/room/ForeignKey)

### Initial merge rules

| Concern | Proposed rule |
|---|---|
| Two channels with the same name | Keep both with a source badge. Do not automatically collapse different feeds. |
| Two groups named Sports | Keep source-qualified identities, even if the display groups them under one heading. |
| Channel numbering | Preserve provider numbers; source badge resolves ambiguity. Cross-source renumbering is a separate option. |
| Default ordering | Library source order, then the source's existing provider/user order, then stable item ID. |
| Favorites/watch history | Reference original item IDs; show their union within the selected library. |
| EPG | Remains attached to each original source/channel. Matching tvg-id across providers does not merge ownership. |
| Playback/recording | Resolve credentials, headers, account limits, and scheduling using the selected item's original source. |
| Multiview | Resolve and count each tile against its provider; the library itself is not a provider. |
| Hidden/locked content | Apply original restrictions in every view, including source filters and search. |
| Source refresh failure | Retain that source's last good catalog and surface its status; other sources remain usable. |
| Remove a member | Removes membership only. Other sources and their user state remain intact. |
| Delete the saved library | Deletes library/membership metadata only. |
| Missing/disabled members | Show the remaining included members; show a repairable empty state when none remain. |

Integrate scope selection with DataStore without storing a library ID in the existing
`lastPlaylistId`. Keep single-source compatibility for deep links and existing settings. Adapt
`HomeViewModel`, repository queries, Guide, search, playback target resolution, and multiview
provider budgeting together. Current `credsFlow` captures credentials once; replace it with
revision-aware source resolution where edit/merged browsing requires it.

Extend backup after source/library schemas settle. Export membership and ordering, omit passwords,
and map old source IDs to restored source IDs before reconstructing libraries. Read existing v1–v5
backups with defaults. A document URI copied to another device does not transfer permission.

## 5. Stage C: file/media additions and phone-assisted setup

### Documents and media

Use Storage Access Framework `ACTION_OPEN_DOCUMENT` through the existing Activity Result API.
Keep persistable read access, validate it, and offer Locate file again if access is lost. Android
notes that persisted grants do not keep access after a document is moved or deleted. Handle TVs
without a document picker with an actionable message.
[Android document access](https://developer.android.com/training/data-storage/shared/documents-files)

Treat a standalone stream URL as a media item. An HLS `.m3u8` can describe a single stream or its
variants, so do not assume it is a channel catalog. Route supported standalone/local media through
Media3 and show actual playback errors for unsupported codecs. Device decoder support remains
relevant. [Media3 supported formats](https://developer.android.com/media/media3/exoplayer/supported-formats)

### QR setup: choose transport after a small prototype

Intended flow: open Pair on TV → scan QR on phone → enter source → confirm TV identity → approve on
TV → import. The session expires, accepts one transfer, and closes when Pair is dismissed. No
provider password appears in the QR or a URL query. A short numeric code must not be the sole
encryption secret; use established authenticated transport and rate-limited pairing.

There are two credible approaches with different costs:

| Approach | Benefit | Cost / decision |
|---|---|---|
| Vesper mobile app → TV over authenticated local TLS | Can pin a TV key learned from the QR, and keep credential transfer local | Requires the mobile app and a reviewed embedded server/transport implementation; test Fire TV and ordinary Android TV. Preferred first prototype using Vesper's existing phone support. |
| Phone browser → trusted HTTPS setup page + encrypted relay | Easy phone access and fewer direct-LAN browser dependencies | Adds a service, operations, metadata/privacy responsibilities, and an independently reviewed end-to-end pairing design. Requires a separate product decision. |

A plain local HTTP form exposes credentials on the network. A self-signed HTTPS page typically
creates browser trust problems; asking users to bypass certificate warnings is not a finished
pairing design. Browser local-network permissions and secure-context rules also make a public
HTTPS-page-to-local-TV approach dependent on browser support.
[Chrome local-network access](https://developer.chrome.com/blog/local-network-access),
[W3C secure contexts](https://www.w3.org/TR/secure-contexts/)

Android NSD can assist discovery, but discovery does not authenticate the TV. Recheck target-SDK
local-network permission behavior when implementing. Google Nearby Connections provides encrypted
device communication, but compatibility/dependency requirements must be tested before selecting it
for every supported TV. QR encoding can use ZXing core, subject to dependency/license review.
[Android NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd),
[Android LAN permissions](https://developer.android.com/privacy-and-security/local-network-permission),
[Nearby Connections](https://developers.google.com/nearby/connections/overview),
[ZXing](https://github.com/zxing/zxing)

## 6. Delivery and acceptance

1. Source-manager foundation: migrate metadata, local rename/order/inclusion controls, file naming,
   duplicate-source prompts. Test migration defaults, D-pad focus, and all-excluded state.
2. Source-edit and refresh integrity: staged validation/credential revision, common refresh
   coordination, per-source intervals, returned-failure handling. Test wrong password, failed
   database commit, process death, edit versus refresh, and delete versus refresh with fake providers.
3. Combined library: membership model, paged queries, UI scope/filter, Guide/search/history,
   original-source playback and multiview budgets. Test two providers reusing identical stream IDs,
   refresh without lost membership, source deletion, PIN restrictions, and backup restoration.
4. Scale: use deterministic 10k/50k combined catalogs and real low-RAM measurements. Check SQL plans,
   paging invalidation and focus; do not regenerate baseline profiles until changed hot paths justify it.
5. Standalone media, then a separate pairing prototype and transport decision.

Use existing tests and policies as regression coverage. Add tests for the new failure boundaries;
do not repeat the closed implementations from the consolidated audit. Hardware tests of existing
recording recovery remain separate release validation and do not become source-management rewrites.

This document is the deliverable for the research request. It authorizes no deployment, subscription
change, new cloud service, or application implementation by itself.
