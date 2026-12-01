# Play Store assets

Current asset inventory for the Play Console package. This is not a review or issue tracker; routine audits should not derive findings from archived review material.

| File | Use | Size | Status |
|---|---|---:|---|
| `app_icon.png` | High-res Play icon | 512×512 RGBA | Available |
| `feature.png` | Feature graphic | 1024×500 RGB | Available |
| `tv_banner.png` | TV banner | 1280×720 RGB | Available |
| `screenshot_tv_01_add_playlist.png` | TV screenshot 1: adding the demo playlist | 1920×1080 | Available (2026-12-01) |
| `screenshot_tv_02_live_tv.png` | TV screenshot 2: Live TV with preview and programme info | 1920×1080 | Available (2026-12-01) |
| `screenshot_tv_03_player.png` | TV screenshot 3: player controls with programme info | 1920×1080 | Available (2026-12-01) |
| `screenshot_tv_04_tv_guide.png` | TV screenshot 4: TV Guide grid | 1920×1080 | Available (2026-12-01) |
| `screenshot_tv_05_settings.png` | TV screenshot 5: Appearance settings | 1920×1080 | Available (2026-12-01) |
| `screenshot_phone_01_live_tv.png` | Phone screenshot 1: Live TV playing, with guide | 1170×2340 | Available (2026-12-01) |
| `screenshot_phone_02_tv_guide.png` | Phone screenshot 2: TV Guide | 1170×2340 | Available (2026-12-01) |
| `screenshot_phone_03_player.png` | Phone screenshot 3: player controls | 1170×2340 | Available (2026-12-01) |
| `demo.m3u` | Demo playlist for reviewers and screenshots (also on vesper-website) | — | Available |

All screenshots use `demo.m3u` (open-licence films and public test streams) on a fresh smoke build. Phone screenshots are padded to 2:1, the tallest ratio Play accepts.

Historical screenshots and UI-review evidence are stored under `docs/archive/ui-review/`. They are not current store assets, app requirements, or audit inputs. Use only the assets listed above for store preparation.

`feature_poster.png` (1080×1920) is optional extra artwork; do **not** upload it as the 1024×500 feature graphic.

The APK Leanback banner remains `res/drawable-*/tv_banner.png` (mdpi 320×180). Do not restore `drawable/tv_banner.xml`.

## Retaking screenshots

Use the smoke build (`studio.vesper.player.smoke`, separate from real installs) with `demo.m3u` only. Check every frame for provider names, real channels, film posters, playlist addresses and personal history before uploading. Capture with `adb exec-out screencap -p`; on the Onn, hardware-decoded films capture as black, so use the live test channel there. Filter the TV Guide to "Demo Live" so every row has programmes. Phone shots are 1080×2340, wider than 2:1 allows, so pad them to 1170×2340 with the app background colour.
