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
- Manual date/time recording with searchable channel selection and background start after Vesper exits

## Current improvement slice

DVR 2.0 daily/weekly recurring rules are implemented on
`app-improvement-dvr-recurring` and await device verification. The verified
rollback point is manual-DVR commit `85654ba`. Series recording remains a
separate EPG-driven slice so schedule matching can be reviewed and tested
independently.

## Next app work, in order

1. Field-test daily/weekly recurring recording rules.
2. Add EPG-driven series recording after recurring rules pass.
3. Improve recording failure visibility and retry actions; this likely needs a Room migration to retain failure reasons.
4. Add per-channel EPG offsets and improve programme artwork/matching.
5. Design local timeshift as a separate storage subsystem with quotas, crash cleanup, removable-storage handling, and recording/multiview resource limits.
6. Add locale-ready resources and the first translated language after the English UI is fully string-backed.
7. Consider encrypted user-controlled sync and Stalker/MAC support only after demand and support costs are clear.

## Separate release work

- Upload version `1.0.5 (5)` to Play Internal testing when convenient; its signed AAB passed the local release pipeline.
- Finish Play closed-testing setup and the required tester period later.
- Configure Play subscriptions and RevenueCat only when paid access work resumes.
