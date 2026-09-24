# Mobile Settings — deep review (2026-09-24)

Scope: `ui/mobile/settings/MobileSettingsScreen.kt` (829 lines, 7 sections, ~25 rows) and its wiring in
`nav/MobileNavHost.kt`. Compared against three references: everything `domain/model/SettingsModels.kt`
actually stores (≈100 fields), the TV Settings screen's seven panes
(`ui/settings/SettingsScreen.kt`, 1902 lines), and what the mobile screens themselves ask the user to do.

**Status: implemented the same day, on the phone only.** The table below is the review as it was written;
what each finding became is recorded here so the two never drift apart.

| # | Finding | What happened |
|---|---|---|
| 1 | Parental controls inert on mobile | **Built.** Locked channels are left out of the Live list (TV-Guide rule) and every path that opens one asks for the PIN: taps in Live and search results, through `MobileParentalGate` + a touch `MobilePinDialog`. The Settings pane is PIN-gated too, and changing the PIN requires the current one. |
| 2 | Premium actions fail silently | **Built.** `MobileNavHost` collects `premiumActionGate.request` exactly as the TV root does and opens the subscription screen on denial; a pending purchase refreshes billing and reports it. |
| 3 | No confirmation on destructive rows | **Built.** Delete source (named in the prompt), clear history, clear caches and clear favorites all confirm first. |
| 4 | No feedback after clearing | **Built.** Every one of those actions ends in a Toast. |
| 5 | No source picker | **Built.** The active source is a row with a picker; `SettingsViewModel.selectPlaylist` does the switch. |
| 6 | No source editing | **Built.** `MobileSourceEditor` writes the same fields as the TV editor through `savePlaylistSource`, so an endpoint change re-imports. |
| 7 | No EPG management | **Deliberately skipped** on the user's steer ("TV channels mostly user watch on tv"). The edit dialog does carry the per-source EPG URL. |
| 8 | Theme is a boolean over four themes | **Built.** A four-way chooser; the stored theme is shown, never rewritten. |
| 9 | No text-size control | **Built.** A `fontScale` row cycling the same four steps the TV offers. |
| 10 | No About / version / privacy | **Built** (version line, privacy, feedback, the player-only notice). Diagnostics stays TV-side. |
| 11 | Favorites can't be cleared | **Built.** A clear-favorites row, confirmed, with feedback. |
| 12 | No subscription surface | **Built.** A settings row plus the new `mobile/subscription` destination. |
| 13 | Advanced playback knobs | **Not taken** in this round (subtitle size, buffer size, EPG-on-start). |
| 14 | 37 hardcoded strings | **Built.** Every string in the screen is a resource now. |
| 15 | Flat 25-row list, no grouping | **Not taken.** The rows gained headers, but no search or Advanced section. |
| 16 | Mobile-first niceties | **Not taken.** |

The original text follows, unchanged, because it is the record of what was wrong and why.

---

## Summary

| # | Finding | Severity | Effort |
|---|---|---|---|
| 1 | Parental controls on mobile do nothing (settings that lie) | **High** | M |
| 2 | Premium actions on mobile fail silently — no paywall, no message | **High** (latent until enforcement is on) | S–M |
| 3 | Delete playlist / clear history / clear caches: no confirmation | **High** | S |
| 4 | Clear caches / clear history / delete give no feedback at all | **High** | S |
| 5 | No source (playlist) picker on mobile — multi-source users are stuck | **High** | M |
| 6 | No source editing on mobile (URL, EPG URL, UA, auto-update, disable) | Medium | M |
| 7 | No EPG management on mobile (refresh now, EPG sources, time shift) | Medium | M |
| 8 | Theme is a boolean over four themes — silently rewrites the choice | Medium | S |
| 9 | No text-size (accessibility) control although `fontScale` is already wired | Medium | S |
| 10 | No About / version / privacy / feedback, no diagnostics | Medium | S–M |
| 11 | Favorites can't be cleared or managed (My List exists on mobile Home) | Medium | S |
| 12 | No subscription / restore-purchases surface on mobile | Medium | S |
| 13 | Advanced playback knobs missing (subtitle size, buffer, EPG-on-start, auto-update) | Low | M |
| 14 | 37 hardcoded English strings, all section headers, whole PIN dialog | Medium | S–M |
| 15 | Structure: one flat 25-row list, no search, no "Advanced" grouping | Low | M |
| 16 | Mobile-first additions nobody has: Wi-Fi-only cast/artwork, startup tab | Nice-to-have | M |

---

## Tier 1 — settings that lie, or taps that do nothing

### 1. Parental controls are inert on mobile — the most serious finding

Mobile Settings offers *Parental Controls Enabled*, a PIN dialog and "PIN protection active". No mobile
screen reads either `parentalEnabled`, `parentalPinHash` or `lockedGroups`:

```
$ grep -rn "parental|lockedGroups|\.locked" app/src/main/java/com/nova/iptv/ui/mobile/
MobileSettingsScreen.kt:182,203,474,480,482,485,497      # all inside the Settings screen itself
```

`lockedGroups` is consumed only by `GuideViewModel:159` and `HomeScreen:640,688` — the **TV** screens. So on
the phone every group locked on the TV is listed and playable, and a user who enabled the switch believes
otherwise.

Three more holes in the same feature:

* **The switch is not PIN-gated.** TV gates the whole PARENTAL pane behind
  `ParentalSettingsPolicy.requiresPin(settings)` (`SettingsScreen.kt:1111`); mobile lets anyone with the
  phone flip the switch off.
* **Changing the PIN never asks for the current one** — "Change PIN" opens a blank field and overwrites.
* **There is no way to choose what is locked.** TV lists every group with a toggle
  (`SettingsScreen.kt:1616-1622`). The data mobile needs is already available in the shared ViewModel
  (`groups` StateFlow, `SettingsViewModel:246`).

Two honest options — this needs your decision:

| Option | What it means |
|---|---|
| **A. Enforce (recommended)** | Filter locked groups in mobile Live/Home/Search/Guide row building, block playback of locked channels in the mobile player, PIN-gate the section and the PIN change, add the per-group lock list. Mobile-only files, ~M effort. |
| **B. Be honest** | Hide the parental section on mobile with a one-line note ("Managed on your TV") until A ships. ~S effort, no lying switches. |

Doing neither is the only option that is actually wrong.

### 2. Premium actions fail silently on mobile

The mobile player shows a **Record** button (`MobilePlayerScreen.kt:1281 → vm.startRecording()`). That call
opens with:

```kotlin
fun startRecording() = viewModelScope.launch {
    if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) return@launch   // PlayerViewModel:1819
```

`allow()` records the denial in `premiumActionGate.request` for the root navigator to handle.
`NovaNavHost` does that (toast for "checking", navigate to `Routes.Subscription` when denied);
`MobileNavHost` **never collects the flow** (`grep -c premium MobileNavHost.kt` → `0`). Result: tap → nothing
at all — no message, no paywall, and the request is never consumed. Same call shape gates the player's other
premium actions (`CATCH_UP` 984, `TIMESHIFT` 1261, `ADVANCED_VOD` 1683/1744).

Today this is **latent**: `MONETIZATION_ENFORCEMENT_ENABLED` defaults to false (`app/build.gradle.kts:93`), so
`FeatureAccessPolicy` allows everything. It arms the day enforcement is switched on — and the failure would
land on paying-customer flows.

`ui/subscription/SubscriptionScreen.kt` already exists and is string-complete (plans, per-month/year, trial,
manage, **restore purchases**, disclosure). Only the wiring is TV-only:
`Routes.Subscription` → `NovaNavHost:392`, entered from the TV Settings pane (`:357`).

Fix (~S–M): collect `premiumActionGate.request` in `MobileNavHost` — consume it, show a message, and either
route to a mobile subscription screen or explain which feature is premium. This is the same rule the casting
round established: *a failed tap is always explained*.

### 3. Destructive actions have no confirmation

| Action | Mobile today | TV today |
|---|---|---|
| Delete a source | trash icon → **deleted immediately** (`MobileScreen` wiring → `vm.delete(id)`) | also immediate; the bigger panes are TV-side, but see note |
| Clear watch history | taps through, no confirm | `confirmClearHistory` dialog |
| Clear caches | taps through, no confirm | immediate |
| Clear favorites | *not offered at all* | `confirmClearFavorites` |
| Delete all recordings | ✅ confirm dialog | ✅ |

Deleting a source is the expensive one: the whole catalogue for that source goes, and re-adding means a full
resync. A one-tap `AlertDialog` (the recordings row already demonstrates the pattern, and
`action_cancel`/`Delete` strings exist) removes the risk. **S.**

### 4. No feedback for the fire-and-forget actions

`clearCaches()` and `clearHistory()` (`SettingsScreen.kt:764,772`) launch and return — no toast, no message,
and nothing on screen changes, so a user cannot tell a successful clear from a dead tap. Backup export and
restore *do* report (`showBackupMessage` → toast, with a dedicated message for
`backup_too_large` / `unsupported_backup_version`), so the pattern to copy is already in the same file.
**S.**

---

## Tier 2 — capabilities mobile users will look for

### 5. No source picker on mobile

With two or more sources, what the phone browses is decided by `settings.lastPlaylistId`, resolved through
`ActivePlaylistPolicy` (mobile search: `MobileSearchViewModel:84`, `MobileSearchCategoryViewModel:41`; Home /
Live / Movies / Series via the shared `HomeViewModel`). There is **no mobile UI to change it** — TV has the
source row. A phone user with, say, a US and a UK source is locked to whichever was last active, with no
explanation of why half their channels are missing. **M.**

### 6. No source editing

`SettingsViewModel.savePlaylistSource()` handles name, URL, username, password, **EPG URL**, **User-Agent**,
`autoUpdate`, `updateIntervalHours` and the **`enabled`** flag (with endpoint-change detection and re-import).
Mobile exposes only add / refresh / delete. Consequences on a phone: a URL typo can't be corrected, a dead
source can't be disabled without deleting it, and a source whose M3U has no EPG URL can't be given one.
**M** (a mobile form; the ViewModel side exists).

### 7. No EPG management on mobile

Mobile has a Guide screen and shows programme data, but there is no "Update EPG now", no EPG source list, and
no `epgTimeShiftHours` — all TV-only. Provider EPG is frequently served in a different timezone, and the
shift setting is the only fix; on the phone the user just sees wrong times. The ViewModel already exposes
`epgRefresh`, `epgSources`, `epgSourceMessage`, so this is mostly UI. **M.**

### 8. Theme is a boolean over four themes

`enum class ThemeName { MIDNIGHT, DARK, CINEMA, LIGHT }`. Mobile shows one switch:

```kotlin
checked = settings.theme != ThemeName.LIGHT
onCheckedChange = { s.copy(theme = if (isDark) ThemeName.MIDNIGHT else ThemeName.LIGHT) }
```

A viewer who chose **CINEMA** or **DARK** on the TV sees the switch on; toggling it off and on silently
rewrites their choice to MIDNIGHT. Either present the four themes as a picker (the values exist) or at least
preserve the current non-LIGHT value. **S.**

### 9. No text-size control, although the plumbing is done

`fontScale` is applied app-wide — `NovaTheme` provides `LocalFontScale` and builds
`novaTypography(settings.fontScale)` (`ui/theme/Theme.kt:239-243`) — and the TV exposes
0.9 / 1.0 / 1.1 / 1.25. Mobile has no such row, so a phone user who needs larger text can only use Android's
system font scale (which this app's fixed `sp` sizes partly ignore). One row, immediate effect. **S.**

Related and mobile-relevant: the mobile player renders subtitles but `subtitleSize` is TV-only. **S.**

### 10. No About / diagnostics section

TV's GENERAL pane carries version+code, LowRam/memory status, and Privacy / Terms / Feedback links, plus a
whole diagnostics pane (channel/movie/series counts, DB size, image-cache size, decoder count, last EPG ingest
duration). Mobile has none of it. For a Play Store listing, the privacy-policy link is effectively expected;
for support, "what version are you on" is the first question asked — and diagnostics is what turns "it's
broken" into a one-message answer. **S–M.**

### 11. Favorites: visible on mobile, unmanageable from mobile

Mobile Home has a My List rail and the mobile Guide has a **Favorites** group tab (`MobileGuideScreen:86`) —
so favorites are very visible. But there is no way to clear or manage them from mobile settings
(`clearFavorites` is neither wired in `MobileNavHost` nor offered in the screen; TV has
`clear_favorites` with a confirm). **S.**

### 12. No subscription / restore-purchases surface on mobile

See #2. Whatever the mobile monetization plan is, the `Restore purchases` action is required wherever
purchases are offered, and it exists only on TV today. **S** once #2's routing decision is made.

### 13. Advanced playback knobs not exposed

Available in `AppSettings`, TV-exposed, absent on mobile — each of these is a real phone complaint:

| Setting | Why a phone user wants it |
|---|---|
| `liveBufferSize`, `bufferSize` | buffering on mobile networks |
| `updateOnStart`, `updateEpgOnStart` | "refresh my sources when I open the app" |
| `overlayTimeoutSec` | player overlay linger |
| `startupMode` | could become "start on Live/Movies/Series" on mobile |
| `seekStepSec` | the mobile player seeks ±10 s; keep the *default* but this is what makes it tunable |
| `aspect` | the player has its own control, so lowest priority here |

**M** in total; can be split per row.

> Note: the mobile player's ±10 s double-tap zones were a deliberate product decision; exposing
> `seekStepSec` would change them only if you want it to. Flagged, not assumed.

---

## Tier 3 — polish, consistency and future-proofing

### 14. 37 hardcoded English strings

The screen title, **all seven section headers** ("Playlists & Sources", "General & Display", "Playback",
"Parental Controls", "Data & Storage"), every row label and summary line, and the entire PIN dialog
("Set Parental PIN", "4-8 Digit PIN", "Save", "Cancel", …) are string literals. The recordings rows added
later correctly use `R.string.*`, and the repo already has this audit precedent (`da21b39`). Keys that already
exist should be reused (`parental_set`/`parental_change`, `action_save`, `action_cancel`,
`sec_playlists`…), so the two hosts share strings instead of drifting. **S–M.**

### 15. Structure and discoverability

* One flat `LazyColumn` of ~25 rows in 7 sections, no search, no collapsed "Advanced".
* "General & Display" mixes clock, channel numbers and theme; "Data & Storage" mixes caches, history and
  backup. A phone user looking for "text size" or "backup" has to scan everything.
* Rows that *cycle a value* (concurrent recordings, padding) render a bare number on the right, where a
  toggle renders a switch — cycling is undiscoverable. A value chip or "tap to change" hint fixes it.
* Icon semantics: `FileUpload` for **Export** and `FileDownload` for **Import** read backwards to most users;
  the recordings storage row uses a `Delete` icon, which looks like an action rather than a capacity readout.

### 16. Mobile-first additions that don't exist anywhere yet

Not gaps against TV — genuinely phone-shaped features worth considering:

* **Wi-Fi-only switches** — "cast only on Wi-Fi" (the gateway already requires a LAN address:
  `CastStreamGateway.canServe()`), "download artwork/EPG only on Wi-Fi".
* **Startup tab** on mobile (Home/Live/Movies/Series) — `startupMode` exists but is TV-shaped.
* **Sleep timer default** — `sleepTimerEndAtMs` exists; the mobile player has a sleep timer, the default
  isn't configurable.
* **Storage footprint row** in Data & Storage: image cache + DB size (already computed by
  `SettingsViewModel.diagnostics()`), next to the recording storage row that already does this well.

---

## What I'd do first (proposed order)

1. **#3 + #4** — confirmations and feedback. Small, removes real data-loss risk and dead-tap confusion. (S)
2. **#2** — route the premium request in `MobileNavHost` so a gated tap is explained; decide on a mobile
   subscription entry. (S–M)
3. **#1** — pick A or B for parental controls. B is a 10-line honesty fix; A is the real feature. (S or M)
4. **#8 + #9 + #11** — theme picker, text size, clear favorites. All plumbing exists. (S each)
5. **#14** — string extraction, so everything above lands translatable. (S–M)
6. **#5 → #6 → #7** — source picker, source editing, EPG management: the three that need new mobile UI. (M each)

## Decisions I need from you before building any of it

1. **Parental on mobile:** enforce it (A) or hide the section (B)?
2. **Subscription on mobile:** add a mobile entry (settings row and/or on denial), or keep purchasing TV-only —
   in which case a denied premium tap on mobile should say "manage your subscription on your TV"?
3. **Source/EPG/editing on mobile:** all three, or start with the source picker only?

Everything above is mobile-only: no TV file
(`PlayerScreen.kt`, `HomeScreen.kt`, `GuideScreen.kt`, TV `SettingsScreen.kt`, `VodScreens` TV composables)
needs to change for any of it.
