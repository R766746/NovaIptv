# Agent accuracy review — 2026-09-26

Review of the local DeepSeek harness proposal (`tools/agent_validator.js` +
`docs/AGENT_ACCURACY_BEST_PRACTICES.md`) for avoiding agent errors. Reviewed at `6ad9874`.

**Note:** neither proposal file had been pushed to any branch of `R766746/NovaIptv` when this
review was written, so the review covers the proposal *as described*, not its code.

## 1. What actually went wrong (measured, not guessed)

| Error class | Count | Example | What would have caught it |
|---|---|---|---|
| Compile error, no compiler in the loop | 2 | Missing `focusRequester` extension import; `$DocumentsStub` read as a string template in a **test** file | A Kotlin compiler run that includes test sources (`testDebugUnitTest`) |
| Finding already fixed at HEAD | 6 / 31 | P1-1 `bind()` — `bindJob?.cancel()` sits at `PlayerViewModel.kt:274` | Reading the enclosing function, not only the cited lines |
| Right line, wrong conclusion (missing cross-file context) | 8 / 31 | P2-13 "PiP is a stub" — the cited `prepareForPictureInPicture()` exists, but PiP lives in `MainActivity.enterPlayerPictureInPicture()` | Caller/callee lookup plus written product constants |
| Fix that is generic Android advice and a regression here | 5 | Default Stalker to `https://`; release decoders in `onCleared()`; restrict backups to `filesDir` | Architectural constants (`AGENTS.md` §9) |
| Wrong path / stale line number | 1 PATH + ~5 DRIFT | `data/local/RecordingRepository.kt` (real: `data/recordings/`) | `tools/verify_citations.py` |

`tools/verify_citations.py` on the two audit reports: `COMPREHENSIVE_ARCHITECTURAL_AUDIT_2026.md`
20 citations → 17 OK, 1 PATH, 1 DRIFT, 1 UNCHECKED; `FINAL_AUDIT_REPORT.md` 21 → 18 OK,
1 DRIFT, 2 UNCHECKED. **Most citations were real. Most of the errors were in the reasoning.**
Line-level grounding is needed, but on its own it would not have stopped most of the bad findings.

## 2. The proposal, point by point

| Proposal | Verdict | Why |
|---|---|---|
| `find-refs` (text scan for references/callers) | **Useful, not sufficient** | It targets the largest error class (missing context), but only when the agent decides to call it. A text scan does not resolve overloads, extension functions or imports, so it would **not** have caught either compile error. |
| `verify-build` (Gradle → compact JSON) | **Useful locally, with two fixes needed** | (a) If compilation fails, no JUnit XML is written. A parser that counts XML failures then reports "0 failures", which is a false pass. It must check the Gradle exit code, `BUILD SUCCESSFUL`, and test count > 0. (b) It must compile test sources. `assembleDebug` would not have caught the `$DocumentsStub` bug. It also cannot run in the cloud sandbox (no JDK/SDK, and `dl.google.com` is blocked), so CI stays the gate there. "Mathematically proving" overstates what it does: it shows that the tests which exist still pass. |
| "Architectural Constants" in `AGENTS.md` | **Best idea in the proposal, but the proposed text was wrong** | The suggested constant "decoders are intentionally scoped to MainActivity" is incorrect. `PlayerManager` is a `@Singleton`. `releaseMain()` is called from `PlayerScreen.kt:159` and `MobilePlayerScreen.kt:196`, not from `MainActivity`, which only pauses. An unchecked constant in an auto-injected file repeats the same mistake in every future session. |
| Existing `AGENTS.md` | **Was a hallucination source itself** | Before this review it listed Room schema 14 (actual 17), version 1.0.6 (actual 1.0.7), 2 modules (actual 4), `PlayerViewModel` 1,140 L (actual 1,928), and an `M3uParser.kt` path that no longer exists (moved to `core-import`). This is fixed. |

## 3. What changed in this commit

1. `AGENTS.md`: stale ground-truth and hotspot facts corrected. §4 gained the test-source compile rule
   and an "unverified, CI pending" rule for sandboxes with no JDK. New §9 Architectural constants,
   each with a `path:line` citation that `verify_citations.py` checks (12 OK, 1 UNCHECKED). New §10
   Audit protocol.
2. `tools/verify_citations.py`: checks every `path:line` citation in a Markdown document against the
   working tree (PATH / RANGE / DRIFT / ABSENT / OK), with `--selftest`. It checks that the evidence
   exists, **not** that the conclusion is true.

## 4. Recommended stack, in order of return

1. **Compiler in the loop:** `testDebugUnitTest` locally (it compiles main + test); CI annotations in the sandbox.
2. **Constants with citations** (`AGENTS.md` §9). Re-run `verify_citations.py AGENTS.md` after refactors.
3. **Finder / refuter split for audits:** a second pass whose only job is to disprove each finding
   with a quoted line from HEAD. In the 2026-09-26 reverification this pass removed 14 of 31 findings
   and 5 harmful fixes.
4. **Mechanical citation check** (`verify_citations.py`) on every audit or bug board before it is committed.
5. **Honest completion labels:** 7 of 9 audit agents failed, yet the output was titled "FINAL". Label reports from partial runs as drafts.
6. `find-refs` / `verify-build` as tools the agent may call. They help, but only the steps above are enforced.
