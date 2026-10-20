# TV guide release readiness

> **Final Guide regression template.** The Guide was implemented and field-tested after this file
> was created, but its boxes were not maintained. Unchecked does not mean unimplemented. Use
> `STATUS.md` and `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md` for current work, then complete this
> checklist against the final release candidate.

The next public APK is blocked until every gate in this document passes. Building a local debug APK is allowed for validation; changing the version, producing the signed release artifact, tagging, or publishing is not.

## Recommendation review

The Arena.ai report correctly identified the release-critical problems in the old guide: mismatched timeline geometry, one programme query per channel, timed full reloads, a silent 160-channel cap, weak remote navigation, a non-reactive preview, unreachable EPG assignment for empty rows, incomplete reminder actions, stale catch-up flags, and discarded XMLTV metadata.

The implementation follows those recommendations with two deliberate scope decisions:

- Series recording is not a guide correctness requirement. NOVA supports a state-aware single-program recording workflow; series rules need their own conflict, identity, cancellation, and retention design and remain a later recording feature.
- Video-behind-guide, numeric channel entry, and genre coloring are optional differentiators. They are not required for a complete, reliable first TV guide.

## Implemented

- One reactive Room query loads the selected playlist/group/favorites time window. There is no per-row query loop, 30-second database reload, or channel cap.
- Channel groups and Favorites are selectable, persisted, and filtered for hidden/parentally locked content.
- Header cells, programme cells, grid bands, and the now line share the same channel-column and weighted timeline geometry.
- D-pad focus, Channel Up/Down row stepping, hour/day movement, and Jump to Now are separate actions.
- Empty EPG rows show a focusable placeholder; long OK/Menu opens manual XMLTV assignment and refreshes EPG afterward.
- The preview follows the focused channel after a debounce and respects Preview and Autoplay Preview settings.
- Guide search covers programme titles from seven days back through seven days ahead and jumps to the selected programme.
- Programme details include subtitle, episode, rating, multiple categories, description, recording state, reminder, live viewing, catch-up, favorite, and EPG assignment actions.
- Catch-up availability is calculated at display time from channel capability and retention days; expired items cannot be launched.
- Reminders use unique persistent work and their notifications open the programme or start the channel with a Watch now action.
- XMLTV ingestion streams parser batches through a bounded coroutine channel, retains richer metadata, and preserves the last good cache on failed imports.
- Database migration 4 to 5 preserves existing programme rows and backfills category metadata.
- The guide exposes EPG match coverage, last successful ingestion time, manual refresh, and current refresh state.

## Automated gates

- [x] Debug Kotlin compilation
- [x] Unit tests
- [x] Android-test source compilation
- [x] Android lint
- [x] Room schema 5 exported and migration test added
- [x] Instrumented migration test run on Android TV emulator and connected TV target
- [x] Guide Compose test verifies initial focus, empty rows, and rich programme details on both TV targets
- [x] Complete seven-test connected Android suite passes on both TV targets
- [x] Debug APK assembled and cold-launched on the Android TV emulator

## TV/device gates

These are release blockers because JVM and lint checks cannot validate focus geometry, decoder behavior, notifications, or provider-specific streams.

- [ ] D-pad traversal never traps focus across filters, controls, channel rows, programme cells, dialogs, and search results.
- [ ] Channel Up/Down changes the selected row without changing the time window.
- [ ] Header, programme blocks, half-hour grid, and now line remain aligned at every supported EPG row height and window length.
- [ ] A large playlist displays channels beyond row 160 without ANR or unbounded memory growth.
- [ ] Groups, Favorites, hidden channels, and parental filtering update correctly.
- [ ] Empty rows can play live and open manual EPG assignment.
- [ ] Preview follows rapid focus changes, debounces correctly, respects autoplay, hands off to fullscreen, and releases on exit.
- [ ] Search opens with usable text input, returns results, and jumps to the correct date/channel/programme.
- [ ] Manual and scheduled EPG refresh show progress; a failed refresh leaves the last good guide intact.
- [ ] XML, XML.GZ, shifted-time, multi-category, subtitle, episode, and rating feeds display correctly.
- [ ] Recording success, conflict, insufficient-space, and already-scheduled states are clear.
- [ ] Reminder notification content tap and Watch now work from cold and warm app states.
- [ ] Catch-up launches only for provider-enabled, unexpired programmes and uses the provider's expected URL format.
- [ ] Back exits dialogs/search first and returns to the expected previous screen.

Only after all unchecked gates pass should the project version be advanced and the signed release workflow run.
