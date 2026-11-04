# ARCHIVED — Historical Gemini verification prompt (do not run as a current audit)

> This prompt belongs to a retired 2026-10-07 review. Do not execute it or reopen its findings during routine work. The current source and tests supersede this review; use only if the user explicitly requests historical analysis.

Paste everything below into Gemini after pointing it at the repository working copy
(Android Studio / Antigravity / CLI — it needs **read access to the repo root**).

---

## PROMPT — copy from here

You are an independent verification engineer. A UI/UX audit of this app was produced by another AI and
is now under review. Your job is **to falsify as much of it as possible**. Do not be agreeable. Do not
summarise the audit back to me. Run commands, read code, and report what is actually true.

### Context

- Repo: an Android IPTV player (`studio.vesper.player`). Modules: `app`, `core-domain`, `core-import`.
- Current `main`: commit `fc05d87` (2026-09-29). It is a squashed root commit — there is no useful history.
- Size: ~310 Kotlin files, ~52,600 lines.
- **Two UI surfaces.** TV code is under `app/src/main/java/com/nova/iptv/ui/**`.
  Mobile code is under `app/src/main/java/com/nova/iptv/ui/mobile/**`.
  Settings models live in `core-domain/src/main/kotlin/com/nova/iptv/domain/model/`.
  A finding that is true on TV and false on mobile (or vice versa) is **PARTIAL**, and I want to know that.
- The audit documents to review are in the repo root:
  - `UI_UX_DESIGN_REVIEW_2026-10-07.md` (original, written against commit `1867a7d`)
  - `UI_UX_REVIEW_DELTA_2026-10-07.md` (re-check against `fc05d87`)
  Read both first.

### Rules

1. **Do not modify, fix, or refactor any code.** Verification only. Do not open a pull request.
2. **Run the command. Report the real output.** If the output differs from what the audit claims, that is
   a finding — report it.
3. Use these verdicts exactly:
   - `CONFIRMED` — I reproduced it and the audit's description is accurate.
   - `PARTIAL` — true in some places/surfaces but not all, or the numbers differ materially.
   - `REFUTED` — the claim is wrong.
   - `UNVERIFIABLE` — cannot be checked from source (needs a device, a screenshot, or a human judgement).
4. **If you cannot verify something, say `UNVERIFIABLE` and say why.** Never guess. Never invent line
   numbers. If a line number in the audit is stale, report the correct current line.
5. Where a claim is a **design judgement** rather than a code fact, classify it as `JUDGEMENT` in your
   notes and say whether you agree or disagree *as a designer* — do not treat taste as a bug.
6. Actively hunt for **counter-evidence**. If the code contradicts the audit anywhere, lead with that.
7. At the end, list **anything the audit missed** that you consider a genuine UI/UX defect.

### Findings to verify

Run each check from the repository root. "Expect" is what the audit claims.

---

**F-01 — Focused controls render white text on a full-opacity accent fill, failing contrast.**
```
grep -rn "val onTint" --include=*.kt . | wc -l
grep -rn "val onTint" --include=*.kt .
grep -rn "tint = colors.accent" --include=*.kt . | wc -l
grep -rn "inkOn" --include=*.kt . | wc -l
```
- Expect: **9** `onTint` definitions, every one of the form
  `if (colors.isLight) Color(0xFF0B0E16) else Color.White`; roughly **37** `tint = colors.accent` sites;
  **0** occurrences of `inkOn`.
- Then confirm `focusHighlight` in `nav/FocusKit.kt` draws the tint at **full opacity** (not a low-alpha
  wash) and that focused labels/icons switch to `onTint` — check `ui/components/Components.kt`,
  `ui/settings/SettingsScreen.kt`, `ui/player/PlayerSeekUi.kt`.
- Then recompute the contrast ratios yourself (do not trust the audit's table). WCAG 2.x relative luminance:
```
python3 - <<'PY'
def lum(c):
    f=lambda v:(v/255)/12.92 if v/255<=0.03928 else (((v/255)+0.055)/1.055)**2.4
    return 0.2126*f((c>>16)&255)+0.7152*f((c>>8)&255)+0.0722*f(c&255)
def cr(a,b):
    l1,l2=sorted([lum(a),lum(b)],reverse=True); return (l1+0.05)/(l2+0.05)
for v in [0xFF3D8BFD,0xFF6C5CE7,0xFFFF6B6B,0xFF00D2A0,0xFFFFB020,0xFFFF4D8D,0xFF29B6F6,0xFFE0E6F0,0xFFC9A36A]:
    print(f"#{v&0xFFFFFF:06X}  white-text-on-fill = {cr(v,0xFFFFFF):5.2f}:1")
PY
```
- Expected headline numbers: default accent `#C9A36A` ≈ **2.35:1**; `#E0E6F0` ≈ **1.25:1**;
  WCAG AA body-text threshold is 4.5:1.
- **Falsified if:** `onTint` already varies with accent luminance, or the tint is drawn at low alpha, or
  the ratios are materially different.

---

**F-02 — Settings show raw Kotlin enum constants to users on TV.**
```
grep -rn -A8 "fun <T> CycleRow" --include=*.kt .
grep -rn "override fun toString" --include=*.kt . | wc -l
grep -rn "fun themeLabel\|fun aspectLabel\|fun animLabel\|fun startupLabel\|fun rowHeightLabel\|fun listStyleLabel" --include=*.kt .
```
- Expect: `CycleRow`'s default is `display: (T) -> String = { it.toString() }`; **0** enum `toString`
  overrides; and exactly **one** label mapper in the whole tree
  (`ui/mobile/settings/MobileSettingsScreen.kt`, a `themeLabel`).
- Then check the TV call sites in `ui/settings/SettingsScreen.kt` that pass enum lists **without** a
  `display` lambda — expect `ThemeName`, `AspectMode`, `EpgRowHeight`, `AnimSpeed`, `StartupMode`,
  `ListStyle`, `PosterSize`. Confirm the user-visible result would be `MIDNIGHT`, `RATIO_16_9`,
  `COMPACT`, `LAST_CHANNEL`, and `1.0` for `fontScale`.
- Then check whether the correct strings exist but are unused:
```
grep -c "R.string.aspect_16_9\|R.string.row_compact\|R.string.theme_midnight\|R.string.anim_off\|R.string.startup_last\|R.string.list_style_list" --include=*.kt -r .
```
- **Falsified if:** enums have `toString` overrides, or the TV call sites do pass a `display` mapper, or
  the UI renders a humanised value some other way.

---

**F-03 — The Series tab shows "No movies in this collection."**
```
grep -rn "empty_movies\|empty_series" --include=*.kt .
grep -rn "empty_series" app/src/main/res/values/strings.xml
```
- Expect: `empty_movies` used for both Movies **and** Series panes; `empty_series` exists as a string but
  is referenced by **no** Kotlin.
- Also verify the second line of these empty states is `empty_channels_hint`
  ("Add a playlist or pick another group with the D-pad.") — dialogue that is wrong for a Movies/Series
  collection.
- **Falsified if:** the Series pane selects its copy by category.

---

**F-04 — Store screenshots disagree with the code, and the asset set is now internally inconsistent.**
```
ls -la store/*.png
cat store/README.md
grep -rn -A8 "private fun ModeTile" --include=*.kt .
grep -rn "Obsidian\|Twilight" -r . --include=* | head
grep -rn "enum class ThemeName" -A3 --include=*.kt .
```
- Expect: `store/README.md` marks `screenshot_02_empty_home.png`, `screenshot_03_settings.png`,
  `screenshot_04_player.png` as **Ready**; "Obsidian"/"Twilight" appear **nowhere** in the source;
  `ThemeName` is `{MIDNIGHT, DARK, CINEMA, LIGHT}`.
- Then **open the PNGs yourself** and judge:
  - `screenshot_03_settings.png` — does it show theme names Obsidian/Twilight and a
    "Selected: Champagne Gold" caption?
  - `screenshot_02_empty_home.png` — is the empty state centred with a slashed-TV icon, whereas
    `EmptyState` in `ui/components/Components.kt` is left-aligned with no icon?
- **Falsified if:** the screenshots match current code.

---

**F-05 — The accent picker cannot return to the brand default.**
```
grep -rn -A14 "AccentSwatches" core-domain/src/main/kotlin/com/nova/iptv/domain/model/SettingsModels.kt
grep -rn "accentArgb" --include=*.kt . | head
```
- Expect: 8 swatches, and `#C9A36A` (the declared default) is **not among them**; no reset control.
- **Falsified if:** gold is in the list, or a reset exists.

---

**F-06 — A type ramp exists but is barely used, and Font Size is therefore mostly ineffective.**
```
grep -rn "MaterialTheme.typography\." app/src/main/java/com/nova/iptv/ui/ | wc -l
grep -rho "fontSize *=" app/src/main/java/com/nova/iptv/ui/ | wc -l
grep -rhoE '[0-9]+(\.[0-9]+)?\.sp' app/src/main/java/com/nova/iptv/ui/ | sed 's/\.sp//' | sort -g -u | tr '\n' ' '
grep -rn -A6 "fun novaTypography" --include=*.kt .
```
- Expect (audit's numbers): **116** typography call sites, **449** hard-coded `fontSize =`, about
  **33** distinct sp values including 8 and 9.
- Measure the **share of text that ignores the ramp**, not just raw counts, and say whether the audit's
  characterisation is fair. Check whether `settings.fontScale` actually reaches the pinned sizes.
- **Falsified if:** most text flows through the ramp, or `fontScale` is applied to the hard-coded sizes.

---

**F-07 — Token leakage: too many ad-hoc colours and radii.**
```
grep -rhoE 'Color\(0x[0-9A-Fa-f]{8}\)' app/src/main/java/com/nova/iptv/ui/ | sort -u | wc -l
grep -rhoE 'RoundedCornerShape\([0-9]+\.dp\)' app/src/main/java/com/nova/iptv/ui/ | sort -u | wc -l
grep -rn "0xFFFF4D4D\|0xFFFF3B30\|0xFFD63232\|NovaDanger\|NovaLive" --include=*.kt .
```
- Expect: ~**39** distinct literal colours, ~**16** distinct corner radii, and **five** different reds
  serving the live/recording/danger family.
- **Falsified if:** these are actually centralised in a token file I overlooked — check
  `ui/theme/` and `docs/design-system.md` carefully before answering.

---

**F-08 — The app draws its own clock that may collide with the Android TV system clock.**
```
grep -rn "clockWithDate" --include=*.kt .
```
- Expect: a clock rendered inside `NovaTopBar`.
- This is **`UNVERIFIABLE` from source** — whether it collides depends on the device. Say so, and state
  what you would need (a 1920×1080 capture on a real Android TV) to settle it.

---

**F-09 — Setting rows ignore D-pad Left/Right.**
```
grep -rn -A40 "fun <T> CycleRow" app/src/main/java/com/nova/iptv/ui/settings/SettingsComponents.kt
grep -rn "KEYCODE_DPAD_LEFT\|KEYCODE_DPAD_RIGHT" app/src/main/java/com/nova/iptv/ui/settings/
```
- Expect: `CycleRow` binds only `dpadClickable { advance to next option }`; **no** Left/Right key
  handling in settings.
- Then confirm the consequence: changing a value from the first option to the last requires N-1 OK
  presses with no way back except wrapping around.
- **Falsified if:** settings rows handle Left/Right somewhere else in the focus chain.

---

**F-10 — The live OSD is a VOD-style transport row.**
```
grep -rn "isLive\|seekable" app/src/main/java/com/nova/iptv/ui/player/PlayerScreen.kt | head -40
```
- Verify: on a **live** target, are Rewind/Forward disabled? Are Previous/Next re-purposed to
  channel −/+ while carrying episode −/+ icons on VOD? Does the live progress bar use the same
  geometry as the VOD seek bar?
- Also check whether the OSD shows the **channel number** — the audit claims it does not.
- **Falsified if:** a live-specific control set already exists, or the channel number is displayed.

---

**F-11 — Two competing "zap" surfaces.**
```
grep -rn "zapDigits\|quickZapVisible" app/src/main/java/com/nova/iptv/ui/player/PlayerScreen.kt
```
- Expect: a centred digit card **and** a bottom-left quick-zap card, both driven by the same input.
- **Falsified if:** one of them is unreachable or they are mutually exclusive by state.

---

**F-12 — Empty states have an action API but no caller uses it.**
```
grep -rn -A8 "fun EmptyState" app/src/main/java/com/nova/iptv/ui/components/Components.kt
grep -rn "actionLabel" --include=*.kt .
```
- Expect: `EmptyState` declares `actionLabel`/`onAction`, and `actionLabel` appears **only** in the
  declaration — zero call sites pass it.
- **Falsified if:** any caller passes an action.

---

**F-13 — The Home chrome collapse is an unanimated layout jump.**
```
grep -c "animateDpAsState\|AnimatedVisibility" app/src/main/java/com/nova/iptv/ui/home/HomeScreen.kt
grep -rn "catCollapsed" app/src/main/java/com/nova/iptv/ui/home/HomeScreen.kt
```
- Expect: **0** matches for animation APIs; the category rail width switches discretely
  (`if (catCollapsed) 72.dp else 156.dp`) and `showNav` removes the group pane outright.
- **Falsified if:** the collapse is animated some other way (e.g. `animateContentSize`, a transition
  modifier, or an animation in a child composable) — check thoroughly, this is the claim most likely to
  have an innocent explanation.

---

**N-1 — Orphaned string resources.**
Count strings defined in `app/src/main/res/values/strings.xml` that are referenced nowhere in Kotlin or
XML, and list the ones that are clearly **user-facing UI labels** for the enums above.
- Expect ~**117** orphans of ~**1,113** strings, of which ~**23** are those enum labels.
- Report the real numbers and the real list.

---

**N-2 — The new store captures contain visible image-editing artifacts.** *(JUDGEMENT)*
Open `store/screenshot_03_live_tv.png` at full size and look at the first group row, the middle-pane
channel names, and the area around the logo tiles. The audit claims smudged redaction with visible halos.
State whether you see this and how bad it is for a store listing.

---

**N-3 — Three stale captures are still published as "Ready".** *(partly JUDGEMENT)*
Cross-check `store/README.md`'s status table against the actual files and against the code. State which
assets would misrepresent the app if uploaded today.

---

### Deliverable

Reply in this exact structure:

**1. Verdict table** — one row per finding:
`ID | Verdict | Actual evidence (command output or line ref) | Agree with severity? (P0/P1/P2/none)`

**2. Corrections** — every place I was wrong, overstated, or stale. Be blunt. Include wrong line numbers
and wrong counts. If a number is close but not right, give the right one.

**3. Could not verify** — claims needing a device, a screenshot, or human judgement, and what would
settle each.

**4. Missed defects** — genuine UI/UX problems the audit did not mention, each with a `file:line`.

**5. One-paragraph bottom line** — is this audit trustworthy enough to act on?

Do not fix anything. Do not write code. Report only.

## PROMPT — copy to here

---

## Notes for you (not part of the prompt)

- **Why verification is worth doing:** several claims are counting exercises (`grep | wc -l`) where an
  off-by-one or a missed directory changes the verdict. F-06 and F-07 are the most fragile — my counts
  came from `ui/` only, and a token file I did not look at could legitimately refute F-07.
- **F-08 should come back `UNVERIFIABLE`.** If Gemini claims to confirm or refute it from source, it is
  guessing — that is a useful signal about how much to trust the rest of its report.
- **F-13 is the one to watch.** If the collapse *is* animated somewhere I did not grep, that is my error
  and you should know before you spend time on it.
- **Ask it for the frames.** If you have the two `.MOV` recordings locally, run
  `./scripts/extract_video_frames.sh IMG_6227.MOV` first and let Gemini look at the stills too — that
  covers F-08, F-10 and F-11 far better than source reading can.
