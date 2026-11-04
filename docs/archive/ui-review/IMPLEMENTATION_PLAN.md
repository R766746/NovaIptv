# ARCHIVED — Vesper UI review tracker (historical; excluded from current audits)

> This tracker and its checkboxes are preserved only as history. Do not reopen its findings or use them to create tasks; current source, tests, `AGENTS.md`, and `STATUS.md` supersede it. Review only if the user explicitly requests this historical UI audit.


**Branch:** `arena/35b7944d-novaiptv` — rebased onto `main` @ `fc05d87` on 2026-10-07 so fixes land on the
current app code (310 Kotlin files). The rebase also removes the old "unrelated histories" PR blocker.
**Source of findings:** `UI_UX_DESIGN_REVIEW_2026-10-07.md` + `UI_UX_REVIEW_VERIFICATION_2026-10-07.md`
(14/16 verified; F-11 withdrawn, F-08 closed on device).
**Environment limit:** no JDK/Android SDK in this sandbox — changes are verified by source re-read,
**not** compiler-verified. Please build locally after pulling.

## Rules (so nothing is lost if the session stops)

1. One commit per fix, pushed immediately. Commit messages start with the finding ID.
2. This file is updated **in the same commit** as the fix — check the checkbox before pushing.
3. If the session stops, read this file + `git log --oneline` to see exactly where work stopped.
4. `main` is never touched directly; everything lands on this branch (a PR to `main` is now clean).

## Wave 1 — P0 wiring (user-visible defects)

- [x] **F-01** `inkOn(accent)` helper in `Theme.kt` + replace the 9 `onTint` sites
      (Components.kt:647,733 · HomeLiveChrome.kt:94 · HomeScreen.kt:895 · HomeVodToolbar.kt:292,325 ·
      PlayerScreen.kt:1131 · SettingsScreen.kt:1063 · VodScreens.kt:798). Threshold 0.19 = luminance
      crossover where white stops beating `#14110C` → all 9 accents reach ≥ 4.5:1.
- [x] **F-02** label mappers: new `ui/settings/SettingsLabels.kt` + wire `display =` at the 7 enum
      `CycleRow`s (SettingsScreen.kt:1153, 1182, 1183, 1186, 1236, 1346, 1685) **+ 2 BufferSize rows
      the verifier missed (1524, 1555)** + percent display for fontScale (1187). Adds `poster_*` strings.
- [x] **F-03** Series shows "No movies": `emptyTitle` param on `PagedVodPane` (HomeScreen.kt:1638,
      caller :603) + `emptyMessage` param on `VodGridScreen` (VodScreens.kt:432; MoviesRoute/SeriesRoute
      pass movies/series string) + new `empty_vod_hint` string. Note: `VodPane` (:1413) and
      `ChannelPane` (:1302) are **dead code** (no callers) — left untouched, deletion is a separate cleanup.

## Wave 2 — interaction (P1)

- [x] **F-09** `CycleRow` handles D-pad Left/Right via `onPreviewKeyEvent` (`SettingsComponents.kt`);
      `ToggleRow` inherits it (Left/Right toggles).
- [x] **F-12** wire `EmptyState.actionLabel`/`onAction`: GroupPane (:878) + PagedChannelPane (:1094)
      + PagedVodPane (:1665) get "Add playlist" (`onAddPlaylist` threaded from HomeScreen through
      HomeLiveChannels); `VodGridScreen` (VodScreens.kt:456) gets "Back" (`onBack`).
- [x] **F-05** brand gold `0xFFC9A36A` back in `AccentSwatches` (`SettingsModels.kt:130`) — makes the
      default reachable again from the picker.
- [x] **F-13** animate the category-rail collapse: `animateDpAsState` on the 72/156 dp width switch
      (HomeScreen.kt:444, :550).
- [x] **M-1** `maxLines = 1, softWrap = false` (+Ellipsis) on `FocusButton` label (Components.kt:750)
      and the sync-offset centre text (PlayerScreen.kt:1352) — fixes "-100m / s" wrap.

## Wave 3 — visual system

- [x] **M-3** inset focus-glow strokes in `FocusKit.kt` (`focusHighlight`, `glowBorderOnFocus`,
      `drawFocusRing`) by half the stroke width via one `DrawScope` helper — the ring then sits fully
      inside the node and parent/LazyColumn clipping can no longer cut it.
- [x] **F-07** consolidate the 5-reds: `Color(0xFFFF4D4D)` (Components.kt:332, 897),
      `Color(0xFFFF3B30)` (HomeLiveChrome.kt:144), `Color(0xFFD63232)` (PlayerScreen.kt:758) → `colors.live`.
- [x] **M-2** when `state.previewChannel == null`, skip `PreviewPane` and give the channel list
      `weight(1f)` instead of 0.44 (HomeScreen.kt:~663) — no more empty right half / cramped names.

## Wave 4 — player

- [x] **F-10** live OSD: hide Rew/Fwd when `!state.seekable`; Prev/Next labels switch to
      "Previous/Next channel" on live (new strings); channel number prepended to the centre OSD title.
- [x] **M-4** player sheet nested back-row: distinct background + `semantics { heading() }`
      (PlayerScreen.kt:1082).

## Wave 5 — hygiene

- [x] **N-1** delete orphaned `strings.xml` entries (recomputed after F-02 wires 21 labels +
      F-03 uses `empty_series`; no `getIdentifier` dynamic lookups exist).
- [x] **F-04/N-2/N-3** `store/README.md`: marked `screenshot_02/03/04` stale (re-shoot needed), added the
      4 current captures, flagged `screenshot_03_live_tv.png` redaction artifacts. **The re-shoots themselves
      are blocked — they need a device with a demo playlist** (see out-of-scope).

## Out of scope for this pass (needs a device or a larger effort)

- **F-06** full type-ramp migration — 449 hard-coded `fontSize` sites; needs a dedicated, device-tested effort.
- **F-07 (rest)** full consolidation — 39 literal colours / 16 radii in `ui/`; only the 5-reds fixed here.
- **F-10 (rest)** full OSD redesign — only the live corrections above.
- **M-4 (rest)** sticky-header restructure of the player sheet — only distinct treatment here.
- **F-04/N-2/N-3 assets** — re-shooting screenshots needs a device with a demo playlist.
- **Dead code** `VodPane`/`ChannelPane` (HomeScreen.kt:1302, 1413) — recommend deletion, separate cleanup.
- **F-08** closed on device · **F-11** withdrawn (verification 2026-10-07).

## Commit log

(`git log --oneline` is authoritative; this list lags one commit — each entry is written by the
next commit)

- c19e8f3 docs(ui-review): add fix implementation plan and tracker
- 1f374dd fix(ui): F-01 readable ink on accent fills at all 9 onTint sites
- ef3b4f6 fix(ui): F-02 human labels for settings enums instead of raw constants
- ad55072 fix(ui): F-03 Series tab no longer says "No movies"
- 14bcf66 fix(ui): F-05 accent picker can return to brand gold
- 00945ad fix(ui): F-09 settings rows respond to D-pad Left/Right
- 709e7e2 fix(ui): F-12 empty states are no longer dead ends
- 4c6dd6a fix(ui): F-13 animate the category-rail collapse
- 6e64542 fix(ui): M-1 stop button labels wrapping onto two lines
- 0e59cd7 fix(ui): M-3 focus glow ring no longer clipped at pane edges
- 2fedec4 fix(ui): F-07 consolidate the five reds onto the live token
- 76966ff fix(ui): M-2 channel list expands when there is nothing to preview
- 707c741 fix(ui): F-10 live OSD stops presenting a VOD transport row
- cbf0a90 fix(ui): M-4 give the player sheet's nested back-row header treatment
- ba23bb4 chore(ui): N-1 remove 91 orphaned strings.xml entries
- d87572a docs(store): F-04/N-2/N-3 correct screenshot statuses in store README

## Result (2026-10-07)

**15 fix commits, all pushed, one per finding.** Waves 1-5 complete: F-01, F-02, F-03, F-05, F-09,
F-12, F-13, M-1, M-2, M-3, M-4, F-07 (5-reds), F-10 (live OSD), N-1 (91 strings), F-04/N-2/N-3 (README).

Still open (see out-of-scope above): F-06 full type-ramp migration · F-07 remaining literal colours/
radii · F-10 full OSD redesign · M-4 sticky-header restructure · store asset re-shoots (need a device)
· dead-code `VodPane`/`ChannelPane` deletion.

**Not compiler-verified** (no JDK/SDK in this sandbox) — please build locally. The branch is rebased
onto `main` @ `fc05d87`, so a PR `arena/35b7944d-novaiptv` → `main` now shows exactly these 15 fix
commits plus the review docs (the old unrelated-histories blocker is gone).
