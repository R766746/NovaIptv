# Vesper — UI review re-check against current `main`

**Re-checked:** 2026-10-07
**Previous review:** `UI_UX_DESIGN_REVIEW_2026-10-07.md` (against `1867a7d`)
**Now reviewed:** `origin/main` @ **`fc05d87`** — *"docs: append screen timeout fix note to STATUS.md"*, 2026-09-29

## 0. Important: what happened to `main`

`main` has been **force-pushed / history-rewritten**. `fc05d87` is a **root commit** (no parents) dated
2026-09-29, and my previous base `1867a7d` is no longer an ancestor — the two histories have diverged.

| | Old base `1867a7d` | Current `fc05d87` |
|---|---|---|
| History | 1 commit | 1 commit (root, rewritten) |
| Kotlin files | 102 | **310** |
| Kotlin lines | ~16.1k (UI/nav) | **52,607** total |
| Modules | single `app` | `app` + **`core-domain`** + **`core-import`** |
| UI surface | TV only | TV (**23,282** lines) **+ mobile (8,376 lines)** |

**Consequence for you:** the previous review is not obsolete in its findings (most reproduce — see below),
but the code has moved a long way: a second product surface, a new module split, and a design-system doc
(`docs/design-system.md`) that did not exist. This re-check is written against the current tree.

I extracted the tree read-only (`git archive`) so my branch is untouched; nothing here modified `main`.

---

## 1. Scorecard — what changed since the last review

| # | Finding | Status now | Evidence in current tree |
|---|---|---|---|
| F-01 | Focused controls white-on-gold (contrast) | ❌ **Unchanged** | `onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White` × **9 sites**; `tint = colors.accent` × **37 sites**; no `inkOn()` exists |
| F-02 | Raw enum constants in settings | ❌ **Unchanged on TV** — 🟡 *half-fixed on mobile* | `CycleRow` still `display = { it.toString() }`; **zero** `override fun toString` in the whole tree |
| F-03 | Series says "No movies in this collection." | ❌ **Unchanged** | `HomeScreen.kt:1425, 1665`, `VodScreens.kt:456` still pass `empty_movies`; `empty_series` still never referenced |
| F-04 | Store screenshots don't match the build | 🟡 **Partly addressed** — 4 new captures added, 3 old ones still shipped as "Ready" | `store/README.md` now documents the set; but see §2 |
| F-05 | Accent picker can't return to brand gold | ❌ **Unchanged** | `AccentSwatches` identical in `core-domain/.../SettingsModels.kt:130-139`; default `#C9A36A` still absent |
| F-06 | Type ramp unused / Font Size ineffective | 🟡 **Improved** — 0 → **116** call sites; but hard-coded sizes **grew** 309 → **449**, still ~33 distinct sizes incl. 8 sp / 9 sp | `grep -c "MaterialTheme.typography."` |
| F-07 | Token leakage (colours / radii) | ❌ **Worse** | distinct literal colours 30 → **39**; distinct corner radii 13 → **16** |
| F-08 | Second clock under the system clock | ⚪ **Not reproduced** | `NovaTopBar` still draws its own clock (`Components.kt:161`); the new captures show only one clock, so the system overlay was absent when they were taken. Still needs a device check |
| F-09 | Setting rows ignore Left/Right | ❌ **Unchanged** | `CycleRow` still only `dpadClickable { next }` |
| F-10 | Live OSD = VOD transport row | ❌ **Unchanged** | Player capture shows Prev/Rew/Play/Fwd/Next/Audio/Subs/Options; Rew & Fwd greyed on a live channel |
| F-11 | Two zap surfaces | ❌ **Unchanged, now richer** | centred `# 918` card (now with channel name) **+** bottom-left quick-zap card (`quickZapVisible` still live) |
| F-12 | Empty states are dead ends | 🟡 **Capability added, not used** | `EmptyState` now has `actionLabel` / `onAction` params — but **no caller anywhere passes them** |
| F-13 | Unanimated chrome collapse | ❌ **Unchanged** | `animateDpAsState|AnimatedVisibility` count in `HomeScreen.kt` = **0** |
| — | Orphaned UI strings | 🟡 **Improved but still open** | 74 → **117** orphaned of 1,113 total; **23** are still the UI labels for enums (see §2) |
| — | Design system documented | ✅ **New** | `docs/design-system.md` — single source of truth for tokens. *Good addition; it has not yet changed the code* |

**Net: 11 of the 13 findings confirmed open** — **6 reproduce unchanged** (F-01, F-03, F-05, F-09, F-10, F-13), **one got measurably worse** (F-07), **four were partially addressed** (F-02, F-04, F-06, F-12). **F-11 was withdrawn** (refuted by verification) and **F-08 was closed on device**. Verification added 4 new defects (M-1..M-4) — see `UI_UX_REVIEW_VERIFICATION_2026-10-07.md`. The work between the two commits was real and large
(mobile app, `core-domain` extraction, a new playlist panel, features like Quick List and Stalker
Portal), but the **design-system items were not part of it**.

---

## 2. Three things the new material exposed

### N-1 · Mobile fixed the enum problem on one screen — proving the fix is cheap

`MobileSettingsScreen.kt:1252` has:

```kotlin
private fun themeLabel(theme: ThemeName): String = stringResource(
    when (theme) {
        ThemeName.MIDNIGHT -> R.string.theme_midnight
        ThemeName.DARK     -> R.string.theme_dark
        ThemeName.CINEMA   -> R.string.theme_cinema
        ThemeName.LIGHT    -> R.string.theme_light
    }
)
```

That is exactly the right fix — and it is **the only label mapper in the entire 52,607-line tree**.
The TV settings screen renders the same enum through `CycleRow`'s `{ it.toString() }` default, so TV still
shows **`MIDNIGHT`**. Mobile picked the theme chips instead of a cycle row
(`ThemeName.entries.forEach` at `:404`), so it sidesteps the bug by accident of layout.

Meanwhile the deck is still holding these unused, correct labels:
`aspect_16_9`, `aspect_4_3`, `aspect_fit`, `aspect_fill`, `row_compact`, `row_normal`, `row_tall`,
`anim_off`, `anim_normal`, `anim_fast`, `startup_home`, `startup_last`, `startup_favorites`,
`startup_guide`, `list_style_list`, `list_style_logos`, `list_style_compact`, `empty_series`,
`empty_epg`, `cd_logo`, `cd_poster`, `cd_play`, `cd_favorite`.

**TV still prints `RATIO_16_9`, `COMPACT`, `NORMAL`, `LAST_CHANNEL` and `1.0` to users.**

### N-2 · The new Play Store screenshots contain visible image-editing artifacts

The new captures are genuinely better as *content* — the add-playlist screen now shows eight documented
source types, live TV shows the three-pane browser in real use, and the player shows the full transport
row. But they were **retouched to redact real provider names, and the retouching is visibly poor.**

Measured on `store/screenshot_03_live_tv.png` (1920×1080):

- The focused group row renders as `SPORTS ____[smudge] 600` — the group name is a **grey blob**, while
  the row directly beneath (`EUROPE | DENMARK`) and the rows below that are sharp.
- Channel names in the middle pane are **smeared**, with **visible halos** left behind around the logo
  tiles (there is a red glow bleeding off the `918` tile into the background).
- The result reads as *rendering corruption* rather than as a deliberate privacy mask.

`store/README.md` asks for clean, upload-ready assets. A smudge does not meet that bar, and the Live TV
shot is the one a prospective user sees first.

**Fix:** redact with solid rounded bars in the app's own surface colour (`#110F18`), or generate the
screenshots from a demo playlist so nothing needs masking at all. The README already says the player shot
uses a generic "Live stream" — apply that same discipline to the browser shot.

### N-3 · Three of the four original store screenshots are still marked "Ready"

`store/README.md` lists `screenshot_02_empty_home.png`, `screenshot_03_settings.png` and
`screenshot_04_player.png` as **Ready**, but all three are **byte-identical to the previous review's
copies** and still disagree with the code:

| Still-shipped capture | What it shows | What the code does |
|---|---|---|
| `screenshot_03_settings.png` | Themes **"Obsidian" / "Twilight"**, a **"Selected: Champagne Gold"** caption, muted navy/violet/wine/gold swatches | `ThemeName{MIDNIGHT,DARK,CINEMA,LIGHT}`; no such caption; 8 vivid swatches |
| `screenshot_02_empty_home.png` | Centred text + slashed-TV icon | `EmptyState` is left-aligned with an accent dash, **no icon** |
| `screenshot_04_player.png` | A progress bar down the middle of the frame | — |

So the store asset set is now **inconsistent with itself**: four new captures in the app's real
blue/rose visual language sit alongside three older ones in a gold/navy mockup language. A user comparing
screenshots 3 and 5 in the same listing sees two different apps. **Replace or remove the three stale
files** and strike them from the README table.

---

## 3. What is genuinely better

Real credit where it is due — the new captures show progress that the code metrics alone would hide:

- **Player OSD** (`screenshot_06_player.png`) is now far richer than the old one-bar version: a
  channel logo tile, channel name, `No programme information / Open TV Guide to refresh or assign EPG.`
  helper copy, a programme-progress line, and the full eight-control transport row **with labels under
  every icon** — `Previous · Rewind · Play · Forward · Next · Audio · Subtitles · Options`.
  The labelled controls are a meaningful 10-foot improvement; keep that.
- **Add Playlist** (`screenshot_01`) went from three unlabelled tiles to **eight tiles with one-line
  descriptions** — `M3U PLAYLIST / URL or local file`, `STALKER PORTAL / MAC address portal`,
  `RESTORE BACKUP / Restore from .json`, and so on. That directly answers F-16, plus a visible
  Terms-of-Service line and a `LIST PLAYLISTS →` shortcut. **This is the single biggest UX improvement
  between the two commits.**
- **Empty states gained an action** — `EmptyState(..., actionLabel, onAction)` now exists. The capability
  I asked for is built; it just has no callers yet, so F-12 is one wiring pass from done.
- **Typography adoption started** — 116 call sites now read the ramp, which also means the Font Size
  setting now partially works. F-06 is in progress rather than untouched.
- **`docs/design-system.md`** — a real token document with a "code wins" rule and an explicit list of
  *intentional* focus-scale overrides (guide 1.02, player 1.08/1.12, media tiles 1.1). That is the right
  instinct; it just needs to be enforced by the code.

---

## 4. New observations from the current build

**O-1 · The entry screen's value proposition disappeared.** The live TV capture shows a large white title
on the video surface rendered as `REDACTED ▪▪▪▪ ▪▪` — a *content* title, redaction aside — while the same
screen previously carried channel number + name + now/next. Confirm the OSD always shows **which channel
you are watching** (number + logo + name) and not only what programme is on. In the capture the channel
identity is missing from the centre OSD; the bottom-left card carries it but is easy to miss.

**O-2 · Blue is the de-facto brand colour, gold is the declared one.** In the new captures the dominant
accent is **blue/cyan** — the selected group row, the `KS` logo tile, the settings value chips, the
`LIST PLAYLISTS` button — while `NovaAccent` is still champagne gold `#C9A36A`, and the add-playlist shot
leans **rose/pink**. Three accent families across three screens. Pick one primary and use the others as
semantic roles (live/recording/danger) — this is F-07's root cause showing up visually.

**O-3 · The accent chips in `screenshot_05_settings.png` are the correct pattern.** Eight circular
swatches with a clear focus ring is a good, scannable control — better than the cycle rows around it.
Consider promoting that pattern to *all* multi-choice settings (it is Fix F-09's "segmented" idea already
implemented for colour).

**O-4 · `TvLazyColumn` is now used for the settings rail** (240 dp wide). Vertical virtualisation in a
10-item list is unnecessary; more importantly it means the rail's focus/scroll behaviour differs from the
rest of the app's `LazyColumn` usage. Low priority — worth a consistency check, not a rewrite.

---

## 5. Recommended next step

The findings that reproduce are all still small, and most are now **wiring rather than design**:

| Order | Work | Why now |
|---|---|---|
| 1 | F-01 — `inkOn(accent)` applied to the 9 `onTint` sites | Highest visible impact; a few lines; fixes 8 of 9 accents at once |
| 2 | F-02 — label mappers for TV `CycleRow` | Mobile already proves the pattern; 23 resources are waiting |
| 3 | F-03 — category-aware empty copy | Two call sites |
| 4 | F-12 — pass `actionLabel` from the 3–4 empty panes | The parameter already exists |
| 5 | N-2/N-3 — redo or remove the stale store assets | Listing credibility |

F-06, F-07, F-09, F-10 and F-13 are the substance of the original review and remain open; none of them
require new features, only discipline.

---

*Method: `git archive origin/main` extracted read-only to a temp dir; all counts via `grep`/`python3`
over the extracted tree. Screenshot analysis via Pillow on `store/*.png`. My working branch was not
modified, and `main` was not touched or merged.*
