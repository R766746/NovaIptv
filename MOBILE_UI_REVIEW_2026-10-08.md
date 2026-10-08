# Vesper — Mobile UI Redesign Review (2026-10-08)

**Scope:** the mobile redesign merged into `main` (`f8946c2`): `MobileSettingsScreen.kt` (rewritten),
`MobileSettingsComponents.kt` (+644), `MobileHomeScreen.kt` (+184), `MobileLiveScreen.kt` (+40),
`MobileMoviesScreen.kt` / `MobileSeriesScreen.kt` (+10), `MobileDetailScreen.kt` (+464),
`MobilePlayerScreen.kt` (+33), `MobileTrailerOverlay.kt` (+2), `MainActivity.kt` (+4), `strings.xml` (+13).
**Method:** source review of the exact diff (`arena/35b7944d-novaiptv..main` before the branch reset).
Build, unit tests, lint (0 errors) and debug/release APKs were verified by the user's Gemini on a
Samsung Galaxy S22 — I could not run the app here; findings are source-grounded, not device-verified.
**Branch note:** `main` is now a single squashed commit containing the 15 TV fixes + both redesigns.
The session branch `arena/35b7944d-novaiptv` was reset onto `main` (`f8946c2`) — all prior work is
content-contained in `main` (verified: inkOn, all 9 label mappers, `@Composable display`, F-09
`onPreviewKeyEvent`, gold swatch, new strings all present).

## Verdict

The redesign is **solid engineering with strong visual craft** — tests, lint and both APK builds are
green, and the risky parts (orientation toggle, bottom sheets, preview lifecycle) are wired correctly.
No P0. **8 findings, all P1/P2** — one is the same raw-enum bug class we fixed on TV (MR-1), the rest
are polish: a legend mismatch, a static a11y label, dead code under the new portrait lock, token debt,
and missing button semantics.

## What is genuinely good — protect these

- **Layered poster fallback** (`MobilePosterFallback`, `MobileHomeScreen.kt:1432`): deterministic
  title-hashed gradient, `remember(title)`, watermark icon, bottom scrim + title chip. Reused by
  `MobileVodCard` (:1515) so home rails **and** the Movies/Series grids get zero blank cards
  (grid screens call `MobileVodCard` at `MobileMoviesScreen.kt:113` / `MobileSeriesScreen.kt:113`).
- **Bottom sheets apply + dismiss correctly** (`MobileSettingsScreen.kt:377-400`): source picker calls
  `onSelectPlaylist`, theme picker calls `onUpdate { copy(theme = …) }`.
- **Storage math is safe**: division guarded (`MobileSettingsComponents.kt:242`), `StatFs` off the main
  thread (`SettingsScreen.kt:199-200` `withContext(Dispatchers.IO)`).
- **No hardcoded prose** in the new UI — every label is a string resource (0 `Text("…")` literals).
- **Orientation lifecycle**: toggle flips `requestedOrientation` (`MobilePlayerScreen.kt:388-396`),
  icon reflects `LocalConfiguration` (:385), and `onDispose` restores portrait (:193-196). Manifest uses
  `fullUser` + `configChanges` (`AndroidManifest.xml:87-92`), so the activity is not recreated on
  rotation and `MainActivity`'s portrait lock (`:65-67`, `savedInstanceState == null`) never fights it.
- **Preview lifecycle**: `onDispose { vm.releasePreview() }` (`MobileLiveScreen.kt:160`); the pane
  collapses only when the preview is already dead (`:238`), so no hidden audio can leak.

## Findings

### MR-1 · P1 — Source picker badge renders raw enum constants (same bug class as TV F-02)
`MobileSettingsComponents.kt:539`: `MobileSettingsValueBadge(text = playlist.type.name, …)` prints
`M3U`, `XTREAM`, `FILE`, `STALKER`, `ONE_STREAM` — raw uppercase Kotlin constants
(`PlaylistType`, `PlaylistModels.kt:3`). Exactly the defect F-02 fixed on TV.
**Fix:** small label mapper with 5 new strings (M3U / Xtream / Local file / Stalker / 1-Stream).

### MR-2 · P2 — Storage widget: legend promises a segment the bar does not draw
`MobileSettingsComponents.kt:240-242`: `freeBytes ?: 0L` makes the bar read **100 % used** when free
space is unknown. The bar (:304-315) draws only the accent fill over a `#262432` background, but the
"free" legend dot (:338-343) uses a *different* grey (`#5A5868`) with no segment in the bar.
**Fix:** draw the remainder segment in the legend grey (or drop the dot); when `freeBytes == null`,
show an indeterminate/neutral bar instead of full.

### MR-3 · P2 — Fullscreen toggle has one static a11y label
`MobilePlayerScreen.kt:650`: `contentDescription = stringResource(R.string.multiview_fullscreen)`
("Full screen") for a button that both enters and exits fullscreen; the icon flips but the
announcement never changes.
**Fix:** two strings ("Enter fullscreen" / "Exit fullscreen"), or one "Toggle fullscreen".

### MR-4 · P2 — Portrait lock makes the new landscape grid branch dead code (product call)
`MainActivity.kt:65-67` force-locks portrait for all non-TV devices. The new
`GridCells.Adaptive(110.dp)` landscape branch (`MobileMoviesScreen.kt:92`, `MobileSeriesScreen.kt:92`)
is then unreachable except after a process-death restore in landscape.
**Fix (choose one):** drop the landscape branch, or relax the lock on catalog screens
(`SCREEN_ORIENTATION_FULL_SENSOR` there) — many users rotate phones to browse. The player's
fullscreen toggle keeps working either way.

### MR-5 · P2 — Token debt: 6 hardcoded `#C9A36A` literals + duplicated theme swatches
`MobileDetailScreen.kt:209, 392, 412, 645` (watchlist tint, genres, Play/Trailer buttons) and
`MobileSettingsComponents.kt:441` hardcode brand gold instead of `novaColors().accent`; the theme
picker (:397-400) hardcodes the four theme palettes, duplicating `paletteFor`. Mobile has no accent
picker today, so nothing user-visible breaks — but the moment mobile gains one, the gold CTAs will
refuse to follow it (same class as TV F-07).
**Fix:** replace literals with `novaColors().accent`; derive swatches from `paletteFor`.

### MR-6 · P2 — New tappable cards/rows have no button semantics
`MobileSettingsComponents.kt:589` (VIP card), `:414` (theme rows), `:518` (source rows) use plain
`Modifier.clickable` — TalkBack reads the text but never announces an actionable button.
**Fix:** `.semantics { role = Role.Button }` on each, or wrap in `Surface(onClick = …)`.

### MR-7 · P2 — No way to collapse the live preview once it starts
`MobileLiveScreen.kt:238`: `AnimatedVisibility(visible = previewPlayer != null && previewAlive &&
previewChannel != null)` — the pane expands on channel selection and collapses only when the preview
ends. The feature's headline benefit (full-height channel list) exists only before the first
selection; there is no stop/collapse control on the pane.
**Fix:** tapping the selected channel again (or a close button on `LivePreviewPane`) stops the
preview → pane collapses → list fills the screen.

### MR-8 · P2 — Report/code mismatch: "app data" storage segment does not exist
The storage widget shows recordings + free only (`MobileSettingsComponents.kt:304-356`); the
announced "app data, recordings, and free storage GB readouts" segment is not implemented.
**Fix:** implement the third segment or correct the copy.

## Checked and cleared (not bugs)

- **Detail-screen floating buttons vs status bar:** MainActivity hides system bars app-wide
  (`MainActivity.kt:141-144`, immersive, transient-by-swipe), so the buttons at `top = 16.dp`
  (`MobileDetailScreen.kt:154-160, 175-181`) do **not** overlap a persistent status bar; the 80 dp top
  scrim even keeps them legible during a transient swipe. Bottom content is likewise under a hidden
  nav bar. (Initially suspected — verified false.)
- **Orientation lock vs fullscreen toggle:** no conflict (see "good" above).
- **My 15 TV fixes inside the redesigned TV settings:** all present in `main` — 9 label-mapper
  call sites + fontScale %, `@Composable display` param, F-09 `onPreviewKeyEvent`, inkOn, gold swatch,
  new strings. `strings.xml` carries both my 91 deletions and their 13 additions; their green build
  proves no dangling references.
- **Preview audio leak:** none — collapse only happens after the VM released the player.

## Suggested order

1. MR-1 (raw enums — user-visible language bug, 5 strings + one mapper)
2. MR-6 (a11y roles — 3 one-line changes)
3. MR-3 (2 strings)
4. MR-2, MR-5 (small, mechanical)
5. MR-4 (product decision — needs your call), MR-7, MR-8
