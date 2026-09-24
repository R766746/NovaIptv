# Multi-view channel picker: search focus, typing, and the panel over the list

Reported: *"when I open multiview and click OK to add a channel, it routes to the category list. When I move
focus to search it is not moving and I cannot type and search. Also I noticed a black block at the bottom
covering some channels."*

All three symptoms are one bug, and the picker was the only TV search field in the app doing it.

## Cause: a second key handler in front of `TvTextField`

On TV, `TvTextField` is deliberately read-only until it is asked to edit. Its own key handler owns that
lifecycle: OK starts editing (and shows the keyboard), OK or Back stops editing (and hides it), and the
D-pad leaves the field. The picker added *its own* handler on top, to "activate" search:

```kotlin
TvTextField(
    modifier = Modifier.weight(1f)
        .onPreviewKeyEvent { event ->                 // caller modifier = outer, runs first
            if (activate && event.type == KeyEventType.KeyUp) {
                pickerSearchEditing = true            // consumed here…
                true
            } else false
        },
    ...
)
```

Key events reach the outer (caller) modifier first, so the OK press was consumed there and
`TvTextField`'s handler — the one that actually flips its internal `isEditing` — never ran. The result:

| Symptom | Mechanism |
|---|---|
| A black panel over the lower channels | the picker's `LaunchedEffect(pickerSearchEditing) { keyboard?.show() }` asked the TV to show its on-screen keyboard over the dialog |
| Nothing could be typed | the field was still `readOnly` (`isEditing == false`), and `onValueChange` drops every keystroke while `isEditing` is false — so the keyboard was open with no field behind it |
| Focus "not moving" to search | nothing in the picker drew a focused state for the search row, and with the keyboard window up the D-pad no longer drove the dialog |

`GuideScreen`'s TV search dialog is the working reference in this codebase: a `FocusRequester` on the field,
a `LaunchedEffect` that requests focus, and **no** key handler of its own. The picker now matches it.

## What changed (`MultiViewScreen.kt`, `strings.xml`)

1. **The duplicate handler is gone**, along with `pickerSearchEditing` — `TvTextField` owns its edit
   lifecycle, so OK now starts editing for real and the field accepts input.
2. **Focus is requested on the search field when the picker opens** (two frames, because a dialog window
   needs to exist first). Search is the primary target in a picker that can hold thousands of channels;
   the category list is one Down press away. No D-pad guesswork required to reach the field.
3. **The search row shows its focus**: accent border (2 dp) and a brighter hint when focused, so "where is
   the focus" is never ambiguous on a 10-foot display.
4. **The two corrupted labels are fixed.** The "currently selected category" marker was mojibake
   (`"Ã¢Å"â€œ  All channels"` — a check mark that went through a PowerShell-era encoding round trip) and is
   now `R.string.multiview_group_selected` = `✓  %1$s`, proper UTF-8 for everyone.
5. The picker hint now describes the actual flow: *Search or browse · OK on Search to type · Back to
   cancel*.

The clear (×) button only clears the text now; it no longer tries to drive the field's editing state from
outside.

## Verifying on the TV

1. Multi-view → OK on an empty tile → the picker opens with the search field focused (accent border).
2. Press OK → the TV keyboard appears, **and typing changes the query** (the list filters as you type).
3. Press Down → editing stops, the keyboard hides, focus moves into the filtered channel list.
4. Press OK on a channel → it is placed in the tile.
5. Category list: the selected entry carries a `✓` prefix — no garbled characters.

## The same class of damage elsewhere — now fixed

The rest of the multi-view screen (tiles, layouts, tile actions, leases, the decoder fallback) is unchanged.

The mojibake found here was not unique: a repo-wide sweep (reverse the corruption — decode each line as
CP1252 and re-read it as UTF-8) found the same damage in five more files, including two nobody had
reported — the sort menu's "selected" marker in `HomeVodToolbar.kt` and four check marks in
`ManualRecordingDialog.kt`. All repaired, and `tools/static_checks.py` rule 7 now fails the checks on any
new occurrence. Details and the sweep command: `docs/ENCODING_2026-09-24.md`.
