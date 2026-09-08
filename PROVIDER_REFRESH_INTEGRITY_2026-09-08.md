# Provider Refresh Integrity — 2026-09-08

**Branch:** `provider-refresh-integrity`

**Baseline:** `main` at `febb911` (search-index v13)

**Status:** implemented and locally verified; not merged into `main`

## Outcome

Provider refresh now uses explicit snapshot semantics:

- Successful Xtream Movies and Series list calls are authoritative, including valid empty lists.
- If either list call fails, Vesper preserves the complete last-known-good Movies/Series catalog.
- A wholly empty import remains rejected as unusable, protecting the full local library from a broken provider response.
- Episodes belonging to a series removed by a successful catalog refresh are deleted before the VOD rows are replaced.
- A successful series-detail response replaces that series' episode list exactly, including a zero-episode response.
- Poster or metadata enrichment does not claim to have fetched episodes and therefore preserves the episode cache.
- Existing episode playback progress is retained when refreshed episode metadata is written.
- VOD detail and episode replacement now share one Room transaction.

No Room schema change or migration is required.

## Why the API changed

`PlaylistRepository.saveVodDetails` now accepts nullable episode data:

- `null` means the caller did not fetch episode details, so existing rows are preserved.
- a non-null list means a successful exact provider snapshot; an empty list clears stale rows.

This prevents artwork-only enrichment from accidentally deleting valid episodes while fixing the old successful-empty response bug.

## Regression coverage

- `CatalogRefreshPolicyTest`: success/failure replacement decision, successful empty response, retained and removed IDs.
- `EpisodeRefreshDaoTest`: exact replacement, empty replacement, removed-series cleanup, and playback-progress preservation.

## Local verification

- `:app:testDebugUnitTest` — **206 tests passed**
- emulator instrumentation — **23 tests passed** on `emulator-5554`
- `:app:lintDebug` — passed
- `:app:assembleDebug` — passed
- `:app:assembleSmoke` with R8 — passed
- `:app:assembleBenchmark` — passed
- `:app:assembleRelease` with R8 — passed
- signed release verification — passed for `studio.vesper.player`, version `1.0.5 (5)`

## Suggested field check

1. Open a series that has episodes and play briefly so progress is saved.
2. Refresh the playlist and reopen the series; its episode list and progress should remain.
3. If a provider removes a series, refreshing must remove it and its cached episodes without affecting retained series.
4. If the provider is temporarily unreachable, refresh should fail or report retained Movies/Series rather than emptying the previous catalog.
