# Store assets (Batch 7)

Play Console sizes (2026). JPEG or 24-bit PNG. **Feature graphic, TV banner, and screenshots must have no alpha.** Icon may have alpha.

| File | Use | Size | Status |
|---|---|---|---|
| `app_icon.png` | High-res Play icon | **512×512** RGBA | Ready |
| `feature.png` | Feature graphic | **1024×500** RGB | Ready |
| `tv_banner.png` | TV banner | **1280×720** RGB | Ready |
| `screenshot_01_add_playlist.png` | TV screenshot 1 | **1920×1080** RGB | Ready — upload first |
| `screenshot_02_empty_home.png` | TV screenshot 2 | **1920×1080** RGB | Ready |
| `screenshot_03_settings.png` | TV screenshot 3 | **1920×1080** RGB | Ready |
| `screenshot_04_player.png` | TV screenshot 4 | **1920×1080** RGB | Ready (generic “Live stream”, no real channels) |

`feature_poster.png` (1080×1920) is optional extra. Do **not** upload it as the 1024×500 feature graphic.

APK Leanback banner remains `res/drawable-*/tv_banner.png` (mdpi 320×180). **Do not restore** `drawable/tv_banner.xml`.

No copyrighted channel or studio logos on these files.

## Hosting privacy + terms

Play needs a public HTTPS URL. The HTML is in `docs/` (and copies here).

1. GitHub → repo **Settings → Pages** → Deploy from branch `arena/01a01aa3-novaiptv` / folder `/docs`.
2. Confirm `https://r766746.github.io/NovaIptv/privacy.html` loads (no geo-block).
3. If you host elsewhere, change `privacy_url` / `terms_url` in `strings.xml` and rebuild.

About in the app opens those URLs.

## You still do in Play Console

See `CONSOLE.md` and `DATA_SAFETY.md`. FGS demo video, App Access legal M3U, Data Safety form, internal track.
