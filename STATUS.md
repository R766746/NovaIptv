# Vesper current status — 2026-09-07

This is the living work list. Older audit and planning files are historical evidence and may describe work that is already complete.

## Recoverable Play baseline

- Branch: `play-store-foundation`
- Commit: `2284cc9`
- Play identity: `studio.vesper.player`
- Internal-test version installed on three devices: `1.0.4 (4)`
- Monetization enforcement remains disabled; Play products and RevenueCat configuration are intentionally postponed.

## Field-verified app work

- Four-tile multiview, including optimized lower-quality feed selection
- Background scheduled recording with the app closed
- Reminder notification delivery and reminder list
- Hidden-channel restore/editor flows
- Sleep timer, Last Channel, explicit PiP, and remote shortcuts
- Provider status plus advisory/manual connection limits

## Current improvement slice

Android TV Continue Watching is implemented on branch `app-improvement-watch-next`:

- opt-in and off by default;
- publishes unfinished movies and episodes only (never live channels);
- resumes playback from the saved position;
- removes completed or cleared history entries;
- disables and clears launcher entries while parental controls are enabled;
- successfully publishes eligible entries into the Android TV provider on a Verizon Stream TV Soundbar;
- is not rendered by Verizon's carrier-curated launcher, matching the independent second-opinion review;
- still requires a Play-installed release test and a standard Google TV / Android TV launcher test before merging into the Play baseline.

Internal-test candidate `1.0.5 (5)` is built at
`app/build/outputs/bundle/release/app-release.aab`. Unit tests, debug lint,
release lint, R8, signing, and bundle generation pass. Monetization enforcement
remains disabled.

## Next app work, in order

1. Upload `1.0.5 (5)` to Play Internal testing, install it through Play on the Verizon device, then test on a standard Google TV / Android TV launcher. Merge the feature only after the standard-launcher test passes.
2. DVR 2.0 first slice: manual date/time recording, then recurring/series recording. Existing overlap detection and the combined reminder/recording list should be reused.
3. Improve recording failure visibility and retry actions; this likely needs a Room migration to retain failure reasons.
4. Add per-channel EPG offsets and improve programme artwork/matching.
5. Design local timeshift as a separate storage subsystem with quotas, crash cleanup, removable-storage handling, and recording/multiview resource limits.
6. Add locale-ready resources and the first translated language after the English UI is fully string-backed.
7. Consider encrypted user-controlled sync and Stalker/MAC support only after demand and support costs are clear.

## Separate release work

- Version code 5 is prepared on `app-improvement-watch-next`; the Play-tested baseline remains at version code 4 until this slice is accepted.
- Finish Play closed-testing setup and the required tester period later.
- Configure Play subscriptions and RevenueCat only when paid access work resumes.
