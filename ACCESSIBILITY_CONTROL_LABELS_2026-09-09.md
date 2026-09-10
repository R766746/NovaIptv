# Accessibility control labels — 2026-09-09

**Branch:** `accessibility-control-labels`

**Baseline:** field-tested `main` at `bdd1476`

## Scope

- Search, clear-search, and toolbar icon controls expose one button description on the clickable container instead of relying on or duplicating child-icon semantics.
- The 2-up/4-up Multi-view selector exposes a radio-button role and selected state.
- Home and guide preview video surfaces expose the existing `Live preview` description.
- Accent-color swatches expose a radio-button role, selected state, and color value.
- Remaining hardcoded `Clear search` and `Search` icon descriptions use string resources.

The earlier audit's count was stale: contextual descriptions were already present for channel logos, posters, player controls, category icons, the app mark, and the Multi-view layout labels. Those more useful item-specific descriptions were retained rather than replaced with generic labels.

## Verification

- `:app:testDebugUnitTest`: passed, 242 tests.
- `:app:lintDebug`: passed.
- `:app:assembleSmoke`: passed through R8 and resource shrinking.
- Minified Smoke APK SHA-256: `AA7212E3126CFCF0554798566FB4C6E1FE67A038B6AF8157033001C502598E5E`.
- Installed on the connected Mi TV without clearing data.
- Android UI hierarchy inspection exposed `Search`, `Sort: Provider`, `Vesper home`, navigation categories, and contextual poster titles as accessibility descriptions.

## Visual/D-pad check

The change is semantics-only and should not alter layout. Verify Search open/clear, the poster sort menu, Multi-view 2/4 selection, and Settings accent selection still respond normally to the remote.
