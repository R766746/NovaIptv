# Play Console — TV listing draft

**Application name:** NOVA  
**Package:** `com.nova.iptv`  
**Category:** Video Players & Editors  
**Form factor:** Android TV (Leanback required)

## Short description (80)

NOVA is a player only. It does not provide IPTV channels or VOD — add a playlist you already have.

## Full description

NOVA is a 10-foot IPTV *player* for Android TV.

Nova IPTV is a media player. It does not provide, host, or contain any playlists, streams, or media content. Users must supply their own authorised content (M3U/M3U8 URL, local file, or Xtream-compatible portal).

What NOVA does:

• Live TV in a three-pane Home (categories, groups, channels) built for a D-pad  
• XMLTV and Xtream EPG with a full-screen guide  
• Movies & series posters, continue watching, detail pages  
• Catch-up / timeshift when your provider supports it  
• Optional local recordings (time-shift of a stream you already receive — no transcode)  
• 2 / 4 / 9 multi-view, search, parental PIN, backup/restore  
• Tuned for low-RAM sticks (Fire TV class): one extra preview decoder, never nine plus preview  

What NOVA does **not** do:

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
- Playlist URLs, Xtream passwords, and the parental PIN stay on the device (EncryptedSharedPreferences / DataStore)  
- Network goes to hosts *you* configure **and** to optional metadata services the app calls for artwork, trailers, and subtitles (TMDB, iTunes, Wikipedia, TVMaze, OpenSubtitles, YouTube)  
- Optional SAF folder for recordings and backups  
- Backup export omits passwords unless you choose otherwise  

## Support / policy line

NOVA is a player only and does not provide IPTV content.
