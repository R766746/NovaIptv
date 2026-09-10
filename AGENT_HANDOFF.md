# Vesper project handoff

> **Historical long-form memory.** Its release/version/current-work sections are stale. For all new
> sessions, read `STATUS.md`, `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`, and
> `CONSOLIDATED_PROJECT_AUDIT_VERIFICATION_2026-09-10.md` first. Preserve this file only as detailed
> historical evidence where it does not conflict with those documents.

Read this file first in a new AI session. It is the current, non-secret source
of truth for the Android app, public website, and release process. Verify git
and GitHub state before relying on mutable details, then update this document
after material changes.

Last updated: **4 September 2026**

## 1. Current state

Both projects are on `main`. The Android audit-hardening batch described below
is source-only and has not been released as an APK.

| Project | Local path | GitHub | Current `main` |
|---|---|---|---|
| Android app | `C:\Users\Raja\Documents\GitHub\NovaIptv` | `R766746/NovaIptv` | `main`; published v1.0.4 source remains `81bbe79` |
| Public website | `C:\Users\Raja\Documents\GitHub\vesper-website` | `R766746/vesper-website` | `8200166` |

Do not resume the obsolete instruction to work only on
`arena/01a043a2-novaiptv`. That branch contains useful history, but `main` is
now the approved and published source branch.

Useful first checks:

```powershell
git -C C:\Users\Raja\Documents\GitHub\NovaIptv status --short --branch
git -C C:\Users\Raja\Documents\GitHub\NovaIptv fetch origin main
git -C C:\Users\Raja\Documents\GitHub\NovaIptv rev-list --left-right --count main...origin/main

git -C C:\Users\Raja\Documents\GitHub\vesper-website status --short --branch
git -C C:\Users\Raja\Documents\GitHub\vesper-website fetch origin main
git -C C:\Users\Raja\Documents\GitHub\vesper-website rev-list --left-right --count main...origin/main
```

Expected sync count for each clean synchronized repository: `0  0`.

### Post-v1.0.4 development (not released)

Commit `de8a8fd` contains the current unreleased app work:

- Active fullscreen and multiview playback keeps Android TV awake, preventing
  ambient mode from interrupting a live channel.
- The top-bar placeholder square is replaced by the Vesper star-over-V mark.
- Fullscreen live channels can fill persistent multiview slots, with an
  explicit replacement picker once all four slots are occupied.
- Multiview players no longer compete for audio focus, and the 2x2 layout is
  constrained to one TV viewport without vertical scrolling.
- Xtream semantic genres are stored separately from provider folders and are
  used for title-specific recommendations. Upgraded libraries backfill genre
  metadata automatically when a detail page needs it.
- Settings can clear all favorites/watchlists and all recent/watch history.
- The About page links to the website feedback form.

Website commit `8200166` adds the feedback form, optional attachments, privacy
disclosure, and confirmation page. FormSubmit may require a one-time activation
from the support inbox before deliveries begin.

The September 3 security/reliability audit batch adds:

- Xtream credentials are secured before any database transaction; new Room
  entity writes always blank the legacy password column, and startup repairs
  older non-empty rows after a verified vault write.
- Plain SharedPreferences are no longer accepted for new secret writes.
- Scheduled recordings run under WorkManager foreground execution, the recording
  service fulfills its foreground contract before all return paths, uses the
  `dataSync` type, and cancels its owned coroutine scope.
- Settings wait for DataStore before rendering protected sections; PIN checks
  fail closed while loading and throttle repeated failures.
- Fullscreen/multiview decoder ownership is enforced. Dead PiP and playback
  service declarations/code were removed.
- Phone and TV launcher support remains intentional; compile/target SDK is 36
  with AGP 8.9.1. Android CI now runs tests, lint, and release assembly.
- Local verification passed unit tests, debug assembly, debug lint, R8 release
  assembly, and benchmark assembly.

The September 4 field-test and competitive-gap batch adds:

- Four-screen multiview and closed-app scheduled recording were confirmed by
  the user on the target TV.
- TV reminder notifications now use the Android TV extension and include a
  permission-recovery path; the focused physical-TV notification test passed.
- Xtream provider status now exposes expiry, active/maximum connections,
  formats, timezone, and measured portal latency per playlist.
- Reported provider connection limits are retained in DataStore, can be
  manually overridden, and cap simultaneous multiview streams without
  deleting saved tile assignments.
- The source README now reflects SDK 36 and the real 2/4 multiview layouts.
- Settings now provides a per-playlist hidden-channel manager with individual
  and restore-all actions. It uses the existing refresh-preserved `hidden`
  field and therefore requires no Room migration.
- Fullscreen options now include a persistent sleep timer for 15, 30, 60, or
  90 minutes and, for live EPG programmes, end of programme. Expiration stops
  playback and returns from fullscreen.
- Fullscreen Options includes a persisted Last channel action. It swaps the
  current and previous live channel on repeated use and rejects removed or
  hidden history targets.
- The refresh-safe channel editor now supports local channel aliases, custom
  groups, bulk favourite/hide/lock operations, group aliases/merge, pinning,
  and D-pad group ordering through the schema-v9 override layer.
- Fullscreen playback supports dedicated remote keys plus configurable
  red/green/yellow/blue actions; assignments are included in backup v5.
- Manual Picture-in-Picture is available from fullscreen Options and as a
  configurable shortcut on devices that advertise PiP support. Auto-entry is
  deliberately disabled, player chrome is hidden in PiP, and unsupported TV
  firmware does not show the action.

Per the user's instruction, this work is source-only for now. Do not publish a
new APK, replace the v1.0.4 release assets, or update the website release
manifest until the remaining updates are complete and a new release is
explicitly requested.

## 2. Current and previous releases

### Published v1.0.4

Current public release: **Vesper v1.0.4**

This release adds the production TV Guide, including multi-day/channel-group
browsing, programme details, live and catch-up playback, recording, reminders,
search, manual EPG assignment, health/refresh status, and player now/next data.
Users can add playlist-scoped XMLTV sources from HTTPS URLs or local XML/XML.GZ
files. Returning from fullscreen restores the exact programme focus, and the
main navigation is Live TV, Movies, Series, TV Guide.

The production-signed candidate passed unit tests, release build/lint,
R8 shrinking, instrumentation compilation, APK signature/version verification,
and AAB integrity verification. The exact public APK was downloaded, hashed,
and installed successfully on a Stream TV Soundbar. Per the user's instruction,
the installed release was not launched or tested afterward.

- Release page: `https://github.com/R766746/vesper-website/releases/tag/v1.0.4`
- Website: `https://r766746.github.io/vesper-website/`
- Direct APK: `https://github.com/R766746/vesper-website/releases/latest/download/app-release.apk`
- Play application ID: `studio.vesper.player`
- Kotlin namespace/source packages: `com.nova.iptv` (intentionally unchanged)
- Version name: `1.0.4`
- Version code: `4`
- Minimum SDK: `26` (Android 8.0)
- Published APK target/compile SDK: `35` (unreleased source now uses `36`)
- Android source commit: `81bbe79`
- Website changelog commit: `6343d46`
- Website release-workflow fix: `1ac8396`

Release integrity:

| Item | Value |
|---|---|
| APK file | `app-release.apk` |
| APK size | `6,887,853` bytes |
| APK SHA-256 | `c14178bf604258917ec382ddad84471ce535fb6d5c4065e9aa0ba0a29f6a7197` |
| AAB file | `app-release.aab` |
| AAB size | `11,986,940` bytes |
| AAB SHA-256 | `f932391581c3b3ad2fbd9b83d6c3f832cc50f039c67d712c7491ca3f59d85a0a` |
| Signing certificate SHA-256 | `1f7ab4e6797220a05facc0d5551a49647bdabc8e5445c9c9ec7a612f34be2162` |

Only these two assets are attached to the public GitHub release:

- `app-release.apk`
- `SHA256SUMS.txt`

The signed AAB is intentionally local because it is for Play Console upload,
not direct installation. Signing credentials and the keystore are also local
only and must never be committed, uploaded, printed, or pasted into logs.

Previous stable release v1.0.3 remains in GitHub release history. Its public APK
and checksum are archived under `app/release/archive/v1.0.3`; the AAB was never
public and is not present in that archive.

## 3. Local release artifacts

Final verified files:

```text
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\app-release.apk
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\app-release.aab
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\SHA256SUMS.txt
```

Prior local artifacts are preserved under:

```text
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\archive\v1.0.0\
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\archive\v1.0.2\
C:\Users\Raja\Documents\GitHub\NovaIptv\app\release\archive\v1.0.3\
```

APK, AAB, checksum output, `keystore.properties`, and keystore files are
ignored. They will not appear in GitHub source history. This is intentional.

## 4. Release signing configuration

`app/build.gradle.kts` reads release signing from either the ignored root file
`keystore.properties` or `VESPER_*` environment variables. It enables Android
APK signing schemes v1, v2, v3, and v4.

Local property names:

```properties
storeFile=C:/path/to/vesper-release.jks
storePassword=REDACTED
keyAlias=REDACTED
keyPassword=REDACTED
```

Environment alternatives:

```text
VESPER_KEYSTORE_PATH
VESPER_KEYSTORE_PASSWORD
VESPER_KEY_ALIAS
VESPER_KEY_PASSWORD
```

Use `keystore.properties.example` as the safe template. Commit the example,
never the real file. Commit `54c5ebd` made quoted Windows paths and ordinary
backslash paths work correctly. This fixed the signed release build error.

The established production certificate fingerprint above must remain stable.
If a new APK has a different certificate, stop: existing users would not be
able to install it as an update.

## 5. Repeatable Android build and verification

Known working local tools:

```text
JDK 21: C:\Users\Raja\.jdks\jdk-21.0.12.1+1
Android SDK: C:\Users\Raja\AppData\Local\Android\Sdk
Build tools used for verification: 36.0.0
Project Gradle cache: C:\Users\Raja\Documents\GitHub\NovaIptv\.gradle
```

Build from a clean, pushed `main` commit:

```powershell
$env:JAVA_HOME='C:\Users\Raja\.jdks\jdk-21.0.12.1+1'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
$env:GRADLE_USER_HOME='C:\Users\Raja\Documents\GitHub\NovaIptv\.gradle'
.\gradlew.bat clean :app:testDebugUnitTest :app:assembleRelease :app:bundleRelease
```

If Windows locks `app/build/intermediates/lint-cache`, run
`.\gradlew.bat --stop` and retry. Do not broadly delete repositories or user
directories.

Generated files:

```text
app\build\outputs\apk\release\app-release.apk
app\build\outputs\bundle\release\app-release.aab
```

Verify the APK:

```powershell
.\scripts\verify-release.ps1 `
  -ApkPath .\app\build\outputs\apk\release\app-release.apk
```

The script verifies package, version name/code, APK signature, production
certificate fingerprint, and SHA-256, then writes `SHA256SUMS.txt` beside the
APK. Do not publish if any check fails.

For the AAB, use `jarsigner -verify` for archive signature integrity and
`keytool -printcert -jarfile` for the exact certificate fingerprint.
`jarsigner -strict` reports the normal self-signed Android upload certificate
as an untrusted PKIX chain; that trust warning is not an integrity failure.
Fingerprint mismatch is a real failure.

The final v1.0.4 clean build passed:

- `testDebugUnitTest`
- release compilation and R8 shrinking
- release lint vital analysis
- `assembleRelease`
- `bundleRelease`
- APK package/version/signature verification
- AAB signature integrity and fingerprint verification

v1.0.2 device installation smoke test on 30 August 2026:

- Installed the verified release APK with `adb install -r --no-streaming` on a
  Mi TV and a Stream TV Soundbar; update installation succeeded on both and
  preserved existing app data.
- Both devices reported package `com.nova.iptv`, version `1.0.2`, version code
  `2`, and launcher activity `com.nova.iptv/.MainActivity`.
- Vesper launched successfully on both devices, remained running, and was
  confirmed as the resumed/visible foreground activity. Device serial numbers
  are intentionally not stored in source control.

v1.0.3 compatibility smoke test on 31 August 2026:

- A Motorola Razr 2025 resolved the standard `LAUNCHER` activity, installed
  version `1.0.3` (3), launched successfully, and remained foreground.
- A Mi TV resolved `LEANBACK_LAUNCHER`, installed the same production-signed
  APK, launched successfully, and remained foreground.

v1.0.4 installation on 2 September 2026:

- The exact public APK was downloaded and matched the local verified SHA-256.
- `adb install -r --no-streaming` succeeded on the Stream TV Soundbar.
- The app was intentionally not launched or tested afterward, per user request.

## 6. Public website architecture

The site is deliberately a small static GitHub Pages project: semantic HTML,
one CSS file, one JavaScript file, and no runtime framework or dependency
bundle. Keep this architecture unless the user explicitly requests a larger
application.

Important files in `vesper-website`:

```text
index.html                 landing page and download state
privacy.html               privacy policy
terms.html                 terms
changelog.html             release history
404.html                   error page
assets/style.css           complete visual system and responsive layout
assets/site.js             navigation and verified-release discovery
.github/workflows/pages.yml
.github/workflows/lighthouse.yml
.htmlvalidate.json
lhci.config.js
RELEASE_CHECKLIST.md
```

`assets/site.js` checks `latest-release.json` and the public GitHub Releases
API. It requires a stable release with an asset named exactly
`app-release.apk`. Withdrawn tags `v1.0.0` and `v1.0.1` are explicitly blocked,
so the site fails safely instead of offering an obsolete APK. It also exposes
the checksum asset when available.

The Pages workflow generates `latest-release.json` from GitHub Releases during
deployment. GitHub's `github-pages` environment permits deployments from
`main`, not release tag refs. Commit `1ac8396` therefore makes release events
dispatch `pages.yml` on `main`, while ordinary `main` pushes deploy directly.

Historical caveat: v1.0.2 was tagged before `1ac8396`, so re-editing that old
release uses the workflow frozen at tag commit `892510d` and leaves a red
release-event run in Actions. This does not affect the live site. The `main`
Pages run and Lighthouse run both passed, and future tags created from current
`main` inherit the corrected dispatcher. Do not move the published v1.0.2 tag
just to erase historical Actions output.

## 7. Website validation and live checks

Before pushing website changes:

```powershell
npx.cmd --yes `
  --cache C:\Users\Raja\Documents\GitHub\NovaIptv\.gradle\site-npm-cache `
  html-validate@9.7.1 `
  index.html privacy.html terms.html changelog.html 404.html
```

GitHub Actions must show both of these green for a website `main` push:

- `Deploy site to GitHub Pages`
- `Lighthouse CI`

After a release, verify all of the following:

1. `/releases/latest` reports the intended stable tag.
2. It contains exactly `app-release.apk` and `SHA256SUMS.txt`.
3. `https://r766746.github.io/vesper-website/latest-release.json` reports the
   intended tag and assets.
4. The live changelog contains the version.
5. Download the public APK and compare its SHA-256 with the local verified APK.

These checks passed for v1.0.4. A fresh download was `6,887,853` bytes and
matched SHA-256
`c14178bf604258917ec382ddad84471ce535fb6d5c4065e9aa0ba0a29f6a7197`.

## 8. Safe GitHub release procedure

`gh` was not installed during the v1.0.2/v1.0.3/v1.0.4 releases. GitHub's REST API was used
with the existing Git credential manager. Never display the credential output
or authorization header.

Safe publication sequence:

1. Confirm Android and website `main` are clean and synchronized.
2. Increment `versionCode` and make `versionName` match the planned tag.
3. Clean-build APK and AAB from the exact pushed Android commit.
4. Run all APK/AAB verification and create the checksum.
5. Preserve previous local artifacts, then copy final files to `app/release`.
6. Update and validate the website changelog; push website `main`.
7. Check that the release tag does not already exist.
8. Create the GitHub release as a **draft**.
9. Upload only `app-release.apk` and `SHA256SUMS.txt`.
10. Query the draft and verify exact asset names, sizes, and uploaded state.
11. Publish only after both assets pass those checks.
12. Wait for Pages and Lighthouse, then download and hash the live APK.

If upload verification fails, leave the release as a draft. Never publish an
empty release, a debug APK, an unsigned APK, or an APK with a different signer.
The AAB stays local for Play Console unless the user explicitly requests a
different secure delivery method.

## 9. Product and implementation map

Vesper is an Android TV IPTV **player**, not a content provider. It ships no
channels or sample streams. The Play application ID is `studio.vesper.player`; the
internal Kotlin namespace remains `com.nova.iptv` even though the
product branding is Vesper.

Stack: single-activity Kotlin/Compose, `androidx.tv`, Media3 ExoPlayer, Hilt,
Room, Paging 3, DataStore, OkHttp, and WorkManager.

```text
app/src/main/java/com/nova/iptv/ui/       TV screens and focus behavior
app/src/main/java/com/nova/iptv/domain/   models and use cases
app/src/main/java/com/nova/iptv/data/     playlist, EPG, DB, player, recording
app/src/main/java/com/nova/iptv/di/       dependency injection
app/src/main/java/com/nova/iptv/nav/      navigation and focus helpers
app/schemas/                              committed Room schemas (current DB v9)
```

Read these before modifying their areas:

- `PLAYER_IMPL_PLAN.md`: fragile preview/fullscreen decoder handoff and seek
  behavior.
- `PERFORMANCE.md`: decoder and low-memory limits.
- `MANUAL_QA.md`: TV/D-pad verification.
- `PRE_RELEASE_REVIEW.md` and `RELEASE_PLAN.md`: older audit/release context;
  prefer this handoff when facts conflict.
- `PROJECT_AUDIT_TODO.md`, `TODOS.md`, and `TEST_TODO.md`: remaining work;
  confirm each item still applies before implementing it.

Important non-regression rules retained from earlier work:

- Never write Xtream credentials into Room URLs; inject vault credentials at
  playback/EPG time.
- Never share mutable HTTP default request properties between preview,
  fullscreen, or multiview players.
- Do not clear the video surface while promoting preview to fullscreen.
- Do not stop the live player on Back; demote it to preview when appropriate.
- Avoid persistent state writes on every D-pad focus movement; this previously
  caused Home recomposition and input ANRs.
- Keep paged poster access through `items[index]`, not `peek()`, so Paging can
  load beyond the initial window.
- Preserve every Room migration through `8 -> 9` and all committed schema files
  through `9.json`.
- Official OpenSubtitles API only; do not scrape subtitle sites.
- Never embed TMDB/OpenSubtitles/signing secrets in committed source.
- Android Auto Backup remains disabled for the database containing user data.

## 10. What is cloud vs local

Cloud/public:

- Android and website source on GitHub `main`.
- Static website on GitHub Pages.
- v1.0.4 release page, verified APK, and checksum.
- Website changelog, legal pages, and release automation.

Local only by design:

- Production keystore.
- `keystore.properties` and signing passwords.
- Signed AAB for Play Console.
- Local copy of the signed APK/checksum.
- Archived old local release artifacts.
- `local.properties` and API keys.

## 11. Updating this memory

After material work:

1. Replace current commit/version/checksum facts; do not merely append a
   conflicting note.
2. Record validation actually performed, not intended validation.
3. Keep secrets and private credential paths out of this file.
4. Update the cloud-vs-local distinction if publication behavior changes.
5. Commit and push this file with, or immediately after, the related changes.

For a new AI session, the user can say:

> Read `AGENT_HANDOFF.md` completely, verify both repositories, and continue
> from the current state. Do not expose or commit any signing/API credentials.
