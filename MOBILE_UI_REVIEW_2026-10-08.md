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

---

## Verification (2026-10-08, later) — all fixes confirmed in `main` @ `8a9a9f4`

Independent source verification of the fix commit `8a9a9f4` ("fix(mobile): resolve audit findings
MR-1 through MR-8", 9 files, +94/-21, on top of `f8946c2`). Build evidence (89 test classes green,
lint 0 errors, debug+release assemble, on-device S22 checks) is the user's Gemini's; every code
claim below was re-checked by me against `origin/main`.

| ID | Verdict | Evidence in `8a9a9f4` |
|---|---|---|
| MR-1 | **CONFIRMED** | `playlistTypeLabel()` added to `SettingsLabels.kt` (all 5 `PlaylistType` entries → new `playlist_type_*` strings); 4 call sites replaced (`MobileSettingsScreen.kt:487,536,539` + `MobileSettingsComponents.kt:557`); imports added; **0** `.type.name` left under `ui/mobile` |
| MR-2 | **CONFIRMED** | `MobileStorageWidget` (`MobileSettingsComponents.kt:242-247`): `hasFree` guard → `usedRatio = 0f` when free space is unknown (no more false 100 % bar); track colour switches to `#5A5868` (the legend-dot grey) when `hasFree`; `rec_storage_free_unknown` shown in the else branch |
| MR-3 | **CONFIRMED** | `MobilePlayerScreen.kt:650-652`: announcement is now `multiview_fullscreen_exit` in landscape, `multiview_fullscreen` in portrait |
| MR-4 | **CONFIRMED** (+1 nit) | Portrait lock removed from `MainActivity.kt:65-67`; player dispose now restores `SCREEN_ORIENTATION_UNSPECIFIED` (`MobilePlayerScreen.kt:196`); manifest `fullUser` governs. **Nit:** the removal left `import android.content.pm.ActivityInfo` unused in `MainActivity.kt:7` (warning only, not an error) |
| MR-5 | **CONFIRMED** | **0** `Color(0xFFC9A36A)` left under `ui/mobile`; detail screen uses `novaColors().accent` + `inkOn(novaColors().accent)` for button ink (`MobileDetailScreen.kt:211,394,414-415,647-648`); swatch uses `colors.accent` (`MobileSettingsComponents.kt:456`); imports added |
| MR-6 | **CONFIRMED** | `role = Role.Button` on the VIP card (`:607-609`), theme sheet rows (`:426-429`), source sheet rows (`:533-536`); `Role` import added |
| MR-7 | **CONFIRMED** | Close `IconButton` with `contentDescription = mobile_live_preview_close` at `LivePreviewPane` top-start (`MobileLiveScreen.kt:365-378`), wired to `vm.releasePreview(); previewPlayer = null`. **Dismiss-stick analysis:** after release, the `LaunchedEffect(previewChannel?.id, previewAlive, tapToken)` re-runs, but `bindPreview` returns `currentPreviewPlayer()` (null once released; `returnLiveToPreview()` finds nothing because fullscreen is not active) → `previewPlayer` stays null → the pane stays collapsed. Re-tapping the same channel still restarts via `pendingTapId`/`tapToken` |
| MR-8 | **CLOSED** (folded into MR-2) | The widget UI never claimed an app-data segment (the claim existed only in the redesign report, not in the app). The MR-2 fix removes the misleading states (false 100 % bar, mismatched legend). No third segment added — acceptable; noted for a future storage redesign |

**No regressions found:** all 15 TV fixes still intact in `main` (inkOn, F-09 `onPreviewKeyEvent`,
brand-gold swatch, label mappers); all 8 new strings are referenced exactly once (no new orphans);
`strings.xml` carries both my 91 deletions and their additions without conflict.

**Bottom line:** the fix commit is clean, minimal (9 files, +94/-21), and every finding is resolved
as specified. One cosmetic nit (unused `ActivityInfo` import in `MainActivity.kt`) — safe to leave
or remove in a future cleanup.
