# Vesper — UI/UX Review: Independent Verification Results

**Date:** 2026-10-07
**Verifier:** the user's local Gemini AI (Windows), run against commit `fc05d87` (`main`)
**Method:** static code analysis + ffmpeg frame extraction from both recordings
(`IMG_6227.MOV`, `IMG_6228.MOV`, captured on a physical TCL 4K Android TV)
**Audited by:** Arena agent — every verdict below was re-checked in source before being recorded here.

---

## 1. Scorecard

16 items checked (13 findings + N-1/N-2/N-3):

- **14 CONFIRMED** — 11 findings (F-01..F-07, F-09, F-10, F-12, F-13) + N-1, N-2, N-3. Several now carry on-device frame evidence.
- **1 REFUTED** — F-11 (withdrawn; see §2.1).
- **1 UNVERIFIABLE from source → resolved on device** — F-08: non-issue on the tested TV (see §3).
- **4 NEW DEFECTS** found by the verifier that the audit missed (M-1..M-4, §4) — all re-verified in source.
- **Counts corrected** — §2. **Severity disputes recorded** — §5.

| ID | Audit verdict | Verifier verdict | Severity (audit → verifier) | Device-frame evidence |
|---|---|---|---|---|
| F-01 | Open | **CONFIRMED** | P0 → P1 (disputed) | `frame_120s.png`: channel name washes out white-on-gold |
| F-02 | Open | **CONFIRMED** | P0 → P1 (disputed) | `frame_180s/240s.png`: raw `MIDNIGHT`, `LIST`, `MEDIUM`, `NORMAL`, `FIT` |
| F-03 | Open | **CONFIRMED** | P0 → P1 (disputed) | source only |
| F-04 | Open | **CONFIRMED** | P0 → P1 (disputed) | store screenshots inspected directly |
| F-05 | Open | **CONFIRMED** | P1 → P2 (disputed) | `frame_180s.png`: gold unreachable after change |
| F-06 | Open | **CONFIRMED** (counts corrected) | P1 → P1 | n/a (counts) |
| F-07 | Open | **CONFIRMED** (line numbers corrected) | P1 → P2 (disputed) | source only |
| F-08 | Open | **REFUTED on device** | P1 → none | `frame_10s.png`: immersive mode, **no** system clock overlay |
| F-09 | Open | **CONFIRMED** | P1 → P1 | source only |
| F-10 | Open | **CONFIRMED** | P1 → P2 (disputed) | `frame_6228_30s.png`: channel number absent from OSD |
| F-11 | Open | **REFUTED** | P1 → withdrawn | n/a (code) |
| F-12 | Open | **CONFIRMED** | P1 → P2 (disputed) | source only |
| F-13 | Open | **CONFIRMED** | P1 → P1 | source only |
| N-1 | Open | **CONFIRMED** (counts corrected) | P2 → P2 | n/a (counts) |
| N-2 | Open | **CONFIRMED** | P1 → P1 | `screenshot_03_live_tv.png` inspected |
| N-3 | Open | **CONFIRMED** | P1 → P1 | README + 3 stale screenshots inspected |

---

## 2. Corrections applied to the audit

### 2.1 F-11 WITHDRAWN — the audit's premise was wrong

The audit claimed the centred `# 918` card and the bottom-left quick-zap card are "the same user
action, two answers." Source proves they are **two different inputs driving two different features**:

- `zapDigits` (centred card, `PlayerScreen.kt:966-977`) is fed **only** by numeric keys 0-9:
  `PlayerScreen.kt:366` (`if (down && state.isLive) vm.digit(d)`) → `PlayerViewModel.digit()`
  (`PlayerViewModel.kt:1584`, `appendDigitBuffer(..., maxDigits = 4)`).
- `quickZapVisible` (bottom-left card, `PlayerScreen.kt:921`) is fed **only** by channel
  increment/decrement: `PlayerScreen.kt:219-220` (`CHANNEL_UP/DOWN -> vm.zap(±1)`),
  `:335` (D-pad Up/Down on live), `:349-350` (channel keys) → `PlayerViewModel.zap()`
  (`PlayerViewModel.kt:598`).

Direct numeric jump and channel zapping are distinct, legitimate features. **F-11 is withdrawn.**
(The audit's underlying observation — two zap *surfaces* exist — remains true; it is a design
opinion, not a defect.)

### 2.2 F-06 — exact counts

- `MaterialTheme.typography.` call sites in `ui/`: **116** (confirmed exact)
- hard-coded `fontSize =` in `ui/`: **449** (confirmed exact)
- distinct `.sp` values: **32**, not ~33: `0, 0.6, 0.8, 1, 1.1, 1.2, 1.4, 1.6, 3, 5, 8, 9, 10, 11, 12,
  13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 24, 26, 28, 40, 42, 46, 48`

### 2.3 N-1 — exact counts

- Orphaned strings: **113** of 1,113 (audit said 117).
- Enum-label orphans: **21** (audit said 23). Exact list:
  `anim_fast, anim_normal, anim_off, aspect_16_9, aspect_4_3, aspect_fill, aspect_fit,
  buffer_large, buffer_medium, buffer_none, buffer_small, list_style_compact, list_style_list,
  list_style_logos, row_compact, row_normal, row_tall, startup_favorites, startup_guide,
  startup_home, startup_last`

### 2.4 F-07 — line numbers corrected

| Colour | Correct sites on `fc05d87` |
|---|---|
| `#FF4D4D` (recording badge) | `Components.kt:332`, `Components.kt:897` |
| `#FF3B30` (live dot) | `HomeLiveChrome.kt:144` |
| `#D63232` | `PlayerScreen.kt:758` |
| `NovaDanger` / `NovaLive` | `Theme.kt:36-37` (tokens) |

### 2.5 F-02 — call-site precision

`CycleRow` default is `display: (T) -> String = { it.toString() }` (`SettingsComponents.kt:763-767`).
**7 enum-typed rows omit `display`** and print raw constants:
`SettingsScreen.kt:1153` (ThemeName), `:1182` (ListStyle), `:1183` (PosterSize), `:1186` (AnimSpeed),
`:1236` (EpgRowHeight), `:1346` (AspectMode), `:1685` (StartupMode).
Numeric rows print bare numbers (acceptable); `fontScale` prints `1.0` (`:1187`).
12 other rows pass `display` correctly (`:1364` SubtitleLangs, `:1418-1511` remote actions, `:1534`).

---

## 3. F-08 — closed on device

The verifier extracted `frame_10s.png` from `IMG_6227.MOV` (TCL Google TV): the app runs in
immersive mode (`hideSystemBars()`), **no system clock overlay exists** — only Vesper's own
top-bar clock is visible. Verdict: **non-issue on the tested device; remove from the fix list.**

Kept as hygiene advice (not a finding): some OEM/operator launchers inject persistent overlays,
so keep the top-right ~240×56 dp zone free of essential controls.

---

## 4. New findings from verification (M-1..M-4)

Found by the verifier during its pass; each re-verified in source by the auditor.

### M-1 · P1 · Audio-sync buttons wrap "-100ms" onto two lines

- `PlayerScreen.kt:1344-1358`: the sync row is `FocusButton(-100ms)` + centred offset `Text` +
  `FocusButton(+100ms)` in a `Row(fillMaxWidth().padding(horizontal = 8.dp))`, both buttons
  `weight(1f)`, centre text `padding(horizontal = 16.dp)`.
- `Components.kt:730-758` (`FocusButton`): label `Text` has **no `maxLines` / `softWrap = false`**;
  button padding is `horizontal = 20.dp`.
- `strings.xml:1169-1171`: `player_sync_offset_minus` = `-100ms`, `player_sync_offset_plus` =
  `+100ms`, `player_sync_offset_ms` = `%1$s%2$d ms`.
- **Seen on device:** `frame_6228_30s.png` renders `-100m` / `s` wrapped.
- **Fix:** `maxLines = 1, softWrap = false` on the button label and the centre text; if still
  tight, drop the button's horizontal padding to 12.dp in this context.

### M-2 · P2 · Channel names truncate at ~12-14 characters while the right third of the screen is empty

- **Seen on device:** `frame_10s.png` — `BIGG BOSS 24X7…` in the middle pane; the right half of
  the 1080p screen is empty when no channel is playing.
- **Source:** channel rows render via `ChannelRow` (`Components.kt:244`) inside fixed-width panes
  (tokens `PaneCategories = 210.dp`, `PaneGroups = 220.dp`, `PanePreview = 300.dp`,
  `Theme.kt:249-251`; pane width applied at `HomeScreen.kt:564`); rows truncate with
  `maxLines = 1` (+ `TextOverflow.Ellipsis` on folder rows, `HomeScreen.kt:1632-1633`).
- **Citation correction:** the verifier cited `PaneChannels = 232.dp` at `HomeScreen.kt:1115` —
  no such constant exists on `fc05d87`. The pane tokens above are the real values.
- **Fix:** let the channel pane flex (`weight`) when the preview pane is empty, or widen the
  middle pane; never truncate below ~24 characters.

### M-3 · P2 · Focus glow ring is clipped by its own `.clip()`

- `focusHighlight` draws a **6.dp glow stroke** + 2.dp ring centred on the node edge
  (`FocusKit.kt:275`, `:281`; `FocusRing = 2.dp`, `FocusGlow = 6.dp`) — the outer 3.dp of the
  glow falls outside the node's bounds.
- Where the modifier chain continues with `.clip(...)` **after** `focusHighlight`, that outer half
  is cut: `FocusButton` (`Components.kt:744`), `ChannelRow` (`Components.kt:289-291`), group rows
  (`HomeScreen.kt:957`), `HomeLiveChrome.kt:109`, `HomeVodToolbar.kt:337` — all
  `clip(RoundedCornerShape(0.dp))` immediately after `focusHighlight`.
- **Fix:** reorder to `.clip(...)` **before** `.focusHighlight(...)` at those sites (or add 3.dp
  outward margin). Five sites, mechanical change.

### M-4 · P2 · Player side-sheet nested header has no navigation semantics

- The back affordance in nested menus (`AUDIO` → tracks etc.) is a plain focusable `Row` styled
  like a list row — `PlayerScreen.kt:1082-1108`: `focusHighlight(focusedScale = 1f,
  cornerRadius = 8.dp, tint = accent 0.12)` + `dpadClickable(goNestedBack)`. Not sticky, and it
  competes as the first focusable item with the content rows below it.
- **Citation nuance:** the verifier said it is "the exact same standard list item `FocusButton`" —
  it is actually a custom `Row`, not `FocusButton`. The substance holds: same visual language as
  content rows, no header treatment, not pinned.
- **Fix:** pin a header (title + back arrow) above the scrollable list and give it a distinct,
  non-list treatment.

---

## 5. Severity disputes (recorded, not silently changed)

The verifier rated 8 items one notch lower than the audit: F-01, F-02, F-03, F-04 (P0→P1),
F-05 (P1→P2), F-07 (P1→P2), F-10 (P1→P2), F-12 (P1→P2).

The audit keeps its original ratings: F-01..F-04 are user-visible defects a viewer hits in the
first minute — focused text at 1.25:1 contrast (invisible with the `#E0E6F0` accent), raw enum
constants in Settings, wrong copy on the Series tab, store assets that misrepresent the product.
Severity is a judgement; **the defects themselves are confirmed by both checks either way**, and
the fix order is unchanged.

---

## 6. Updated open list — 18 items

- **P0 (4):** F-01, F-02, F-03, F-04
- **P1 (10):** F-05, F-06, F-07, F-09, F-10, F-12, F-13, N-2, N-3, M-1
- **P2 (4):** N-1, M-2, M-3, M-4
- **Closed:** F-08 (device, §3) · **Withdrawn:** F-11 (§2.1)

---

## 7. What this changes for the fix list

The Week-1 wiring fixes are now pinned by two independent checks:

1. **F-01** — `inkOn(accent)` at the 9 `onTint` sites: `Components.kt:647, 733` ·
   `HomeLiveChrome.kt:94` · `HomeScreen.kt:895` · `HomeVodToolbar.kt:292, 325` ·
   `PlayerScreen.kt:1131` · `SettingsScreen.kt:1063` · `VodScreens.kt:798`.
2. **F-02** — label mappers at the 7 enum `CycleRow`s (`SettingsScreen.kt:1153, 1182, 1183, 1186,
   1236, 1346, 1685`); 21 label strings already exist in `strings.xml`.
3. **F-03** — `empty_series` copy at `HomeScreen.kt:1425, 1665` and `VodScreens.kt:456`
   (+ a VOD-appropriate hint instead of `empty_channels_hint`).

Plus **F-12** — pass `actionLabel`/`onAction` at the empty-state call sites
(`HomeScreen.kt:878, 1094, 1324, 1425, 1665`; `VodScreens.kt:456`).

New cheap adds from verification: **M-1** (two `maxLines = 1` lines) and **M-3** (modifier
reorder at 5 sites).
