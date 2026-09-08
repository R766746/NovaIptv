# Search index v13 implementation

## Decision

Keep the production database on Room 2.7.2 and FTS4 for this release.

Room-managed `@Fts5` is part of the new `androidx.room3` line. Moving Vesper to
Room 3 would also replace the current `SupportSQLiteDatabase` migration APIs and
database driver, making it a persistence-layer migration rather than a search
optimization. That risk is not justified immediately before the first release.

Official references:

- https://developer.android.com/training/data-storage/room/defining-data
- https://developer.android.com/jetpack/androidx/releases/room3

## Implemented

- Database schema 12 to 13 migration.
- `unicode61` tokenization for channel, programme, and VOD FTS tables.
- FTS4 prefix indexes for 2, 3, and 4-character type-ahead searches.
- Atomic rebuild of all three external-content FTS tables during migration.
- Live TV paging now searches provider channel names through `channel_fts`.
- VOD paging now searches titles through `vod_fts`.
- Channel editor and global search use FTS for provider names/groups while still
  finding locally overridden names and groups.
- User text is converted to a bounded, operator-safe, locale-independent prefix
  query. Punctuation cannot inject FTS operators or malformed expressions.

## Verification

- Unit tests cover query sanitation, Unicode, operator text, punctuation, and
  the eight-token work limit.
- `Migration12To13Test` upgrades a real schema-12 database, validates schema 13,
  confirms Unicode/title prefix matches, and confirms channel/programme/VOD rows
  survive the index rebuild.
- `CatalogSearchDaoTest` verifies provider Unicode search, local display-name
  search, local group search, and hidden-channel exclusion.

## Remaining field check

On a large real playlist, type two or more characters in Live TV and Movies.
Confirm results update promptly, locally renamed channels remain searchable, and
normal playback/navigation are unchanged. A low-RAM 50k/100k catalog timing run
is still useful before production but is not required for schema correctness.
