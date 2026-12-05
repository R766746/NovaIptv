# Vesper 1.1.6

**Package:** `studio.vesper.player`  
**versionCode:** 161 (TV) / 162 (phone)  
**Date:** 2026-12-04

Polish from the TV and phone screenshot review (second part).

## What's new

### TV
- Home: "Tonight · Picked for You" no longer repeats the titles already in "From Your Watchlist", shows each film once instead of once per language, and fills the row instead of stopping at a few cards.
- Home: a Live / Movies / Shows filter with nothing on Home now offers "Browse all live channels" (or movies / series) instead of a dead end.
- Cards without artwork show the title once (it was printed twice), and the focus ring no longer runs through the title.
- Detail page: the rating appears once, a series overview is no longer repeated in the episode panel, and the details under the title are easier to read over bright artwork.
- Player: films no longer show a greyed-out Next button.
- Titles printed on posters sit on a darker shade, so they stay readable over the poster's own artwork.
- Player: the on-screen controls hide while the Options sheet is open, and the subtitle/audio sync buttons are no longer cut off ("-100…").
- TV Guide: "No programme information" starts after the red now line instead of under it.
- Multi-view: the "Four-channel view" label fits on one line.
- Settings: smart-feature descriptions show in full; the Support Vesper help is listed under "Support" (was "Licensing"); the chosen accent colour shows a tick; "Browse" is hidden when the TV has no folder picker; combined libraries appear once you have two playlists.
- Add playlist: each page shows its own heading, the empty form no longer claims a detected format, and Mobile setup starts on Cancel.

### Phone
- Home: Tonight no longer repeats titles in My List.
- Buttons and selected chips on the gold accent use dark text for contrast (for example "Resume").
- Live TV: channels without a guide show the full channel name with "No programme information" under it (the same wording as the TV Guide).
- The live preview's close, sound and full-screen buttons have a dark background so they stay visible over the picture.
- Settings descriptions show in full; recording padding shows as "3 min".
- Support Vesper uses a normal phone app bar and buttons.
- Search has a back button, and results without artwork show a placeholder instead of an empty box.

## Play Store "What's new" text (under 500 characters)

Cleaner Home: Tonight no longer repeats your watchlist or the same film in other languages. Easier-to-read titles and buttons, a tidier TV player Options sheet with sync buttons that fit, and the TV Guide's now line no longer covers text. On phones: full channel names in Live TV, clearer preview buttons and a phone-style Support screen.

## Builds

- **Google Play:** `./gradlew :app:bundleTvRelease :app:bundlePhoneRelease` (default `-Pvesper.store=play`). Upload both bundles (161 TV, 162 phone) in one release to the closed-testing track, with each bundle's R8 mapping file.
- **Website / GitHub:** `./gradlew :app:assembleTvRelease :app:assemblePhoneRelease -Pvesper.store=web`.

Requires local `keystore.properties`; optional API keys stay in `local.properties`.

## Privacy

https://r766746.github.io/vesper-website/privacy.html
