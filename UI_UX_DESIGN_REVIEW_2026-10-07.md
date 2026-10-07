# Vesper — TV UI/UX Design Review

**Date:** 2026-10-07
**Reviewer role:** senior design architect / 10-foot UI specialist
**Target:** `studio.vesper.player` (Android TV, minSdk 26 / targetSdk 36), branch `arena/35b7944d-novaiptv`
**Method:** source-grounded audit of `app/src/main` (102 Kotlin files, ~16.1k lines of UI/nav) plus the four Play Store screenshots in `/store`.

---

## 0. About the screen recordings

I could not retrieve `IMG_6227.MOV` / `IMG_6228.MOV` from the Drive folder — this sandbox has no route to
`drive.google.com` (DNS resolves, TLS is blocked; Google is unreachable while GitHub/PyPI work).
So **this review is based on the code that actually renders your UI plus your four store screenshots** —
not on the recordings. That is a real limitation, and I have flagged it rather than pretended otherwise.

Section 10 explains how to turn the videos into something I *can* read (frames as PNGs), and section 9
lists the interaction questions that only the video can answer. Everything below is verifiable in the
repo today with the `file:line` references given.

**One thing you should know up front:** your store screenshots do **not** match the code in this repo
(see F-14). Some of what they show is *better* than what ships. I have reviewed the code as the source
of truth and used the screenshots only for layout/branding impressions.

---

## 1. Verdict

The foundation is genuinely strong. This is **not** a redesign situation — it is a *finishing* situation.

- The three-pane Home with progressive chrome collapse (`main` → `folders` → `content`) is a real
  information-architecture idea, not a copy of TiviMate. It is the most original thing in the product.
- Focus feedback is fast (130 ms) and correct in spirit, with focus/blur sound cues.
- Copy is largely externalised **and specific** ("No favorites yet. Long-press a channel and choose
  Favorite." is better than 90 % of TV apps ever manage).
- The code is unusually well-commented about *why* (the `focusedContentIndex` ANR note in
  `HomeScreen.kt:279` is a genuinely expert piece of engineering discipline).

The gap is that **the design system exists on paper but is not wired to the screen.** There is a
9-style type ramp nothing uses, 74 human-written labels the UI never shows, an accent palette whose
focused state is unreadable in 8 of 9 cases, and 30 hard-coded colours / 13 corner radii / ~72 dp
values doing the work instead. The product is being held back by plumbing, not by taste.

If you fix the twelve P0/P1 items below and change nothing else, Vesper will *feel* two years newer.

---

## 2. What is already working — protect these

| | Strength | Evidence |
|---|---|---|
| S-1 | **Progressive chrome collapse.** The rail narrows to icons and the nav disappears as focus moves right, giving content the full frame. Genuinely good TV thinking. | `HomeScreen.kt` `chrome` state, `catCollapsed`, `showNav` (L352, L444–448) |
| S-2 | **Fast, tactile focus.** 130 ms focus animation on a dedicated snappier curve, plus 6 dp accent glow and a real border. | `Theme.kt:78–85`, `FocusKit.kt:74–140` |
| S-3 | **Sound design on the remote.** Navigation/click sound effects on focus and select. Subtle, and rarely done. | `FocusKit.kt:229–249` |
| S-4 | **Specific, human copy.** Empty states name the exact next action; error strings distinguish 401 / TLS / timeout / DNS. | `strings.xml:26–36`, `error_*` set |
| S-5 | **Contextual accessibility labels**, not generic ones — posters announce their title, channel tiles their name, the accent swatch announces its hex and radio state. | `Components.kt:223,444`; `SettingsScreen.kt:1004` |
| S-6 | **Performance is treated as a design feature** — latched images, 180 ms search debounce instead of per-keystroke writes, clock on a 15 s tick, state deliberately kept out of recomposition. This is why the UI will still feel fast in two years. | `HomeScreen.kt:279,384`; `Components.kt:102` |
| S-7 | **The quick-zap card is the best-designed surface in the app** — logo + number + name + now + next, one 560 dp panel. It answers "what am I watching?" completely. | `PlayerScreen.kt:747–780` |

---

## 3. P0 — user-visible defects, fix before the next release

### F-01 · Focused controls render white-on-gold. 8 of your 9 accents fail contrast.
**Severity: P0 · the single highest-impact fix in this document.**

When an item takes focus, `focusHighlight` paints a **full-opacity accent fill** behind the content
(`FocusKit.kt:167–170`), and the text/icon on top is switched to `Color.White`
(`Components.kt:691` `onTint`; `SettingsScreen.kt:821`; `PlayerSeekUi.kt:171–178`).

Champagne Gold `#C9A36A` against white is **2.35:1**. WCAG AA needs 4.5:1 — it does not even reach the
3:1 threshold for large text. This is the *focused* state, i.e. the pixel the user's eye is on while
deciding what to press, on a screen across the room.

Measured across your actual `AccentSwatches` (`AppSettings.kt:89–98`):

| Accent | White text **on** filled accent | Accent used **as** text on `#08070C` |
|---|---|---|
| `#3D8BFD` blue | 3.33:1 ✗ | 6.03:1 ✓ |
| `#6C5CE7` violet | 4.86:1 ✓ | 4.13:1 ✗ |
| `#FF6B6B` coral | 2.78:1 ✗ | 7.23:1 ✓ |
| `#00D2A0` mint | 1.96:1 ✗ | 10.25:1 ✓ |
| `#FFB020` amber | 1.83:1 ✗ | 10.98:1 ✓ |
| `#FF4D8D` pink | 3.14:1 ✗ | 6.40:1 ✓ |
| `#29B6F6` sky | 2.30:1 ✗ | 8.72:1 ✓ |
| `#E0E6F0` near-white | **1.25:1 ✗✗** | 16.01:1 ✓ |
| `#C9A36A` **default (not in the list)** | 2.35:1 ✗ | 8.54:1 ✓ |

`#E0E6F0` is the catastrophic case: a focused button becomes a near-white box with white text on it —
literally invisible. That swatch is shipped as a selectable accent.

**Root cause:** the ink colour is chosen by *background* luminance (`if (colors.isLight) Color(0xFF0B0E16) else Color.White`,
`Components.kt:691`), but the fill is the *accent*. On the light theme it happens to be right; on every
dark theme it is wrong.

**Fix (spec):**
```
// ink on an accent fill is a property of the ACCENT, not of the background
fun inkOn(accent: Color) = if (accent.luminance() > 0.35f) Color(0xFF14110C) else Color.White
```
Apply `inkOn(colors.accent)` to: `FocusButton` label, settings-rail label when focused,
`PlayerControlIcon` glyph + label when focused. Verify every entry in `AccentSwatches` at ≥ 4.5:1 —
by the table above, the vivid swatches will then all pass with dark ink, and violet stays white.
Alternatively, demote accent fills to a **2 dp border + 12 % tint** and never fill. Either rule, applied
once, fixes the whole app.

> Your own store screenshot of Settings already shows the selected rail row with **dark** text on gold —
> the mockup is right and the shipped code is wrong. That is a one-line fix with an outsized effect.

---

### F-02 · Settings displays raw Kotlin enum constants to users
**Severity: P0 · reads as "unfinished app"**

`CycleRow`'s default formatter is `display: (T) -> String = { it.toString() }`
(`SettingsComponents.kt:396`, value chip at `:433–438`) and **no domain enum overrides `toString()`**
(verified: zero `override fun toString` in `domain/`).

So the UI prints:

| Screen | What ships today | What it should say |
|---|---|---|
| Appearance → Theme | `MIDNIGHT`, `DARK`, `CINEMA`, `LIGHT` | Midnight, Dark, Cinema, Light |
| Player → Aspect | **`RATIO_16_9`**, `RATIO_4_3`, `FIT`, `FILL` | 16:9, 4:3, Fit, Fill |
| Guide → Row height | `COMPACT`, `NORMAL`, `TALL` | Compact, Normal, Tall |
| Appearance → Animation | `OFF`, `NORMAL`, `FAST` | Off, Normal, Fast |
| General → Startup | `HOME`, `LAST_CHANNEL` | Home, Last channel |
| Appearance → Font size | `1.0` | Normal |
| Player → Subtitle size | `18` | Medium (18) |

`RATIO_16_9` on a 55-inch television is the kind of detail that makes a user distrust the whole app.

**The bitter part:** the correct strings are already written and sitting unused. 74 strings (10.3 % of
your 718) are orphaned, including the entire label set that belongs here:
`theme_midnight/dark/cinema/light`, `aspect_fit/16_9/4_3/fill`, `row_compact/normal/tall`,
`anim_off/normal/fast`, `list_style_list/logos/compact`, `buffer_none/small/medium/large`,
`startup_home/last/favorites/guide`, `layout_2/4/9`, `panel_opacity`, `logo_size`.

**Fix:** pass an explicit `display` lambda at the ~15 enum call sites (`SettingsScreen.kt:984, 1013,
1014, 1017, 1067, 1085, 1099, 1145, 1151, 1157, 1163, 1178, 1186, 1209, 1277`), mapping to the
existing resources. Add units for the numeric rows (`18 sp`, `5 s`, `10 s`, `70 %`) and replace
`1.0` with a word. Then delete or re-home the remaining orphans so the deck stays honest.

---

### F-03 · The Series tab tells users "No movies in this collection."
**Severity: P0 · embarrassing, and trivially fixable**

`VodPane` (`HomeScreen.kt:1378`) and `PagedVodPane` (`HomeScreen.kt:1618`) are shared by Movies and
Series and both hard-code `R.string.empty_movies`. `empty_series` exists and is **never referenced**.

Worse, the second line of every empty state in these panes is `empty_channels_hint`:
*"Add a playlist or pick another group with the D-pad."* — advice that is correct for Live TV and
meaningless when a movie collection is empty (`HomeScreen.kt:1047, 1277, 1378, 1618`;
`VodScreens.kt:388`).

**Fix:** pass title + hint per category (`empty_movies`/`empty_series`), and write purpose-built hints:
Movies → *"This provider returned no movies. Try another playlist, or refresh it in Settings → Playlists."*

---

### F-04 · Store screenshots do not match the shipping build
**Severity: P0 (release hygiene)**

I cannot tell from here whether these are mockups or captures of an older build — this checkout has a
single squashed commit, so there is no history to check against. Either way they disagree with the code
that ships today, in ways no user-facing setting can explain:

| Screenshot shows | Code says |
|---|---|
| Add-playlist source tiles: first tile a **circle** with a gold ring | `ModeTile` is a `GlassPanel` rounded rectangle, `RoundedCornerShape`, no circle (`AddPlaylistScreen.kt:242–255`) |
| Theme options "Obsidian", "Twilight" | `ThemeName { MIDNIGHT, DARK, CINEMA, LIGHT }` (`Models.kt:45`); "Obsidian"/"Twilight" appear **nowhere** in the repo |
| Rows "Show Date", "Menu Transparency (70 %)", "Font Size (Normal)", "Selected: Champagne Gold" | None of these rows exist; `fontScale` renders as `1.0`; swatches have no "Selected:" caption |
| 6 muted swatches (navy, violet, wine, gold, crimson, steel) | 8 vivid swatches (blue, violet, coral, mint, amber, pink, sky, near-white) |
| Selected rail row: **dark** text on gold | `onTint = Color.White` on a full gold fill (`SettingsScreen.kt:821`) |
| Empty home: centred text + slashed-TV icon | `EmptyState` is left-aligned with an accent dash and **no icon** (`Components.kt:353–371`) |

Two consequences:
1. **Play Store policy risk.** Screenshots must represent the app. Mockups showing UI that does not
   exist are a listing-review hazard, and worse, a trust problem with users.
2. **You are shipping the less attractive version of your own design.** The mockup's dark-on-gold
   selection and muted brand-aligned palette are better decisions than the code's.

**Fix:** re-shoot from the real build on a real device/emulator at 1920×1080 after F-01/F-02 land, and
treat `/store/*.png` as a build artefact generated from a release candidate, not a design file.

---

## 4. P1 — design-system debt (the reason the app feels less premium than it is)

### F-05 · Accent picker cannot return to brand gold, and the palette fights the brand
`AppSettings.accentArgb = 0xFFC9A36A` — but `AccentSwatches` (`AppSettings.kt:89–98`) does **not contain
gold**. A user who taps any other swatch has permanently lost the brand default; there is no reset.
Separately, eight vivid Material-ish hues sit on top of a deliberately restrained dusk (`#08070C`) +
champagne identity. The mockup's six muted, tonal swatches matched the brand far better.

**Fix:** include the default (and label it "Vesper Gold"), add "Reset to default", and re-pick the set
to *tonal* variants that share the champagne's saturation and value. Add a contrast assertion test so a
new swatch cannot be added below 4.5:1.

### F-06 · The type ramp exists but nothing uses it — and the Font Size setting barely works
- 9 styles, all with `fontFamily = NovaFontFamily` and `* scale` sizes (`Theme.kt:108–158`).
- **Zero** call sites read `MaterialTheme.typography.*` (verified: 0 matches).
- **309** call sites hard-code `fontSize = …`, across **~30 distinct sizes** (6, 8, 9, 10, 11, 12, 13,
  14, 15, 16, 17, 18, 19, 20, 21, 22, 24, 28, 30, 40, 42, 46, 48…).
- Only **12** places pass `fontFamily` explicitly (top bar, splash, theme file).

Consequence: **"Font Size (Normal/Large)" in Appearance changes almost nothing**, because a pinned
`fontSize` wins over the scaled style. A user with poor eyesight — a large share of TV audiences —
gets no help from the accessibility control you built for them.

There is also a 10-foot legibility problem independent of that: **13 instances at 10 sp and 2 at 9 sp**,
e.g. the catch-up badge at `9.sp` (`GuideScreen.kt:646`), recording badge at `9.sp`
(`Components.kt:853`), "BUFFERING…" at `10.sp` (`PlayerScreen.kt:661`), control labels at `10.sp`
(`PlayerSeekUi.kt:199`), multi-view labels at `10.sp` (`MultiViewScreen.kt:153, 271, 281`).
Default body copy is **13 sp across 67 call sites** — below comfortable 10-foot reading for secondary
information.

**Fix:** adopt the ramp in section 7, migrate the highest-traffic surfaces first (Home rows, Guide cells,
player OSD), and raise the floor: **no user-facing text below 11 sp, list titles 16–20 sp**. Then make
Font Size honest: either it scales the ramp (and the ramp is respected), or relabel it
"Text size — Large/Extra large" with a preview line so the effect is visible.

### F-07 · Token leakage: 5 reds, 13 radii, ~72 dp values
| Token family | Count now | Problem |
|---|---|---|
| Distinct hard-coded colour literals in `ui/` | **30** | bypasses the palette; theme changes miss them |
| Reds for one semantic family | **5** — `#FF4D4D` recording badge (`Components.kt:326,853`), `#FF3B30` live dot (`HomeLiveChrome.kt:144`), `#D63232` (`PlayerScreen.kt:560`), `NovaDanger #FF5C7A`, `NovaLive #E24B5A` | "recording", "live" and "error" read as three different products |
| Corner radii | **13** (1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 14 + 0) | no shape language; 5/6/7 dp are optically identical anyway |
| dp values | **~72** | 3/5/6/7/9/11/13/15 all appear |

**Fix:** collapse to the spec in section 7 — 3 semantic reds, 5 radii, an 8-step spacing scale. This is
mostly mechanical and is the cheapest "premium feel" upgrade available.

### F-08 · The app's own clock likely collides with the Android TV system clock
`NovaTopBar` renders its own time at the far right of the top bar, 28 dp in, muted 14 sp
(`Components.kt:159–167`). Android TV draws the system time + Wi-Fi + profile in exactly that corner,
over your window. Your `screenshot_03` appears to show the system cluster beside the app's own bar.

**Fix:** verify on device. If duplicated: drop the in-app clock by default (Android TV users already have
one), or move it to the left of the trailing controls. Keep the 15 s tick — that optimisation is right.
Also: the system overlay occupies roughly the top-right 240×56 dp, so *keep nothing interactive or
essential there*. Your `cat_guide` button and the sync/artwork status text (`HomeScreen.kt:462–486`)
sit in that zone today.

### F-09 · Cycle rows ignore Left/Right — the only way to change a value is to press OK repeatedly
`CycleRow` binds a single `dpadClickable { onChange(options[(i + 1) % options.size]) }`
(`SettingsComponents.kt:411–414`) with no `onKeyEvent` for Left/Right.

On TV, **Left/Right is the universal gesture for adjusting a value.** Here, changing Font Size from
Normal to Extra Large costs 4 separate OK presses that cycle *forward through every value*, with no way
back except more presses. `ToggleRow` inherits this (`:443–447`), including the iOS-style switch seen in
your screenshot — a touch affordance on a D-pad device.

**Fix:** add Left/Right handling (Left = previous, Right = next, OK = next as today for discoverability);
and render choices as a **segmented pill** (e.g. `Off · Normal · Fast` with the active segment filled) so
the available range and current position are visible at a glance instead of hidden behind a cycle.
Consider a `Slider` for genuinely continuous values.

### F-10 · Live OSD: a live programme-progress bar drawn as a seek bar
For a live channel the bar is filled from `nowNext.now.progress(now)` but rendered with the same 4 dp
track, accent fill and geometry as the VOD playhead (`PlayerScreen.kt:629–650`). Your `screenshot_04`
shows it — and it reads as "you can scrub this", which for live you cannot.

Meanwhile the transport row is VOD-shaped: `SkipPrevious / Rewind / Play-Pause / Forward / SkipNext /
Audio / Subtitles / More` (`PlayerScreen.kt:667–716`). On a live channel, Rewind and Forward are
**disabled** (`enabled = state.seekable && duration > 0`), so two of eight controls are permanently grey,
and Previous/Next silently mean "channel −/+" on live but "episode −/+" on VOD — same glyphs, different
meaning, no label to disambiguate. Ten-foot rule: *an icon that changes meaning is worse than no icon.*

**Fix — a live-specific OSD:** `[CH −] [⏸/▶] [CH +] [Record] [Guide] [Options]`, channel number and logo
leading the info block. Render live progress as a **programme timeline**: thin bar with start/end clock
labels (`20:15 ——●—— 21:00`), no handle, no accent fill, plus the programme name above it.

### F-11 · Two competing surfaces for the same moment (zap)
Digits entered on the remote render as a 48 sp centred number (`PlayerScreen.kt:768–772`) *while*
`quickZapVisible` renders the 560 dp bottom-left card with logo, number, name, now and next
(`:747–780`). Same user action, two answers in two corners.

**Fix:** keep the card (it is excellent) and fold the digits into it as the leading element; or keep big
digits and drop the card. One surface, consistently placed.

### F-12 · Empty states are dead ends with nowhere to focus
`EmptyState` is three text elements (`Components.kt:353–371`) — no action, and nothing focusable inside
the pane. On a TV, "No channels in this group yet." + "Add a playlist…" tells the user what to do but
gives them no way to do it; they must reason out that "add a playlist" lives in Settings.

**Fix:** add an optional primary action to `EmptyState` (`FocusButton`), and place initial focus on it
when the pane is empty. For first-run, `FirstRunCard` already does this (`HomeScreen.kt:1797`) — the
pattern exists, it just is not generalised. Also consider skeletons instead of a bare
`CenteredProgressIndicator` for poster panes (`HomeScreen.kt:1610–1614`): Vesper has **no loading
skeleton anywhere**, so a cold poster grid is a spinner in a large void.

### F-13 · Home chrome collapse is an unanimated layout jump
The category rail snaps between 156 dp and 72 dp, and the group pane is removed outright, with **no
`animateDpAsState` / `AnimatedVisibility` anywhere in `HomeScreen.kt`** (verified: zero matches).
At the same moment the clock and brand vanish (`showClock = chrome != "content"`). The user's peripheral
context changes instantly, mid-navigation, with no visual explanation of where the panes went.

**Fix:** animate the width (200–250 ms, `NovaEmphasized`) and cross-fade the group pane. Keep a
persistent 3–4 dp accent marker or the collapsed icon rail visible in `content` chrome so the user
retains a "you are in Live TV / Movies" anchor. This is the difference between "focus-driven" and
"disorienting".

---

## 5. P2 — flow, language and craft

| # | Finding | Detail & recommendation |
|---|---|---|
| F-15 | **"Long-press" is phone vocabulary** | `empty_favorites`: *"Long-press a channel and choose Favorite."* On a remote this is "press and hold OK". Standardise remote verbs across the deck: **Press OK**, **Press and hold OK**, **Press Back**, **Press Left/Right**. Note `empty_channels_hint` already says "with the D-pad" — pick one voice. |
| F-16 | **Onboarding under-explains the only thing that matters** | The Add-playlist card offers `M3U URL / Xtream Codes / Local file` with no subtext (`AddPlaylistScreen.kt:172–189`, `ModeTile` at `:242`). A first-time user does not know which one their provider gave them, and there is no "where do I find this?" escape hatch — the highest-risk moment for uninstall. Add a one-line description under each tile plus a helper link, and rename for clarity: *Playlist link (M3U)*, *Provider login (Xtream)*, *Playlist file*. |
| F-17 | **"Welcome. Configure your stream."** | "Configure" is a developer verb and "stream" is jargon. Try *"Add your IPTV provider to get started."* — and use the empty right-hand space (the card uses ~1/3 of a 1920 px frame) to explain the three options properly. |
| F-18 | **Settings is a flat 10-section rail** | `SettingsSection` spans PLAYLISTS → ABOUT (`SettingsScreen.kt:133`), 1 480 lines. Deep items (OpenSubtitles key, TMDB/OMDB keys, diagnostics) sit in the same list as Appearance. Group into 3 clusters (Content / Playback / System), or add a "Search settings" entry point — the standard Android TV escape from long D-pad travel. |
| F-19 | **Search/guide discoverability** | Search and sort live in the top bar (`HomeScreen.kt:491+`) while `Guide` is a `FocusButton` in the same cluster. Confirm focus *order* is rail → top bar → content; on TV, a control that sits above the content pane but is reached after it feels random. |
| F-20 | **Multi-view affordance** | `MultiViewScreen` long-press is wired to an empty lambda (`MultiViewScreen.kt:253`) — a control that accepts input and does nothing. Either remove the binding or give it the same actions menu as channels. |
| F-21 | **A11y: keep the contextual labels, extend the coverage** | Only ~21 `contentDescription` sites exist. `cd_logo`, `cd_poster`, `cd_play`, `cd_favorite` are orphaned while posters/logos use ad-hoc values. Guide grid cells are a wall of text for TalkBack. At the same time, the swatch semantics (role + selected + hex, `SettingsScreen.kt:1001–1008`) are exemplary — the same rigour applied to guide cells and settings rows would make Vesper one of the better TV apps for accessibility. |
| F-22 | **Focus-visible escape hatch at the edges** | With chrome collapsing, confirm there is always a deterministic Back path back to the rail (the `contentRefocusRequest` / restore-arming logic at `HomeScreen.kt:289–320` handles this carefully for content — verify the same for the rail and top bar). |

---

## 6. Motion

Keep what exists: 130 ms focus on a snappier curve than the 220 ms emphasized spec is exactly right for
D-pad responsiveness, and the reasoning in `Theme.kt:78–85` is correct. Two additions:
**pane transitions** (F-13) and **content cross-fades** when the group/category changes, so the screen
never hard-cuts. Respect `AnimSpeed.OFF` and `LowRam` as you already do — the guard logic is sound.

---

## 7. Proposed design tokens

**Type ramp (use these names; retire literals)** — TV reading distances need a bigger floor than phone:

| Role | Size / weight | Used for | Replaces |
|---|---|---|---|
| Display | 40 / SemiBold | Empty-state numerals, zap digits | 42, 46, 48 |
| Title L | 28 / SemiBold | Screen titles, dialog titles | 24, 28, 30 |
| Title M | 20 / Medium | Pane headers, list highlights | 19, 20, 21, 22 |
| **Body** | **16 / Normal** | Channel & poster titles, row primary text | 13, 14, 15 |
| Body S | 14 / Normal | Secondary rows, now/next | 12, 13 |
| Label | 12 / Medium +1.2 tracking | Metadata, badges, control labels | 9, 10, 11 |
| Micro | 11 / Medium | Absolute floor — timestamps in dense grids only | 8, 9, 10 |

**Spacing:** 4 · 8 · 12 · 16 · 24 · 32 · 48 · 64 (retire 3, 5, 6, 7, 9, 11, 13, 15, 19, 23, 25).
**Radius:** 0 (edge-to-edge rows) · 6 (chips/badges) · 8 (tiles, logos) · 12 (posters, panels) · 16 (modals) · full (circular controls).
**Colour semantics:** `live` (one red) · `recording` (one red, distinct from live or derived from it) ·
`danger` (one red) · `accent` + `onAccent` (computed by luminance — F-01) · `surface / surface2 / glass / muted / onBackground`.
**Overscan:** keep all content inside a 5 % safe area (≈ 48 px at 1080p) — the top bar's 28 dp padding is
tight against the system overlay zone.

---

## 8. Screen-by-screen

**Home / Live** — Strongest area. Priorities: F-13 (pane transitions), F-03/F-12 (empty states),
F-08 (clock zone), and make the now-playing channel visually distinct from the *focused* channel so
"browsing" and "watching" cannot be confused.

**Guide** — 230 dp channel column (`GuideScreen.kt:95`) is good. Programme cells use a 2 dp accent
progress bar (`:643`) — the cleanest progress treatment in the app; reuse it for the live OSD (F-10).
Catch-up badge at 9 sp is unreadable (F-06). `formatDay` uses a fixed pattern (`:806`) — fine, but
localise via `DateFormat.getBestDateTimePattern` for consistency with `formatDateTime` on the line below.

**Player** — Best single surface is the quick-zap card. Priorities: F-01 (focused controls),
F-10 (live OSD), F-11 (zap duplication). The Options sheet is coherent and well-scoped; the
`OPTIONS` header at 11 sp and the sleep-timer/"active" state text are good patterns.

**Settings** — Priorities: F-02 (enum names), F-09 (Left/Right + segmented), F-05 (accent palette),
F-18 (grouping). The left rail is well-proportioned; keep it.

**Movies / Series / Detail** — F-03 (copy), F-12 (skeletons), and give the poster grid a visible
"continue watching" progress treatment (currently a 4 dp bar — good — but no "resume" affordance on
focus). Series/Movies share `VodPane`; separate their language now before it spreads.

**Multi-view** — Remove the dead long-press (F-20). The 10 sp pane labels need to be 12–14 sp with a
tinted scrim; consider a per-pane channel number so users can tell tiles apart at a glance.

**Add Playlist / Onboarding** — F-16/F-17. This is the conversion screen; it deserves the most design
attention of any screen in the app.

---

## 9. Questions only the recordings can answer

1. Does the category rail → group → content focus path feel deliberate, or does the collapse surprise you?
2. When you hold Down through a long live channel list, does the **preview pane** change channel on every
   move? (`preview` defaults **on**, `autoplayPreview` off — `AppSettings.kt:20–21`.) This is the most
   likely "why did my channel change?" complaint.
3. On your device, **is the clock doubled?** (F-08)
4. How long does the OSD stay up, and is 5 s (`overlayTimeoutSec` default) long enough to read now/next?
5. When a pane is empty, where does focus land — and is it obvious? (F-12)
6. TalkBack: can you reach and understand the guide grid and the settings rows?

---

## 10. Appendix — how to get the recordings reviewed

This sandbox cannot reach Google Drive. To review the video content properly, convert it to frames and
bring those into the repo (or let me work from a locally-mounted copy):

```bash
# scripts/extract_video_frames.sh — see the repo for the full script
./scripts/extract_video_frames.sh IMG_6227.MOV 3     # one frame every 3 s
# → frames/IMG_6227/frame_0001.png …
```

Then either commit the frames under `docs/ui-review/frames/` (keep them small — 1280 px wide JPEG is
plenty) or drop the folder into the workspace and tell me. From frames I can produce a **timestamped,
annotated walkthrough** — annotations on the actual pixels, which is the review you originally asked
for. A cheap alternative: if the videos can be re-shared via a link this sandbox *can* reach (a GitHub
release asset or a public repo file would work), I can pull them directly.

---

## 11. Suggested 30-day sequence

**Week 1 — credibility (all P0).** F-01 ink rule · F-02 wire the 74 labels · F-03 category copy ·
F-04 re-shoot store assets. *These four are small and change how the app is perceived more than anything
else in this document.*

**Week 2 — system.** F-06 type ramp on the top 5 surfaces · F-07 collapse colours/radii/spacing ·
F-05 accent palette + reset.

**Week 3 — interaction.** F-09 Left/Right + segmented rows · F-13 pane transitions · F-12 actionable,
focused empty states + skeletons.

**Week 4 — the 10-foot experience.** F-10 live OSD · F-11 zap consolidation · F-08 clock zone ·
F-16/F-17 onboarding copy and layout.

Then re-record the walkthrough videos — the "before/after" of a single month will be the best product
marketing you have.

## 12. Verification outcome (2026-10-07)

The findings were independently verified by your Gemini against `fc05d87`, which also extracted
ffmpeg frames from both recordings on your TCL 4K Android TV. Full report:
`UI_UX_REVIEW_VERIFICATION_2026-10-07.md`.

- **14 of 16 items confirmed** (11 findings + N-1/N-2/N-3), several now with on-device frame evidence.
- **F-11 withdrawn** — refuted: the two zap surfaces are driven by different inputs
  (numeric keys vs channel up/down).
- **F-08 closed on device** — the TCL Google TV recording shows no system-clock collision.
- **4 new defects found by the verifier** — M-1 audio-sync label wrap · M-2 channel-name
  truncation · M-3 clipped focus glow · M-4 side-sheet header semantics — re-verified in source.
- **Counts corrected:** 113 orphaned strings (not 117) · 21 enum-label orphans (not 23) ·
  32 distinct sp values (not ~33).
- **Severity disputes recorded** (verification report §5) — the verifier rated 8 items one notch
  lower; the defects are confirmed either way.

**Open items: 18** — P0: F-01..F-04 · P1: F-05, F-06, F-07, F-09, F-10, F-12, F-13, N-2, N-3, M-1 ·
P2: N-1, M-2, M-3, M-4.

---

*Every finding above is reproducible from this commit. Line references are to
`app/src/main/java/com/nova/iptv/**` unless a resource path is given.*
