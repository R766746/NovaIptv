# The two design documents, checked against the tree (2026-09-24)

Reviewed: `DESIGN_REPORT_AS_WORLD_BEST_UI_DESIGNER.md` and `DESIGN_VISION_2026.md`, both committed in
`ae0024c` and sitting at the repo root. Method: every line-level claim in both documents was checked
against the source at `3752113` — files opened, constants read, symbols grepped — rather than accepted on
its own authority. Where the documents cite a commit, the commit was resolved in this repo.

**Verdict in one line:** the assessment is the more useful of the two — its readings of the code are mostly
accurate and four of its recommendations are worth doing; the vision document is a strategy deck whose
"verified foundations" are real but a third of whose *proposals* are already built, and whose technical
paths name files, methods and a dependency that do not exist in this repository.

---

## 1. Claims verified true

The assessment clearly read the code it names. Everything below is exact.

| Claim | Evidence |
|---|---|
| Palette: `#08070C` bg, `#C9A36A` accent, `#9A9286` muted, `#110F18`/`#1C1826` surfaces, `#E24B5A` live | `Theme.kt:29-38` — all five match |
| Outfit variable font | `res/font/outfit_variable.ttf`, `Theme.kt:102-107` |
| `displayLarge` -0.4sp, `headlineMedium` -0.2sp, spacing set {-0.4, -0.2, +1.4, +0.8} | `Theme.kt:109-160` |
| `NovaEmphasized` = (0.05, 0.7, 0.1, 1.0), `NovaFocusEasing` = (0.3, 0.0, 0.1, 1.0), `FocusAnimMs = 130` | `Theme.kt:78-86` |
| `FocusRing = 2.dp`, `FocusGlow = 6.dp`, `scaleOnFocus` | `Theme.kt:252-253`, `FocusKit.kt:77` |
| Category pane 156 dp, 72 dp collapsed; group pane 220 dp; content pane weighted | `HomeScreen.kt:549`, `Theme.kt:250` (`PaneGroups`), `HomeScreen.kt:573` |
| `PreviewPane` with a real `PlayerView`; `PagedChannelPane`, `PagedVodPane`, `GroupPane` all exist | `HomeScreen.kt:1494`, `:1070`, `:1637`, `:827` |
| Player: `useController = false`, quick-zap badge at 48.sp, PiP wired | `PlayerScreen.kt:163`, `:946-959`, `:121-128` |
| Four different `GlassPanel` widths — 560 / 420 / 360 / 300 dp | `PlayerScreen.kt:908`, `:1006`, `:992`, `:1022` — **the inconsistency is real** |
| Nested submenus `audio / sub / video / sleep / playback / picture / tools`, uppercase headers | `PlayerScreen.kt:1037-1049` |
| SettingsScreen is 1,902 lines with a 7-value `SettingsSection` enum | exactly 1,902; enum at `:144` |
| `RecordingSummary(count, bytes, freeBytes, …)` is text-only, no usage bar | `SettingsScreen.kt:159-167`; no `LinearProgressIndicator` in the file |
| Remote-shortcut customization exists but is buried in Settings | `SettingsScreen.kt:1356-1364`, `remote_buttons_hint` `strings.xml:533` |
| Add-playlist header uses a Close icon; first tile subtitle reads "URL, Xtream, Stalker" | `AddPlaylistScreen.kt:783`, `:632`/`:669` |
| Mobile shell: bottom `NavigationBar` on phone, `NavigationRail` on ≥600 dp | `MobileNavHost.kt:251-253` |
| Hero auto-advance is 6 s and pauses on interaction | `MobileHomeScreen.kt:90`, `:177-186` |
| Vision doc's "verified foundations": contextual hero, EPG-aware live rail, episode-aware Continue Watching, personalisation rails, viewport-gated collection | all present in `MobileHomeScreen.kt` / `HomeViewModel.kt`; the claim that the Home plan shipped is substantively correct |
| `LowRam` exists and is already used to gate animation | `core/perf/LowRam.kt:7-22`, `MobileHomeScreen.kt:177` |
| `BringIntoViewSpec` is available (Compose BOM 2025.06.01 → foundation 1.8.x; `compileSdk`/`targetSdk` 36) | `gradle/libs.versions.toml:5`, `app/build.gradle.kts:118-125` — **feasibility claim holds** |
| `1dcd678` and `eb5f2f7` are real ancestors of this branch | resolved; both are in `main`'s history |

## 2. Claims that are wrong, stale, or cite something that does not exist

| Claim | What the tree says |
|---|---|
| "`focusHighlight` … in `Components.kt`" (vision, Layer 2) | `focusHighlight` is `nav/FocusKit.kt:144`. `Components.kt` hosts `FocusButton` |
| "Modify `MultiviewTile.kt`" (vision, Layer 3) | **No such file.** `MultiViewTile` is a private composable at `MultiViewScreen.kt:237` |
| "Expose `vm::addChannelToMultiView(channel)`" | **No such method.** `MultiViewViewModel` has `selectTile(index, channel)` `:192` and `acquireTileLease` `:240` |
| "trigger `PlayerViewModel::toggleFullscreen`" | **No such method** on `PlayerViewModel` |
| "Audio Focus Indicator … beyond UI scope, flag for future" | **Already implemented.** `MultiViewScreen.kt:254-255` sets `player?.volume = if (it.isFocused) 1f else 0f`; a focused tile also shows an "audio active" badge `:282-288` and a focus glow `:252`. Layer 3's "Active Focus Highlight" is therefore half-built already |
| "Use `Palette` API" for adaptive accent theming | `androidx.palette` is **not a dependency** (`gradle/libs.versions.toml` has no entry) — the proposal needs a new dependency, which contradicts its own "avoid heavy dependencies" mitigation |
| "hero slide's `backdropUrl`" | `HomeHeroSlide` has `imageUrl` (`HomeViewModel.kt:155`); `backdropUrl` lives on `VodItem` |
| "Apply via `MaterialTheme.colorScheme`" | This app colors through `LocalNovaPalette`, not Material's scheme (`Theme.kt:169-181`). Applying a scheme change alone would not reach the screens |
| "`MobileHomeRailHeader` uses `Arrangement.spacedBy(8.dp)`" | It uses `SpaceBetween` inside `Row` with no `spacedBy` (`MobileHomeScreen.kt:498-504`). The 10 dp spacer it wants changed is real (`:973`) |
| "Cap the hero title at 2 lines — currently it allows more" | Already `maxLines = 2` with ellipsis (`MobileHomeScreen.kt:329`); the CTAs are already a `FlowRow` (`:364`) — that was `7c8d40b` |
| "`scaleOnFocus(1.02f)`" as the project's focus scale | The default is **1.05f**, and the nine call sites use 1.02 / 1.03 / 1.04 / 1.05 / 1.08 / 1.10 / 1.12 (`GuideScreen.kt:800`, `BackupDialogs.kt:319`, `PlayerSeekUi.kt:156`, …). The *observation* (inconsistent) is right; the number is not the project's |
| "`PlayerScreen.kt`, 1,094 lines" | **1,463 lines** today — +34 % since the document was written |
| STATUS.md:446 cited for "swipe-to-volume/brightness … deferred" | That line is a dated 2026-09-19 record. The mobile player has had left-half brightness / right-half volume swipes since the touch rebuild (`MobilePlayerScreen.kt:236-273`) |
| "audited at `0e85116`" | That SHA is **not in this repository** (`eb5f2f7` is) |
| "All hardcoded English moved to `strings.xml`" (vision, mobile Home section) | True for `MobileHomeScreen.kt` (zero literals found). Not true repo-wide: the mobile Settings screen alone held 37 literals until `a5b501a`, and the add-playlist first tile still has a hardcoded `"URL, Xtream, Stalker"` (`AddPlaylistScreen.kt:632`) |

## 3. Proposed as new, already in the tree

This is the most expensive kind of error in a design document — it turns into re-done work or, worse, work
that *undoes* a deliberate decision.

| Proposal | Reality |
|---|---|
| "Audio focus indicator" (vision Layer 3) | Shipped, with a visible badge |
| "Active focus highlight" on multiview tiles (border + accent) | Focus glow and audio badge exist (`:252`, `:283`). Only the 1.05× scale is absent |
| Hero title clamp + CTA reflow (assessment §2) | Both shipped (`7c8d40b`, `864802c`) |
| "Reduce content-pane density, max 5 posters" (assessment §2) | Columns are fixed at 7 / 6 / 5 by `PosterSize`, with the reason in the code: *"Adaptive + hold-Down focus search crashed Compose on large folders. D-pad needs a stable column count."* `PosterSize.LARGE` already yields 5. Changing the column math re-opens a fixed crash |
| "Persistent focus indicators per pane" (vision Layer 2) | The 3-pane layout already tracks `chrome = main/folders/content` and restores group focus on Back (`HomeScreen.kt:443`, `:554-570`) — a "ghost indicator" is a variation, not a gap |
| "Micro-haptics (mobile)" (vision Layer 4) | Genuinely absent — **no** `HapticFeedback`/`SoundPool` anywhere in the app. This one is a real, cheap win |

## 4. Where I disagree on judgment

Not factual errors — opinion, but the kind that decides whether a sprint does good or harm.

1. **"Focus-to-full transition": focus a multiview tile, and after a delay expand it to fullscreen.** Reject.
   Switching focus between tiles is *how the user chooses which tile's audio they hear* — it is implemented
   and useful. Auto-expanding after a dwell turns that into an accident generator, on the screen where the
   crash history is longest. There is an explicit Fullscreen button on the focused tile (`:545-549`); that is
   the right affordance.
2. **Adaptive accent theming from genre/metadata.** Reject. It contradicts the same author's own §8 ("keep the
   gold sacred, do not add a second accent"), it needs a new dependency and a color-extraction pass over
   every hero slide, and it fights the four-theme system we just finished fixing on mobile.
3. **Sound design for navigation.** Defer, and honestly: probably never. This is a TV-first IPTV app people
   use at night as a tuner; clicks on every D-pad move are a liability, not a luxury. It also needs new audio
   assets plus a new settings field to switch them off.
4. **Ken Burns hero animation.** Reject in the proposed form. The hero already hosts an *opt-in trailer*
   (`70cd0cb`); a slow zoom fighting a playing video in the same card is worse than either alone. If motion is
   wanted on the hero, apply it only when the trailer is off, and gate it on `LowRam` like the auto-advance.
5. **Dynamic backdrop bleeding (blurred backdrop tinting the whole screen).** Defer. On the phones this app
   targets (the low-RAM gating exists for a reason) a full-screen blur per slide is the single most expensive
   item on the list. A static gradient scrim derived from the hero's average color gets 80 % of the look for
   ~0 % of the cost.
6. **Player submenu → horizontal tab bar.** Real friction, wrong first move. The tabs mix concerns (Quick List
   and Archive already live in their own drawer), and this is the TV surface with the most recent crash and
   focus history. Do the cheap half first (back arrow + a back-navigation title on the submenu header), and
   only redesign the whole sheet as a dedicated round with on-device D-pad testing.
7. **"Group settings into 3 tiers."** Skip. Seven sections is a horizontal tab row a remote can reach in one
   press; hiding General behind a tier adds a press to reach backup/diagnostics and contradicts the flat-list
   direction the mobile Settings work just took.
8. **"Unify pane borders with 1 dp accent dividers."** I would not. The 3-pane layout separates by space and
   focus, and the current look is deliberate; a divider on every pane edge adds structure the eye does not
   need on a 10-foot UI. Cheaper test if wanted: one divider, between group pane and content.

## 5. What I would actually do

Cost model first, because both documents price their items as if a change were free: here a change costs a
build (the local Gradle run took ~2,000 s) plus a device pass. A "30-minute" item is realistically an
afternoon. Both roadmaps should be multiplied by 2–3.

**Tier A — small, clearly right, low risk**

| Item | Note |
|---|---|
| GlassPanel width token: two widths (320 dp dialogs / 440 dp content panels) | Real inconsistency (560/420/360/300). Touches `PlayerScreen.kt` (TV) |
| Storage usage bar in Recordings | Real gap, TV pane + mobile row both text-only today |
| Player submenu **back arrow + title** (not the tab-bar redesign) | Cheap, addresses the actual complaint about depth |
| Add-playlist polish: `ArrowBack` instead of Close; first tile subtitle off the hardcoded literal | Note: the *other three* subtitles are already action-ish ("Restore from .json", "Device & USB files") |
| Focus-scale token: one `FocusScale` constant + one `cardFocus()` modifier | With the corrected number (1.05f) and an audit of the 9 call sites |
| Micro-haptics on mobile (selection / long-press / error) | No assets needed, nothing exists today, `LowRam` gate available |
| `docs/design-system.md` | Doc-only; genuinely prevents drift, and both documents independently ask for it |

**Tier B — a dedicated round each, with device testing**

- Player overlay redesign (tab bar), if wanted after the cheap back-arrow proves the direction.
- `BringIntoViewSpec` smooth-snap on TV rails — feasible, but it changes the feel of every rail; needs a
  benchmark (`ChannelScrollBenchmark`) before/after, not just a build.

**Tier C — park or reject**

Focus-to-full, adaptive accent theming, navigation sounds, Ken Burns, backdrop blur bleeding, poster-density
change, 3-tier settings. Parked items are not "no" forever — they are "not without a reason that beats what
they cost in risk", and the three with real risk here (blur, Ken Burns, focus-to-full) are exactly the ones
the vision document rates "Low effort".

## 6. Process notes

- Both documents live at the repo root. Research documents in this repo live in `docs/`
  (`docs/CASTING_2026-09-22.md`, `docs/HOME_SCREEN_IMPROVEMENT_PLAN_2026-09-21.md`, …). Move them, or they
  become the fourth root-level design document competing with `STATUS.md` for authority.
- Cite symbols, not line numbers. `PlayerScreen.kt` grew 34 % since this assessment; every line number in it
  now points somewhere else.
- The vision document's "Verified via Agent …" lines are second-hand. It is right about the big things, but
  its verification did not catch the audio-focus or title-clamp items, both of which are visible in the first
  200 lines of the files it names.
- Fitting pattern worth keeping: the assessment's §8 ("what I would not change") is the strongest section of
  either document — naming the strengths is what stops a polish round from dismantling them.
