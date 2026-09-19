# AI Handoff — Phase 1 Architecture Contracts

## Current phase
Architecture specification only. Production code and Gradle structure are intentionally unchanged.

## Protected baseline
- Branch: `consolidated-project-audit`
- HEAD: `3a24e277f2fd1129973caf0cc37ba38a7ed8f0db`
- Working tree was clean and synchronized with `origin/consolidated-project-audit` at phase start.
- Alternate refs remain untouched: `b48cbc5`, `arena/01a043cb-novaiptv`, `feature/home-recommendations`, `arena/01a043a2-novaiptv`, and `refs/stash`.

## Completed in this phase
- Defined contracts for playback, playlist/catalog, EPG, settings, credentials, billing, recording, provider access, and search.
- Classified current responsibilities and TV/mobile/mixed boundaries.
- Designed the future Hilt/application boundary and Room strategy.
- Proposed the minimum eventual module sequence without creating modules.

## Key decisions
- Preserve the current TV UI and behavior as the reference implementation.
- Do not extract `PlayerManager`, `PlayerViewModel`, Room, or large repositories first.
- First meaningful implementation candidate is pure, tested code such as M3U parsing/policies; module extraction waits for architect approval.
- Contracts must not depend on Compose, TV key events, routes, `PlayerView`, or raw ExoPlayer objects.
- TV and mobile should share domain/data/playback behavior but own navigation and presentation.
- EPG schema 18, recording changes, mobile UI, application IDs, Play Store work, Chromecast, and `.bak` cleanup remain deferred.

## Current errors/build status
No implementation commands were required for this documentation-only phase. Phase 0B freshly executed `:app:compileDebugKotlin` and `testDebugUnitTest` successfully.

## Files changed in this phase
- `AI_ARCHITECTURE.md`
- `AI_HANDOFF.md`
- `docs/AI_DECISIONS.md`
- `docs/ai/ARCHITECT_REVIEW.md`

## Exact next step
Wait for architect review. Do not create modules or modify production code until the contract and extraction sequence are approved.
