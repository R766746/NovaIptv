# Play Console checklist

**Not legal advice.** Package `studio.vesper.player`. Listing title: **Vesper – IPTV Player**. Developer: **Vesper Digital Studio**. Public support email: `vesper_player@proton.me`. Website: https://r766746.github.io/vesper-website/

Re-check any answer against the current app and [privacy policy](https://r766746.github.io/vesper-website/privacy.html) if the app changes. If Play Console wording differs from this page, follow Play Console's own help text.

## Order of work

1. Finish **Dashboard → Finish setting up your app** (the 11 tasks below).
2. **Monetize → Products → In-app products**: create the three tips.
3. **Advanced settings → Form factors**: add Android TV.
4. **Closed testing**: upload both bundles, add 12+ testers, keep them opted in for 14 days.
5. **Apply for production**, then release.

The account must run the closed test (Dashboard shows "Have at least 12 testers opted-in… for at least 14 days").

## The 11 setup tasks

### 1. Privacy policy
`https://r766746.github.io/vesper-website/privacy.html`

### 2. App access (Sign in details)
Choose **All or some functionality in my app is restricted** and add one set of instructions:

- Name: `Demo playlist`
- Username / password: leave empty (Vesper has no login)
- Any other information:

> Vesper is a player only and ships with no content. To test it, add our demo playlist of open-licence films and public test streams: open Vesper, choose Add playlist → M3U Playlist, enter `https://r766746.github.io/vesper-website/demo.m3u`, and save. Live TV then lists "Demo Live" (a live test channel and a test pattern) and the playlist also contains Big Buck Bunny and Tears of Steel. Optional tips are in Settings → Support Vesper; they unlock nothing.

### 3. Ads
**No, my app does not contain ads.**

### 4. Content rating
Email: `vesper_player@proton.me`. Category: **All other app types**. Answer for what Vesper itself contains (it ships no media):

- Violence, fear, sexuality, language, controlled substances, crude humour, gambling: **No**
- Users can interact or exchange content with other users: **No**
- Shares the user's current physical location with other users: **No**
- Users can buy digital goods: **Yes** (optional tips)
- Web browser or search engine: **No**

### 5. Target audience and content
- Target age groups: **18 and over** only. Vesper plays whatever playlist the user adds, so it is not for children, and this keeps it out of the Families programme.
- Could unintentionally appeal to children: **No**.

### 6. Data safety
Vesper has no server, account, analytics, ads or crash reporter, but the Play Billing library records tip purchases, and libraries count. Declare only that:

- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes**
- Which account creation methods does your app support? **My app does not allow users to create an account**
- Do you provide a way for users to request that their data is deleted? **No** (Vesper holds no data; Google Play keeps the purchase record)
- Data types: only **Financial info → Purchase history**. Nothing else.
- Purchase history: **Collected** yes, **Shared** no. Processed ephemerally: **No**. Required or optional: **Users can choose whether this data is collected** (only when they tip). Purpose: **App functionality**.

Not declared: playlists, history and settings stay on the device; requests to the user's own provider and to optional metadata services happen only at the user's request, and Vesper receives nothing.

### 7. Government apps
**No.**

### 8. Financial features
**My app doesn't provide any financial features.** Tips are in-app purchases, not a financial feature.

### 9. Health
**My app does not have any health features.**

### 10. App category and contact details
- App or game: **App**. Category: **Video Players & Editors**. Tags: video player, live TV, media player.
- Email `vesper_player@proton.me`; website `https://r766746.github.io/vesper-website/`. Phone: optional.

### 11. Store listing
Text from [PLAY_LISTING.md](PLAY_LISTING.md) (name, short description, full description). Graphics: see [README.md](README.md).

- App icon `app_icon.png` (512×512), feature graphic `feature.png` (1024×500).
- **Phone screenshots** (2–8, needed because the phone bundle ships): `phone_01…` files.
- **Android TV**: TV banner `tv_banner.png` (1280×720) and TV screenshots (1920×1080).
- Never show real channel names, sports leagues, provider names, film posters or personal history.

## After the first bundle upload

Play Console then asks for more declarations under **App content**:

- **Advertising ID**: **No** (the app does not use it; the merged manifest has no `AD_ID` permission).
- **Foreground service permissions**:
  - **Media playback**: `RecordingService` (a user-started or user-scheduled recording keeps reading the user's own stream and writing it to storage while Vesper is in the background; it always shows a notification with Stop) and `CastGatewayService` (forwards the stream from phone to TV while the phone screen is off).
  - **Data sync**: WorkManager's `SystemForegroundService`, used only by `PlaylistUpdateWorker` and `EpgRefreshWorker` (scheduled playlist and TV guide refreshes). Tick **Network processing → Other** and **Local processing → Importing, exporting**. Video: the guide refresh started from the phone TV Guide, with the "Vesper · Refreshing EPG" notification in the shade (`data-sync-demo.mp4`, recorded with the demo playlist). Settings → Update now does **not** use the service, so it shows no notification.
  - A short screen recording: start a recording of the Live Test Channel, leave the player, show the ongoing notification.
- **All files access (`MANAGE_EXTERNAL_STORAGE`, TV bundle only)**: core use "backup and restore" / "file management". Explanation:

  > Android TV has no system file picker (DocumentsUI), so the Storage Access Framework cannot be used there. Vesper's TV app has its own file browser so users can save and restore their backup file and play their own media from internal storage or a USB drive. Access is requested only when the user opens backup/restore or Local Media on a TV without a system picker. The phone app does not request it.

  If Google rejects this, the Play TV build must drop the permission (backup then only uses the app folder).
- **Photo and video permissions (`READ_MEDIA_VIDEO`)**: core use: Vesper is a video player. Text for "Read media video":

  > Vesper is a video player. Local Media lists all of the user's videos as a browsable library, grouped by folder and sorted by date. The photo picker only returns single picked files, and most Android TV devices have no photo picker at all.

  (The field allows 250 characters; this is 238.)
- **Exact alarms (`SCHEDULE_EXACT_ALARM`)**: used only for user-scheduled recordings and EPG reminders that must start at a chosen time; WorkManager is the fallback when the permission is not granted.

## In-app products

**Monetize → Products → In-app products → Create product**, then **Activate**:

| Product ID | Name | Description | Price |
|---|---|---|---|
| `vesper_tip_small` | Coffee | A small tip to support Vesper. Unlocks nothing. | USD 2.00 |
| `vesper_tip_medium` | Lunch | A medium tip to support Vesper. Unlocks nothing. | USD 5.00 |
| `vesper_tip_large` | Big thanks | A big tip to support Vesper. Unlocks nothing. | USD 10.00 |

Let Play convert local prices. In **Setup → License testing**, add your own Google account so test tips are free.

## Android TV

**Test and release → Setup → Advanced settings → Form factors → Add form factor → Android TV.** Accept the TV terms. Keep TV on the **same tracks** as phones (no dedicated TV track): one release carries both bundles, and Play gives each device the right one. TV apps get an extra TV-quality review.

## Bundles

Both bundles go in the **same release**:

- `vesper-<version>-tv.aab`: versionCode `base*10+1`, requires `android.software.leanback` (TVs only).
- `vesper-<version>-phone.aab`: versionCode `base*10+2`, requires a touchscreen (phones and tablets).

Upload both bundles' `mapping.txt` files (App bundle explorer → the bundle → Downloads → ReTrace mapping file).

## Closed testing (needed for production access)

1. **Test and release → Testing → Closed testing → Create track** (or use "Closed testing – Alpha").
2. **Testers**: create an email list with at least 12 Google accounts (Gmail addresses of family, friends and colleagues; add 15–20 so drop-outs don't reset the count). A Google Group also works.
3. **Countries**: select the countries the testers are in.
4. **Create release**: upload both bundles, release notes from `docs/RELEASE_NOTES_<version>.md`, then **Send for review**. The closed test is reviewed too.
5. When it is live, copy the **opt-in link** and send it to the testers. Each tester opens it while signed in to the listed account, taps **Become a tester**, then installs Vesper from Play (phone or TV).
6. The 14-day count needs **12 testers opted in continuously**. Ask testers to open the app a few times and send feedback; Google asks about this when you apply.

## Applying for production

After 14 days, **Dashboard → Apply for production**. Answer honestly; typical questions are how you recruited testers, how engaged they were, what feedback you received and what you changed, and why the app is ready. Keep notes during the test.

## Trader status (EU)

**Declare your trader status** (banner on the Console): the EU Digital Services Act requires every developer to declare whether they act as a trader (a business). Accepting payments, including tips, usually means **trader**. A trader's name, address, email and phone are shown on the listing to EU users. If you do not want a home address shown, use a business address or service. This is your legal decision.

The account is declared as a trader. At app level choose **Yes, my trader status applies to this app** (the app takes tips). Terms of Service URL: `https://r766746.github.io/vesper-website/terms.html`.

## Other

- Category: Video Players & Editors. Ads: No.
- Provide copyright/takedown contact details on the listing (the support email).
- Never use an unauthorised playlist or source for review, screenshots or testing.
- Never commit API keys or signing material. Keep real secrets in local, ignored configuration only.
