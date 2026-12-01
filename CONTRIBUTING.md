# Contributing to Vesper

Thanks for your interest. Vesper is a free hobby project, so reviews may take a while.

- **Bugs and ideas:** open a GitHub issue. Say which device (TV model or phone), Android version and Vesper version you use. **Never paste playlist URLs, usernames, passwords or stream links**; they contain your provider credentials.
- **Pull requests:** keep them small and focused, and explain what they fix. Run before you open one:

  ```bash
  ./gradlew :app:testTvDebugUnitTest :app:testPhoneDebugUnitTest :app:lintTvDebug
  ```

- Vesper is a player only. Pull requests that add channel lists, playlists, or ways around DRM or geo-blocking will be closed.
- Read [AGENTS.md](AGENTS.md) for the architecture rules (player lifecycle, `:core-domain` purity, Room migrations).
- By contributing you agree that your contribution is licensed under GPL-3.0 with the additional permission in [NOTICE](NOTICE).
