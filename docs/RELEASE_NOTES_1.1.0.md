> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.1.0`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.1.0

**Package:** `studio.vesper.player`  
**versionCode:** 10  
**Date:** 2026-11-20

## Highlights

- **New TV Home tab:** Ask Vesper search bar, Continue Watching, Tonight, From Your Watchlist, New Episodes and New from Provider, sized so every row fits on a TV screen. Live channel cards now match the poster size.
- **Live / Movies / Shows filter:** one bar at the top of Home filters every row at once. On TV, moving onto a filter applies it immediately and moving down keeps it. Back, or OK on the active filter, shows everything again. On a phone, tap a filter, and tap it again to clear it.
- **New Episodes:** for series you have finished, Home shows the next episode, marked "New · S02E05" when it arrived after you last watched or "Next · S02E05" otherwise. Opening Home makes no network requests. Recently watched series are checked for new episodes only during a playlist refresh, never while something is playing.
- **New from Provider:** the newest movies and series added by your provider, skipping titles you have watched.
- **On-device smart features:** search understands phrases like "comedy movies from the 90s" or "on now", TV search results appear in rows (Channels, On now/next, Movies, Series), and more channels are matched to guide data. Everything runs on the device; nothing is sent anywhere.
- **Playback:** when the TV's video decoder will not start, Vesper tries one backup copy at once and then explains the problem instead of retrying over the network. Automatic backup switches are limited to one per channel, recently failed copies are tried last, and backup copies no longer appear in watch history.
- **Security:** saved passwords and provider logins move to a vault protected by the Android Keystore; existing logins are moved over automatically on first launch. Phone-to-TV setup pairing is encrypted and single-use.
- **Parental controls:** PIN protection covers all on-demand playback, and locked categories stay hidden in the new Home rows.
- **Reliability and polish:** M3U files with a byte-order mark import correctly; faster browsing of large catalogues on TV; backup files record their settings version; resetting settings keeps playlists and recording folders; the TV "Edit playlist source" dialog scrolls so Save is always reachable; phone layout fixes for the add-playlist header and the Local Media permission card.
- **Free release:** Premium is coming soon; purchases remain disabled.

## Install

1. Update in place: signed with the same key as v1.0.9, so your playlists and settings are kept.
2. Verify the APK's SHA-256 against the release page.
3. On first launch, Vesper moves saved logins to the new secure vault automatically.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
