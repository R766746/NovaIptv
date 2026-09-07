# Vesper current status — 2026-09-07

This is the living work list. Older audit and planning files are historical evidence and may describe work that is already complete.

## Recoverable Play baseline

- Branch: `play-store-foundation`
- Play identity: `studio.vesper.player`
- Current internal-test candidate: `1.0.5 (5)`
- Previous working baseline: `play-store-foundation-v1.0.4-safe` at `2284cc9`
- Monetization enforcement remains disabled; Play products and RevenueCat configuration are intentionally postponed.

## Field-verified app work

- Four-tile multiview, including optimized lower-quality feed selection
- Background scheduled recording with the app closed
- Reminder notification delivery and reminder list
- Hidden-channel restore/editor flows
- Sleep timer, Last Channel, explicit PiP, and remote shortcuts
- Provider status plus advisory/manual connection limits
- Android TV Continue Watching on a standard Android TV stick; Verizon Stream TV accepts the provider rows but its carrier launcher does not render them

## Current improvement slice

DVR 2.0 is next. The first slice will add manual date/time recording while
reusing the existing recording scheduler, overlap protection, permissions, and
combined reminder/recording list. Recurring and series recording will follow
only after the manual flow is field-tested.

## Next app work, in order

1. DVR 2.0 first slice: manual date/time recording, then recurring/series recording. Existing overlap detection and the combined reminder/recording list should be reused.
2. Improve recording failure visibility and retry actions; this likely needs a Room migration to retain failure reasons.
3. Add per-channel EPG offsets and improve programme artwork/matching.
4. Design local timeshift as a separate storage subsystem with quotas, crash cleanup, removable-storage handling, and recording/multiview resource limits.
5. Add locale-ready resources and the first translated language after the English UI is fully string-backed.
6. Consider encrypted user-controlled sync and Stalker/MAC support only after demand and support costs are clear.

## Separate release work

- Upload version `1.0.5 (5)` to Play Internal testing when convenient; its signed AAB passed the local release pipeline.
- Finish Play closed-testing setup and the required tester period later.
- Configure Play subscriptions and RevenueCat only when paid access work resumes.
