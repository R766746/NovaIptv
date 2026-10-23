# Play Console checklist

**Not legal advice.** Package `studio.vesper.player`. Listing title: **Vesper – IPTV Player**. Developer: **Vesper Digital Studio**. Public support email: `vesper_player@proton.me`.

## Graphics

Use the assets listed in [README.md](README.md). Upload the Add Playlist screenshot first. Archived UI-review reports are historical only and are not submission requirements.

## Data Safety

Use [DATA_SAFETY.md](DATA_SAFETY.md) as a draft and reconcile every answer with the current app and [privacy policy](https://r766746.github.io/vesper-website/privacy.html). Subscription-related answers are **not applicable to free version 1.0.8**; revisit them only when subscription support is enabled and offered to users.

## Privacy and terms URLs

The app uses these published URLs, also configured in `strings.xml`:

- https://r766746.github.io/vesper-website/privacy.html
- https://r766746.github.io/vesper-website/terms.html

## App access and declarations

- Give reviewers a legal M3U on a server you control (for example, nginx with Big Buck Bunny or Sintel). Never use an unauthorized playlist or source.
- Declare **Data Sync** only for manifest `dataSync` services used by recording and long-running refresh work. Do not declare `mediaPlayback` unless the app adds that foreground service. Provide a short demonstration of a legal recording and its foreground notification when required.
- Declare `SCHEDULE_EXACT_ALARM` only for user-scheduled EPG reminders and recordings that require a chosen start time; explain the WorkManager fallback when exact-alarm access is unavailable.

## Other

- Category: Video Players & Editors. Ads: No.
- Provide copyright/takedown contact details on the listing.
- Publish a signed AAB and R8 mapping; validate on Google TV and a low-RAM device before production.
- If a Play account or policy requirement changes, verify the current Play Console requirements rather than relying on an old report.
- Never commit API keys or signing material. Keep real secrets in local, ignored configuration only.
