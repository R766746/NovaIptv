# Historical AI analysis — Vesper TV guide

> Prepared 2026-09-02 against commit `d86708e`. This is not a current implementation plan: proposed findings and recommendations have not been reconciled against the current source. Verify each item independently before acting.

*Analysis only — no repository files were modified.*

## 1. Repository verification

| Check | Result |
|---|---|
| `R766746/NovaIptv` local checkout | Clean; HEAD `d86708e` == `origin/main`, sync `0 0` |
| `R766746/vesper-website` | Exists, `main` default branch, pushed 2026-08-30 |
| Release v1.0.2 | Published (not draft); assets exactly `app-release.apk` (6,840,445 bytes — matches handoff) + `SHA256SUMS.txt` |
| Secrets | Untouched. Keystore/`keystore.properties` remain local-only; nothing read, printed, or committed |
| Sandbox caveat | Local clone is shallow (depth-1), so `54c5ebd` isn't locally fetchable — sandbox limitation, not a repo issue |

## 2. The guide today (code-verified)

**Stack:** `ui/guide/GuideScreen.kt` + `GuideViewModel.kt`; streaming XMLTV parser (`XmltvParser`, batched, sync-token cleanup), Xtream auto-EPG (`EpgRefreshWorker`), name matcher (`EpgMatcher`), Room v4 with FTS title search, reminder worker, single-program recording, corner video preview, catch-up playback.

**Genuine strengths (keep, don't regress):** streaming ingest that survives giant files; failed-import cache preservation; decoder-budget-aware preview; FTS search; `debugEpgTimes`; per-guide appearance settings; paged/virtualized rows.

### Defects & design debts (verified with file:line)

| # | Finding | Evidence |
|---|---|---|
| D1 | **Now-line & time-header misalignment.** Programs are laid out across the *actual* grid width (screen − 230dp channel column), but the time header steps across a fixed `220dp/hour × hours = 880dp` and the now-line is offset by `230dp + 880dp·t`. They align only where grid width happens to be exactly 880dp — on virtually no device. | `GuideScreen.kt:119-121, 165, 204-212` |
| D2 | **N+1 sequential DB reads.** `reload()` runs one `programsFor()` query per channel (≤160 sequential queries), rebuilding all rows on every window shift. | `GuideViewModel.kt:90-104` |
| D3 | **30-second full-rebuild polling.** `init` loop: full reload + `delay(30_000)`; `now` (progress bars, now-line) updates only every 30s and jumps in steps. DAO's `observeOverlapping` Flow exists but is unused anywhere. | `GuideViewModel.kt:74-81`; `Daos.kt:169` |
| D4 | **Preview doesn't follow focus.** It shows `selectedChannel ?: first row with EPG ?: first row` — never the focused row (TiviMate follows focus). After dismissing a program dialog, the preview silently switches to that dialog's channel (`dismiss()` clears only the program). Reused player forces `volume = 1f`; `autoplayPreview` is honored (default off). | `GuideScreen.kt:166-172`; `PlayerManager.kt:457-475` |
| D5 | **Reminder notifications have no tap action** — no `contentIntent`/`PendingIntent`; tapping does nothing. | `ReminderWorker.kt` (verified: no matches) |
| D6 | **No series recording** — single-program scheduling only. | `RecordingRepository.schedule(program, …)` |
| D7 | **Catch-up bookkeeping is vestigial**: per-program `catchup` flag stamped at ingest (`endMs < now` at import time) is never recomputed (UI recomputes correctly from time), and `channel.catchupDays` is never surfaced ("available until …"). | `EpgRepository.ingestUrl`; `GuideScreen.kt` |
| D8 | **Parser drops metadata**: `episode-num`, `sub-title`, `rating`, and multi-`category` are discarded; DB has no columns for them → no SxxExx / ratings / genre coloring possible without migration. | `XmltvParser.kt:98-157`; `Entities.kt:157` |
| D9 | **Silent 160-channel cap** — guide just ends with no indication on large playlists. | `GuideViewModel.kt:90` |
| D10 | **No "No Information" placeholder** for EPG-less channels (blank rows), and the manual EPG mapping flow (`searchXmltvNames`/`assignEpg`) is reachable only from settings/home, not from the guide. | `GuideRowView`; `HomeViewModel.kt:515` |
| D11 | **CH+/CH- shift the time window** (UP = 1h *earlier*), not the channel cursor — unconventional; TiviMate's channel keys navigate channels. | `GuideScreen.kt:130-131` |

## 3. Competitive benchmark (top players)

- **TiviMate** — the consensus benchmark on Android TV: clean cable-like UI, full EPG, catch-up, recording, multi-view [6](https://www.reddit.com/r/Tivimate_Tivimate/comments/1stfj6g/tivimate_iptv_player_review_2026_features_setup/), [3](https://easy-ip.tv/blog/best-iptv-player-android-tv). Guide specifics: live video of the current channel behind the guide [12](https://iptv-help.com/iptv-help-me/tivimate/tivimate-epg/); group switching *inside* the guide [8](https://www.reddit.com/r/TiviMate/comments/1emau5q/channels_list_vs_tv_guideepg/); long-press → **"Assign EPG"** with live search to fix "No Information" channels in place [9](https://www.reddit.com/r/TiviMate/comments/yu2xsf/epg_no_information_for_many_of_my_channels/). Highest measured EPG mapping reliability (92% vs 68% for Smarters) [1](https://electronics.alibaba.com/buyingguides/best-android-iptv-apps-how-to-choose-in-2026).
- **OTT Navigator** — power-user pick: advanced EPG layout + filtering, deep grouping customization, fast zap [5](https://www.techbloat.com/top-14-alternatives-to-tivimate-in-2026-updated.html), [2](https://electronics.alibaba.com/question/best-android-iptv-players-free-vs-paid,-setup-compatibility).
- **iMPlayer** — polished guide views + **series manager/PVR** identity [4](https://tivimateiptvplayer.net/best-iptv-player-2025/), [5](https://www.techbloat.com/top-14-alternatives-to-tivimate-in-2026-updated.html).
- **Televizo / IPTV Smarters** — "clean simple guide" / free-cross-platform tiers; lowest EPG reliability scores [5](https://www.techbloat.com/top-14-alternatives-to-tivimate-in-2026-updated.html), [1](https://electronics.alibaba.com/buyingguides/best-android-iptv-apps-how-to-choose-in-2026). Recurring Reddit "big 3": TiviMate, iMPlayer, Sparkle — plus the telling complaint that even TiviMate "lacks time shift" for pause/rewind users [11](https://www.reddit.com/r/IPTV_Help_Desk/comments/1uz6a3c/new_to_iptv_which_app_has_the_best_ui_and_search/).

## 4. What users actually demand (Reddit/Quora synthesis)

1. **"No Information" is the #1 rage trigger.** Instant, full 7-day EPG is called the "#1 requirement" [7](https://www.reddit.com/r/SingaporeTravel/comments/1qbvdwn/best_iptv_service_for_tivimate_in_2026_my_test/); mismatched `tvg-id`s across multiple sources are the root cause users fight [9](https://www.reddit.com/r/TiviMate/comments/yu2xsf/epg_no_information_for_many_of_my_channels/); standard recovery paths are force-refresh, clear cache, per-channel assign [13](https://gisuser.com/2026/07/iptv-epg-not-working-how-to-fix-missing-or-incorrect-tv-guide-data/), [14](https://www.zorixtv.com/blog/epg-not-working-fixes).
2. **Group/favorites-first guide, not "all 12,000 channels."** Group switching inside the guide and guide-vs-channel-list redundancy are perpetual topics [8](https://www.reddit.com/r/TiviMate/comments/1emau5q/channels_list_vs_tv_guideepg/); "channel grouping" is a top-praised trait [1](https://electronics.alibaba.com/buyingguides/best-android-iptv-apps-how-to-choose-in-2026).
3. **Baseline checklist users repeat:** search, favorites, categories, catch-up, parental controls, simple navigation [15](https://www.iptvsat-forum.com/threads/iptv-app-2026-best-apps-features-complete-guide.4940/); grid guide + logos + descriptions + category filtering is what "feels like a cable box" [5](https://www.techbloat.com/top-14-alternatives-to-tivimate-in-2026-updated.html).
4. **EPG maintenance is a burden:** multi-source setup confuses beginners; per-channel remapping is tedious; off-peak refresh scheduling is recommended practice [10](https://www.reddit.com/r/TiviMate/comments/1eqipc3/looking_for_epg/), [14](https://www.zorixtv.com/blog/epg-not-working-fixes).
5. **Cable-box feel:** D-pad-first, video behind guide, next-program info, runtime bar [12](https://iptv-help.com/iptv-help-me/tivimate/tivimate-epg/); low-RAM stick performance is a hard constraint [2](https://electronics.alibaba.com/question/best-android-iptv-players-free-vs-paid,-setup-compatibility).

## 5. Improvement ideas (prioritized)

### P0 — Correctness & performance (fix the floor)
| # | Idea | Fixes |
|---|---|---|
| P0.1 | Measure the real grid width (`BoxWithConstraints`) and derive header spacing, now-line position, and `ProgramTimeline` scale from that single source; delete duplicated hardcoded `230dp`/`220dp` math | D1 |
| P0.2 | One batched windowed DAO query (channel-id set → all overlapping programs, ordered) replacing the per-channel loop; off-main-thread | D2 |
| P0.3 | Reactive rows via the unused `observeOverlapping` Flow(s) + a lightweight ~1s `now` ticker so progress bars and the now-line glide; full row reload only on window change or DB invalidation | D3 |
| P0.4 | Preview v2: follow the focused row (debounced), explicit policy after dialog dismissal, mute-until-interact, keep `autoplayPreview` honored and the `PlayerBudget`/handoff rules intact | D4 |
| P0.5 | Reminder notification gains `contentIntent` deep-link (channel/program in Vesper) + "Watch now" action | D5 |
| P0.6 | Catch-up computed at render from `now` + `channel.catchup` + `catchupDays` with "available until" display; retire the ingest-time stamp | D7 |
| P0.7 | Replace `runBlocking` in XMLTV ingest callbacks with a bounded producer-consumer (already flagged in repo `ANALYSIS.md`) | data-layer debt |
| P0.8 | Decide the CH+/- convention (channel cursor à la TiviMate vs. current time-shift), at minimum fix the inverted direction | D11 |

### P1 — Competitive parity
| # | Idea | Evidence |
|---|---|---|
| P1.1 | **Left rail: group switcher inside the guide** (All / Favorites / groups), persisted, respecting hidden/locked channels | §4.2 |
| P1.2 | **Day navigation**: Today → +6 day tabs + "Now" button; window moves without full reload | §4.4 |
| P1.3 | **"No Information" placeholder + long-press "Assign EPG"** with live XMLTV-name search (reuse `searchXmltvNames`/`assignEpg`) — in-guide recovery instead of a settings scavenger hunt | §4.1 |
| P1.4 | **EPG health transparency**: matched %, per-source last refresh, off-peak schedule, force-refresh from guide | §4.1, §4.4 |
| P1.5 | **In-guide program search** via FTS `searchTitles` with jump-to-result (unified search currently bounds EPG to ±8h) | §4.3 |
| P1.6 | **Remove the silent 160-cap**: rail scope first, then paged rows; show "X of Y channels" | D9, §4.2 |
| P1.7 | **Program dialog v2**: scrollable description, category chip, SxxExx/rating (after P2.1), state-aware buttons (✓ reminder set / ✓ recording scheduled), scrollable action row, "Watch from start" where timeshift allows | §4.3, §4.5 |

### P2 — Differentiators (post-parity)
| # | Idea | Evidence |
|---|---|---|
| P2.1 | **Room migration 4→5 + parser enrichment**: `episode-num`, `sub-title`, `rating`, multi-category → enables SxxExx, ratings, genre filters (commit `5.json` per convention) | D8 |
| P2.2 | **Series recording** (rule = channel + title, optional SxxExx) + series manager | §3 iMPlayer |
| P2.3 | **Genre-colored cells / category chips** | §3 OTT Navigator |
| P2.4 | **Video-behind-guide mode** (translucent guide over the live surface) as an alternative to corner preview — reuse the live player, no second decoder; respect `PLAYER_IMPL_PLAN.md` handoff rules | §4.5 |
| P2.5 | **Channel-number jump overlay** (type digits → jump) + optional color-key shortcuts | §4.5 |

## 6. Implementation plan (on your green light)

| Phase | Contents | Scope/risk | Sessions* |
|---|---|---|---|
| **0 — Correctness** | P0.1, P0.4, P0.5, P0.6, P0.8 | UI/VM/notification only; no schema change; full `MANUAL_QA.md` D-pad pass | 1–2 |
| **1 — Data layer & performance** | P0.2, P0.3, P0.7, P1.6 | New batched/reactive DAO queries; Room stays v4 (queries only); unit tests for windowed queries; `baselineprofile` check on large synthetic playlists | 2–3 |
| **2 — Parity UX** | P1.1–P1.5, P1.7 | Mostly current-schema; metadata display lands with Phase 3 migration | 3–4 |
| **3 — Schema v5 & differentiators** | P2.1–P2.5 | Migration `4→5` + committed `5.json`; preserve `3→4` rules; series recording on existing `RecordingService` | 3–5 |

\* Session = one focused working turn set; phases are independently shippable.

**Non-regression guardrails (from handoff, applied to every phase):** never write Xtream credentials into Room URLs; never share mutable HTTP properties between preview/fullscreen/multiview; never clear the video surface during preview→fullscreen promotion; no persistent writes on D-pad focus; keep paged access via `items[index]`; preserve migration 3→4 and `4.json`; official APIs only; no secrets in source; release flow stays version-bump → clean build → `verify-release.ps1` → stable fingerprint `1f7ab4…` → draft → verify → publish.

## 7. Bottom line

Vesper's guide has an unusually strong engineering foundation (streaming ingest, cache-preservation on failed imports, decoder budget discipline, FTS) but trails TiviMate on exactly the three axes Reddit users care most about: **reliability transparency** (no in-guide "No Information" recovery or EPG health), **group-first navigation** (no rail, silent 160-cap), and **cable-box polish** (misaligned now-line, no day jump, focus-blind preview, dead reminder notifications, no series recording). P0 removes every verified defect, P1 reaches parity, P2 differentiates.

---

Historical analysis only. Its findings, priority order, and release procedure were not revalidated against the current tree; use current source, tests, `AGENTS.md`, and `STATUS.md` before treating any point as actionable.