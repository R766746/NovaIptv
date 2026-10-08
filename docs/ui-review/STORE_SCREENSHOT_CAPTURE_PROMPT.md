# PROMPT — Store screenshot capture & redaction for Vesper (`studio.vesper.player`)

> Copy everything between the `## PROMPT — copy from here` and `## PROMPT — copy to here`
> markers into your Gemini. It is self-contained.

## PROMPT — copy from here

You are capturing and redacting Google Play Store screenshots for the IPTV app **Vesper**
(package `studio.vesper.player`) on my Windows PC. Two devices are connected via adb:

- **Samsung Galaxy S22** (phone, screen 1080×2400) — for **phone** screenshots.
- **Onn 4K Streaming Box** (Android TV) — for **TV** screenshots. It may output 1080p or 4K;
  check the capture size and normalise (below).

Repo: `C:\Users\Raja\Documents\GitHub\NovaIptv` (branch `main`). Store assets live in `store/`.

## 1. Goal

Produce Play-Store-ready screenshots and save them in a NEW folder
`store/retakes-2026-10-08/` with subfolders `tv/` and `phone/`, plus a `manifest.txt`.
I will upload them to Play Console myself afterwards.

The current store listing has stale screenshots (review findings F-04/N-2/N-3): three TV
screenshots are old mockups that do not match the app, and one current capture has visible
blur-redaction artifacts. This run replaces/re-shoots them all so the listing reads as one app.

## 2. Play Console specs (2026) — enforce exactly

| Asset | Device | Exact size | Format | Notes |
|---|---|---|---|---|
| TV screenshots ×6 | Onn TV | **1920×1080** | 24-bit PNG (**RGB, no alpha**) | replaces stale `screenshot_02/03/04`, re-shoots `03_live_tv` |
| Phone screenshots ×6 | Galaxy S22 | **1080×1920 (9:16)** | 24-bit PNG (**RGB, no alpha**) | crop from the 1080×2400 native capture; **never stretch** |

Already existing and Ready — **do not touch**: `feature.png` (1024×500), `tv_banner.png`
(1280×720), `app_icon.png` (512×512). Play requires ≥2 screenshots per device type; I want 6 each.
Rules: screenshots are JPEG or 24-bit PNG; **no alpha** on TV screenshots (flatten to RGB);
max 8 MB each; phone aspect must be exactly 16:9 or 9:16 — the S22's native 1080×2400 is
**9:20, which Play rejects**, so cropping to 1080×1920 is mandatory.

## 3. Screens to capture

**TV (Onn box), 1920×1080:**
1. `tv_01_add_playlist.png` — first-run / Add Playlist screen
2. `tv_02_home_live.png` — Home, Live TV 3-pane with a group selected and channels listed
3. `tv_03_guide.png` — TV Guide grid
4. `tv_04_movies.png` — Movies grid
5. `tv_05_settings.png` — Settings, Appearance section
6. `tv_06_player.png` — Player with the OSD visible on a live channel

**Phone (Galaxy S22), 1080×1920:**
1. `phone_01_home.png` — Home (rails)
2. `phone_02_live.png` — Live TV list (preview collapsed or expanded)
3. `phone_03_movies.png` — Movies 3-column grid
4. `phone_04_detail.png` — VOD detail hero
5. `phone_05_player.png` — Player with controls visible
6. `phone_06_settings.png` — Settings (grouped cards + storage widget)

## 4. Capture recipes

- List devices: `adb devices`. Use `-s <id>` on every command.
- **Always capture to the device then pull** (Windows PowerShell redirection corrupts binary
  stdout — do NOT use `adb exec-out screencap -p > file.png` in PowerShell):
  ```powershell
  adb -s <id> shell screencap -p /sdcard/shot.png
  adb -s <id> pull /sdcard/shot.png "C:\capture\shot.png"
  adb -s <id> shell rm /sdcard/shot.png
  ```
- Launch the app: `adb -s <id> shell am start -n studio.vesper.player/com.nova.iptv.MainActivity`
- **TV navigation:** `adb -s <tv> shell input keyevent KEYCODE_DPAD_LEFT/RIGHT/UP/DOWN/CENTER`
  with short sleeps; `KEYCODE_BACK` to go back. For the player OSD: open a channel, press
  `KEYCODE_DPAD_CENTER` and capture within ~4 s (the OSD auto-hides; if needed raise the overlay
  timeout in Settings first).
- **Phone navigation:** dump the UI to find tap targets:
  `adb -s <ph> shell uiautomator dump /sdcard/ui.xml` + `adb pull`, parse `bounds="[x1,y1][x2,y2]"`,
  tap the centre with `adb shell input tap <x> <y>`. Keep the phone in **portrait**.
- **Clean state before every capture:** no toasts, no sync/artwork spinners, no progress bars,
  no error banners; wait for posters/images to finish loading; dismiss dialogs.
- Check raw capture size: if the TV captured at **3840×2160**, downscale to 1920×1080
  (Lanczos). Phone raws are 1080×2400 → crop (below).

## 5. Redaction spec — this is the part that failed review last time

**What is pirated/copyrighted and must never appear:** real channel names, channel logo tiles
(the coloured initial tiles), EPG "now/next" programme titles, provider group names, VOD
titles/backdrops/posters, studio logos, **and playlist URLs containing credentials**
(Xtream/M3U URLs embed `username:password` — redact them on any screen that shows them).

**Preferred path:** before capturing, create a **demo playlist** in the app with fictional
channels (e.g. `Demo Sports 1`, `Demo News 24`, `Sample Cinema`, `Test Movies`) so most screens
need little or no redaction. Use demo/fictional VOD entries where possible.

**Redaction method (mandatory):** cover each sensitive element with a **solid, opaque, rounded
rectangle in the app's own surface colour `#110F18`** (NovaSurface), fully covering the text
with ≥4 px margin on every side, corner radius ~8–12 px. **Never use Gaussian blur, smudge, or
pixelation** — the previous attempt's blur was visible at 100% zoom and failed review. No halos,
no glow bleed, no semi-transparent edges, no leftover letter shapes. Redact whole elements
(name + logo together), not just the text.

**After redacting, inspect every file at 100% zoom** and re-cover anything legible.

## 6. Processing (Python + Pillow; `pip install pillow` if missing)

For every raw capture:
1. Open with Pillow, `.convert("RGB")` (kills alpha), resize/crop to the exact spec size:
   - TV: resize to 1920×1080 if needed (Lanczos).
   - Phone: crop 1080×2400 → **1080×1920** (9:16). Choose the vertical offset per screen so the
     header and the key content survive; never stretch.
2. Redact per §5 (`ImageDraw.rounded_rectangle` works well:
   `draw.rounded_rectangle([x0,y0,x1,y1], radius=10, fill=(0x11,0x0F,0x18))`).
3. Save as PNG into `store/retakes-2026-10-08/tv/` or `.../phone/` with the names in §3.

Then run a verification pass and print a table (and fail loudly on any mismatch):

```python
from PIL import Image
import os
specs = {"tv": (1920, 1080), "phone": (1080, 1920)}
for sub, (w, h) in specs.items():
    d = os.path.join("store/retakes-2026-10-08", sub)
    for f in sorted(os.listdir(d)):
        im = Image.open(os.path.join(d, f))
        ok = im.size == (w, h) and im.mode == "RGB"
        print(f"{sub}/{f}: {im.size} {im.mode} {'OK' if ok else 'MISMATCH'}")
        assert ok, f
```

Write `store/retakes-2026-10-08/manifest.txt`: one line per file — name, dimensions, mode,
and what was redacted (or "demo content, no redaction needed").

## 7. Finish

1. Update `store/README.md`: mark the re-shot TV files Ready, add rows for the 6 phone
   screenshots, and strike/flag the three stale files (`screenshot_02_empty_home.png`,
   `screenshot_03_settings.png`, `screenshot_04_player.png`) as replaced by this run.
2. Commit the new folder + README update on a branch (e.g. `feature/store-screenshots-2026-10-08`)
   with a clear message. Do not push to `main` without me asking.
3. Report back: the file list with dimensions/modes, what was redacted per screen, and anything
   you could not capture cleanly (with the reason).

## PROMPT — copy to here
