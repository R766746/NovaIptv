# Play Console checklist

**Not legal advice.** Package `studio.vesper.player`. Listing title: **Vesper – IPTV Player**. Developer: **Vesper Digital Studio**. Public support email: `vesper_player@proton.me`.

## Graphics

Use the assets listed in [README.md](README.md). Upload the Add Playlist screenshot first. Archived UI-review reports are historical only and are not submission requirements.

## Data Safety

Use [DATA_SAFETY.md](DATA_SAFETY.md) as a draft and reconcile every answer with the current app and [privacy policy](https://r766746.github.io/vesper-website/privacy.html). The app is free; the only in-app products are the optional tips listed in [PLAY_LISTING.md](PLAY_LISTING.md). Create them under **Monetize → Products → In-app products** as consumables, priced USD 2 / 5 / 10, and activate them before release.

## Privacy and terms URLs

The app uses these published URLs, also configured in `strings.xml`:

- https://r766746.github.io/vesper-website/privacy.html
- https://r766746.github.io/vesper-website/terms.html

## App access and declarations

- Give reviewers a legal M3U on a server you control (for example, nginx with Big Buck Bunny or Sintel). Never use an unauthorized playlist or source.
- Declare **both** foreground service types the manifest uses:
  - **Media Playback**: `RecordingService` (a user-scheduled or user-started recording keeps reading the user's own stream and writing it to storage while Vesper is in the background; always shows a notification with Stop) and `CastGatewayService` (phone-to-TV stream forwarding while the phone screen is off).
  - **Data Sync**: WorkManager's `SystemForegroundService`, for long-running playlist and EPG refreshes.
  - Provide a short demonstration video that starts one legal recording, leaves the player, and shows the ongoing recording notification.
- Declare `SCHEDULE_EXACT_ALARM` only for user-scheduled EPG reminders and recordings that require a chosen start time; explain the WorkManager fallback when exact-alarm access is unavailable.

## Other

- Category: Video Players & Editors. Ads: No.
- Provide copyright/takedown contact details on the listing.
- Publish a signed AAB and R8 mapping; validate on Google TV and a low-RAM device before production.
- If a Play account or policy requirement changes, verify the current Play Console requirements rather than relying on an old report.
- Never commit API keys or signing material. Keep real secrets in local, ignored configuration only.
