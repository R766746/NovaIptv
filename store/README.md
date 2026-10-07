# Store assets (Batch 7)

Play Console sizes (2026). JPEG or 24-bit PNG. **Feature graphic, TV banner, and screenshots must have no alpha.** Icon may have alpha.

| File | Use | Size | Status |
|---|---|---|---|
| `app_icon.png` | High-res Play icon | **512×512** RGBA | Ready |
| `feature.png` | Feature graphic | **1024×500** RGB | Ready |
| `tv_banner.png` | TV banner | **1280×720** RGB | Ready |
| `screenshot_01_add_playlist.png` | TV screenshot 1 | **1920×1080** RGB | Ready — upload first |
| `screenshot_02_empty_home.png` | TV screenshot 2 | **1920×1080** RGB | **Stale — re-shoot needed.** Byte-identical to the pre-rewrite mockup; centred icon layout that does not exist in the code |
| `screenshot_02_mobile_setup.png` | TV screenshot — mobile setup | **1920×1080** RGB | New capture — not audited in the 2026-10-07 review |
| `screenshot_03_settings.png` | TV screenshot 3 | **1920×1080** RGB | **Stale — re-shoot needed.** Fictional themes “Obsidian”/“Twilight” and a “Selected: Champagne Gold” caption — none exist in the code |
| `screenshot_03_live_tv.png` | TV screenshot — live TV | **1920×1080** RGB | Content current, **re-shoot needed** — redaction is visible: smudge over the focused group row, halos around logo tiles, red glow bleeding off the `918` tile |
| `screenshot_04_movies.png` | TV screenshot — movies | **1920×1080** RGB | Ready (verify on device) |
| `screenshot_04_player.png` | TV screenshot 4 | **1920×1080** RGB | **Stale — re-shoot needed.** Mock OSD that does not match the shipped player |
| `screenshot_05_settings.png` | TV screenshot — settings | **1920×1080** RGB | Ready (verify on device) |
| `screenshot_06_player.png` | TV screenshot — player OSD | **1920×1080** RGB | Ready (verify on device) |

Screenshot status audited 2026-10-07 (findings F-04/N-2/N-3 in `docs/ui-review/IMPLEMENTATION_PLAN.md`).
The three files marked **Stale** must not be uploaded. Re-shoot them from the current build with a demo
playlist; if anything still needs masking, use solid rounded bars in the app's surface colour
(`#110F18`) instead of blur. The set also mixes two visual languages (old gold/navy mockups beside the
current blue/rose UI) — re-shoot everything in one pass so the listing reads as one app.

`feature_poster.png` (1080×1920) is optional extra. Do **not** upload it as the 1024×500 feature graphic.

APK Leanback banner remains `res/drawable-*/tv_banner.png` (mdpi 320×180). **Do not restore** `drawable/tv_banner.xml`.

No copyrighted channel or studio logos on these files.

## Hosting privacy + terms

Play needs a public HTTPS URL. Canonical public pages live on **vesper-website**
(`https://r766746.github.io/vesper-website/privacy.html`). Copies under `docs/` and
`store/` in *this* repo are mirrors for review and offline reading.

**Never bulk-copy `NovaIptv/docs/*.html` onto `vesper-website/`.** That overwrites the
styled marketing site (`index.html`, `assets/site.js`, nav). For a version cut:

1. Bump/download logic only in `vesper-website` (release tag + `assets/site.js`).
2. Edit privacy/terms dates **in vesper-website**, then optionally mirror the same text back here.
3. Keep app `privacy_url` / `terms_url` pointing at the live vesper-website HTTPS URLs.

About in the app opens those URLs.

## You still do in Play Console

See `CONSOLE.md` and `DATA_SAFETY.md`. FGS demo video, App Access legal M3U, Data Safety form, internal track.
