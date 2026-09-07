# Vesper current status — 2026-09-07

This is the living work list. Older audit and planning files are historical evidence and may describe work that is already complete.

> Device-test safety: never run `connectedDebugAndroidTest` on a field-test TV
> that contains user configuration. Gradle removes the debug target package
> during cleanup, which can clear that package's sandbox. Use an emulator or a
> disposable test device; normal `adb install -r` preserves field-test data.

## Recoverable Play baseline

- Branch: `play-store-foundation`
- Play identity: `studio.vesper.player`
- Current internal-test candidate: `1.0.5 (5)`
- Latest working baseline: `play-store-foundation-v1.0.5-dvr-series-safe` at `6961de6`
- Earlier Play baseline: `play-store-foundation-v1.0.4-safe` at `2284cc9`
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
- Daily and weekly recurring recordings, including pause/resume/delete and background rollover
- EPG-driven series recordings, including Guide scheduling and rule pause/resume/delete

## Current improvement slice

Recording failure explanations and safe retry are being implemented on
`app-improvement-dvr-failure-recovery`. Room stores only fixed failure codes,
never provider URLs or raw exception messages. A failed recording can be retried
only while its programme window remains open; encrypted streams remain non-retryable.
The verified rollback point is series-DVR commit `6961de6`.

## Next app work, in order

1. Field-test recording failure explanations and Retry while a programme is still live.
2. Add per-channel EPG offsets and improve programme artwork/matching.
3. Design local timeshift as a separate storage subsystem with quotas, crash cleanup, removable-storage handling, and recording/multiview resource limits.
4. Add locale-ready resources and the first translated language after the English UI is fully string-backed.
5. Consider encrypted user-controlled sync and Stalker/MAC support only after demand and support costs are clear.

## Separate release work

- Upload version `1.0.5 (5)` to Play Internal testing when convenient; its signed AAB passed the local release pipeline.
- Finish Play closed-testing setup and the required tester period later.
- Configure Play subscriptions and RevenueCat only when paid access work resumes.
