# Vesper

A TV-first IPTV **player** for Android TV, with a landscape phone/tablet experience. It does not provide channels, movies, or series; users supply their own authorised sources.

```
applicationId  studio.vesper.player
minSdk         26
targetSdk      36
compileSdk     36
```

Single-activity Compose app using AndroidX TV, Media3 ExoPlayer, Hilt, Room, and DataStore. The current release is **1.1.2 / versionCode 12**. It is free; Premium is coming soon and is not available in this release.

## Features

- Three-pane TV home for categories, groups, channels, and posters
- Refresh-safe channel and group editing, favourites, hide/lock, pinning, and D-pad ordering
- Full-screen EPG with provider, URL, or local XML/XML.GZ sources; catch-up, timeshift, and local PVR
- TV remote shortcuts, explicit Picture-in-Picture, and 2/4-way multi-view with a hard decoder budget
- M3U URL/local-file and Xtream Codes import
- Movies, series, details, continue watching, and optional Android TV integration
- Parental PIN, backup/restore, and four appearance themes
- First launch is Add Playlist only; no sample streams or built-in catalogue

## Build and verify

Open this folder in Android Studio with SDK 36 installed. Use the Gradle wrapper and the flavor-explicit commands in [AGENTS.md](AGENTS.md); see [STATUS.md](STATUS.md) for the latest verified release and CI state.

```bash
./gradlew :app:assembleTvDebug :app:assemblePhoneDebug
./gradlew :app:testTvDebugUnitTest :app:testPhoneDebugUnitTest
./gradlew :app:lintTvDebug
```

## Project references

Historical reports and review artifacts are preserved under [`docs/archive/`](docs/archive/README.md) and are excluded from routine audits and TODO discovery. Use current source, tests, `AGENTS.md`, and `STATUS.md` instead.

- [Current release notes — 1.1.2](docs/RELEASE_NOTES_1.1.2.md)
- [Play listing copy](store/PLAY_LISTING.md)
- [Play Console checklist](store/CONSOLE.md)
- [Data Safety draft](store/DATA_SAFETY.md) — subscription fields apply only after subscription support is enabled
- [Store asset inventory](store/README.md)
- [Privacy policy](https://r766746.github.io/vesper-website/privacy.html) · [Terms](https://r766746.github.io/vesper-website/terms.html)

## Legal

Vesper is a player only and does not provide IPTV content. You are responsible for every source you add and the rights to view or record it.
