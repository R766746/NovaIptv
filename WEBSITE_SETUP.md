# Vesper Website & APK Hosting — Setup Guide

This repo now has a TiviMate-inspired site in `docs/` and CI workflows to build APKs.

## What was built

**Site:** `docs/`
- `index.html` — hero, features, screenshots, download, FAQ, footer (dusk #08070C + gold #C9A36A)
- `assets/style.css` — full responsive stylesheet
- `assets/app_icon.png`, `feature.png`, `tv_banner.png` — copied from `store/`
- `screenshots/` — 4 TV screenshots
- `privacy.html` — updated with contact `vesper_player@proton.me`
- `terms.html` — updated with contact
- `changelog.html` — new page (v1.0.0 + v0.9.0 + versioning guide)
- `404.html`, `robots.txt`, `sitemap.xml`, `.nojekyll`

**CI:**
- `.github/workflows/pages.yml` — deploys `docs/` to GitHub Pages on push to `main`
- `.github/workflows/release.yml` — builds `app-release.apk` + `app-debug.apk` on tag `v*` and attaches to GitHub Release
- `.github/workflows/ci.yml` — quick debug build on PR/push
- `app/build.gradle.kts` — now supports `keystore.properties` or env vars, falls back to debug keystore for CI
- `keystore.properties.example` — template

**Live URLs (after Pages enabled):**
- Site: https://r766746.github.io/NovaIptv/
- Latest APK: https://github.com/R766746/NovaIptv/releases/latest
- Direct APK for TV Downloader: `https://github.com/R766746/NovaIptv/releases/latest/download/app-release.apk`

## One-time GitHub setup

### 1. Enable GitHub Pages
- Go to https://github.com/R766746/NovaIptv/settings/pages
- **Source:** GitHub Actions (not branch)
- Push to `main` will then deploy. Current branch `arena/01a043cb-novaiptv` already has site files pushed (without workflows due to permission). Merge to `main` or push workflows after reconnecting.

### 2. Fix workflows permission (current blocker)
Push of `.github/workflows/*.yml` was rejected:
> refusing to allow a GitHub App to create or update workflow without `workflows` permission

**Fix:**
- In Arena, reconnect GitHub with `workflows` scope enabled, then:
  ```
  git push origin arena/01a043cb-novaiptv
  ```
- Or manually create the 3 workflow files via GitHub UI:
  - Go to `.github/workflows/` → Add file → copy content from local files:
    - `pages.yml`
    - `release.yml`
    - `ci.yml`

### 3. Create first release (builds APK)

Option A — Tag push (recommended):
```bash
git checkout main
git merge arena/01a043cb-novaiptv
git tag v1.0.0
git push origin main --tags
# Actions → Build APK and Release → builds and creates Release with APKs
```

Option B — Manual dispatch:
- GitHub → Actions → Build APK and Release → Run workflow → set version `v1.0.0` + create_release `true`

After first release, `docs/index.html` auto-fetches latest via `api.github.com/repos/R766746/NovaIptv/releases/latest` and updates download button.

### 4. Signing for consistent updates (important)

Without secrets, CI generates a temporary keystore each run (different key = users can't update over old APK, must uninstall).

**To make updates work:**
1. Run first release workflow — it generates `release.keystore` and uploads artifact `generated-keystore-IMPORTANT-save-as-secret`
2. Download that artifact
3. Base64 it:
   ```bash
   base64 -w0 release.keystore > keystore.b64
   ```
4. Add GitHub Secrets (Repo → Settings → Secrets → Actions):
   - `KEYSTORE_BASE64` = content of `keystore.b64`
   - `KEYSTORE_PASSWORD` = `android` (if you used generated one) or your real password
   - `KEY_ALIAS` = `vesper`
   - `KEY_PASSWORD` = `android`

For production Play Store, generate your own:
```bash
keytool -genkey -v -keystore release.keystore -alias vesper -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.keystore
# then set secrets with your passwords
```

Local builds: copy `keystore.properties.example` → `keystore.properties` and fill.

## Downloader app on TV

In Downloader by AFTVnews, enter:
- Code: not needed, use URL
- URL: `r766746.github.io/NovaIptv` or `github.com/R766746/NovaIptv/releases/latest/download/app-release.apk`

## Contact

`vesper_player@proton.me` — used in privacy.html, terms.html, footer, and site meta.

## Local preview

```bash
python3 -m http.server 8000 --directory docs --bind 0.0.0.0
# open http://localhost:8000
```
