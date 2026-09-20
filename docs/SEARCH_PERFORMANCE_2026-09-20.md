# Global search: root cause, architecture, and verification — 2026-09-20

Scope: `PlaylistRepository.kt`, `Daos.kt`, the search ViewModels, `MobileSearchScreen.kt`,
`MobileSearchCategoryScreen.kt`, `TvSearchProvider.kt`.
Branch reviewed: `consolidated-project-audit` @ `78eba9e` (tip).
Method: every claim below was measured by extracting the **shipped SQL** and running it in
SQLite against a Nova-shaped database (60k channels / 57k VOD / 1.44M programmes / 2.5k
overrides, WAL, 8 MB cache, `temp_store=FILE`). Harness and raw output: `/tmp/bench/`
(`make_db.py`, `bench_plans.py`, `bench_final.py`, `verify_shipped_sql.py`).

The performance problem was **not** the FTS index, the EPG table, or the Compose grid. It was
join order: three of the four search statements let SQLite drive from the catalog table and
probe the FTS b-tree once per catalog row, so latency scaled with the size of the library
instead of with the number of matches. Elastic search UI on top of that made it worse.

---

## 1. What the measurements show

### 1.1 The killer: how the VOD lane was written

Shipped (`VodDao.searchKind`, `VodDao.search`):

```sql
SELECT v.* FROM vod v
JOIN vod_fts fts ON v.pk = fts.rowid
WHERE v.playlistId = :playlistId AND v.kind = :kind AND vod_fts MATCH :q
LIMIT :limit
```

Query plan: `SEARCH v USING INDEX index_vod_kind (kind=?)` **then** `SCAN fts VIRTUAL TABLE`.
The planner chooses `vod` (all 34k movies of that playlist) as the outer loop and evaluates the
FTS predicate per row.

| shape | limit | measured (one playlist) |
|---|---|---|
| `FROM vod JOIN vod_fts` (shipped) | 50 | **260.9 ms** |
| `FROM vod JOIN vod_fts` (shipped) | 500 | **2 450.3 ms** |
| same, library scope (`playlistId IN (...)`, 3 sources) | 500 | **4 768.6 ms** (worst measured: 7 152.0 ms) |
| `WHERE v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)` | 30 | **0.6–3.1 ms** |

Commit `78eba9e` ("increase vod search limits to 500") multiplied the dominant cost by ~10 on
the exact screen where the user types.

### 1.2 Keystroke cost of the old pipeline

`searchAll` ran, **per playlist in scope**, four statements (`overrideMap` full read + channels
`searchResolved` limit 100 + movies 50 + series 50) with no shared statement, then
`.distinctBy{}.take(150)`. Tapping "More" re-ran the same work with `limit = 500`
(`searchCategory`). Measured on the synthetic catalog:

| statement | per source | scope (3 sources) |
|---|---|---|
| `searchResolved` (UNION + LEFT JOIN + `LIKE '%q%'`) | 3.4–22.4 ms | 33.4 ms |
| movies `searchKind(limit=50)` | ~200 ms | ~600 ms |
| series `searchKind(limit=50)` | ~200 ms | ~600 ms |
| **"More" (movies or series, `limit=500`)** | 0.4–2.5 s | **4.8–7.2 s** |

A desktop CPU does this in seconds; a mid-range phone with a cold cache is 2–4× slower, which
is the reported 10–15 s.

### 1.3 The `UNION` / `OR` / `LEFT JOIN` shapes

`ChannelDao.searchResolved` (now removed):

```sql
SELECT * FROM (
    SELECT c.* FROM channels c WHERE ... AND c.pk IN (SELECT rowid FROM channel_fts ...)
    UNION                                        -- ← de-duplicate the whole row, no index
    SELECT c.* FROM channels c JOIN channel_overrides o ... LIKE '%q%' ...
) ORDER BY groupName, name LIMIT :limit
```

Plan: `COMPOUND QUERY` → `UNION USING TEMP B-TREE` → `USE TEMP B-TREE FOR ORDER BY`.
`UNION` (not `UNION ALL`) materialises and sorts both arms over all 21 columns *before* `LIMIT`
can apply, and the override arm's leading-wildcard `LIKE` can never use an index.

`channelSearchClause` (still used by `pagedChannels`/`editableChannels`) embeds the same idea as
a nested `OR`:

```sql
AND ( c.pk IN (SELECT rowid FROM channel_fts WHERE channel_fts MATCH ?)
      OR c.id IN (SELECT channelId FROM channel_overrides WHERE displayName LIKE ? ...) )
```

Measured 34.7–49.1 ms and 4 278 rows materialised before the pager's first page — tolerable for
a paging-backed channel list, wrong for a per-keystroke search (see §5, follow-ups).

### 1.4 COUNT is the dangerous shape

The same join-form predicate with `COUNT(*)` instead of `LIMIT` cannot stop early:

```
SELECT COUNT(*) FROM channel_fts f JOIN channels c ON c.pk = f.rowid
WHERE f.name MATCH ? AND c.playlistId IN (?,?,?) AND c.hidden = 0
→ 21 950.8 ms / 22 066.3 ms     plan: SEARCH c USING INDEX index_channels_playlistId … SCAN f …
```

If a result-count badge is ever added to a category header, it must use the
`pk IN (SELECT rowid …)` shape (measured 6.2 ms for channels, 2.4 ms for VOD).

### 1.5 EPG was never in global search — and must stay out

- `SearchCatalogUseCase` injected `EpgRepository` and never used it (dead dependency).
- Guide/EPG search is a separate path: `program_fts` + a mandatory time window → measured
  **1.5 ms** scoped, **12.5 ms** even on 1.44M programmes.
- The expensive EPG statement is the **guide window** (`observeGuideWindow`):
  **296.0 ms**, plan `SEARCH c (playlistId)` → `SEARCH p (channelId)` → `LEFT JOIN overrides`
  → `USE TEMP B-TREE FOR ORDER BY`. That belongs to the Guide screen, not to search.

Keeping `programs` out of catalog search is a design invariant, not an optimisation: the same
join-form mistake applied to a multimillion-row EPG table is unrecoverable.

### 1.6 The UI was doing per-keystroke work

- `MobileSearchScreen` re-filtered the full result list three times *inside composition*
  (`results.filter { it.kind == ... }`), so every recomposition was O(3n).
- `MobileSearchCategoryViewModel` had **no debounce** and re-queried with `limit = 500`.
- Both search ViewModels combined `query` with `settings.settings`, and
  `browsingScopes()`. Any settings write (clock format, player preference) re-resolved the
  scope to the *same* value and `flatMapLatest` restarted the entire multi-second search.
- `MobileSearchScreen` showed "More" even when the rail held ≤ 20 items, and its empty-state
  branch order (`query.isBlank` → `results.isEmpty` → else) hid per-category empty states.
- `TvSearchProvider` (Android TV global search) ran two leading-wildcard `LIKE` scans
  (`channels.name LIKE '%q%'` UNION ALL `vod.title LIKE '%q%'`) on every keystroke.

---

## 2. The architecture now in the tree

### 2.1 One rule for every search statement

```
pk IN (SELECT rowid FROM <fts> WHERE <column> MATCH :match)
```

FTS match list first, rowid probe into the content table second. Cost grows with matches, never
with the catalog. Two corollaries:

1. Never write `JOIN <fts> ON t.pk = fts.rowid … WHERE … MATCH ?`.
2. Never OR two indexed predicates together in a search statement.

### 2.2 Lanes, not one mega-query

| category | lanes | limit |
|---|---|---|
| Live TV | `channel_fts.name MATCH` · `channel_fts.groupName MATCH` · `channel_overrides` LIKE | 30 · 10 · 20, merged and ranked in Kotlin (provider name → local rename → group) |
| Movies | `vod_fts.title MATCH` + `kind='MOVIE'` | 30 |
| Series | `vod_fts.title MATCH` + `kind='SERIES'` | 30 |

Lanes are separate statements so the planner can never fuse them into an OR, and so ranking is
explicit and testable. Overrides are read only for the ids that matched
(`byChannelIds`), not as a full-table `overrideMap` per source per keystroke.

### 2.3 Scope-wide statements

Every lane takes `playlistId IN (:playlistIds)`. A five-source library costs the same as a
single playlist: previously each lane ran once per source.

### 2.4 Progressive emission

`searchAll` emits three times per query — Live TV, then +Movies, then +Series. The first rail
paints in ~8 ms while the VOD lanes are still running, and a slow category can no longer block
the others (the old `coroutineScope { async × 4N }` awaited everything before the first frame).

### 2.5 Caching, debounce and cancellation

- `debounce(220 ms)` + `distinctUntilChanged` on the trimmed query, then `flatMapLatest`, so a
  superseded search is cancelled (Room's suspending queries propagate cancellation).
- Minimum query length 2: the FTS prefix indexes are `[2,3,4]`; shorter prefixes degrade to a
  term-list scan.
- The browsing scope is `distinctUntilChanged`, so unrelated settings writes no longer restart
  the search.
- `stateIn(WhileSubscribed(5 s))`: one upstream query per screen, shared across recompositions.
- The query is persisted in `SavedStateHandle`.

### 2.6 Pagination

The preview rails are capped (`LIMIT`, 30 per category). "See all" no longer loads 500 rows in
one statement: it streams the same FTS lane through Paging 3 (`searchCategoryPaged`), 30 rows
per page. Room appends `LIMIT/OFFSET`; its count query is 8–16 ms on the same lane.

Measured page cost, live lane: 7.1 ms at offset 0, 7.7 ms at offset 300. VOD lane: 2.9 ms and
4.4 ms. Pagination stays flat because the match list is bounded, not the table.

### 2.7 UI

`MobileSearchScreen` is stateless and receives `SearchUiState` with `live` / `movies` / `series`
already split (grouping happens once per emission in the ViewModel). Rails carry stable keys and
content types, the header owns the "See all" affordance, and loading / too-short / empty states
are explicit per state instead of being inferred from a flat list.

---

## 3. Files changed

| file | change |
|---|---|
| `data/local/dao/Daos.kt` | `ChannelDao.searchFtsByName`, `searchFtsByGroup`, `searchCursor` (TV provider; replaces `searchRaw`); removed `search`/`searchResolved`; `VodDao.searchFts` replaces `search`/`searchKind`; `ChannelOverrideDao.searchIds`; `ProgramDao.searchTitles` moved to the lane shape, removed `searchTitlesInPlaylists` |
| `data/playlist/PlaylistRepository.kt` | lane-based `searchAll` (progressive) / `searchCategory(limit)` / new `searchCategoryPaged`; `liveHitLane`, `vodHitLane`, `channelHit` helpers; search constants |
| `core-domain/.../CatalogSearch.kt` | `perCategoryLimit`/`limit` parameters + `DEFAULT_SEARCH_LIMIT`; documents the O(matches) contract |
| `domain/usecase/UseCases.kt` | dropped the dead `EpgRepository` dependency from `SearchCatalogUseCase`; limit pass-through |
| `ui/search/SearchScreen.kt` | `SearchViewModel`: stable scope, 220 ms debounce, min length 2, error isolation |
| `ui/mobile/search/MobileSearchViewModel.kt` | **new**: `SearchUiState`, debounce/cancel, grouped categories, `SavedStateHandle` |
| `ui/mobile/search/MobileSearchScreen.kt` | rewritten: state-driven rails, no filtering in composition, per-state empty/loading UI |
| `ui/mobile/search/MobileSearchCategoryViewModel.kt` | Paging 3 feed, stable scope, no 500-row load |
| `ui/mobile/search/MobileSearchCategoryScreen.kt` | `LazyPagingItems`, refresh/append load states, retry |
| `nav/MobileNavHost.kt` | new ViewModels + one `navigateToSearchHit` routing rule for rails and paged list |
| `data/search/TvSearchProvider.kt` | FTS lanes instead of two `LIKE '%q%'` scans |
| `res/values/strings.xml` | 16 `mobile_search_*` strings (the new screens no longer hard-code UI text) |

---

## 4. Verification

`verify_shipped_sql.py` extracts the SQL **from the Kotlin sources** (no retyping) and executes
it against the 60k/57k/1.44M database:

| shipped statement | rows | time | plan |
|---|---|---|---|
| live name lane | 30 | 7.5 ms | `SEARCH c USING INDEX index_channels_playlistId (playlistId=? AND rowid=?)` + `LIST SUBQUERY` + FTS |
| live group lane | 0 | 0.1 ms | same, group index |
| override lane | 30 | 0.2 ms | `SEARCH channel_overrides USING INDEX …playlistId` |
| movies lane | 30 | 3.1 ms | `SEARCH v USING INDEX index_vod_kind (kind=? AND rowid=?)` + `LIST SUBQUERY` + FTS |
| EPG lane (1.44M rows) | 30 | 12.5 ms | rowid probe + FTS |
| TV provider UNION | 30 | 0.8 ms | both arms rowid probes |
| **full 3-category keystroke** | | **12.3 ms** | no catalog sweep in any plan |

For comparison, the same database with the previous SQL: 260.9 ms / 2 450.3 ms (VOD, one
playlist), 4.8–7.2 s (VOD, scope, `limit=500`), 21.9–22.1 s (join-form `COUNT`).

Notes and limits of the evidence:

- Absolute numbers are a desktop CPU. What transfers is the **shape**: old statements are
  O(catalog) and change with library size; new ones are O(matches). Device numbers still need a
  profile/benchmark run on real hardware (the repo's own rule: never run
  `connectedDebugAndroidTest` on a configured field TV).
- The sandbox has no JDK/Android SDK, so the Kotlin changes were **not compiled** here. Static
  checks performed: every `db.<dao>().<method>()` call in `PlaylistRepository` resolves to a DAO
  method that exists; every call site of a changed signature (`SearchRoute`, `navigateToSearchHit`,
  `MobileScreen.detail/searchCategory`, `searchCategoryPaged`) matches its new declaration; every
  `R.string.` reference resolves to a resource in `strings.xml`; braces/parens balanced across all
  touched files; the shipped SQL executed for real. `./gradlew :app:assembleDebug` (or the repo's
  CI) is the remaining gate.
- `INSERT INTO channel_fts(channel_fts) VALUES('optimize')` after bulk import was **not** added:
  it measured ~0 benefit on this dataset (segments 188 → 188, lane 6.65 → 6.72 ms), and the
  Room-safe forms each need a compile/API check this environment cannot run. The dominant factor
  is join order, not segment count. Add it only if device profiling shows FTS b-tree overhead.

---

## 5. Follow-ups (in priority order)

1. **Index the effective (override-applied) names.** The preview rails resolve local renames,
   but the paged "See all" lane matches provider text only. Best practice is to stop searching
   two sources of truth: maintain a denormalised search text (or a dedicated FTS row) that
   contains the effective name/group whenever `channel_overrides` is written. That removes the
   override lane entirely and makes preview and paged results identical by construction. It needs
   a schema migration, which ADR-004 currently defers ("no schema 18 work in this phase"), plus a
   device test of the FTS/trigger interaction — so it is a deliberate follow-up, not a gap.
2. **`pagedChannels` / `editableChannels` search clause.** Same nested-`OR` + `LEFT JOIN`
   shape (measured 35–49 ms and a full materialisation before the first page). It is bounded by
   Paging 3 today, but it should be moved onto the lanes as well — the channel editor's search
   box currently pays that cost per page.
3. **Guide window query** (`observeGuideWindow`, 296 ms): the `LEFT JOIN channel_overrides` +
   `COALESCE(NULLIF(...))` ordering keeps it off every index. If the Guide ever feels slow on
   large lists, this is the statement to attack (e.g. resolve overrides in Kotlin after a
   bounded query, or index the resolved group).
4. **Result counts** in category headers are cheap (6.2 ms / 2.4 ms) *only* in the
   `IN (SELECT rowid …)` shape — never with `JOIN … COUNT(*)`.
5. **Repository hygiene at the branch tip:** `app/src/main/java/com/nova/iptv/data/playlist/PlaylistRepository.kt.bak`
   (1 464 lines of stale code inside the source tree), `crash_tv.txt` (9.8 MB device log) and
   `replace_textfield.ps1` are committed. The `.bak` file in particular invites future edits to
   a file that is not compiled.
6. **Guide search sanitizer.** `EpgRepositoryImpl.searchTitles` builds its match string as
   `query.trim().replace("\"", "") + "*"`. Stripping quotes is not enough for FTS syntax: typing
   `a OR b` in the guide searches with `OR` semantics, and other operators pass through. It should
   call `FtsSearchQuery.prefix(query)`, exactly like the catalog lanes, for one sanitizer and one
   behaviour across the app.
