# The two design documents, checked against the tree (2026-09-24)

Reviewed: `docs/DESIGN_REPORT_AS_WORLD_BEST_UI_DESIGNER.md` and `docs/DESIGN_VISION_2026.md`, both committed in
`ae0024c` and sitting at the repo root. Method: every line-level claim in both documents was checked against
the source at `3752113` — files opened, constants read, symbols grepped — rather than accepted on its own
authority. Where a document cites a commit, the commit was resolved in this repo.

A second verification pass tightened the numbers in this file (the GlassPanel inventory and several line
references). **§8 lists every command used, with the output it produces**, so the findings can be
independently re-checked without re-reading this document's prose.

**Verdict in one line:** the assessment is the more useful of the two — its readings of the code are mostly
accurate and four of its recommendations are worth doing; the vision document is a strategy deck whose
"verified foundations" are real but a third of whose *proposals* are already built, and whose technical paths
name files, methods and a dependency that do not exist in this repository.

---

## 1. Claims verified true

The assessment clearly read the code it names. Everything below is exact.

| Claim | Evidence |
|---|---|
| Palette: `#08070C` bg, `#C9A36A` accent, `#9A9286` muted, `#110F18`/`#1C1826` surfaces, `#E24B5A` live | `Theme.kt:29-38` — all five match (these are the MIDNIGHT constants; see the note below the table) |
| Outfit variable font | `res/font/outfit_variable.ttf`, `Theme.kt:102-107` |
| `displayLarge` -0.4sp, `headlineMedium` -0.2sp, spacing set {-0.4, -0.2, +1.4, +0.8} | `Theme.kt:109-160` |
| `NovaEmphasized` = (0.05, 0.7, 0.1, 1.0), `NovaFocusEasing` = (0.3, 0.0, 0.1, 1.0), `FocusAnimMs = 130` | `Theme.kt:78-86` |
| `FocusRing = 2.dp`, `FocusGlow = 6.dp` | `Theme.kt:252-253` |
| Category pane 156 dp, 72 dp collapsed; group pane 220 dp; content pane weighted | `HomeScreen.kt:549`, `Theme.kt:250` (`PaneGroups`), `HomeScreen.kt:573` |
| `PreviewPane` with a real `PlayerView`; `PagedChannelPane`, `PagedVodPane`, `GroupPane` all exist | `HomeScreen.kt:1494`, `:1070`, `:1637`, `:827` |
| Player: `useController = false`, quick-zap badge at 48.sp, PiP wired | `PlayerScreen.kt:163`, `:946-959`, `:121-128` |
| **`GlassPanel` sizing is genuinely inconsistent** | 13 distinct widths across 8 files: 196, 300, 320, 360 (×2), 380, 400, 420 (×2), 440, 480 (×2), 520 (×3), 620, 760, 860 dp — the *observation* is right and the problem is larger than the document says (see §2 for the numbers it quotes) |
| Nested submenus `audio / sub / video / sleep / playback / picture / tools`, uppercase headers | `PlayerScreen.kt:1037-1050` |
| SettingsScreen is 1,902 lines with a 7-value `SettingsSection` enum | exactly 1,902; enum at `:144` |
| `RecordingSummary(count, bytes, freeBytes, …)` is text-only, no usage bar | `SettingsScreen.kt:159-167` (`freeBytes` at `:166`); no `LinearProgressIndicator` in the file |
| Remote-shortcut customization exists but is buried in Settings | `SettingsScreen.kt:1356-1364`, `remote_buttons_hint` `strings.xml:533` |
| Add-playlist header uses a Close icon; first tile subtitle reads "URL, Xtream, Stalker" | `AddPlaylistScreen.kt:768`, `:783`; the literal at `:630` and `:670` (two layout variants) |
| Mobile shell: bottom `NavigationBar` on phone, `NavigationRail` on ≥600 dp | `nav/MobileNavHost.kt:199-201` (`screenWidthDp >= 600`), `:217-225` |
| Hero auto-advance is 6 s and pauses on interaction | `MobileHomeScreen.kt:90`, `:177-186` |
| Vision doc's "verified foundations": contextual hero, EPG-aware live rail, episode-aware Continue Watching, personalisation rails, viewport-gated collection | all present in `MobileHomeScreen.kt` / `HomeViewModel.kt`; the claim that the Home plan shipped is substantively correct |
| `LowRam` exists and is already used to gate animation | `core/perf/LowRam.kt:7-22`, `MobileHomeScreen.kt:177` |
| `BringIntoViewSpec` is available (Compose BOM 2025.06.01 → foundation 1.8.x; `compileSdk`/`targetSdk` 36) | `gradle/libs.versions.toml:5`, `app/build.gradle.kts:118-125` — **feasibility claim holds** |
| `1dcd678` and `eb5f2f7` are real ancestors of this branch | resolved; both are in `main`'s history |

Note on the palette: the constants it quotes are the **MIDNIGHT** theme. They are not "the palette" the app
renders — `paletteFor(settings, lowRam)` (`Theme.kt:164-186`) derives a different one per `ThemeName`
(`MIDNIGHT / DARK / CINEMA / LIGHT`, `SettingsModels.kt:5`) and from the user's own `accentArgb`
(`SettingsRepository.kt:265`, default `0xFFC9A36A`, swatch picker `SettingsScreen.kt:1205-1208`). Everything
the document says about *taste* still applies to the default theme.

## 2. Claims that are wrong, stale, or cite something that does not exist

| Claim | What the tree says |
|---|---|
| "quick zap (`width(560.dp)`) … four widths: 560 / 420 / 360 / 300" | **No `560.dp` GlassPanel exists anywhere.** In `PlayerScreen.kt` the four are 360 (`:992`), 420 (`:1006`), 300 (`:1022`), **520** (`:1324`). App-wide the count is 13 widths in 8 files (§1). The recommendation (two widths) is right; its evidence is not |
| "central `focusHighlight` modifier in `Components.kt`" → "Modify `focusHighlight` in `Components.kt`" | Defined once, in **`nav/FocusKit.kt:144`**; it is *called* from `ui/components/Components.kt` (5 sites). Editing it means editing FocusKit, which every focusable surface in the app shares — a bigger blast radius than the document implies |
| "Replace simple scale in `focusHighlight`/`cardModifier`" | `focusHighlight` contains no scale, and **`cardModifier` does not exist**. Scale lives in `FocusKit.kt:77` (`scaleOnFocus`) |
| "Modify `MultiviewTile.kt`" | **No such file.** `MultiViewTile` is a private composable at `MultiViewScreen.kt:237` (0 references to `MultiviewTile` in the source) |
| "Expose `vm::addChannelToMultiView(channel)`" | **No such method.** `MultiViewViewModel` has `selectTile(index, channel)` `:192` and `acquireTileLease` `:240` |
| "trigger `PlayerViewModel::toggleFullscreen`" | **No such method** on `PlayerViewModel` |
| "Audio Focus Indicator … beyond UI scope, flag for future" | **Already implemented.** `MultiViewScreen.kt:255` sets `player?.volume = if (it.isFocused) 1f else 0f`; the focused tile shows an "audio active" badge (`:283`) and a focus glow (`:252`). Layer 3's "Active Focus Highlight" is therefore half-built already |
| "Use `Palette` API" for adaptive accent theming | `androidx.palette` is **not a dependency** (`gradle/libs.versions.toml` has no entry) — it needs a new dependency, which contradicts the document's own "avoid heavy dependencies" mitigation |
| "hero slide's `backdropUrl`" | `HomeHeroSlide` has `imageUrl` (`HomeViewModel.kt:155`); `backdropUrl` lives on `VodItem` |
| "Apply via `MaterialTheme.colorScheme`" | This app colors through `LocalNovaPalette` (`Theme.kt:58`, provided at `:237`), not Material's scheme. A scheme change alone would not reach the screens |
| "`MobileHomeRailHeader` uses `Arrangement.spacedBy(8.dp)`" | It uses `SpaceBetween` inside `Row` with no `spacedBy` (`MobileHomeScreen.kt:498-504`). The 10 dp spacer it wants changed is real (`:973`) |
| "Cap the hero title at 2 lines — currently it allows more" | Already `maxLines = 2` with ellipsis (`MobileHomeScreen.kt:329`); the CTAs are already a `FlowRow` (`:364`) — that was `7c8d40b` |
| "`scaleOnFocus(1.02f)`" as the project's focus scale | The default is **1.05f** (`FocusKit.kt:77-79`), and the nine call sites use 1.02 / 1.03 / 1.03 / 1.04 / 1.05 / 1.05 / 1.08 / 1.10 / 1.12. The *observation* (inconsistent) is right; the number is not the project's |
| "`PlayerScreen.kt`, 1,094 lines" | **1,463 lines** today — +34 % since the document was written |
| STATUS.md:446 cited for "swipe-to-volume/brightness … deferred" | That line is a dated 2026-09-19 record. The mobile player has had left-half brightness / right-half volume swipes since the touch rebuild (`MobilePlayerScreen.kt:261`, import at `:16`) |
| "audited at `0e85116`" | That SHA is **not in this repository** (`eb5f2f7` is) |
| "All hardcoded English moved to `strings.xml`" (vision, mobile Home section) | True for `MobileHomeScreen.kt` (zero literals found on a scan). Not true repo-wide: the mobile Settings screen alone held 37 literals until `a5b501a`, and the add-playlist first tile still has a hardcoded `"URL, Xtream, Stalker"` (`AddPlaylistScreen.kt:630`, `:670`) |

## 3. Proposed as new, already in the tree

This is the most expensive kind of error in a design document — it turns into re-done work or, worse, work
that *undoes* a deliberate decision.

| Proposal | Reality |
|---|---|
| "Audio focus indicator" (vision Layer 3) | Shipped, with a visible badge |
| "Active focus highlight" on multiview tiles (border + accent) | Focus glow and audio badge exist (`:252`, `:283`). Only the 1.05× scale is absent |
| Hero title clamp + CTA reflow (assessment §2) | Both shipped (`7c8d40b`, `864802c`) |
| "Reduce content-pane density, max 5 posters" (assessment §2) | Columns are fixed at 7 / 6 / 5 by `PosterSize`, with the reason written in the code: *"Adaptive + hold-Down focus search crashed Compose on large folders. D-pad needs a stable column count."* `PosterSize.LARGE` already yields 5. Changing the column math re-opens a fixed crash |
| "Persistent focus indicators per pane" (vision Layer 2) | The 3-pane layout already tracks `chrome = main/folders/content` and restores group focus on Back (`HomeScreen.kt:443`, `:554-567`) — a "ghost indicator" is a variation, not a gap |
| "Micro-haptics (mobile)" (vision Layer 4) | Genuinely absent — **no** `HapticFeedback`/`performHapticFeedback`/`SoundPool` anywhere in the app. This one is a real, cheap win |

## 4. Where I disagree on judgment

Not factual errors — opinion, but the kind that decides whether a sprint does good or harm.

1. **"Focus-to-full transition": focus a multiview tile, and after a delay expand it to fullscreen.** Reject.
   Switching focus between tiles is *how the user chooses which tile's audio they hear* — it is implemented
   and useful. Auto-expanding after a dwell turns that into an accident generator, on the screen with the
   longest crash history. There is an explicit Fullscreen button on the focused tile
   (`MultiViewScreen.kt:545`); that is the right affordance.
2. **Adaptive accent theming from genre/metadata.** Reject, and now with a concrete reason beyond taste: the
   accent is a **user setting** (`accentArgb`, swatch picker in TV Settings) and the palette is derived from
   one of four themes. Extracting a colour from artwork would silently override an explicit user choice, needs
   a new dependency and a per-slide extraction pass, and it contradicts the same author's §8 ("keep the gold
   sacred, do not add a second accent").
3. **Sound design for navigation.** Defer, and honestly: probably never. This is a TV-first IPTV app people
   use at night as a tuner; clicks on every D-pad move are a liability, not a luxury. It also needs new audio
   assets plus a new settings field to switch them off.
4. **Ken Burns hero animation.** Reject in the proposed form. The hero already hosts an *opt-in trailer*
   (`70cd0cb`); a slow zoom fighting a playing video in the same card is worse than either alone. If motion is
   wanted, apply it only when the trailer is off, and gate it on `LowRam` like the auto-advance already is.
5. **Dynamic backdrop bleeding (blurred backdrop tinting the whole screen).** Defer. On the phones this app
   targets (the `LowRam` gating exists for a reason) a full-screen blur per slide is the single most expensive
   item on the list. A static gradient scrim from the hero's average colour gets most of the look for almost
   none of the cost.
6. **Player submenu → horizontal tab bar.** Real friction, wrong first move. The tabs mix concerns (Quick List
   and Archive already live in their own drawer), and this is the TV surface with the most recent crash and
   focus history. Do the cheap half first (back arrow + a back-navigation title on the submenu header), and
   only redesign the whole sheet as a dedicated round with on-device D-pad testing.
7. **"Group settings into 3 tiers."** Skip. Seven sections is a horizontal tab row a remote can reach in one
   press; hiding General behind a tier adds a press to reach backup/diagnostics and contradicts the flat-list
   direction the mobile Settings work just took.
8. **"Unify pane borders with 1 dp accent dividers."** I would not. The 3-pane layout separates by space and
   focus, and the current look is deliberate; a divider on every pane edge adds structure the eye does not need
   on a 10-foot UI. Cheaper test if wanted: one divider, between group pane and content.

## 5. What I would actually do

Cost model first, because both documents price their items as if a change were free: here a change costs a
build (the local Gradle run took ~2,000 s) plus a device pass. A "30-minute" item is realistically an
afternoon. Both roadmaps should be multiplied by 2–3.

**Tier A — small, clearly right, low risk**

| Item | Note |
|---|---|
| GlassPanel width token: two widths (320 dp dialogs / 440 dp content panels) | The real inventory is 13 widths, not 4. Touches `PlayerScreen.kt`, `GuideScreen.kt`, `HomeScreen.kt`, `SettingsScreen.kt`, `Components.kt` — TV files |
| Storage usage bar in Recordings | Real gap; TV pane and mobile row are both text-only today |
| Player submenu **back arrow + title** (not the tab-bar redesign) | Cheap, addresses the actual complaint about depth |
| Add-playlist polish: `ArrowBack` instead of Close; first tile subtitle off the hardcoded literal | Note the *other three* subtitles are already action-ish ("Restore from .json", "Device & USB files"), so this is one string plus one icon |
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

- Both documents now live under `docs/` (moved 2026-09-24). Research documents in this repo live in `docs/`
  (`docs/CASTING_2026-09-22.md`, `docs/HOME_SCREEN_IMPROVEMENT_PLAN_2026-09-21.md`, …). Move them, or they
  become the fourth root-level design document competing with `STATUS.md` for authority.
- Cite symbols, not line numbers. `PlayerScreen.kt` grew 34 % since this assessment; every line number in it
  now points somewhere else.
- The vision document's "Verified via Agent …" lines are second-hand. It is right about the big things, but
  its verification did not catch the audio-focus or title-clamp items, both of which are visible in the first
  200 lines of the files it names.
- Fitting pattern worth keeping: the assessment's §8 ("what I would not change") is the strongest section of
  either document — naming the strengths is what stops a polish round from dismantling them.

## 7. Re-verification checklist

Run from the repo root. Each line is one command and the result it produces at `3752113`/`211ffa6`; a
different result means the corresponding claim above is the one to correct. Nothing here needs a build.

```bash
A=app/src/main/java/com/nova/iptv

grep -n "maxLines = 2" $A/ui/mobile/home/MobileHomeScreen.kt                  # 329  (hero title already clamped)
grep -n "FlowRow(" $A/ui/mobile/home/MobileHomeScreen.kt                      # 364
sed -n 77,79p $A/nav/FocusKit.kt                                              # focusedScale: Float = 1.05f
grep -rn "scaleOnFocus(" $A --include=*.kt | grep -v import                   # definition + 9 call sites, 1.02f…1.12f
wc -l < $A/ui/player/PlayerScreen.kt                                          # 1463
grep -n "detectVerticalDragGestures" $A/ui/mobile/player/MobilePlayerScreen.kt # 261 (import at 16) — swipes exist
grep -n "volume = if (it.isFocused)" $A/ui/multiview/MultiViewScreen.kt        # 255 — audio focus already implemented
ls $A/ui/multiview/                                                           # MultiViewScreen/ViewModel only; no MultiviewTile.kt
grep -rn "addChannelToMultiView\|toggleFullscreen\|cardModifier" $A --include=*.kt   # nothing
grep -rn "MultiviewTile" $A --include=*.kt                                    # nothing (0 hits)
grep -rn "fun focusHighlight" $A --include=*.kt                               # nav/FocusKit.kt:144 only
grep -n "palette" gradle/libs.versions.toml                                   # nothing — no androidx.palette dependency
git cat-file -e 0e85116 ; git cat-file -e 1dcd678 ; git cat-file -e eb5f2f7    # first fails; the other two succeed
grep -rn -A2 "GlassPanel(" $A --include=*.kt | grep -o "width([0-9]*\.dp)" | sort -u   # 196…860, no 560
grep -c "LinearProgressIndicator" $A/ui/settings/SettingsScreen.kt            # 0 — no storage bar anywhere
grep -rn "HapticFeedback\|performHapticFeedback\|SoundPool" $A --include=*.kt # 0 hits
grep -n "URL, Xtream, Stalker" $A/ui/playlist/AddPlaylistScreen.kt            # 630 and 670 (hardcoded literal)
grep -n "Icons.Default.Close" $A/ui/playlist/AddPlaylistScreen.kt             # 783 (header back button)
grep -n "isTablet" $A/nav/MobileNavHost.kt                                    # 199-201 — screenWidthDp >= 600
sed -n 163,167p $A/ui/settings/SettingsScreen.kt                              # RecordingSummary(freeBytes = null, …), text-only
python3 tools/static_checks.py                                                # 179 files / 154 warnings / 0 hard errors
```

The judgment calls in §4 are not verifiable by grep — they are opinions about risk and taste, and they are
labelled as such. The verifiable part is §1–§3, and every row there has a command above.
