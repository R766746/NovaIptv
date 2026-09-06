# Play Console — TV listing draft

**Application name:** Vesper – IPTV Player
**Package:** `studio.vesper.player`
**Category:** Video Players & Editors  
**Form factor:** Android TV (Leanback required)

## Short description (80)

Vesper is a player only. It does not provide IPTV channels or VOD — add a playlist you already have.

## Full description

Vesper is a 10-foot IPTV *player* for Android TV.

Vesper is a media player. It does not provide, host, or contain any playlists, streams, or media content. Users must supply their own authorised content (M3U/M3U8 URL, local file, or Xtream-compatible portal).

What Vesper does:

• Live TV in a three-pane Home (categories, groups, channels) built for a D-pad  
• XMLTV and Xtream EPG with a full-screen guide  
• Movies & series posters, continue watching, detail pages  
• Catch-up / archive playback when your provider supports it  
• Optional local recordings of a live stream you are licensed to receive and to record (no transcode)  
• 2 or 4 multi-view, search, household parental PIN, backup/restore  
• Tuned for low-RAM sticks: one extra preview decoder, never fullscreen plus multi-view  

What Vesper does **not** do:

• Provide IPTV or VOD content  
• Circumvent DRM or geo-blocks  
• Include adult, pirated, or sample streams  
• Recommend, sell, or host playlists  

You are responsible for the legality of every URL you add.

## Feature graphic / TV banner

Play Console feature graphic: **1024×500**, no alpha, wordmark + “A player. Not a provider.”  
Play Console TV banner: **1280×720**.  
APK Leanback banner (`android:banner`): **320×180** density PNGs.  
Store poster: 1080×1920, same system. No channel or studio logos.

## Data safety (draft)

- No account with the developer  
- Playlist URLs and Xtream usernames stay on the device. The portal password is stored in the Android Keystore-backed vault when the device allows it. M3U stream URLs are stored as you pasted them and may include provider tokens.  
- The parental PIN is a salted hash on device (household lock, not strong cryptography)  
- Optional OpenSubtitles login and API keys you type in Settings stay on the device  
- Network goes to hosts *you* configure **and** to optional metadata services (TMDB, iTunes, Wikipedia, TVMaze, OpenSubtitles, YouTube) for artwork, trailers, and subtitles. Those lookups can be left unused.  
- Optional SAF folder for recordings and backups  
- In-app backup export omits passwords by default  
- Android Auto Backup must not include the Room library or Settings DataStore (see release plan)  

## Support / policy line

Vesper is a player only and does not provide IPTV content.
