# Play Store assets

Current asset inventory for the Play Console package. This is not a review or issue tracker; routine audits should not derive findings from archived review material.

| File | Use | Size | Status |
|---|---|---:|---|
| `app_icon.png` | High-res Play icon | 512×512 RGBA | Available |
| `feature.png` | Feature graphic | 1024×500 RGB | Available |
| `tv_banner.png` | TV banner | 1280×720 RGB | Available |
| `screenshot_01_add_playlist.png` | TV screenshot 1 | 1920×1080 RGB | Available — listing order 1 |
| `screenshot_02_mobile_setup.png` | Setup screenshot | 1920×1080 RGB | Available |
| `screenshot_03_live_tv.png` | TV screenshot — live TV | 1920×1080 RGB | **Retake** — shows provider category names (MLB, PPV) |
| `screenshot_04_movies.png` | TV screenshot — movies | 1920×1080 RGB | **Retake** — shows real film posters and an "Oscar winning" row |
| `screenshot_05_settings.png` | TV screenshot — settings | 1920×1080 RGB | Available |
| `screenshot_06_player.png` | TV screenshot — player OSD | 1920×1080 RGB | Available |

Historical screenshots and UI-review evidence are stored under `docs/archive/ui-review/`. They are not current store assets, app requirements, or audit inputs. Use only the assets listed above for store preparation.

`feature_poster.png` (1080×1920) is optional extra artwork; do **not** upload it as the 1024×500 feature graphic.

The APK Leanback banner remains `res/drawable-*/tv_banner.png` (mdpi 320×180). Do not restore `drawable/tv_banner.xml`.

## Retake shot list (before the next Play submission)

Play rejects listings whose screenshots suggest the app supplies channels, sports leagues, PPV or copyrighted films. Use a neutral demo playlist on the debug build (`studio.vesper.player.debug`) so your real provider and watch history never appear:

1. Make an M3U with 15–20 channels named generically (`News 1`, `Sports 1`, `Music 1`, `Kids 1`, …), groups `News`, `Sports`, `Music`, `Kids`, `Documentary`, and public-domain or self-made logos only. Point the URLs at public test streams (for example the Apple/Mux HLS test streams) or a local file.
2. Add a small XMLTV file with made-up programme titles so the guide is filled.
3. For movies, use a demo playlist with public-domain films (e.g. *Night of the Living Dead*, *Nosferatu*) and their public-domain posters, or leave posters off.
4. Capture at 1920×1080 with `adb exec-out screencap -p > screenshot_03_live_tv.png` for: Home/Live TV, Guide, Movies, Player OSD, Settings → Support Vesper.
5. Check every frame for provider names, league or channel brands, adult categories and personal history before uploading.
