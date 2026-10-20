# NOVA manual QA

Run on an Android TV emulator (API 26–35) **and** a Fire TV 4K stick if available. D-pad only unless noted.

NOVA is a player only. Use the bundled showcase or a playlist you are licensed to use.

## 1. Playlist import

| Step | Expected |
| --- | --- |
| Add playlist → M3U URL of a small list | Progress: connecting → parsing → saving. Channels appear under Live TV. |
| Add playlist → Xtream portal / user / pass | Live + VOD categories populate. Password is **not** in logcat. |
| Wrong password | Error maps to “Invalid credentials (401)” / expired copy. |
| Unknown host | “Could not resolve host…” |
| Empty file | “The playlist contained no channels.” |
| Add playlist → Local file (SAF) | Same parse path as URL. |
| Refresh an existing list after starring 3 channels | Favorites and user order survive. Stream URLs update. |
| Delete demo | Blocked. Snack / no-op. |

Automated: `M3uParserTest` (mixed quotes, no attributes, VOD).

## 2. 10k-channel playlist

Import a large M3U (or concatenate the fixture). 

- First frame of Home &lt; 2 s on a warm start (cached Room).
- Scroll All Channels with D-pad: **no ANR**, list stays ≥ 30 fps (systrace / `adb shell dumpsys gfxinfo studio.vesper.player`).
- Memory in Diagnostics does not climb unbounded after 2 minutes of scrolling.

## 3. EPG

| Step | Expected |
| --- | --- |
| Open guide with a large playlist | Every visible channel is available, including channels after row 160; scrolling remains responsive. |
| Switch All / Favorites / provider groups | Rows update immediately; hidden and parentally locked content stays out. |
| Move by earlier/later, previous/next day, then Now | Programme geometry stays aligned to the header and Now returns to the current window. |
| Press Channel Up/Down | Selection moves one channel; the visible time window does not change. |
| Focus several programme cells quickly | Preview follows the focused channel after a short debounce and does not block grid navigation. |
| Disable Autoplay Preview | Preview does not start playback; re-enable it and verify playback resumes on focus. |
| Channel without programme data | A No information cell is focusable; OK plays live and long OK/Menu opens Assign EPG. |
| Search for a programme | Results cover past/future guide data and selecting one opens its channel, time, and details. |
| Settings → EPG → add XMLTV URL (xml or xml.gz) | Source is tied to the active playlist, downloaded immediately, listed on screen, and guide coverage updates. |
| Settings → EPG → choose local XML/XML.GZ file | A persistent document permission is retained, the file imports through the bounded streaming parser, and it remains refreshable after restart. |
| TV without a real document provider | Choose XML file explains that a file-manager/document-provider app is required and recommends the URL path; no crash or dead system screen. |
| Disable / enable a custom source | Disabled source is skipped; enabling it queues a refresh. Once any custom source exists it replaces the playlist provider default. |
| Delete a custom source | Source metadata, its XMLTV channel index, and cached programmes are removed; deleting the last custom source restores provider-default refresh behavior. |
| XMLTV URL (xml or xml.gz) | Streaming ingest, sources listed in Settings → EPG. |
| Exact `tvg-id` | Matched automatically. |
| `CNN HD` vs XMLTV `CNN` | Normalized-name fallback. |
| Long-press channel → Assign EPG | Search display-names, persist `epgId`. |
| Refresh EPG from the guide | Queued/running/success or failure state is visible; coverage and last refresh update. |
| Interrupt or fail a feed update | Previously imported guide data remains available. |
| Time shift +1 h | Programme start/end move; enable debug overlay if it looks wrong. |
| Feed with subtitle, `xmltv_ns` episode, rating, multiple categories | Details display normalized episode and all supplied metadata. |
| Expired catch-up programme | Catch-up action is absent after the channel retention window. |
| Future programme → Remind | Notification content tap opens details; Watch now starts the channel from cold and warm app states. |
| Update on start | Default **OFF**. Turning it ON schedules `EpgRefreshWorker` at launch. |

Automated: `XmltvParserTest`, `EpgMatcherTest`, `NameNormalizerTest`, `GuidePolicyTest`, `Migration4To5Test`.

## 4. Zap + memory

From Player, press CHANNEL_UP/DOWN (or D-pad up/down) 20 times.

- Surface is reused; zap is immediate prepare of the next item.
- Heap in Diagnostics before/after should stay within ~20 MB.
- `lastChannelId` is restored on next `LAST_CHANNEL` startup.

## 5. Preview player

Home + preview enabled, focus a live row.

- Preview pane plays muted.
- Leave Home (Guide / Settings / Back): preview ExoPlayer is released (`PlayerBudget` mode is no longer `FULLSCREEN_PLUS_PREVIEW`).
- Low-RAM path: preview pane is hidden.

## 6. Catch-up URL

Use the Xtream fixture in `CatchupUrlBuilderTest`:

- Path form: `{portal}/timeshift/{user}/{pass}/{duration}/{start}/{stream}.m3u8`
- PHP form when `catchup-source` mentions `timeshift.php`
- M3U: `?utc=&lutc=` or token replacement
- Player shows **CATCH-UP** pill, not LIVE. Timeline is seekable.

## 7. Recordings

| Step | Expected |
| --- | --- |
| Guide → programme → Record with Alarms & reminders allowed | Row appears as Scheduled. An exact alarm starts the recording at start − padding. |
| Deny Alarms & reminders | A best-effort warning is shown and the Recordings page offers an enable button. |
| Background the app on Android 12+ | Exact-alarm recording changes Scheduled → Recording → Completed. |
| Reboot before start time | The pending exact alarm is restored and the recording completes. |
| Short programme | Status → Recording → Completed. File under SAF tree or app movies dir. |
| Free space &lt; 1.5× estimate | Schedule refused. |
| Play completed | Progressive playback in Player. |
| UI note | “Recording quality equals the live stream…” |

Do not use Android's **Force stop** button as a success case: the platform deliberately suppresses
the app's alarms and background work until the user launches it again.

Reminders: if Record is not set, ReminderWorker can fire 2 minutes before.

## 8. Multi-view

- Default 4-up. D-pad moves tile focus; only focused tile has audio.
- OK → fullscreen of that channel.
- Long-press tile → pick from favorites.
- 9-up on low-RAM: warning, stays at 4.
- Decoder init failure: drops to 4.
- Leave screen: all extra players released.

## 9. Parental PIN

Enable PIN in Settings → Parental. Lock a group.

- Opening a locked group / channel shows PIN dialog.
- Wrong PIN stays gated.
- Correct PIN plays.
- Lock settings: section list requires PIN.

PIN is a salted SHA-256 in DataStore, never plaintext.

## 10. Backup / restore

Settings → General → Backup to file (omit passwords). Restore on a **second emulator**.

- Playlists and favorites return.
- Xtream passwords are absent when omitted; user re-enters them.

## 11. D-pad settings

From Home → Settings, D-pad down through every left-rail row (Playlists … About). Each row focuses with a 2 dp accent ring. Right pane updates. Left from the pane returns to the section list. Automated: `SettingsDpadTest`.

## 12. Back stack

Player → Guide (MENU / Guide key) → Back → Player or previous.  
Player → Back → Home.  
Home → Back → exit confirm. Back again / Exit finishes Activity. Player never finishes the Activity itself.

## 13. Picture-in-picture

On a device that supports PiP, leave Player with Home. `enterPictureInPictureMode` 16:9. Audio continues via `PlaybackService`. Leanback-only devices hide the now-playing notification.

## 14. Themes

Settings → Appearance: Midnight / Dark / Cinema / Light. Accent swatches apply live via `CompositionLocal`. Font scale and animation off (`ANIM_OFF` = 0 ms) honor immediately.

## 15. Low-RAM path

Force `LowRam` (or use a 1.5 GB image):

- Preview off
- No blur (solid panels)
- Multi-view max 4
- RGB_565 Coil
- Small ExoPlayer buffers

## 16. First run

Cold install: splash 1.6 s → Add Playlist wizard. “Browse showcase” seeds demo. Empty groups show friendly copy, never a blank pane.

## 17. Global keys

| Key | Action |
| --- | --- |
| GUIDE / G | TV Guide |
| SEARCH / S | Search |
| MENU | Context menu if focused element supports it; otherwise Settings (or player options when playing) |
| CHANNEL ± | Zap while on Player |

## 18. Search + voice

Type with 200 ms debounce. Sections: channels, programmes ±8 h, movies, series. KEYCODE_SEARCH opens the speech recognizer when present.

---

### Instrumentation

```
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedAndroidTest
```

Unit tests do not need a device. Compose tests need an emulator.
