# Store assets (Batch 7 & Retakes 2026-10-08)

Play Console sizes (2026). JPEG or 24-bit PNG. **Feature graphic, TV banner, and screenshots must have no alpha.** Icon may have alpha.

### Core Assets & TV Screenshots (1920×1080 RGB)

| File | Use | Size | Status |
|---|---|---|---|
| `app_icon.png` | High-res Play icon | **512×512** RGBA | Ready |
| `feature.png` | Feature graphic | **1024×500** RGB | Ready |
| `tv_banner.png` | TV banner | **1280×720** RGB | Ready |
| `retakes-2026-10-08/tv/tv_01_add_playlist.png` | TV screenshot 1 — Add Playlist | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08) |
| `retakes-2026-10-08/tv/tv_02_home_live.png` | TV screenshot 2 — Home Live TV | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08, `#110F18` masked) |
| `retakes-2026-10-08/tv/tv_03_guide.png` | TV screenshot 3 — TV Guide Grid | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08, `#110F18` masked) |
| `retakes-2026-10-08/tv/tv_04_movies.png` | TV screenshot 4 — Movies Grid | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08, `#110F18` masked) |
| `retakes-2026-10-08/tv/tv_05_settings.png` | TV screenshot 5 — Settings Appearance | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08) |
| `retakes-2026-10-08/tv/tv_06_player.png` | TV screenshot 6 — Player with OSD | **1920×1080** RGB | **Ready** (Re-shot 2026-10-08, `#110F18` masked) |
| ~~`screenshot_01_add_playlist.png`~~ | TV screenshot 1 | **1920×1080** RGB | Replaced by `retakes-2026-10-08/tv/tv_01_add_playlist.png` |
| ~~`screenshot_02_empty_home.png`~~ | TV screenshot 2 | **1920×1080** RGB | **Replaced** (Stale pre-rewrite mockup; replaced by `tv_02_home_live.png`) |
| ~~`screenshot_02_mobile_setup.png`~~ | TV screenshot — mobile setup | **1920×1080** RGB | Replaced by retakes set |
| ~~`screenshot_03_settings.png`~~ | TV screenshot 3 | **1920×1080** RGB | **Replaced** (Stale fictional themes; replaced by `tv_05_settings.png`) |
| ~~`screenshot_03_live_tv.png`~~ | TV screenshot — live TV | **1920×1080** RGB | **Replaced** (Stale blur redaction artifacts; replaced by `tv_02_home_live.png`) |
| ~~`screenshot_04_movies.png`~~ | TV screenshot — movies | **1920×1080** RGB | Replaced by `tv_04_movies.png` |
| ~~`screenshot_04_player.png`~~ | TV screenshot 4 | **1920×1080** RGB | **Replaced** (Stale mock OSD; replaced by `tv_06_player.png`) |
| ~~`screenshot_05_settings.png`~~ | TV screenshot — settings | **1920×1080** RGB | Replaced by `tv_05_settings.png` |
| ~~`screenshot_06_player.png`~~ | TV screenshot — player OSD | **1920×1080** RGB | Replaced by `tv_06_player.png` |

### Phone Screenshots (1080×1920 RGB — 9:16)

| File | Use | Size | Status |
|---|---|---|---|
| `retakes-2026-10-08/phone/phone_01_home.png` | Phone screenshot 1 — Home (rails) | **1080×1920** RGB | **Ready** (Cropped 9:16, `#110F18` masked) |
| `retakes-2026-10-08/phone/phone_02_live.png` | Phone screenshot 2 — Live TV list | **1080×1920** RGB | **Ready** (Cropped 9:16, demo content) |
| `retakes-2026-10-08/phone/phone_03_movies.png` | Phone screenshot 3 — Movies grid | **1080×1920** RGB | **Ready** (Cropped 9:16, `#110F18` masked) |
| `retakes-2026-10-08/phone/phone_04_detail.png` | Phone screenshot 4 — VOD detail hero | **1080×1920** RGB | **Ready** (Cropped 9:16, `#110F18` masked) |
| `retakes-2026-10-08/phone/phone_05_player.png` | Phone screenshot 5 — Player with controls | **1080×1920** RGB | **Ready** (Cropped 9:16, `#110F18` masked) |
| `retakes-2026-10-08/phone/phone_06_settings.png` | Phone screenshot 6 — Settings + storage | **1080×1920** RGB | **Ready** (Cropped 9:16, demo content) |

Screenshot status audited 2026-10-07 (findings F-04/N-2/N-3 in `docs/ui-review/IMPLEMENTATION_PLAN.md`) and re-shot 2026-10-08.
The files marked **Replaced** must not be uploaded. Re-shot files in `store/retakes-2026-10-08/` are live on-device captures matching current shipped code, with all sensitive elements masked using solid rounded rectangles in the app's surface colour (`#110F18`) rather than blur/smudge.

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
