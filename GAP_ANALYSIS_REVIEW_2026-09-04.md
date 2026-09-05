# Review of `IPTV_COMPETITIVE_GAP_ANALYSIS_2026-09-04.md` — final report

**Reviewed against:** `main` @ `387b6c9` (the docs commit itself), tree read directly.
**Reviewer role:** the "next reviewing agent" the document asks for.
**Constraint:** no build, test or device run was possible here — no JDK, Gradle or Android SDK in
the sandbox. Everything below is source verification plus the two documented Android API checks
noted inline.

## Implementation follow-up on current `main`

The field-test status changed after the reviewed `387b6c9` baseline:

- The user confirmed four-screen multiview works on the target TV after the optimized-feed change.
- A scheduled recording started and continued while the app was closed.
- Reminder delivery was repaired with an Android TV notification extension, permission recovery,
  and retained blocked reminders; focused unit, lint, APK, and physical-TV instrumentation checks
  passed in `ba26632`.
- P2 provider awareness is now implemented without a Room migration. Xtream account status,
  expiry, active/maximum connections, formats, timezone, and portal latency are visible under each
  Xtream playlist. The reported limit is persisted and shown as advisory because provider
  enforcement is inconsistent. Automatic mode attempts every tile; only an explicit manual
  override caps simultaneous multiview playback.
- The stale README SDK and 2/4/9-layout claims are corrected to SDK 36 and the actual 2/4 layouts.
- The first low-risk P1 slice is complete: Settings now lists hidden channels per playlist and can
  restore one or all of them. It reuses the existing durable `hidden` column, whose value is already
  carried across refresh, so this slice does not require schema v9.
- The sleep-timer portion of P3 is implemented in fullscreen playback with 15/30/60/90-minute,
  end-of-current-programme, and off choices. Its wall-clock deadline is persisted in DataStore so
  channel changes and player recreation do not silently cancel it; expiration stops playback even
  if clearing the stored deadline fails.
- P3 previous-channel history is now a persisted two-channel toggle. Fullscreen Options exposes
  `Last channel`, repeated use swaps between the two channels, and missing or hidden channels are
  rejected safely.

The next field check should use a real Xtream account to confirm that a reported one-connection
limit remains advisory in Automatic mode and that a manual override still caps playback.
Recording/watch accounting across a one-connection account remains a separate follow-up; this
change deliberately does not interrupt an active recording or fullscreen session based on a value
that some providers may report incorrectly.

---

## Verdict

The analysis is good work. Its competitor set is sensible, its capability matrix is honest, its
"features not recommended now" list shows real product discipline, and its self-posed review
questions are the right ones.

**It has one significant defect**: it asserts as a *current competitive strength* the one capability
that was broken yesterday and rewritten an hour before the document was committed.

Its factual claims otherwise check out — I verified nine of them individually below.

---

## 1. Factual claims verified against the tree

| Claim in the document | Result |
|---|---|
| Baseline `8c04aee`, migrations 6→7 and 7→8 | **Correct.** `NovaDatabase.kt:50` → `version = 8`; `app/schemas/…/8.json` present; `Migration7To8Test.kt` added in `8c04aee`. |
| "README still says 2/4/9 multiview" | **Correct.** `README.md:23` reads "2 / 4 / 9 multi-view". The UI offers only 2 and 4 (`MultiViewScreen.kt:496-508`); the 9 is a `PlayerBudget` ceiling, not a layout. |
| "README contains stale SDK values; Gradle uses SDK 36" | **Correct.** `README.md:11-12` say target/compile 35; `app/build.gradle.kts:101,106` say **36**. |
| "effectively English-only" | **Correct.** `app/src/main/res/` contains only `values/`; 396 strings, no second locale. |
| "benchmark package is isolated as `com.nova.iptv.benchmark`" | **Correct.** `applicationIdSuffix = ".benchmark"` at `app/build.gradle.kts:156`. |
| "No durable rolling local live buffer" | **Correct.** All 14 `timeshift` hits in `app/src/main` are `epgTimeShiftHours` / `timeShiftHours` — an **EPG clock offset**, not video timeshift. No ring buffer, no segment retention, nothing. |
| "multiview with saved assignments" | **Correct.** Assignments are restored at `MultiViewScreen.kt:323`. |
| "automatic optimized-feed selection and resolution/bitrate caps for 4K" | **Correct, and real.** `MultiViewQualityMatcher` picks a provider-supplied non-4K sibling by name normalisation, and `PlayerManager.kt:578-581` applies `setMaxVideoSize(960,540)` + `setMaxVideoBitrate(3_500_000)` for ≥3 tiles. |
| "hard decoder budgeting and low-RAM behaviour" | **Correct.** `PlayerBudget` + `LowRam`. |

Current counts, for the record: **111 unit `@Test`**, **12 instrumentation `@Test`**, schema v8.

---

## 2. The defect: "stable four-screen multiview" is asserted, not established

The executive conclusion lists **"stable four-screen multiview"** among Vesper's existing
capabilities, and "Areas where Vesper is already competitive" markets "realistic four-screen
multiview with saved assignments".

But:

- The **entire multi-view playback path was rewritten in `3b48838` and `ebdac48`** — the two commits
  immediately preceding this document. `PlayerManager.kt` alone moved +125/−55 lines; a new
  `PlayerRole` enum replaced the `preview` boolean; `MultiViewPlaybackPolicy` and
  `MultiViewQualityMatcher` are new files.
- The document's own **"Current verification state" section does not mention multi-view at all.** It
  lists compilation, unit tests, debug/release assembly, lint, migrations 6→7 and 7→8, reminder
  persistence, and the 10k macrobenchmark. Multi-view is absent.
- The 4-tile 4K failure was **user-reported on real hardware**. The fix has never been on hardware.
- The benchmark figures quoted (median 16.7 ms, P90 21.7 ms, P99 25.2 ms) come from
  `ChannelScrollBenchmark` — the **only** macrobenchmark in `baselineprofile/`. That measures
  catalogue *scrolling* against a 10,000-row list. It says nothing about four concurrent video
  decoders, and presenting the numbers alongside the multiview claim invites a reader to connect
  them.

**Fix:** reclassify multi-view as *recently reworked, device-unverified* — same status the document
already gives the reminder field test — and make a 4×4K multi-view device run a release gate.

### What was and was not done about the reported bug

For completeness, since this determines how much confidence "stable" can carry:

| Recommended fix | Status |
|---|---|
| Dedicated multi-view load control, not the preview profile | **Done.** `MultiViewPlaybackPolicy.bufferProfile` gives 6/14/2/4 s at ≥3 tiles and 8/20/2/4 s at two, versus the broken 2/5/0.5/1 s. `loadControlFor` now branches on `PlayerRole.MULTIVIEW` (`PlayerManager.kt:953-967`). |
| Pass `kind = EngineKind.LIVE` so the live path is reachable | **Done** (`PlayerManager.kt:571`). |
| Scale the buffer by tile count | **Done.** |
| Cap resolution/bitrate for tiles | **Done, and better than suggested** — both a track-selection cap and a provider-side lower-quality sibling lookup. |
| Trigger fallback on stalls, not only decoder errors | **Done and wired.** `shouldFallbackToTwo` is called at `MultiViewScreen.kt:478` and `:485`, with unit tests. |
| Shared `PriorityTaskManager` so the watched tile is fed first | **Not done.** Repo-wide grep: still zero uses. All four tiles load at equal priority. |
| Per-tile retry via `scheduleLiveRetry` | **Not done.** `playMultiView` still installs no listener and no retry. |
| Cap tile count by decode capability rather than RAM | **Not done.** `PlayerBudget.kt:73` is unchanged: `if (LowRam.isLowRam) 4 else 9` — low-RAM devices still get the *highest* allowance. Less critical now that tiles are capped at 540p, but the cap is still the wrong axis. |

The buffer and quality fixes address the primary cause and are probably sufficient on their own. The
unfixed items are the resilience layer — they are what you notice when a tile drops out or one
provider is slower than the others. That is precisely why the claim needs a device run before it
goes in a marketing section.

---

## 3. Answers to the document's own review questions

**Q3 — "Is the Xtream account response already sufficient for reliable connection-limit reporting?"**

**The wire format almost certainly is; the model throws the fields away.** `XtreamUserInfo`
(`XtreamApi.kt:114-120`) parses only:

```kotlin
data class XtreamUserInfo(
    val username: String? = null,
    val status: String? = null,
    val auth: Int? = null,
    @Json(name = "exp_date") val expDate: String? = null,
    val message: String? = null,
)
```

The standard `player_api.php?action=authenticate` `user_info` object also carries `max_connections`,
`active_cons`, `is_trial`, `created_at` and `allowed_output_formats`. *(That field set is the Xtream
API convention, not verifiable from this repo — confirm against one real provider response before
coding to it.)*

If that holds, **P2 is far cheaper than the document implies**: three Moshi fields, no new endpoint,
no schema change, plus a screen. It also means the multiview decision can use a real connection
limit instead of guessing. **I would pull P2 into the pre-release list** — see §4.

**Q1 — "Which P1–P3 items can be implemented without another Room schema change?"**

- **P3 items 1, 2, 3, 5** (manual PiP, sleep timer, remote mapping, previous-channel history) —
  settings/DataStore only. **No schema change.**
- **P3 item 4** (home-screen integration) — no schema change, but needs a new dependency (§Q5).
- **P2** — the manual max-connections override needs somewhere to live; DataStore works, so
  **avoidable**.
- **P1** — needs new tables for hidden-state, aliases and custom groups. That is **schema v9**. The
  document's own risk note ("prefer a separate overrides table") is correct and is exactly what
  forces the migration. Worth stating plainly so P1 is not bundled with a minor release.

**Q4 — "Can manual PiP be added without restoring unwanted auto-PiP behaviour?"**

Yes, cleanly, because the removal was total: the manifest has **no**
`android:supportsPictureInPicture` declaration and there is **no PiP code anywhere** in
`app/src/main` (grep for `pictureInPicture` and `onUserLeaveHint`: zero hits). So add the activity
flag, implement `onPictureInPictureModeChanged`, and expose one explicit user-triggered
`enterPictureInPictureMode(PictureInPictureParams)` — and simply **do not implement
`onUserLeaveHint`**, which is the hook that caused the automatic behaviour.

**Caveat worth adding to the document:** PiP support on Android TV firmware is inconsistent, and
many TV builds ignore it entirely. The document calls PiP a "high polish gap" and puts it in the
pre-release list; on TV hardware it is more likely to be a support burden than a differentiator. I
would demote it below the sleep timer, which works everywhere.

**Q5 — "Which Android TV home recommendations APIs remain appropriate at target SDK 36?"**

Checked against current Android documentation:

- The **home-screen channels API** (`TvContractCompat.PreviewPrograms`, `WatchNextPrograms`) is the
  current, recommended approach for API 26+, and remains the documented path in the TV discovery
  guide (page updated March 2026). Watch Next is system-controlled; the app inserts into it.
- The legacy **recommendations row** API is the pre-API-26 path. **Vesper's `minSdk` is 26**
  (`app/build.gradle.kts:105`), so the dual-path `SDK_INT >= O` branching the docs describe is
  unnecessary — one code path only.
- The old **codelab** is marked deprecated; the API is not. Follow the discovery guide, not the
  codelab.
- Fire TV on Android 14+ uses the same TV Provider API, so one implementation covers both.
- **`androidx.tvprovider` is not currently a dependency** (absent from both `libs.versions.toml` and
  `app/build.gradle.kts`), so this adds one library.

**Q2, Q6, Q7, Q8** are design questions I can't settle from source alone; Q8 is answered in §5.

---

## 4. Priority challenge

The document orders P1 (channel/group editor) first as "the highest-value daily-use gap". I would
**swap P2 ahead of P1 for the next release**, for three reasons:

1. **Cost.** P2 is now three Moshi fields plus a screen (§Q3). P1 is a schema migration plus a
   refresh-persistence design that the document itself flags as the main risk.
2. **Failure prevention.** A real `max_connections` value feeds directly into the multi-view and
   recording decisions. The document already identifies the exact scenario — "four decoders and
   sufficient bandwidth exist but the provider permits only one or two connections" — and P2 is the
   only item that solves it with data rather than heuristics.
3. **Risk.** P1's failure mode is silent data loss on provider refresh. That deserves its own
   release with its own test cycle, not a slot in a pre-release checklist.

Keep P1 as the flagship of the *following* release. The document's "Immediately after release
stability" list is the right home for it.

For the pre-release list I would therefore propose:

1. **4×4K multi-view device run** (new — see §2)
2. Complete the reminder/background-recording field test *(already listed)*
3. **P2 provider status + connection limits** *(promoted)*
4. Minimal channel editor with Restore Hidden Channels *(keep, but scope it to hidden-state only — no aliases, no custom groups, so it can stay off schema v9)*
5. **Sleep timer** *(promoted above PiP)*
6. Manual PiP *(demoted — TV firmware support is unreliable)*
7. Fix the two README discrepancies *(already listed — both confirmed)*
8. Existing test suites

---

## 5. Two things the document misses

### It does not cross-reference the open audit items

`AUDIT_2026-09-03.md` still carries three gating verification tasks that this document does not
mention:

- **T1** — the Compose 1.8 UI has been smoke-tested, not focus-tested. "Major screens opened" does
  not catch a `tv-material` focus-restorer behaving differently under Compose 1.8; none of those
  failures throw.
- **T2** — the v6→v7 migration has never run against a real installation. The document says
  migrations "passed as focused instrumentation tests", which is the same caveat: seeded fixtures,
  not real data. **There is now a 7→8 migration with the same exposure.**
- **T3** — the 10k macrobenchmark has run (this document reports it), so T3 is now closed. Worth
  recording so it isn't re-done.

Add **T1 and the 7→8 real-install upgrade** to the pre-release list. They are cheap and they are the
two remaining ways this release can fail badly.

### Twenty markdown files at the repo root

`AGENT_HANDOFF`, `ANALYSIS`, `AUDIT_2026-09-03`, `FINAL_IMPLEMENTATION_PLAN`,
`IPTV_COMPETITIVE_GAP_ANALYSIS_2026-09-04`, `MANUAL_QA`, `MULTIVIEW_4K_ROOT_CAUSE`, `PERFORMANCE`,
`PLAYER_IMPL_PLAN`, `PLAY_LISTING`, `PRE_RELEASE_REVIEW`, `PROFESSIONAL_IPTV_REPORT`,
`PROJECT_AUDIT_TODO`, `PROJECT_IMPLEMENTATION_PLAN`, `README`, `RELEASE_PLAN`, `STORE_NAMES`,
`TEST_TODO`, `TODOS`, `TV_GUIDE_RELEASE_READINESS`.

Several overlap in purpose and at least one (`README.md`) is already provably stale in two places.
This is how contradictory status claims start: a future agent reads `TODOS.md`, another reads
`PROJECT_AUDIT_TODO.md`, and neither matches the tree. Recommend consolidating to **one live work
order plus one release checklist**, and moving the historical analyses into `docs/archive/`.

---

## 6. Bottom line

- The gap analysis is a sound basis for planning. Its competitor research, capability matrix and
  "don't build this" list are all defensible.
- **Correct one claim before anyone acts on it:** multi-view is *reworked*, not *proven*. Make the
  4×4K device run a gate.
- **P2 is much cheaper than estimated** and should move ahead of P1 — three Moshi fields unlock
  real connection-limit enforcement.
- Its own review questions have concrete answers: Q1 (only P1 needs schema v9), Q3 (fields are on
  the wire but dropped by the model), Q4 (clean, because the removal was total), Q5 (channels API,
  one path at minSdk 26, needs `androidx.tvprovider`).
- Add the two open audit gates (Compose 1.8 focus pass, real-install 6→7→8 upgrade) to the
  pre-release list, and consolidate the documentation before it contradicts itself further.
