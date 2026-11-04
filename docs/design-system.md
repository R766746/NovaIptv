# Nova IPTV design system

Single source of truth for tokens and interaction rules. Prefer this file over
root-level design essays when implementing UI. Values are taken from the tree
at the time of writing; if code and this doc disagree, **code wins** — update
the doc in the same change.

## Colour

App colours go through `LocalNovaPalette` (`Theme.kt`), not
`MaterialTheme.colorScheme` (TV Material3 scheme is a thin bridge only).

| Role | MIDNIGHT default | Notes |
|---|---|---|
| Background | `#08070C` (`NovaBg`) | |
| Surface / Surface2 | `#110F18` / `#1C1826` | |
| Accent | `#C9A36A` (`NovaAccent`) | User-overridable via `accentArgb` |
| Muted text | `#9A9286` | |
| Live / danger | `#E24B5A` / `#FF5C7A` | |
| Glass fill | `#C7121018` (`NovaGlass`) | |

Themes: `ThemeName.{MIDNIGHT, DARK, CINEMA, LIGHT}` via `paletteFor(settings, lowRam)`.
Do **not** invent a second accent or drive accents from artwork/`Palette` API
(that dependency is not in the project).

## Typography

- Family: Outfit (`Theme.kt` `novaTypography`)
- Letter spacing conventions in use: title −0.4 / −0.2, labels +1.4 / +0.8
- Always user-facing copy through `strings.xml` (no hardcoded English in new UI)

## Motion & focus (TV)

| Token | Value | Where |
|---|---|---|
| `NovaEmphasized` | cubic(0.05, 0.7, 0.1, 1.0) | General motion |
| `NovaFocusEasing` | cubic(0.3, 0, 0.1, 1.0) | Focus only |
| `FocusAnimMs` | 130 | Focus animations |
| `NovaFocusScale` | **1.05f** | Default `scaleOnFocus` / `cardFocus` |
| `FocusRing` / `FocusGlow` | 2.dp / 6.dp | Glow border |

Modifiers live in `nav/FocusKit.kt`:

- `scaleOnFocus(focusedScale = NovaFocusScale)` — scale only
- `glowBorderOnFocus` — accent ring
- `focusHighlight` — combined scale + tint + border (default scale 1.02 for dense rows)
- `cardFocus(radius)` — canonical card: `NovaFocusScale` + glow
- `dpadClickable` — OK / click + optional long-press

**Do not flatten every scale to 1.05.** Intentional overrides:

- Guide dense rows: `1.02f`
- Player seek primary/secondary: `1.08f` / `1.12f`
- Local media tiles: `1.1f`

## Layout tokens

| Token | Value | Use |
|---|---|---|
| `PaneCategories` | 210.dp | Home category pane |
| `PaneGroups` | 220.dp | Home group pane |
| `PanePreview` | 300.dp | Home preview |
| `GlassPanelWidthDialog` | **320.dp** | Compact dialogs (PIN, menus, toasts) |
| `GlassPanelWidthContent` | **440.dp** | Standard content dialogs |
| `PosterRadius` | 12.dp | |
| `ScreenPad` | 28 × 18.dp | TV screen padding |

### GlassPanel width policy

Prefer the two tokens above for **new** panels. Existing outliers are deliberate
and must not be bulk-rewritten without a visual pass:

- **~300.dp** — player side drawer (`fillMaxHeight`)
- **196.dp** — VOD toolbar chip
- **480–520.dp** — first-run, assign-EPG, multi-view replace, playlist sync
- **620 / 760.dp** — guide dialogs
- **860.dp** — live chrome strip

`GlassPanel` itself is in `ui/components/Components.kt`.

## Mobile tokens (`MobileDimens`)

Screen pad 16.dp, card radius 8.dp, chip 16.dp, sheet 24.dp, poster 110×165
(2:3), channel card 160×90 (16:9), top bar 56.dp. Spacing: 4 / 8 / 16 / 24.dp.

Phone vs tablet: `screenWidthDp >= 600` → `NavigationRail`, else `NavigationBar`
(`MobileNavHost`).

## Haptics (mobile only)

`ui/mobile/MobileHaptics.kt` → `rememberMobileHaptics()`.

| Call | When |
|---|---|
| `tick()` | Tab change, secondary tap |
| `confirm()` | Primary action, PIN submit |
| `reject()` | PIN error |

No-ops when `LowRam.isLowRam`. **Never** call from TV composables.

## Player (standing decisions)

- TV-parity touch: tap, double-tap ±10 s (1/3 zones), vertical swipe (right =
  volume, left = brightness)
- Live: prev/next + channel-switcher sheet
- Custom controls (`useController = false`)
- Submenu depth: back-arrow + title header (not a tab-bar rewrite unless a
  dedicated round is scheduled)
- Trailers play in-app; external YouTube only via an explicit button

## Recordings storage UI

`RecordingSummary` exposes `bytes`, `freeBytes`, `count`, `active`, `scheduled`.
Both TV Settings → Recordings and mobile Settings show used/free text plus a
bar: ratio = `bytes / (bytes + freeBytes)` when free is known.

## What not to do

- No `androidx.palette` / genre-adaptive accents
- No navigation click sounds on TV
- No Ken Burns on the hero while trailers are opt-in
- No full-screen backdrop blur on low-RAM targets
- No focus-to-fullscreen on MultiView (focus already selects audio)
- No second center-consuming `onPreviewKeyEvent` on `TvTextField`
- No `action_cancel` on the MultiView warning dialog

## Audit scope

This guide and the current theme/source files define active design guidance. Historical design reviews and recommendations are retained under `docs/archive/` and must not be used as current audit findings or task lists.

## Player options sheet (TV)

Top-level sections are a **horizontal tab row** (Playback when live / Picture & Sound / Tools).
Nested drills (Audio, Subtitles, Video quality, Sleep) keep a **back arrow + title** header.
Back: nested → parent tab; top-level tab → close sheet. Do not put Quick List or Archive in this sheet.

## TV rail scroll (`BringIntoViewSpec`)

All `TvLazyRow` / `TvLazyColumn` / `TvLazyVerticalGrid` provide a shared
`LocalBringIntoViewSpec` from `FocusKit` (Android TV list guide formula):

- Pivot: `parentFraction = 0.28`, `childFraction = 0` (leading edge near 28% of viewport)
- Motion request: `FocusAnimMs` + `NovaFocusEasing`; **snap** when `LowRam` or animations off
  (foundation 1.8 may ignore the animation spec; the pivot distance still applies)
- Math is pure and unit-tested (`NovaTvScrollTest`); device feel is gated by
  `ChannelScrollBenchmark` (re-run after changing the fractions)

Do not add a second per-screen BringIntoViewSpec without a reason that beats the shared one.

