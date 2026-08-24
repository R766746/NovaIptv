# Store assets

Play Console sizes (2026). Exact pixels; JPEG or 24-bit PNG, **no alpha** except the icon.

| File | Use | Required size | This folder today |
| --- | --- | --- | --- |
| `app_icon.png` | High-res Play icon | **512×512**, 32-bit PNG with alpha | **1024×1024** — do not upload. Use `app/src/main/res/drawable/store_app_icon.png` (512×512). |
| *(missing)* | Feature graphic | **1024×500**, no alpha | Not generated yet. |
| `tv_banner.png` | Play Console TV banner | **1280×720**, no alpha | **1376×768** — regenerate. `tv_banner_fallback.png` is 320×180 (APK Leanback size, not Console). |
| `feature_poster.png` | TV poster | 1080×1920 or 1280×720 | 1080×1920 — OK as a poster, **not** a substitute for 1024×500. |

APK Leanback banner is the density PNG set `res/drawable-*/tv_banner.png` (mdpi = 320×180). **Do not restore** `drawable/tv_banner.xml` — same resource name cannot be XML and PNG.

No copyrighted channel or studio logos on any of these.
