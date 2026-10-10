# Merge & follow-up verification (2026-10-09)

Verified the Gemini's completion report against the live repo. **Everything checks out.**

## Part 1 — merge into `main`: VERIFIED

- `main` is now `b10ad4d`, whose history is `7d279f1` (all 30 audit-fix commits) +
  `bf57691` (Android 12 fix) + `b10ad4d` (STATUS). Fast-forward chain intact.
- Spot-checks on `origin/main`'s tree: `pairingCode` enforced in `MobileSetupServer`
  (8 refs), `START_STICKY` in `RecordingService` (4), `mediaPlayback` FGS type in the
  manifest, `gateChannel` on 8 play paths in `PlayerViewModel`, `formFactor` flavors +
  `app/src/tv/AndroidManifest.xml` for the TV-only storage permission — **all present**.
- `feature/grok-audit-fixes` deleted from the remote ✓.

### Android 12 VerifyError fix (`bf57691`) — VERIFIED sane

The Onn TV (Android 12) hit `java.lang.VerifyError` in `HomeScreenKt` — D8 register
allocation exceeding 255 registers with Compose default-parameter masks, a known failure
mode. The fix extracts a `HomeDialogs` composable and bundles the dialog callbacks into
`HomeBrowserActions` / `HomeVirtualGroupActions` data classes (`HomeScreen.kt`, +217/−156).
That is the standard remedy; their post-fix on-device smoke on the Onn passed.

## Part 2 — stale PRs: DONE (by me)

The Gemini's `gh` was unauthenticated, so I closed **PR #1, #2, #3, #4** via `gh pr close`
with the "superseded — landed on main via feature/grok-audit-fixes (independently verified)"
comment. `gh pr list --state open` is now empty of them.

## Part 3 — `feature/audit-followups`: VERIFIED, PR opened

Branch `feature/audit-followups` @ `25b4d16` = new `main` + 3 commits:

| Commit | Item | Verification |
|---|---|---|
| `b98033f` | Media3 1.8.1 → **1.10.1** | `libs.versions.toml` confirmed `media3 = "1.10.1"`. Version choice is sound: 1.11.x pulls kotlin-stdlib 2.2.x metadata, incompatible with the project's Kotlin 2.0.21/KSP toolchain; 1.10.1 is the newest compatible stable. **I cannot re-verify the POMs** (my sandbox has no maven access) — but their full gates (compile/test/lint, both flavors) and both-device playback smoke (live, VOD, MPEG-TS) are green, which is the stronger evidence |
| `6018e17` | remove 18 orphaned strings | Diff `main..branch` on `strings.xml` = exactly 18 deletions, **all 18 in the expected orphan set**. Orphan scan on the branch tree: **1058 strings, 0 orphans** ✓ |
| `25b4d16` | STATUS.md | docs only ✓ |

**PR #5 opened** (by me, since the Gemini's `gh` was unauthenticated):
`feature/audit-followups` → `main` —
https://github.com/R766746/NovaIptv/pull/5 — state OPEN, verified via `gh pr view`.

## Notes

- `main`'s `strings.xml` still has the 18 orphans until PR #5 merges — expected.
- Remaining for you: review + merge **PR #5**; run the store-screenshot capture prompt
  (`docs/ui-review/STORE_SCREENSHOT_CAPTURE_PROMPT.md`) when ready.
- Future (not blocking): security-crypto 1.1.0 → Keystore/Tink migration (P3 from the plan).

## Bottom line

The Grok audit is fully landed: 26 fixes merged to `main` (+1 Android 12 crash fix found
during merge smoke), follow-ups (Media3 1.10.1 + 0-orphan strings) verified and waiting in
PR #5, stale PRs closed. Nothing left on my side except PR #5's review.
