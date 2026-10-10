# PROMPT — finish the merge + complete the remaining audit work

> Copy everything between the `## PROMPT — copy from here` and `## PROMPT — copy to here`
> markers into your Gemini. It is self-contained.

## PROMPT — copy from here

You are finishing the Grok-audit work on the IPTV app **Vesper** (`studio.vesper.player`).
Repo: `C:\Users\Raja\Documents\GitHub\NovaIptv`. Devices via adb: Samsung Galaxy S22 (phone)
and Onn 4K Android TV box.

Current state (verified on GitHub):
- `main` is at `8a9a9f4`.
- `feature/grok-audit-fixes` is pushed at `7d279f1` (30 commits: 26 fixes + 4 STATUS entries),
  based on `main`, independently verified by me — 25/26 fixes confirmed, 1 partial (see below).
- My verification report is on branch `arena/35b7944d-novaiptv`:
  `git fetch origin arena/35b7944d-novaiptv` then
  `git show origin/arena/35b7944d-novaiptv:GROK_AUDIT_FIXES_VERIFICATION_2026-10-08.md`

## Part 1 — Merge `feature/grok-audit-fixes` into `main` (approved, verified)

1. `git fetch origin` ; `git checkout main` ; `git pull origin main`
2. Sanity: `git merge-base --is-ancestor origin/main origin/feature/grok-audit-fixes` must succeed
   (the branch is based on current main).
3. Pre-merge gates on the branch — all must be green before merging:
   `./gradlew :app:assemblePhoneDebug :app:assembleTvDebug :app:assemblePhoneRelease :app:assembleTvRelease testPhoneDebugUnitTest testTvDebugUnitTest lintPhoneDebug lintTvDebug --no-parallel`
4. Merge fast-forward only: `git merge --ff-only origin/feature/grok-audit-fixes`
   (if it is not a fast-forward, STOP and report — do not force anything).
5. `git push origin main`
6. Post-merge gates on `main`: the same gradle command as step 3.
7. Smoke test: install the phone and TV debug APKs on both devices, launch, exercise home,
   live TV, player, settings; logcat must show no errors.
8. Update `STATUS.md` with the merge entry; commit directly on `main` (`docs: record ...`).
9. Delete the merged branch: `git push origin --delete feature/grok-audit-fixes`
   (skip if you prefer to keep it).

## Part 2 — Close the 4 stale PRs (#1, #2, #3, #4)

They target pre-squash history and cannot merge. Close each with a comment like:
"Superseded — the audit work this was based on has landed on `main` via
`feature/grok-audit-fixes` (independently verified). Closing."
Use `gh pr close <number> --comment "..."` for #1-#4 (if `gh` is not authenticated in your
shell, close them from the GitHub web UI instead).

## Part 3 — Finish the incomplete work

Create `feature/audit-followups` off the NEW `main`. One commit per item. After each item the
full gate (`compileDebugKotlin` for both flavors, `testPhoneDebugUnitTest testTvDebugUnitTest`,
`lintPhoneDebug lintTvDebug`) must be green.

### 3a — Media3 bump (completes C13; the only partial fix)

The MPEG-TS extractor flags are already in (`PlayerManager.kt` sets
`FLAG_ALLOW_NON_IDR_KEYFRAMES or FLAG_DETECT_ACCESS_UNITS`), but `media3` is still pinned at
`1.8.1` (`gradle/libs.versions.toml`).

1. Find the latest stable Media3 version:
   `https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml`
   (or browse `https://maven.google.com/androidx/media3/media3-exoplayer`). An external report
   mentioned 1.11.1 (Sept 2026) — verify, do not assume.
2. Bump `media3 = "X.Y.Z"` in `gradle/libs.versions.toml`.
3. Full gates. Then install on BOTH devices and test playback specifically:
   live channel, VOD movie, catch-up replay, multi-view tiles, a recording, and MPEG-TS
   streams (the new flags target exactly those — find a stream that previously sat in
   buffering and confirm it now starts).
4. If anything regresses, revert the version bump (keep the TS flags), and report exactly
   what broke.
5. Commit: `fix(player): bump Media3 to X.Y.Z`

### 3b — Remove the strings orphaned by the TV settings redesign

The redesign left 20 defined-but-unused strings on `main`. Re-run the orphan scan first
(the list may have shifted after the merge), then delete the orphaned `<string>` entries
from `app/src/main/res/values/strings.xml`. The build is the safety net — any missed reference
fails compilation. Expected list (verify before deleting):

`tmdb_key_hint`, `omdb_key_hint`, `about_tmdb`, `tmdb_fill_idle_hint`, `epg_source_hint`,
`tv_home_continue_watching_hint`, `tv_home_continue_watching_parental_hint`,
`remote_buttons_section`, `remote_buttons_hint`, `opensubtitles_key_hint`,
`opensubtitles_build_key_yes`, `opensubtitles_build_key_no`, `opensubtitles_account_hint`,
`player_external_pkg_hint`, `player_tunnel_hint`, `mobile_rec_storage_summary`,
`mobile_rec_nothing_stored`, `mobile_rec_free_space`, `rec_concurrent_note`,
`mobile_settings_pin_summary`

Commit: `chore(ui): remove N orphaned strings.xml entries`

Orphan scan script (run from the repo root, python3):

```python
import xml.etree.ElementTree as ET, os
tree = ET.parse('app/src/main/res/values/strings.xml')
names = [e.get('name') for e in tree.getroot().findall('string') if e.get('name')]
files = []
for dp, dn, fn in os.walk('.'):
    if '/build/' in dp or '/.git' in dp:
        continue
    for f in fn:
        if f.endswith('.kt') or f.endswith('.xml'):
            files.append(os.path.join(dp, f))
texts = []
for f in files:
    if f.endswith('strings.xml'):
        continue
    try:
        texts.append(open(f, encoding='utf-8', errors='ignore').read())
    except Exception:
        pass
big = '\n'.join(texts)
orphans = [n for n in names if ('R.string.' + n) not in big and ('@string/' + n) not in big]
print(len(names), 'defined,', len(orphans), 'orphans')
print(orphans)
```

## Rules

- One commit per fix; never force-push `main`; never touch `arena/35b7944d-novaiptv`
  (that branch holds my review docs).
- Merge ONLY `feature/grok-audit-fixes` (Part 1). The follow-up branch (Part 3) is pushed and
  opened as a PR — do NOT merge it to `main` yourself.
- Update `STATUS.md` for the merge and for the follow-up branch.
- Keep every gradle gate green at every commit.

## When done

Report: the merge commit on `main`, the closed PR numbers, the follow-up branch + PR link,
Media3 version chosen (and device playback results), the orphan count before/after, and
anything you could not finish with the reason.

## PROMPT — copy to here
