# Vesper

A 10-foot IPTV **player** built for Android TV. It also exposes a landscape
phone/tablet launcher for compatibility testing, but remains TV-first rather
than a touch-first mobile redesign. It does not provide channels, movies, or
series.

```
applicationId  studio.vesper.player
minSdk         26
targetSdk      36
compileSdk     36
```

Single-activity Compose + `androidx.tv` + Media3 ExoPlayer + Hilt + Room + DataStore.

## What you get

- TiviMate-style three-pane Home (categories · groups · channels / posters)
- Refresh-safe channel and group editors for local names, custom groups, bulk favourite/hide/lock, pinning, and D-pad ordering
- Full-screen EPG grid with provider, URL, or local XML/XML.GZ sources; catch-up, timeshift, local PVR
- TV remote shortcuts for dedicated media keys and configurable red/green/yellow/blue buttons
- Explicit Picture-in-Picture from fullscreen Options on supported devices; never automatic
- M3U URL / local file / Xtream Codes import (streaming parse)
- Movies, series, detail, continue watching, and opt-in Android TV Continue Watching integration
- 2 / 4 multi-view with a hard decoder budget, optimized alternate feeds, and an optional provider connection limit
- Parental PIN, backup/restore, four themes, dusk `#08070C` + champagne gold `#C9A36A`
- First launch is Add Playlist only — the app does not ship sample streams

## Open in Android Studio

1. Android Studio Ladybug+ / AGP 8.7, JDK 17, SDK 36.
2. Open this folder. Let it generate `gradle/wrapper/gradle-wrapper.jar` if it is missing (`File → Sync` or `gradle wrapper --gradle-version 8.11.1`).
3. Create an **Android TV** emulator (API 28–36, 1080p, leanback).
4. Run `app`.

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## First run

Splash → Add Playlist. Paste an M3U / Xtream portal you already own. There is no built-in catalogue.

## Architecture

```
ui/          home guide player vod settings search recordings multiview playlist splash
domain/      model usecase
data/        playlist epg local remote player recordings backup
di/  nav/  core/util  core/perf
```

`PlayerBudget` enforces 1 fullscreen + 1 preview **or** N multi-view decoders, never both. See [PERFORMANCE.md](PERFORMANCE.md).

## Tests & release

- Unit: M3U parser, XMLTV, EPG matcher, catch-up URLs — `app/src/test`
- Compose: Home panes, settings rail — `app/src/androidTest`
- AI/project memory: [AGENT_HANDOFF.md](AGENT_HANDOFF.md) — current repositories, release state, signing, website, and repeatable publishing procedure
- Manual script: [MANUAL_QA.md](MANUAL_QA.md)
- Play listing draft: [PLAY_LISTING.md](PLAY_LISTING.md)
- Leftover work: [TODOS.md](TODOS.md)

## Legal

Vesper is a player only and does not provide IPTV content. You are responsible for every stream URL you add.
