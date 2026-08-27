# Vesper

A 10-foot IPTV **player** for Android TV. It does not provide channels, movies, or series.

```
applicationId  com.nova.iptv
minSdk         26
targetSdk      35
compileSdk     35
```

Single-activity Compose + `androidx.tv` + Media3 ExoPlayer + Hilt + Room + DataStore.

## What you get

- TiviMate-style three-pane Home (categories · groups · channels / posters)
- Full-screen EPG grid, catch-up, timeshift, local PVR
- M3U URL / local file / Xtream Codes import (streaming parse)
- Movies, series, detail, continue watching
- 2 / 4 / 9 multi-view with a hard decoder budget
- Parental PIN, backup/restore, four themes, dusk `#08070C` + champagne gold `#C9A36A`
- First launch is Add Playlist only — the app does not ship sample streams

## Open in Android Studio

1. Android Studio Ladybug+ / AGP 8.7, JDK 17, SDK 35.
2. Open this folder. Let it generate `gradle/wrapper/gradle-wrapper.jar` if it is missing (`File → Sync` or `gradle wrapper --gradle-version 8.11.1`).
3. Create an **Android TV** emulator (API 28–35, 1080p, leanback).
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
- Manual script: [MANUAL_QA.md](MANUAL_QA.md)
- Play listing draft: [PLAY_LISTING.md](PLAY_LISTING.md)
- Leftover work: [TODOS.md](TODOS.md)

## Website & Downloads

**Live site:** https://r766746.github.io/NovaIptv/ — hosted via GitHub Pages from `docs/` folder (inspired by https://tivimate.com/)

- Download APK: https://github.com/R766746/NovaIptv/releases/latest
- Direct APK URL for TV Downloader: `https://github.com/R766746/NovaIptv/releases/latest/download/app-release.apk`
- Privacy: https://r766746.github.io/NovaIptv/privacy.html
- Terms: https://r766746.github.io/NovaIptv/terms.html
- Changelog: https://r766746.github.io/NovaIptv/changelog.html

**How releases work (CI auto-build):**
1. Push a tag: `git tag v1.0.0 && git push origin v1.0.0`
2. GitHub Actions builds `:app:assembleRelease` & `:app:assembleDebug`, attaches APKs to Release
3. Site auto-fetches latest release via GitHub API to show download button

**Signing:**
- For consistent updates, set repo secrets: `KEYSTORE_BASE64` (base64 of .keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
- Without secrets, CI generates a temporary keystore and uploads as artifact — save it as secret for next builds
- Local: copy `keystore.properties.example` → `keystore.properties` and fill

**Enable Pages (one-time):**
- GitHub → Settings → Pages → Source: GitHub Actions
- Push to `main` with `docs/` changes triggers deploy

## Legal

Vesper is a player only and does not provide IPTV content. You are responsible for every stream URL you add.
Contact: vesper_player@proton.me
