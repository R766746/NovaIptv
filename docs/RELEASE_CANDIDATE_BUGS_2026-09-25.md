# Release-candidate bug board (2026-09-25)

Sweep of `arena/01a0bfdd-novaiptv` @ `ff2723f` + MultiView Stalker fail-closed fix.
Goal: ship the next website / sideload version after the design-debt queue.

**Not a TEST_TODO rewrite.** Device checklist items 02–22 remain the field gate.
This board is **code-verified defects and release blockers**, ranked for the next cut.

---

## TEST_TODO #21 / #22 — code status

| Item | Code verdict | Still needs |
|---|---|---|
| **#21** Phone parental, premium, Settings | **Implemented.** `MobileParentalPolicy` + `MobileParentalGate` on Live / search / guide; PIN lock on Settings parental pane; confirm dialogs for delete source / clear history / caches / favorites; source switch + editor; Record → `PremiumActionGate` → Subscription on both nav hosts. Enforcement is **off** by default (`MONETIZATION_ENFORCEMENT_ENABLED=false`) so Record currently succeeds unless you build with enforcement on — matches the TEST_TODO note. | **Device pass only.** Mark `[x]` after phone run. |
| **#22** Mobile-login QR + backup picker | **Implemented.** `MobileLoginForm` portrait (QR above) / landscape (QR left); `BackupRestoreDialog` uses `OpenDocument`, cancel leaves state alone, copy failure → `pickerFailed`. | **Device pass only.** |

No further code work on 21/22 unless device finds a miss.

---

## P0 — fix before the next public APK

| # | Bug | Evidence | Status |
|---|---|---|---|
| **P0-1** | **MultiView Stalker auth failure fell back to raw portal CMD** and fed it to ExoPlayer (not a URL). Fullscreen player already failed closed; MultiView did not. | `MultiViewScreen` `runCatching { resolve… }.getOrDefault(channel)` | **Fixed this pass** — tile → `ERROR`, caches invalidated, lease released, no CMD playback. |
| **P0-2** | **GitHub Actions red on every PR** at `android-actions/setup-android@v3` before Gradle. Blocks merge confidence and any “green CI” release story. | Recent runs die at setup-android; assemble never starts | **Infra.** Needs authorized workflow change (drop the action; use ubuntu preinstalled SDK + `sdkmanager`). |
| **P0-3** | **Website / package version drift for the next cut** | App is `versionName 1.0.6` / `versionCode 6`. Public handoff still describes **v1.0.4**. `docs/index.html` has no download / changelog. Live site is `R766746/vesper-website` (separate repo). | **Release ops** when cutting APK: bump if needed, publish APK + checksum, update website + `AGENT_HANDOFF` version table. |

---

## P1 — real product bugs / honesty gaps (next sprint or same cut if cheap)

| # | Bug | Why it matters | Suggested fix |
|---|---|---|---|
| **P1-1** | **Artwork enrich status strings are hardcoded English** in `ArtworkEnrichment.kt` (shown in Settings). | Breaks i18n; inconsistent with Round 7/11 string work. | Move messages to `strings.xml`; format with args. |
| **P1-2** | **Mobile-setup HTML form labels** (`"My IPTV (Optional)"`, `"Direct Channel Name"`, …) hardcoded in `MobileSetupServer.kt`. | Phone browser UI during TV pairing is English-only. | String resources or a small HTML template with localized labels. |
| **P1-3** | **MultiViewViewModel carries a large unused Compose import block** (Screen leftovers). | Noise for review; static_checks floods unused-import warnings on this file (~88 warnings across MultiView). | Strip imports to ViewModel-only (no behavior change). |
| **P1-4** | **Four Kotlin files still have a UTF-8 BOM** | Historical; harmless to kotlinc but messy. | Strip BOM when those files are next touched: `QrCodeGenerator.kt`, `Models.kt`, `ManualRecordingDialog.kt`, `GuideNumericJumpTest.kt`. |
| **P1-5** | **Stalker resolve throws `IllegalStateException`** from `StreamResolver`; most callers `runCatching`, but `ProviderSourceAdapter.resolveStreamUrl` is an unguarded pass-through. | Safe today (no production caller without catch found); future call sites can crash. | Return `Result<String>` or catch inside the adapter. |
| **P1-6** | **OpenSubtitles / vault fallback** is surfaced on TV Settings diagnostics; confirm mobile Settings shows the same when `vault.usingFallback`. | Honesty vs “encrypted on device”. | Audit mobile About/diagnostics row. |

---

## P2 — release / store hygiene (not runtime crashes)

| # | Item | Notes |
|---|---|---|
| **P2-1** | Listing copy: **2/4 multi-view**, **catch-up** not timeshift, no showcase / 9-view | `RELEASE_PLAN` / `PLAY_LISTING` still have open checkboxes. |
| **P2-2** | Play Console Data Safety + FGS demo video | `store/DATA_SAFETY.md`, `store/CONSOLE.md`. |
| **P2-3** | Host `docs/privacy.html` + `docs/terms.html` (or GitHub Pages) so About links resolve | Already in tree; need live HTTPS URLs. |
| **P2-4** | TMDB key only via `local.properties` / env for store AAB — never commit | Already wired; verify before store upload. |
| **P2-5** | Full `TEST_TODO` 02–20 device matrix on the RC build | Only #01 is checked. |

---

## Already closed (do not re-open)

- Design-debt Tier A + strings + cast start-grace + player tab-bar + BringIntoViewSpec + static rule 9.
- `allowBackup=false`, network security user-CA debug-only, first-party HTTPS domains.
- Xtream password redaction into vault + reconstruct-at-play (`XtreamUrls`).
- OpenSubtitles password → vault (DataStore key removed on write).
- Playlist update worker retries on failure; notification permission requested on API 33+.
- Settings `update` uses DataStore transaction + write lock (no lost-update via StateFlow).
- Recording orphan reconcile on boot.
- Decoder-budget `check(acquire*)` crash path removed.
- PiP is explicit (`enterPictureInPictureMode` API), not auto `onUserLeaveHint`.

---

## Recommended order for “fix then release”

1. **Verify P0-1** on a Stalker (or forced-fail) MultiView tile — tile shows error chrome, no bogus URL load.  
2. **Device TEST_TODO #21 and #22** on the RC build (code ready).  
3. **P0-2 CI** if you want green checks on the release PR (authorize workflow edit).  
4. **P1-1** artwork strings (small, visible).  
5. **Cut APK** (`1.0.6` or bump to `1.0.7` if you want a clean tag after this branch), publish to **vesper-website**, update privacy date if needed.  
6. Defer P2 store Console work until Play upload is actually scheduled.

---

## This pass code change

- `MultiViewViewModel.resolvePlaybackChannel` documented; `invalidateStalkerCaches(channel)` added.  
- `MultiViewScreen` tile bind: Stalker resolve failure → `TilePlaybackState.ERROR`, no CMD fallback; `playMultiView` failure also binds id + ERROR (stops retry spin).
