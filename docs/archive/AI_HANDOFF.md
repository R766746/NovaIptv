# AI Handoff — Phase 1 Architecture Contracts

## Current phase
Phase 2 first safe shared-core extraction complete; awaiting architect review. No app-tv/app-mobile modules were created.

## Protected baseline
- Branch: `consolidated-project-audit`
- HEAD: `3a24e277f2fd1129973caf0cc37ba38a7ed8f0db`
- Working tree was clean and synchronized with `origin/consolidated-project-audit` at phase start.
- Alternate refs remain untouched: `b48cbc5`, `arena/01a043cb-novaiptv`, `feature/home-recommendations`, `arena/01a043a2-novaiptv`, and `refs/stash`.

## Completed in this phase
- Defined contracts for playback, playlist/catalog, EPG, settings, credentials, billing, recording, provider access, and search.
- Classified current responsibilities and TV/mobile/mixed boundaries.
- Designed the future Hilt/application boundary and Room strategy.
- Created `:core-import` as the first shared module.
- Moved the streaming M3U parser into `core-import` with parser DTOs and a small app-side domain mapper.
- Removed the duplicate app parser; `PlaylistImporter` now consumes the shared parser.
- Moved `M3uParserTest` and its three focused fixtures into `:core-import`.
- Verified `:core-import:test`, full app JVM tests, app compile, and debug assembly successfully.

## Key decisions
- Preserve the current TV UI and behavior as the reference implementation.
- Do not extract `PlayerManager`, `PlayerViewModel`, Room, or large repositories first.
- First meaningful implementation candidate is pure, tested code such as M3U parsing/policies; module extraction waits for architect approval.
- Contracts must not depend on Compose, TV key events, routes, `PlayerView`, or raw ExoPlayer objects.
- TV and mobile should share domain/data/playback behavior but own navigation and presentation.
- EPG schema 18, recording changes, mobile UI, application IDs, Play Store work, Chromecast, and `.bak` cleanup remain deferred.

## Current errors/build status
Successful verification after extraction:
- `./gradlew :core-import:test` — successful; parser tests executed in the shared module.
- `./gradlew :app:compileDebugKotlin` — successful.
- `./gradlew testDebugUnitTest` — successful.
- `./gradlew :app:assembleDebug` — successful.
Known non-blocking warnings remain: existing Android/API deprecations, Media3 opt-in diagnostics, and Moshi KAPT deprecation.

## Files changed in this phase
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `app/build.gradle.kts`
- `core-import/build.gradle.kts`
- `core-import/src/main/kotlin/com/nova/iptv/core/imports/M3uParser.kt`
- `app/src/main/java/com/nova/iptv/data/playlist/M3uImportMapper.kt`
- `app/src/main/java/com/nova/iptv/data/playlist/PlaylistImporter.kt`
- `app/src/main/java/com/nova/iptv/data/playlist/M3uParser.kt` (removed)
- `app/src/test/java/com/nova/iptv/playlist/M3uParserTest.kt`
- `AI_ARCHITECTURE.md`
- `AI_HANDOFF.md`
- `docs/AI_DECISIONS.md`
- `docs/ai/ARCHITECT_REVIEW.md`

## Caveat
The parser module currently exposes import DTOs rather than app `Channel`/`VodItem` models. This intentionally keeps the module independent of the large Compose-annotated domain model, but the DTO-to-domain mapper remains in `:app` until a later domain extraction.

## Exact next step
Wait for architect review. Do not extract another area until this module boundary, DTO shape, and parser test ownership are approved.
