# Architect Review — Phase 1 Contracts

**Status:** Awaiting human architect review  
**Scope:** Phase 2 first shared-core extraction; no TV/mobile modules or high-risk production refactoring.

## Review target

Approve or revise the proposed boundaries in `AI_ARCHITECTURE.md` before implementation begins:

1. `PlaybackSession` / `PlaybackController` hides Media3 and `PlayerManager` details.
2. `PlaylistCatalog`, `EpgAccess`, `SettingsAccess`, `CredentialStore`, `EntitlementAccess`, `RecordingScheduler`, `ProviderSourceAccess`, and `CatalogSearch` expose domain contracts rather than UI/data implementation details.
3. TV owns D-pad/focus/navigation/player chrome/Watch Next/Leanback behavior.
4. Mobile will own touch navigation, adaptive layouts, gestures, and touch player controls.
5. The minimum eventual module path is contract-first, then optional `core-domain`, optional `core-data`, optional `core-playback`, and finally `app-tv`/`app-mobile`.
6. Room remains a shared logical schema, currently version 17; schema 18 is deferred.

## Phase 2 result

Created `:core-import` and moved the single authoritative streaming M3U parser into it. The module owns parser DTOs and pure supporting behavior; `:app` owns the mapper into existing domain models and persistence. `M3uParserTest` and its focused fixtures now live in `:core-import` and pass. No parser duplicate remains.

## Explicit non-goals

- No `app-tv` or `app-mobile` module
- No PlayerManager split
- No Room changes
- No recording changes
- No EPG offset work
- No mobile UI
- No application IDs or Play Store changes
- No integration of alternate branches or stash refs

## Proposed first implementation after approval

The first implementation should be the lowest-risk meaningful extraction: pure, tested M3U parser/provider policy/domain code, selected only after a dependency check. It must preserve current parser behavior and run the existing targeted tests before and after extraction. No high-risk playback, Room, repository, or UI extraction should begin in the same change.

## Approval questions

- Are the contract names and package direction acceptable?
- Should `core-domain` include parser code, or should parsing remain in `:app` until a later `core-data` step?
- Is one optional `core-data` module preferable to separate network/database/settings modules?
- Should the future two applications share one database filename/storage design, or is product-level data isolation required?
- Which specific pure M3U/policy slice should be the first implementation checkpoint?
