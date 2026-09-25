# Design Assessment — NovaIptv / Vesper (studio.vesper.player)
**Role: World-class Android UI / Product Designer**  
**Project version audited:** 1.0.6 (versionCode 6) at `0e85116` / `eb5f2f7`  
**Date:** 2026-09-19  
**Files inspected:** `Theme.kt`, `HomeScreen.kt`, `PlayerScreen.kt`, `AddPlaylistScreen.kt`, `MobileHomeScreen.kt`, `SettingsScreen.kt`, `MobileNavHost.kt`, `PlayerViewModel.kt`, strings/resources.

---

> **Reviewed 2026-09-24** against the tree at `3752113`: see `docs/DESIGN_DOCS_REVIEW_2026-09-24.md`.
> Several line-level claims here are stale (the hero title is already clamped to two lines, `scaleOnFocus` is 1.05f, `PlayerScreen.kt` is 1,463 lines) and the poster-density suggestion conflicts with a fixed crash. The palette, type and motion readings are accurate.

## Executive Summary — The Short Answer

**If I were you, I would keep almost everything you have, but I would design it with one governing principle:** *The app is already a luxury product. Do not make it "friendly." Make it authoritative.*

Your current design is rare in the IPTV space. Most IPTV apps look like reskinned M3U parsers with default Material colors and Comic Sans energy. Vesper does the opposite: dark cinema palette (`#08070C` background, `#C9A36A` gold accent), custom geometric typography (`NovaFontFamily` / Outfit), glass surface layers (`NovaGlass` with 0.78 opacity), and an aggressively organized 3-pane TV layout that treats focus management like a game engine feature. That is the correct instinct. The risk is not that it looks wrong — it is that the feature surface (player overlay with submenus inside submenus, settings with 7+ sections, guide with archive + quick zap + virtual groups + numeric jump) will eventually collapse under its own information density.

**My design recommendation in one sentence:** *Keep the luxury dark identity, but impose stricter information hierarchy — every screen should feel like a premium streaming service (Apple TV, Netflix, TiviMate), not a settings panel with a video behind it.*

---

## 1. Brand Identity & Visual Language (What Works Best)

### The Midnight Theme — Keep It Sacred
Your palette (`Theme.kt` lines 28-56) is exceptional:

| Token | Value | Design Note |
|---|---|---|
| `NovaBg` | `#08070C` | Near-black with a cool blue undertone — avoids the muddy brown-black of cheap dark modes. |
| `NovaSurface` / `NovaSurface2` | `#110F18` / `#1C1826` | Two-step elevation creates depth without needing drop shadows. |
| `NovaAccent` | `#C9A36A` (gold/amber) | Warm metallic accent against cool dark surfaces — reads as premium, not gaming. |
| `NovaLive` | `#E24B5A` (rose-red) | Only used for live indicators — avoids the overused "danger red." |
| `NovaMuted` | `#9A9286` (warm grey) | Keeps secondary text readable without pure white noise. |

**My opinion:** This palette is the single best design decision in the project. Most IPTV apps use flat black (`#000000`) + bright blue (`#2196F3`) which makes everything look like a router admin panel. Your gold-on-cool-black reads like a luxury hotel lobby. **Do not lighten the accent, do not add a second accent color, and do not make the light theme (`ThemeName.LIGHT`) the default.** The light theme exists for accessibility; treat it as an alternate, not an equal.

### Typography
Your scale (`Theme.kt` lines 108-162) uses `Outfit` (variable font). The scale is aggressive:

- `displayLarge`: 30sp, -0.4 letter spacing, SemiBold
- `headlineMedium`: 24sp, -0.2 letter spacing, SemiBold
- `bodyLarge`: 14sp, 20sp line-height

This works because Android TV is viewed at 10ft. At mobile distance, the same type feels authoritative. The negative letter spacing (`-0.4sp` on display) is a premium typography trick — it makes text feel tighter and more designed. **Keep it.**

### What I Would Change — Typography
- **Add a "caption" scale** (9-10sp) specifically for EPG time labels and remote button labels, separate from `labelSmall`. Currently `labelSmall` (11sp) is doing too many jobs.
- **Standardize letter spacing rules:** You have `-0.4`, `-0.2`, `+1.4`, `+0.8`. Create a token table (`spacing-tight`, `spacing-normal`, `spacing-wide`) rather than hard-coding. This is a maintainability issue, not a visual one, but it affects design consistency.

---

## 2. Layout Architecture — TV vs. Mobile

### TV Layout (HomeScreen.kt): The 3-Pane Strategy
Your layout (`HomeScreen.kt`, line 452+) is:

```
[Category Pane (156dp or 72dp collapsed)] + [Group Pane (220dp)] + [Content Pane (remaining weight)]
```

This is the TiviMate / Plex / Apple TV Live model. It is correct. The content pane can split into:
- `Live` → `List` left + `PreviewPane` right (16:9 preview with `PlayerView` surface — lines 626-671)
- `Movies` / `Series` → Full-width poster grid (`PagedVodPane`)

**Strengths:**
- Focus restoration (`focusRestorer`, `rememberFocusRestorer`) handles D-pad navigation gracefully.
- The preview pane (`PreviewPane`) with real-time `PlayerView` is a high-end feature — most IPTV apps don't have live preview in the home screen.
- Collapsing categories (`catCollapsed`) frees horizontal space.

**My Design Changes for TV:**

1. **Unify the pane borders.** Currently the category/group/content separation is implicit (spacing only). I would add a very subtle vertical divider (`1.dp`, `colors.accent.copy(alpha = 0.12)`) between panes. This makes the structure readable at a glance without adding noise.

2. **Standardize focus glow size.** You have `FocusGlow = 6.dp`, `FocusRing = 2.dp`, `focusHighlight` with `scaleOnFocus(1.02f)`. The glow is excellent, but it should be consistent across all interactive surfaces — some cards (poster cards in `PagedVodPane`) may not use the same glow intensity. Audit `PosterCard` and `ChannelRow` to ensure the focus treatment is identical.

3. **Reduce content pane density in Movie/Series mode.** The current `PagedVodPane` uses a grid with `PosterSize` (likely 2:3 posters). At 1080p TV resolution, you can show 5-6 posters horizontally. If the grid is denser, it feels like a database, not a library. I recommend enforcing a maximum of 5 posters visible horizontally (`maxWidth` or `lazyGrid` cell sizing), forcing pagination rather than dense packing.

### Mobile Layout (MobileHomeScreen.kt + MobileNavHost.kt)
Your mobile shell (`MobileNavHost.kt` per STATUS.md line 435) uses:

- Phone (`< 600dp`): Material 3 `NavigationBar` (bottom)
- Tablet (`>= 600dp`): Material 3 `NavigationRail` (left side)
- Navigation hides on Player and Detail screens for edge-to-edge media.

This is correct Material 3 responsive behavior. The `MobileHomeScreen` uses a `LazyColumn` with:
- Hero pager (`HorizontalPager`) with spotlight slides
- Continue Watching rail
- Up Next card
- Category rails (`LazyRow` for Live, Movies, Series)

**My Design Changes for Mobile:**

1. **Hero slide typography is too heavy.** The hero uses `headlineLarge` (24sp, Bold) for the title + `labelMedium` for subtitle + buttons stacked vertically (`FlowRow`). On a narrow phone, this creates vertical crowding. I would:
   - Move the CTA buttons (`Play` / `Details`) to the right of the title (side-by-side), not below the subtitle.
   - Cap the hero title at 2 lines (`maxLines = 2`) with ellipsis — currently it allows more lines which pushes the button down.

2. **Rail headers need more vertical breathing room.** `MobileHomeRailHeader` uses `Arrangement.spacedBy(8.dp)` within a `Row`. Between the rail header and the first card, use `Spacer(height = 12.dp)` instead of `10.dp` — small differences accumulate into a more premium spacing rhythm.

3. **The "Because You Watched" rail title needs hierarchy.** It uses `titleLarge` with dynamic seed title insertion. This makes the title length unpredictable. I recommend using `labelMedium` for the seed title (`"Because you watched: The Crown"`) and `titleMedium` for the recommendation title, keeping the header fixed-size.

---

## 3. Player Experience (PlayerScreen.kt) — The Critical Screen

The player is where users spend 90% of their time. Your `PlayerScreen` (`PlayerScreen.kt`, 1,094 lines) handles:
- Full-screen `PlayerView` (Media3, `useController = false`)
- Touch overlay (`clickable` on video surface) to toggle controls
- Bottom gradient overlay with title, now/next info, progress bar
- Transport controls (previous, play/pause, next, seek, audio/subtitle, options)
- Submenus within options (`audio`, `video`, `sleep`, `playback`, `picture`, `tools`)
- Quick zap (numeric channel jump with `# <digits>` glass badge)
- Quick list drawer (`MiniEpgDrawer`) with group cycling and archive (`MiniEpgArchiveView`)
- Error card (`GlassPanel` with retry / external / guide actions)

### What Is Excellent
- **The bottom gradient (`Brush.verticalGradient`)** hides control text against any video content. Smart.
- **The `zapDigits` glass badge** (line 946) is a beautiful detail — centered, rounded (`RoundedCornerShape(14.dp)`), dark translucent background (`Color.Black.copy(0.78f)`), large bold digits (`48.sp`). This feels like a premium cable box feature.
- **Quick list / archive integration** (`MiniEpgDrawer`) without interrupting playback is a high-value feature.
- **Picture-in-picture** support (`pictureInPictureMode`) is handled cleanly.

### What I Would Redesign — Player Overlay Hierarchy

The current player overlay has a nested structure that creates cognitive friction:

```
Overlay ON → Bottom controls visible
  → Click "More" (⋮) → Options Sheet opens (right-side glass panel)
    → Click "Picture" → Submenu "video" opens inside the same sheet
    → Click "Play" (for live) → Submenu "playback" opens inside the same sheet
```

This is a nested menu inside a side sheet. At TV distance, this is hard to navigate with D-pad because the focus path goes deep.

**My Recommendation — Replace Nested Submenus with a Horizontal Tab Bar:**

Instead of:
```
[Play] [Picture] [Tools] → opens submenu list vertically
```

Use:
```
[Playback  |  Picture & Sound  |  Tools  |  Quick List  |  Archive]
```
As a horizontal pill/tab bar at the bottom (replacing the transport row temporarily when open). Each tab is a flat list (no nested menus). This reduces depth from 2 levels to 1.

If you keep the vertical submenu (`subMenu == "audio"` etc.), at minimum:
- Add a **back arrow** button at the top of the submenu (currently `subMenu = null` on close — implicit, not explicit).
- Change the submenu header from `uppercase()` text (`overlay_audio`) to a clear back-navigation title (`"← Audio & Subtitles"`).

2. **Standardize GlassPanel sizing.** The error card (`width(420.dp)`), options sheet (`width(300.dp)`), next-episode countdown (`width(360.dp)`), and quick zap (`width(560.dp)`) all use different widths. Choose 2 widths maximum: `medium` (320dp) for dialogs/alerts, `wide` (440dp) for content-rich panels. This creates visual consistency.

3. **The progress bar for live streams** uses a custom `Box` with gradient overlay. This is fine for live (no seek), but the `bufferedSafe` calculation line 816-817 is fragile (checks `isFinite()` manually). Ensure the progress indicator never disappears suddenly when `duration == 0L` — the current guard is good but should be tested with synthetic `duration = -1`.

---

## 4. Settings Screen (SettingsScreen.kt) — The Monster

Your settings screen is 1,902 lines. It handles:
- Playlists, Appearance, Guide, Player, Parental, Recordings, General (7 sections per `SettingsSection` enum, line 144)
- Provider health (`ProviderAccountStatus`), connection limits (`ProviderConnectionLimits`)
- Remote button customization (`RemoteButtonPolicy`, 8 actions + press types)
- Backup/restore, local media browser, mobile setup
- Recording summary with storage stats
- Theme selection (Midnight, Dark, Cinema, Light) + accent swatches + font scale + animation speed

This is the most feature-dense settings screen I have seen in a media app. That is not a criticism — it reflects a power-user product.

**My Design Changes:**

1. **Group settings into 3 tiers, not 7 equal tabs.** The current `SettingsSection` treats all 7 as equal weight. I recommend:
   - **Primary:** Appearance (theme, accent, font, animation), Player (remote buttons, playback), Guide
   - **Secondary:** Playlists, Recordings (with storage summary prominently shown), Parental
   - **Advanced:** General (backup, diagnostics, network, version — hidden behind a scroll or collapsible)

2. **The remote button customization (`RemoteButtonPolicy`) is amazing but invisible.** Most users will never discover it. Add a small "Remote Setup" card at the top of the Settings > Player section that shows a preview of the current mapping (`"OK Short → Play/Pause"`) — a visual teaser that teaches the feature exists.

3. **Storage stats need a visual bar.** The `RecordingSummary` (`count`, `bytes`, `freeBytes`) is text-only. I would add a thin horizontal progress bar (`LinearProgressIndicator`) showing used/free recording storage, with the `bytes` value overlaid as text. This is standard in every modern media app (Plex, Emby, Jellyfin) and is more intuitive than numbers alone.

---

## 5. Add Playlist (AddPlaylistScreen.kt) — The Onboarding Moment

Your redesigned `AddPlaylistScreen` (STATUS.md line 106, `AddPlaylistScreen.kt`) uses a 4-card grid (`ChooserGrid`):

```
[Smart URL] [Local Media] [Restore Backup] [Mobile Login (QR)]
```

This is clean, balanced (single-page 4x2 grid, 108dp height, no vertical scroll), with D-pad focus and glow borders. The `SmartForm` detects URL patterns (`player_api.php` → Xtream, `stalker` → Stalker) and collapses manual branches. The `MobileLoginForm` serves a local HTTP server with a QR code.

**My Design Opinion — Excellent, But One Change:**

The `ModeTile` cards (`AddPlaylistScreen.kt` lines 701-764) use a centered icon (`36.dp`) + bold title (`13.sp`) + subtitle (`10.sp`) inside `GlassPanel`. This is readable. However, the subtitle text (`"URL, Xtream, Stalker"`) is too generic. I recommend using the subtitle for the *primary action*, not the category: `"Enter URL or portal"`, `"Browse device storage"`, `"Restore from file"`, `"Set up from phone"`. This tells the user what will happen after the click, reducing anxiety.

Also, the `HeaderBackButton` (`line 767`) uses `Close` icon (`Icons.Default.Close`). A back navigation should use an arrow (`ArrowBack`), not a close (`X`). The close icon implies cancellation/destruction; back implies navigation. Change the icon to `Icons.AutoMirrored.Filled.ArrowBack`.

---

## 6. Motion Design & Micro-Interactions

Your motion system (`Theme.kt` lines 78-96) uses:
- `NovaEmphasized` easing (`0.05, 0.7, 0.1, 1.0`) — premium, slow start, fast finish
- `NovaFocusEasing` (`0.3, 0.0, 0.1, 1.0`) — snappy for D-pad focus
- `FocusAnimMs = 130`
- Default `animMs = 220`

This is sophisticated. The separation of focus animation (`130ms`) from general animation (`220ms`) shows you understand that D-pad input must feel instant.

**My Additions:**

1. **Hero pager auto-advance (`MobileHomeHeroPager`, line 176-186)** advances every 6 seconds. Add a subtle scale/opacity transition (`tween(800, easing = LinearEasing)`) for the slide change, not just a snap. The current `HorizontalPager` uses Compose's default transition — add `Modifier.graphicsLayer` alpha/scale in `MobileHomeHeroPager` during page scroll.

2. **GlassPanel focus state (`GlassPanel`)** should have a very subtle background color shift (`alpha` increase from `0.78` to `0.92`) when focused, not just a glow border. This creates a "lifted" feeling that reinforces the glass material metaphor.

3. **Player overlay fade-in (`fadeIn()` / `fadeOut()`)** is good. Consider adding `slideInHorizontally` for the options sheet (`state.sheet`) from the right edge — it already uses `slideInHorizontally` for `MiniEpgDrawer`. Unify the direction: right-side sheets should always slide in from right.

---

## 7. Accessibility & Focus Design

Your TV focus system (`Theme.kt` `FocusRing`, `FocusGlow`, `scaleOnFocus(1.02f)`) is well thought out. The `TvLazyColumn` and custom `focusHighlight` handle D-pad navigation. The `BackHandler` integration (`line 447`) for collapsing categories is clean.

**Gaps identified in STATUS.md (line 446):** TalkBack label audits, swipe-to-volume/brightness gestures, PiP `onUserLeaveHint` wiring are deferred. As a designer, I would prioritize:

1. **TalkBack order on TV.** The 3-pane layout must have a logical focus traversal (left → middle → right → content). Ensure `focusProperties` (`left`, `right`) on `CategoryPane`, `GroupPane`, and content pane define the exact traversal path.
2. **Content descriptions for all icons.** The `PlayerControlIcon` (`line 848`) uses `label` parameter for content description. Ensure every icon in `PlayerScreen` (audio, subtitles, aspect, record, multi-view) has a non-empty `label` string resource. This is likely done (strings are extracted per STATUS.md line 49), but verify.

---

## 8. What I Would NOT Change

To be clear — these are your strengths. Preserve them:

- **The luxury dark identity** — do not make it "friendly" with bright blues or flat greys.
- **The gold accent (`#C9A36A`)** — do not replace with orange or green.
- **The 3-pane TV layout** — it is the correct information architecture for IPTV.
- **The preview pane** (`PreviewPane` with `PlayerView`) — rare, valuable feature.
- **The custom typography scale** — negative letter spacing and large sizes work.
- **The glass surface system** (`GlassPanel`, `NovaGlass`) — creates depth without shadows.
- **The numeric zap (`zapDigits`)** — premium cable-box feel.
- **The mobile setup with QR (`MobileLoginForm`)** — genuinely innovative for TV onboarding.

---

## 9. Final Design Directive — If I Were You

**Short-term (next sprint):**
1. Fix the `Close` icon → `ArrowBack` in `AddPlaylistScreen.kt`.
2. Change subtitle text in `ModeTile` from category description to action description.
3. Add a visual storage usage bar to Settings > Recordings.
4. Unify `GlassPanel` widths (320dp / 440dp max).

**Medium-term (next release):**
1. Redesign player submenu navigation from nested vertical list to horizontal tab bar (`Playback | Picture & Sound | Tools | Quick List | Archive`).
2. Add `caption` typography scale for EPG time and remote button labels.
3. Audit all `PosterCard` and `ChannelRow` focus glow consistency.
4. Add a remote button mapping preview card in Settings.

**Long-term (product vision):**
1. Keep the luxury identity sacred. If you add a new theme, it should be another shade of dark (e.g., "Midnight Blue" `#060D14`), not a light theme.
2. The app's design quality is now a competitive moat. Document the design tokens (`Theme.kt` palette + typography + spacing + motion) in a design-system file (e.g., `design-system.md`) so future screens (like the deferred "For You" shelves) cannot drift from the established language.

---

*Assessment completed on source at `C:\Users\Raja\Documents\GitHub\NovaIptv`.*  
*Verified against: `Theme.kt`, `HomeScreen.kt`, `PlayerScreen.kt`, `AddPlaylistScreen.kt`, `MobileHomeScreen.kt`, `MobileNavHost.kt`, `SettingsScreen.kt`, `STATUS.md`, and build verification `testDebugUnitTest` / `lintDebug` / `assembleDebug` at `eb5f2f7`.*
