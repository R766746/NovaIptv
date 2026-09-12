# Retry identity and Stalker loopback fixes — 2026-09-12

Base: `633c84a830c65ea006875ad3b1b16d0cbf1673fb` (contains recovery fix `a7bb9eb`).
Delivery branch: `arena/01a095b5-novaiptv`.

## Implemented

### Retry follows the requested target, including a failed first bind

`PlayerViewModel.retry()` now captures the requested PlayTarget and resolves its channel/playlist through a small, testable `PlayerRetryPolicy`. It never chooses a source from `PlayerUiState.channel`, which can be null or refer to a previous successful channel after binding fails.

- Stalker: invalidate the selected source's caches and rerun full bind on the requested target.
- Other source types and direct/local/VOD/recording targets: preserve normal player Retry.
- Deleted/unavailable sources or lookup errors: show an existing safe localized error rather than replay an old target.
- A bind generation, cancelled retry job and a post-lookup currentness check prevent an obsolete lookup from overriding a newer bind or reopening a dismissed player.
- Leaving the player cancels pending binding/retry work.
- Authentication Result failures now use `getOrThrow`, preserving CancellationException instead of wrapping it as an ordinary auth error.

### Final Stalker links reject loopback consistently

`StalkerPortalClient.isValidResolvedStreamUrl` delegates to `StalkerStreamUrlPolicy`, which uses the existing OkHttp parser. This aligns host normalization and port/scheme validation with the HTTP stack instead of relying on Java URI's bracketed IPv6 strings.

Rejected:
- `localhost`, trailing-dot/case/encoded variants and `.localhost` names.
- All canonical IPv4 127/8 loopback addresses.
- Compressed/expanded IPv6 loopback and IPv4-mapped loopback.
- Wildcard placeholders (`0.0.0.0`, `::`).
- Ambiguous numeric hosts, including short/integer/octal/hex IPv4 spellings. Require canonical dotted decimal instead of depending on platform-specific interpretation.
- Missing hosts, unsupported schemes, invalid ports and unstripped commands.

Allowed: ordinary HTTP(S) provider URLs, canonical private IPv4, private/public IPv6 and legitimate LAN hostnames. Validation performs no DNS lookup. It is a literal-host correctness policy, not a DNS-rebinding/redirect security boundary.

## Regression coverage added

`PlayerRetryPolicyTest` — 11 methods:
- First failed bind without any successful channel.
- Failed switch from Xtream to Stalker.
- Distinct Stalker accounts select the requested source for invalidation.
- Direct stream/local/VOD/series/recording retry preservation.
- M3U/FILE/XTREAM/ONE_STREAM retry preservation.
- Deleted sources and lookup failure handling.
- Already obsolete Retry.
- New binding while lookup is suspended (including same-target generation changes).
- Leaving during a failing lookup.
- Cancellation propagation.

`StalkerStreamUrlPolicyTest` — 6 methods with multiple URL fixtures:
- Hostname localhost spellings.
- Complete IPv4 loopback range examples.
- Bracketed/expanded/mapped IPv6 loopback.
- Ambiguous numeric forms and wildcard placeholders.
- Malformed HTTP URLs/ports and command strings.
- Valid external and private-LAN addresses.

The URL-policy tests directly exercise the function used by create_link validation. Retry tests exercise the policy invoked by the ViewModel with suspended fake lookups; they are not full Compose/Media3 device tests.

## Verification

- `git diff --check`: passed before commit.
- Attempted local targeted tests:
  ```bash
  bash gradlew :app:testDebugUnitTest \
    --tests 'com.nova.iptv.player.PlayerRetryPolicyTest' \
    --tests 'com.nova.iptv.playlist.StalkerStreamUrlPolicyTest' --stacktrace
  ```
  **Blocked before compilation:** JAVA_HOME is not set and java is not installed. Maven and Android SDK download endpoints also fail TLS connection from this sandbox. No local test/lint/assemble success is claimed.
- GitHub Actions verification completed on `7a76f59`; build/JVM/lint succeeded, but emulator UI tests have five failures. Exact results follow below.

Recommended Android-capable verification:
```bash
./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin
./gradlew :app:testDebugUnitTest --rerun-tasks
./gradlew :app:lintDebug :app:assembleDebug
```
On a disposable TV/emulator: fail the first Stalker bind, restore service and press Retry; repeat after playing another source. Confirm that rapid channel switching/leaving during Retry never reopens an old target. Confirm real provider/LAN URL acceptance.

## Scope and repository hygiene

No Room/schema changes, stored credentials, APK publication, release assets or changes to `consolidated-project-audit`. The reviewed branch was fast-forwarded onto the fixed Arena branch before editing, avoiding duplicate implementations.

Earlier untracked review drafts were archived outside Git at `/home/user/review-history/`; this document is the current cloud handoff. Do not treat older draft findings as current implementation status.

Out of scope: moving all Stalker resolution into a shared preview/multiview/recording service, DNS-based destination restrictions, and redesigning automatic Media3 reconnect. The existing bounded session/link recovery remains in place.

### Cloud verification follow-up

PR: https://github.com/R766746/NovaIptv/pull/2

Run `34715831602` on source commit `22a6390` reached both Android runners, but failed before compilation because `./gradlew` was not executable (exit 126 / Permission denied). Fixed the inherited Git file mode from 100644 to 100755; no wrapper contents changed. This was an infrastructure failure, not a test result. A rerun is required.

Run `34715996990` on `7e16983` successfully compiled the updated debug Kotlin sources. The overall assemble step failed at `compileBenchmarkKotlin`: the inherited `BenchmarkCatalogReceiver` constructed `PlaylistEntity` without the required `enabled` and `sortOrder` fields introduced by source management. Added `enabled = true`, `sortOrder = 0` for the deterministic seeded source, without changing the database schema. This failure prevented that job's JVM-test/lint steps from running; no pass is claimed for them yet.

### Final cloud results — source commit 7a76f59

Run: https://github.com/R766746/NovaIptv/actions/runs/34716602357

The **verify** job succeeded. I inspected the runner output, not just the job exit status:

| Command | Runner result |
|---|---|
| `./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease --no-parallel --stacktrace` | BUILD SUCCESSFUL in 19m 1s; 145 actionable tasks, 134 executed / 11 from cache |
| `./gradlew testDebugUnitTest --stacktrace` | BUILD SUCCESSFUL in 1m 4s; `:app:testDebugUnitTest` executed (not skipped/up-to-date); 31 actionable tasks, 9 executed / 22 up-to-date |
| `./gradlew lintDebug --stacktrace` | BUILD SUCCESSFUL in 2m 11s; 31 actionable tasks, 8 executed / 1 from cache / 22 up-to-date |

Those counts are **Gradle tasks**, not test case counts. The successful JVM suite includes the two new test classes; no numerical JVM pass count is asserted from annotation counts. Compiler deprecation warnings remain. Release assembly was unsigned because release signing was not configured; this is not a signed release publication.

The runner uploaded JUnit/HTML/lint reports:
https://github.com/R766746/NovaIptv/actions/runs/34716602357/artifacts/10305066150

The **instrumentation** job failed: 31 emulator tests ran with these five failures (26 passed):
- `GuideDpadTest.guideStartsFocusedAndShowsProgrammeMetadataAndEmptyRows` — focused assertion.
- `GuideDpadTest.returningFromWatchLiveRestoresTheSameProgrammeCell` — focused assertion.
- `HomeAndNavTest.homeShowsThreePanesAndCategories` — component not displayed.
- `HomeAndNavTest.exitPopupTrapsFocusAndBackChoosesStay` — focused assertion.
- `SettingsDpadTest.everySectionLabelIsReachable` — component not displayed.

These failures reproduced in runs `34715996990` and `34716602357` on the existing API-30 Pixel 2 emulator configuration. The tests and their Guide/Home/Settings UI implementations were not changed by this fix. A pre-patch baseline run was not performed, so this is not a claim of formally established pre-existing failures. Investigate TV-vs-phone display/input assumptions and the relevant UI focus paths separately; no assertions were weakened or skipped.

**Overall CI is not green.** The requested Retry/loopback fixes, compilation, full configured JVM suite, and lint are verified; full device/regression sign-off remains blocked on those five UI failures.

The final documentation-only update records these results and uses `[skip ci]` to avoid rerunning the same application code solely for report text. It changes neither the tested sources nor tests/build configuration. All pass/fail statements above refer explicitly to `7a76f59`, not to an untested source revision.
