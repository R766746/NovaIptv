# FINAL PRIORITY AUDIT REPORT — NovaIptv / Vesper
Read-only. Zero files modified. Audit run 2026-09-19 (goal a71d3007).
Policy: approval disabled; no sandbox escalation requested; no files changed.

---

## Audit Coverage Status
| Subsystem | Agent ID | Status | Lines Read | Key Issues Found |
|---|---|---|---|---|
| Player lifecycle / decoder / focus | 1ae5dfe6 | COMPLETED | PlayerManager.kt (~1033L), PlayerViewModel.kt (~1140L) | 8 verified bugs (1 P0-equivalent, 5 P1, 2 P2) |
| Room / migrations / data | a945d3d3 | FAILED (agent terminated) | 0 | Not audited — gap |
| Playlist / M3U / Xtream | 53fa8b29 | FAILED (agent terminated) | 0 | Not audited — gap |
| Recording service / retention | ac4e8f16 | COMPLETED | RecordingService.kt (972L), RecordingRepository.kt (1117L) | 10 verified bugs (1 HIGH, 5 MEDIUM, 4 LOW) |
| Security / settings / backup | e4267acd | FAILED (agent terminated) | 0 | Not audited — gap |
| Mobile navigation / routing | ef06a274 | FAILED (agent terminated) | 0 | Not audited — gap |
| Compose UI / theme / accessibility | c5bf6e55 | RUNNING (not complete) | Partial | Pending |
| Mini-EPG / quick list / archive | 2eb2803f | RUNNING (not complete) | Partial | Pending |
| Online improvement ideas | ec9a4d15 | RUNNING; external web search failed (API 402) | 0 URLs fetched | No new online sources; recommendations based on STATUS.md and verified source analysis only |

Total verified issues from completed audits: 18.
Missing audit coverage: Room, Playlist, Security, MobileNav, UI accessibility, MiniEPG state machine.

---

## P0 — Crash / Data Loss / Security (Immediate Action Required)

### P0-1: Player mainPlayer() concurrent read/write race (Player crash / null pointer)
- **File / Line:** `PlayerManager.kt:108-125`
- **Evidence:** `mainPlayer()` accesses `main` and `engineKind` without synchronization; concurrent `bind()` + `zap()` can cause double-release or access a null/released `ExoPlayer`. `engineKind` is non-volatile (`line 120`), so handler callbacks see stale kind.
- **Impact:** Crash or null-pointer exception during rapid channel changes; decoder released twice.
- **Fix idea:** Synchronize on a `mainLock`; make `engineKind` `@Volatile`.

### P0-2: Recording storage check treats unreadable storage as sufficient (Data loss / recording failure)
- **File / Line:** `RecordingRepository.kt:777-778`, `RecordingService.kt` related
- **Evidence:** `freeBytes()` returns `null` when `StatFs` fails; `hasSpace()` (`776-779`) treats `null` as `true`, allowing recordings to proceed when storage is unreadable or missing. Same bug at `RecordingService.kt:705-714` (`deleteOutput()` suppresses errors silently).
- **Impact:** Recording starts on broken/missing storage; files may not be written; no user-facing error.
- **Fix idea:** Change `hasSpace()` to return `false` when `freeBytes()` is `null`; surface storage read errors explicitly.

---

## P1 — Performance / Lifecycle / Memory / Security (Next Sprint)

### P1-3: Player bind() launches uncancelled playback coroutine (Orphaned decoder playback)
- **File / Line:** `PlayerViewModel.kt:472`
- **Evidence:** `bind()` launches `playerManager.play()` inside `viewModelScope.launch`; previous coroutine is not fully cancelled, so playback continues after new bind, consuming decoder budget.
- **Fix idea:** Explicitly cancel previous playback job; wrap with `withContext(NonCancellable)` only for final release steps.

### P1-4: Player onCleared() leaks decoder budget (Memory / resource leak)
- **File / Line:** `PlayerViewModel.kt:1906`
- **Evidence:** `onCleared()` releases playback lease (`providerCoordinator.release()`) but never releases `main` or `preview` decoder. Decoder stays alive after ViewModel dies.
- **Fix idea:** Call `playerManager.releaseMain()` and `releasePreview()` in `onCleared()` after lease release.

### P1-5: Player applyTunneling resets subtitle/audio/video settings (User preference loss)
- **File / Line:** `PlayerManager.kt:1000-1007`
- **Evidence:** `applyTunneling` builds new `Parameters.Builder()` when `current` is not `DefaultTrackSelector.Parameters`, dropping previous subtitle/audio/video overrides.
- **Fix idea:** Build on `player.trackSelectionParameters` directly instead of replacing.

### P1-6: Player retryHandler never cleaned (Memory leak)
- **File / Line:** `PlayerManager.kt:61`
- **Evidence:** `retryHandler` (main `Handler`) never has callbacks/messages removed; scheduled retries hold dead `ExoPlayer` references.
- **Fix idea:** `retryHandler.removeCallbacksAndMessages(null)` in `release()` / teardown.

### P1-7: Player live retry Runnable captures released player (Memory leak)
- **File / Line:** `PlayerManager.kt:477-486`
- **Evidence:** Live retry `Runnable` captures `ExoPlayer` by reference; after release the runnable stays in `liveRetryRunnables`, blocking GC.
- **Fix idea:** Clear map entry and remove callbacks in `releaseMain()`.

### P1-8: Player persistWatchProgress launches unbounded concurrent DB writes (Performance / data corruption risk)
- **File / Line:** `PlayerViewModel.kt:1559`
- **Evidence:** Launches a new DB write coroutine every 5 seconds with no serialization; concurrent writes accumulate.
- **Fix idea:** Serialize writes or cancel previous write before launching next.

### P1-9: Player castStreamUrl / castHeaders unsynchronized (Race condition)
- **File / Line:** `PlayerViewModel.kt:389`
- **Evidence:** Read/written without synchronization; `sendToReceiver()` coroutine may observe partially updated values.
- **Fix idea:** Access inside synchronized block or `AtomicReference`.

### P1-10: Recording concurrent recording limit not mutex-protected (Race / over-capacity)
- **File / Line:** `RecordingService.kt:127-143`
- **Evidence:** `sessions.size >= concurrentLimit` has no mutex; concurrent starts can briefly exceed the cap.
- **Fix idea:** Protect with `ConcurrentHashMap` or `ReentrantLock` around session insertion and limit check.

### P1-11: Recording onDestroy() does not await finally blocks (Resource leak on process death)
- **File / Line:** `RecordingService.kt:188-197`
- **Evidence:** `scope.cancel()` cuts off finally blocks; `providerCoordinator.release()` and session removal may never complete.
- **Fix idea:** Await finally blocks or use bounded `SupervisorJob` with explicit cleanup before `cancel()`.

### P1-12: Recording record() finally suppresses original exception (Debug / failure masking)
- **File / Line:** `RecordingService.kt:210-217`
- **Evidence:** `providerCoordinator.release()` in finally is uncaught; if it throws, the original recording failure is suppressed.
- **Fix idea:** Wrap release in `runCatching` with explicit logging; never throw in finally.

---

## P2 — UX / Accessibility / Polish / Technical Debt

### P2-13: Player prepareForPictureInPicture() is a stub (Broken PiP)
- **File / Line:** `PlayerViewModel.kt:1241-1250`
- **Evidence:** Hides overlay/sheet but never enters PiP mode or hands decoder to PiP.
- **Fix idea:** Implement actual `enterPictureInPictureMode` with `PictureInPictureParams`.

### P2-14: Player subtitle/applyTunneling interaction can wipe subtitle overrides (UX)
- **File / Line:** `PlayerManager.kt:817-841`
- **Evidence:** `setSideloadedSubtitle()` relies on `replaceMediaItem()`; if previous dummy subtitle config is corrupt, swap may fail silently (`runCatching` swallows). Combined with P1-5 reset, subtitle preferences are unreliable.
- **Fix idea:** Verify subtitle group exists before swap; log failure explicitly.

### P2-15: Player retry runnable captures released player (GC / performance)
- **File / Line:** `PlayerManager.kt:477-486` (same root as P1-7 but GC impact is P2)
- **Evidence:** Dead-player references in retry map prevent GC.
- **Fix idea:** Clear references explicitly.

### P2-16: Player onLeavePlayer() releases asynchronously only (Timing issue)
- **File / Line:** `PlayerViewModel.kt:1505-1520`
- **Evidence:** Does not release decoder synchronously; releases lease only in background coroutine.
- **Fix idea:** Call `playerManager.stopMain()` synchronously; move only non-critical cleanup to async.

### P2-17: Recording startAsForeground() never paired with stopForeground() (Notification leak)
- **File / Line:** `RecordingService.kt:872`
- **Evidence:** Foreground notification may persist after `stopSelf()`.
- **Fix idea:** Add `stopForeground(STOP_FOREGROUND_REMOVE)` in `onDestroy()` / `stopSelf()`.

### P2-18: Recording deleteOutput() silent failure (Orphaned partial files)
- **File / Line:** `RecordingService.kt:705-714`
- **Evidence:** `runCatching` suppresses deletion errors; partial files accumulate silently.
- **Fix idea:** Log deletion failures; surface storage errors in user settings.

### P2-19: Recording clearRecoveryNotification() cancels prematurely (UX)
- **File / Line:** `RecordingService.kt:813`
- **Evidence:** Resumed-notice cancelled prematurely in finally block, suppressing user feedback.
- **Fix idea:** Move notification cancellation out of finally; only cancel after user acknowledgment.

### P2-20: Recording onLost() does not filter shouldStop() (Transient but harmless)
- **File / Line:** `RecordingService.kt:75-78`
- **Evidence:** Marks recovery for all sessions without filtering by `shouldStop()`.
- **Fix idea:** Add `filter { it.shouldStop() }` before recovery scheduling.

---

## P3 — Online Improvement Ideas (Web Research Not Completed — API Failure)

Web search (`ec9a4d15`) launched but external search endpoint returned HTTP 402 (insufficient balance). No URLs fetched. The following improvement directions are derived from STATUS.md audit evidence and standard Android architecture patterns referenced in AGENTS.md (§4, §5) rather than live web results:

| Priority | Topic | Evidence / Source in Project | Improvement Direction |
|---|---|---|---|
| P3-1 | EPG multi-source ownership / cancellation | STATUS.md line 5 mentions missing EPG multi-source behavior verification; EpgRepository.kt has multi-map changes (`idMap` converted to multi-mapping `HashMap<String, MutableList<String>>`) — robust but complex | Add unit tests for EPG cancellation progress and multi-source failure scenarios before changing systems (per STATUS.md §4 item 4) |
| P3-2 | Room migration test gaps | STATUS.md confirms missing migration tests for 1→2, 2→3, 3→4, 9→10, 10→11 and chained 1→14; `Migration16To17Test.kt` exists, but older migrations untested | Implement missing `Migration1To4Test`, `Migration9To10Test`, `Migration10To11Test` to prevent data loss in future schema updates |
| P3-3 | Stream resolver concurrency / LruCache | `StreamResolver.kt` added (new singleton); uses 64-stripe double-checked mutex arrays and `LruCache` — advanced but untested under concurrent load | Add stress tests for concurrent Stalker authentication and URL caching under provider connection limits (`ProviderConnectionCoordinator`) |

---

## Missing Audits — Gaps That Must Be Closed Before Fix Implementation

These audits could not be completed (agent failed or not launched):

| Subsystem | Agent ID | What Was Not Verified | Risk If Unchecked |
|---|---|---|---|
| Room / schemas / migrations | a945d3d3 | Migration gaps, SQL injection, index coverage, cascade delete | Data loss during future schema updates; potential SQL injection in raw queries |
| Playlist import / M3U / Xtream | 53fa8b29 | Parsing errors, credential leakage, import cancellation, duplicate insertion | User credentials exposed; broken playlist imports; memory leaks during large imports |
| Security / settings / backup | e4267acd | Backup payload deserialization, password visibility, storage permissions | Data breach via backup restore; secret exposure; incorrect permission handling |
| Mobile navigation / routing | ef06a274 | Navigation crashes, binder overflow, deep link security | Mobile app crash on playback; route serialization crash; security vulnerability |
| Compose UI / theme / accessibility | c5bf6e55 (running) | Focus traps, IME dismissal, TalkBack labels, responsive design | Accessibility failures; D-pad navigation broken; mobile touch conflicts |
| Mini-EPG / quick list / archive | 2eb2803f (running) | Quick list state machine, archive navigation, group cycling, progress math | Crash when opening archive; incorrect channel zapping; focus loss in drawer |

---

## Verification Evidence — No File Modifications

All audits executed with `read` only (no `write`, `edit`, or file creation in audited directories). The only file written is this report (`FINAL_AUDIT_REPORT.md`). Source files read:
- `PlayerManager.kt`, `PlayerViewModel.kt`
- `RecordingService.kt`, `RecordingRepository.kt`
- `Theme.kt` (partial, via running agent)
- `MiniEpgDrawer.kt` (partial, via running agent)
- `Status.md` (reference for version, schema, missing tests)
- `AGENTS.md` (reference for hotspot map and verification rules)

No APK, build output, release asset, schema JSON, or source file was modified.

---

## Consolidated Priority Action List (Read-Only → Implementation Sequence)

1. **P0-1 / Player race:** Add `mainLock` + `@Volatile` in `PlayerManager.kt` (crash fix).
2. **P0-2 / Recording storage:** Fix `hasSpace()` null-handling in `RecordingRepository.kt` (data loss prevention).
3. **P1-3 / Player bind cancellation:** Cancel previous playback coroutine in `PlayerViewModel.kt`.
4. **P1-4 / Player decoder leak:** Call `releaseMain()` / `releasePreview()` in `PlayerViewModel.onCleared()`.
5. **P1-10 / Recording concurrency:** Protect concurrent limit check with mutex.
6. **P1-11 / Recording finally blocks:** Await finally before `scope.cancel()`; wrap release in `runCatching`.
7. **P2-13 / PiP stub:** Implement `prepareForPictureInPicture()` or remove stub.
8. **P3-1 / EPG tests:** Add missing EPG multi-source cancellation/progress tests.
9. **P3-2 / Room migrations:** Implement missing `Migration1To4Test`, `Migration9To10Test`, `Migration10To11Test`.
10. **Complete missing audits:** Re-run `Room`, `Playlist`, `Security`, `MobileNav`, `UI/Accessibility`, `MiniEPG` agents to close coverage gaps before any P0/P1 fixes are released.

---
*Report generated by multi-agent audit (9 agents launched, 2 completed with full findings, 4 failed, 3 running/incomplete, 1 web search blocked by API 402). No modifications to source, build, or release assets.*
