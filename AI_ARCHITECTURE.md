# Vesper Architecture Contract (Phase 1)

Status: Phase 2 extraction complete; awaiting review before another production extraction.
Baseline: `consolidated-project-audit` at `3a24e277f2fd1129973caf0cc37ba38a7ed8f0db`; clean and synchronized with `origin/consolidated-project-audit`.

## Current architecture

One Android application module (`:app`) plus `:baselineprofile`. Compose UI, Hilt, Room schema 18, DataStore, Retrofit/OkHttp/Moshi, Media3, WorkManager, recordings, EPG, playlist/import/provider logic all live in `:app`, separated by packages but not Gradle boundaries. The current TV experience is the protected reference implementation.

## Target shape

```text
shared core/data contracts and implementations
              |
       +------+------+
       |             |
    app-tv       app-mobile
   TV/D-pad       touch/adaptive
```

The target is two presentations over one business/data/playback system, not two copies of the application. Application IDs and Play targeting remain deferred.

## Contract rules

- Contracts must expose domain values, not Compose, `PlayerView`, `ExoPlayer`, TV key codes, or screen routes.
- `Flow` is for continuously observed state; `StateFlow` is for hot state with an explicit initial value; suspend functions are for commands/point reads.
- Implementations own dispatchers and serialization. Callers must not assume Room, Main, or IO threads.
- Errors are typed where recovery differs (not-found, authentication, provider, storage, conflict, unavailable); unexpected failures remain exceptions at the implementation boundary and are redacted before UI display.
- No shared module may depend on `app-tv`, `app-mobile`, Compose TV, or application resources.

## Proposed contracts

Package proposals use `com.nova.iptv.core.contract` until modules exist.

### `PlaybackSession` / `PlaybackController`

`PlaybackSession` exposes immutable `PlaybackState` (target, playing, buffering, position, duration, live/seekable, tracks, audio/subtitle offsets, error) and player events as `Flow`. `PlaybackController` commands include `play(target, options)`, `pause`, `resume`, `stop`, `seek`, `selectTrack`, `setAudioDelay`, `setSubtitleDelay`, `retry`, `setPlaybackSpeed`, and lifecycle attach/detach. Preview and multi-view should be separate session handles or a controlled `PlaybackSurface` capability, never exposed as raw players.

No Android UI types. A platform implementation may use Context, Media3, audio focus, display APIs, and decoder budgets. UI owns controls, focus, gestures, remote keys, PiP requests, and screen composition. TV and mobile consume the same state/commands with different controls. The application/session owner releases it; implementation work is serialized on the required player thread. Existing `PlayerManager` can sit behind an adapter later, but not unchanged as the contract itself.

### `PlaylistCatalog`

Responsibilities: observe playlists/scopes, query channels/groups/VOD/series, resolve individual playable records, import/refresh/delete, favorites/hidden/overrides/order/virtual groups, and expose paging streams. Inputs are playlist/scope IDs, filters, sort, query, and pagination parameters. Outputs are domain models, `Flow`, `PagingData`, or suspend results. No UI or TV behavior. Current `PlaylistRepository` can initially implement an adapter unchanged; its broad responsibilities are a migration risk.

### `EpgAccess`

Responsibilities: now/next, guide windows, title search, source management, ingestion, matching, assignment, pruning, and diagnostics. Uses domain `Program`/`EpgSource`; observations are `Flow`, commands are suspend. No UI; parser/matcher can be pure while ingestion remains Android/Room/network-backed. Current `EpgRepository` can sit behind an adapter, but its Context, Room, settings, recording, and worker coupling must remain internal.

### `SettingsAccess`

Exposes `StateFlow<AppSettings>` plus atomic suspend `update`, reset, and narrowly scoped policy/preferences operations. It must not expose DataStore or vault internals. Storage is Android-specific; the contract is not UI-specific. TV-only remote mappings remain a TV policy namespace, while shared playback/catalog settings remain common. Current `SettingsRepository` can be adapted, with care around its process scope and credential writes.

### `CredentialStore`

Operations: `get(sourceId, kind)`, `put`, `delete`, and migration/status results. Values never appear in route JSON, Room entities, logs, errors, or ordinary backups. Android implementation owns Keystore/EncryptedSharedPreferences and migration fallback. No UI or TV dependency. Current `PasswordVault` can sit behind it unchanged through an adapter; schema 6→7 and fallback semantics are high risk.

### `EntitlementAccess`

Exposes entitlement/offering `StateFlow`, `refresh`, `purchase`, `restore`, and a platform-neutral feature decision. Activity/context-bound purchase or subscription-management calls belong in an application adapter, not the shared policy. Current `BillingGateway` is vendor-neutral in intent but not platform-neutral because it accepts `Activity`/`Context`; retain it behind an adapter initially.

### `RecordingScheduler`

Commands: schedule programme/manual/recurring/series recording, cancel/stop, reschedule, reconcile; observations: recordings/rules/status as `Flow`; point reads are suspend. Domain errors distinguish conflict, unavailable channel, storage, permission, and invalid interval. Android WorkManager, alarms, foreground service, storage, notifications, and Context remain implementation details. Current `RecordingRepository` can sit behind an adapter unchanged; do not alter recording behavior in this phase.

### `ProviderSourceAccess`

Provider-neutral source operations cover authenticate, catalog fetch, EPG fetch, stream-link resolution, account health, and capability/error results. Xtream and Stalker implementations remain provider-specific. No UI. Credential material is supplied through a secure resolver, never stored in provider DTOs. Current Retrofit APIs, `StalkerPortalClient`, and `StreamResolver` can be wrapped incrementally.

### `CatalogSearch`

Inputs: scope, query, kind, filters, sort, and limit/page; outputs: typed `Flow<PagingData<SearchHit>>` or suspend suggestions. Search must not require Compose or a route. Current repository search and TV global search can initially remain behind an adapter. Android TV `ContentProvider` publication is an app-TV adapter, not the shared search contract.

## Responsibility classification

`PlayerViewModel` currently mixes shared playback (bind/play state, seek, retry, tracks), shared domain (catalog lookup, catch-up target construction, recording retention, episode queue), TV presentation (numeric zap, D-pad/remote actions, Mini-EPG focus and contextual actions), and future mobile presentation (none should be copied from it; touch gestures belong in mobile UI). It should not be split until contracts and tests exist.

## Data and UI boundaries

Shared: models, policies, parsers, provider protocols, repository contracts, storage/network/player implementations, recording/EPG/catalog domain behavior.

TV: `FocusKit`, `TvTextField` D-pad mode, TV Material theme, `NovaNavHost` TV key interception, TV home/guide/player/settings/recordings, Mini-EPG remote behavior, Watch Next/Leanback metadata, TV manifest and baseline profile.

Mobile: future touch navigation, adaptive layouts, mobile forms/search, gestures, touch player chrome, phone/tablet orientation and window-size behavior.

Mixed and requiring later refactoring: `MainActivity`, `NovaApplication`, `NovaNavHost`, `Destinations`, all large ViewModels, `PlayerScreen`, `HomeScreen`, `GuideScreen`, `VodScreens`, `SettingsScreen`, and repository implementations.

## Phase 2 extraction checkpoint

`:core-import` is now the first shared module. It contains the platform-free streaming M3U parser and parser DTOs. `:app` depends on it through a small domain mapper; the old parser implementation was removed, so there is one authoritative parser. The module depends only on Kotlin/JVM and Okio and does not depend on Android, Compose, TV, Room, Media3, repositories, or UI. The existing M3U parser tests and three focused fixtures now live in `:core-import`; no parser coverage remains in `:app`.

## Minimum eventual modules

The minimum useful sequence is:

1. Keep `:app` and `:baselineprofile` unchanged while contracts are introduced/documented.
2. `:core-domain` only when pure models/policies/parser contracts have stable tests and no UI/platform dependencies.
3. Optional `:core-data` only when playlist/EPG/settings/credential/recording contracts demonstrate real reuse; it may contain shared Android infrastructure and must not depend on presentation.
4. Optional `:core-playback` only after an explicit session boundary is proven around Media3.
5. `:app-tv` and `:app-mobile` only when a real mobile presentation exists.

Do not create one module per package. `:core-network`, `:core-database`, and separate parser/EPG/settings modules are not justified yet.
