# AI Architectural Decisions

## ADR-001 — Preserve the single TV baseline during architecture work

**Status:** Proposed for review — Phase 1, 2026-09-19.

The protected baseline is `consolidated-project-audit` at `3a24e277f2fd1129973caf0cc37ba38a7ed8f0db`. No alternate branch or stash is to be merged, cherry-picked, applied, deleted, or rewritten as part of migration planning.

The current application remains the TV reference implementation. A future mobile product must reuse business/data/playback behavior without changing TV navigation, focus, remote controls, player lifecycle, Room migrations, recording behavior, or startup behavior.

## ADR-002 — Contract-first, minimum modularization

Do not create modules or move files until contracts are reviewed. The first eventual module should contain only stable, tested, platform-light domain/policy/parser code. A second shared data module is optional and justified only by actual reuse. Playback receives its own module only after a proven session boundary. TV/mobile application modules are created only once mobile presentation exists.

Avoid modules that merely mirror package names. Shared contracts cannot depend on Compose, TV Material, key codes, routes, `PlayerView`, or raw Media3 objects.

## ADR-003 — Playback is an adapter boundary, not a direct PlayerManager move

Future UI talks to `PlaybackController`/`PlaybackSession` exposing domain playback state and commands. Media3, decoder budget, audio focus, retry, headers, AFR, display mode, sync wrappers, preview, and multi-view remain behind implementation adapters. The existing `PlayerManager` and `PlayerViewModel` are too coupled for an initial split.

TV owns D-pad/remote actions, focus, Mini-EPG, and TV chrome. Mobile owns gestures and touch chrome. Both consume the same playback state/commands.

## ADR-004 — One logical Room design, explicit product policy

Room schema ownership remains centralized at version 17. Future applications should consume the same logical entities, migrations, backup format, and database contract unless a deliberate product decision requires separate storage. Database filename, application IDs, migration packaging, and upgrade behavior must be decided before app split; no schema 18 work is part of this phase.

## ADR-005 — Platform adapters around Android-bound services

Credentials, billing, WorkManager, recordings, Settings/DataStore, Watch Next, notifications, storage, and application startup need contracts, but their Android implementations remain platform adapters. `BillingGateway` currently accepts `Activity`/`Context`; this is retained behind an adapter until a platform-neutral purchase intent/result boundary is designed.

## ADR-006 — Alternate histories are recovery references only

`b48cbc5` on `arena/01a043cb-novaiptv` is local-only relative to all remotes and contains Home/FocusKit work. `feature/home-recommendations` and `arena/01a043a2-novaiptv` contain divergent For You history; `refs/stash` contains a Windows backup. They may inform historical investigation but are not part of the protected baseline and must not be automatically integrated.

## ADR-007 — First extraction is a parser boundary, not a domain rewrite

**Status:** Implemented for review — Phase 2.

`:core-import` is the smallest useful first shared module. It owns the streaming M3U parser, parser DTOs, stable IDs, numbering, headers, VOD classification, artwork/title-derived fields, and pure supporting logic. It depends on Kotlin/JVM and Okio only. It does not depend on Android, Compose, TV Material, Room, Media3, repositories, or UI.

`:app` owns the DTO-to-`Channel`/`VodItem` mapper and import persistence. The old `app` parser was removed, leaving one authoritative implementation. The existing parser tests and focused fixtures now live in `:core-import`; application-domain mapping remains in `:app`. The module boundary and DTO ownership require architect review before further extraction.

## ADR-008 — Search is a lane, never a join or an OR

**Status:** Implemented 2026-09-20, pending `./gradlew` verification.

**Decision.** Every catalog or EPG search statement in this codebase must be written as

```sql
pk IN (SELECT rowid FROM <fts_table> WHERE <column> MATCH :match)
```

with an explicit `LIMIT`, and it must take the whole browsing scope
(`playlistId IN (:playlistIds)`) rather than one playlist at a time.

Forbidden in any search path:

- `JOIN <fts> ON t.pk = fts.rowid … WHERE … MATCH ?` — the planner may drive from the content
  table and probe the FTS b-tree once per catalog row;
- `OR`-ing two indexed predicates (FTS arm + `LIKE '%…%'` override arm) in one statement;
- `UNION` between search arms (temp-B-tree de-duplication before `LIMIT`);
- `COUNT(*)` over a join-shaped search predicate;
- joining `programs` into catalog search.

**Rationale.** Measured on a 60k-channel / 57k-VOD / 1.44M-programme database
(`docs/SEARCH_PERFORMANCE_2026-09-20.md`):

| shape | result |
|---|---|
| `FROM vod JOIN vod_fts … MATCH` | 260.9 ms at LIMIT 50, 2 450.3 ms at LIMIT 500, 4.8–7.2 s scope-wide |
| `pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)` | 0.6–3.1 ms |
| join-form `COUNT(*)` over channels | 21 950.8–22 066.3 ms |
| `UNION` of FTS + `LIKE '%q%'` arm | 3.4–22.4 ms per source plus temp B-tree sort |
| `observeGuideWindow` (LEFT JOIN + `COALESCE(NULLIF(...))` ordering) | 296.0 ms |

Only the lane shape keeps latency proportional to the number of matches. Everything else grows
with the library, which is what produced multi-second search on real catalogs.

**Consequences.** Ranking across lanes happens in Kotlin (provider name → local rename →
provider group), not in SQL. Preview rails are `LIMIT`-bounded; "See all" pages the same lane
through Paging 3 instead of raising the limit. Result counts, if added, must use the lane shape.
Persisting override-applied names inside the FTS index would remove the override lane, but it
needs a schema decision and is therefore out of scope while ADR-004 forbids schema 18 work.
