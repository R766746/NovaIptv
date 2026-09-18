# NovaIptv — Cross-Device Architectural Audit

**Date:** 2026-09-18
**Branch audited:** `arena/01a0b5a5-novaiptv` @ `1867a7d` (branched from `main`)
**Scope:** 185 Kotlin files / ~35k LOC, `app/` module

---

## 0. Scope correction — read this first

The brief describes a codebase that does not match this checkout. Before accepting any finding below, note the following verified discrepancies:

| Brief claims | Reality at `1867a7d` |
|---|---|
| Commit `a995e96` | **Does not exist.** `git cat-file -t a995e96` → `fatal: Not a valid object name`. HEAD is `1867a7d`, and `a995e96` is not among the 54 refs on `origin`. |
| `StreamCacheManager` (Local Timeshift) | **No such file or symbol.** Zero matches across `app/src`. |
| `SyncMediaSource` (PTS Sync) | **No such file or symbol.** Zero matches. No custom `MediaSource` subclass exists anywhere; the app uses stock `DefaultMediaSourceFactory`. |
| `StreamResolver.kt` dual-stripe Mutex | **No such file.** There are 4 files using `Mutex`, none named `StreamResolver`, and none implementing a striped-lock scheme. |
| "Global Voice Search" | Not implemented as a global feature. The only voice affordance is a single `RecognizerIntent` launcher in `SearchScreen.kt:109` inside the search screen. |
| Timeshift implemented | Only **stubs**. `PlayerViewModel.showTimeshiftUnavailable()` and string `player_no_timeshift` exist; there is no timeshift buffer, no cache writer, no seekable live window. |
| Multi-View | **This one is real** — `ui/multiview/MultiViewScreen.kt` (777 LOC) + `PlayerBudget` + `MultiViewPlaybackPolicy`. |

**Conclusion:** the "massive phase" (Timeshift, PTS Sync, Global Voice Search) is **not in this repository**. It is either on an unpushed local branch, in a different repo, or was never committed. Multi-View and keyboard/D-pad handling *are* present.

I audited what actually exists. Sections referencing non-existent components are answered as "component absent — here is the real risk in the adjacent code that does exist."

---

## 1. Cross-Device & Touch Compatibility

### 1.1 🔴 CRITICAL — The app is hard-locked to landscape. Phones cannot use it in portrait.

`app/src/main/AndroidManifest.xml:67`

```xml
android:screenOrientation="sensorLandscape"
```

Every phone and tablet is forced into landscape for the entire app — Home, Settings, Guide, Add Playlist, everything. This alone disqualifies the app as a "mobile/tablet" product. It also conflicts with `resizeableActivity="true"` and will be flagged in Play Console's large-screen quality checks.

**Fix** — orientation must be per-screen, not per-app. Remove the manifest lock and pin only the player:

```xml
<!-- AndroidManifest.xml -->
<activity
    android:name=".MainActivity"
    android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboard|keyboardHidden|navigation|uiMode"
    android:resizeableActivity="true"
    android:supportsPictureInPicture="true"
    android:theme="@style/Theme.NovaIptv">
    <!-- no android:screenOrientation -->
```

```kotlin
// New: ui/util/OrientationEffect.kt
@Composable
fun LockLandscape() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(Unit) {
        val previous = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = previous }
    }
}
```

Call `LockLandscape()` at the top of `PlayerRoute` and `MultiViewRoute` only. Leave everything else free.

### 1.2 🔴 CRITICAL — Zero responsive-layout logic exists.

```
grep -rn "WindowSizeClass|LocalConfiguration|screenWidthDp" app/src/main → 0 matches
```

There is no `WindowSizeClass`, no `LocalConfiguration`, no breakpoint anywhere. `material3-window-size-class` is not even a declared dependency in `gradle/libs.versions.toml`. Layouts are hardcoded to 10-foot geometry:

- `HomeScreen.kt:638` — `Modifier.weight(0.44f)` channel list beside a preview pane. On a 360dp phone this is a ~158dp-wide list.
- `HomeScreen.kt:1880` — `GlassPanel(Modifier.width(480.dp).height(360.dp))` — a fixed 480dp dialog overflows every phone in portrait and most in landscape.
- `PlayerScreen.kt:1036` — `GlassPanel(Modifier.width(520.dp))` — same problem, worse.
- `GuideScreen.kt:408` — `.height(34.dp)` fixed EPG rows; no density/compact adaptation.

**Fix** — add the dependency and a single app-level form-factor signal:

```toml
# gradle/libs.versions.toml
compose-material3-window-size = { group = "androidx.compose.material3", name = "material3-window-size-class" }
```

```kotlin
// New: ui/layout/FormFactor.kt
enum class FormFactor { TV, COMPACT, MEDIUM, EXPANDED }

val LocalFormFactor = staticCompositionLocalOf { FormFactor.TV }

@Composable
fun rememberFormFactor(activity: Activity): FormFactor {
    val isTv = remember {
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            (activity.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager)
                .currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }
    if (isTv) return FormFactor.TV
    val size = calculateWindowSizeClass(activity)
    return when (size.widthSizeClass) {
        WindowWidthSizeClass.Compact -> FormFactor.COMPACT
        WindowWidthSizeClass.Medium  -> FormFactor.MEDIUM
        else -> FormFactor.EXPANDED
    }
}
```

Then make the fixed panels adaptive:

```kotlin
// PlayerScreen.kt:1036 and HomeScreen.kt:1880
val panelWidth = when (LocalFormFactor.current) {
    FormFactor.COMPACT -> Modifier.fillMaxWidth(0.95f)
    FormFactor.MEDIUM  -> Modifier.width(440.dp)
    else               -> Modifier.width(520.dp)
}
GlassPanel(panelWidth) { /* … */ }
```

And collapse the Home split-pane below MEDIUM:

```kotlin
// HomeScreen.kt ~line 630
if (LocalFormFactor.current == FormFactor.COMPACT) {
    ChannelList(..., modifier = Modifier.fillMaxSize())   // preview pane hidden
} else {
    Row {
        ChannelList(..., modifier = Modifier.weight(0.44f).fillMaxHeight())
        PreviewPane(..., modifier = Modifier.weight(0.56f))
    }
}
```

Hiding `PreviewPane` on compact is also a decoder win (see §2.1).

### 1.3 🟡 MODERATE — Component divergence is the *opposite* of what you assumed.

You asked whether you branch between `androidx.tv.material3` and `androidx.compose.material3`. You do not branch, but you also barely use either:

```
import androidx.tv.material3.Text            → 20 files
import androidx.tv.material3.Icon            →  5 files
import androidx.tv.material3.MaterialTheme   →  1 file
import androidx.compose.material3.*          →  0 files
```

No `androidx.tv.material3.Card`, `Button`, `Surface`, or `ListItem` is used anywhere. All interactive components are hand-rolled `Box`/`Row` + the custom `Modifier.dpadClickable` in `nav/FocusKit.kt:217`. So there are no TV-focusable nodes leaking into touch — because there are no Material components at all.

This is actually a defensible architecture (one component set, one focus model, no double-theming), and I would **not** recommend introducing `compose.material3` now. But it means you own accessibility, touch targets, and ripple semantics yourself — and you currently get them wrong (see §3.2).

### 1.4 🟢 GOOD — Touch input is *not* ignored.

Contrary to the brief's assumption, `dpadClickable` already handles both paradigms (`nav/FocusKit.kt:233-300`): a `clickable` for a11y/click semantics, `onKeyEvent` for D-pad OK/long-press, **and** a `pointerInput { detectTapGestures(onTap, onLongPress) }` block that explicitly requests focus before firing so a tapped card becomes the focus owner. `PlayerSeekUi.kt:86` adds `detectHorizontalDragGestures` for touch scrubbing.

One real bug: `dpadClickable` attaches **both** `clickable(onClick)` and `pointerInput { detectTapGestures(onTap) }`. On a touch device a single tap can be delivered by both paths → **double invocation** (double-zap, double-navigate, double-purchase).

**Fix** — make the two paths mutually exclusive:

```kotlin
// nav/FocusKit.kt:233
val isTouchDevice = LocalContext.current.packageManager
    .hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) &&
    !LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

Modifier
    .then(
        if (isTouchDevice) Modifier   // touch: gestures own the tap
        else Modifier.clickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            onClick = { runCatching { focusTarget.requestFocus() }; clickWithSound() },
        )
    )
    .focusRequester(focusTarget)
    .focusable(enabled, interaction)
    .onKeyEvent { /* unchanged */ }
    .then(
        if (!isTouchDevice) Modifier  // TV: key events own the click
        else Modifier.pointerInput(onClick, onLongPress) { detectTapGestures(...) }
    )
    .semantics(mergeDescendants = true) { role = Role.Button; onClick { onClick(); true } }
```

---

## 2. Media3 & ExoPlayer Pipeline

### 2.1 🟢 GOOD — Decoder ownership is the strongest part of this codebase.

`core/perf/PlayerBudget.kt` is a `@Singleton` state machine (`IDLE / FULLSCREEN / FULLSCREEN_PLUS_PREVIEW / MULTIVIEW`) with every mutator `@Synchronized`. It refuses fullscreen while multi-view is live and vice-versa, caps tiles at 4 on low-RAM (`LowRam.isLowRam`) and 9 otherwise. `PlayerManager.mainPlayer()` force-releases multi-view rather than over-allocating:

```kotlin
if (!budget.acquireFullscreen()) {
    releaseMultiView()
    check(budget.acquireFullscreen()) { "Fullscreen decoder budget unavailable" }
}
```

Release paths are thorough: `releaseMain()` does `stop() → clearVideoSurface() → clearMediaItems() → release()`, forgets the per-player OkHttp factory, and returns budget. `MainActivity.onStop()` releases preview + multi-view. Listeners are tracked in `IdentityHashMap` and detached. **No decoder leak found.**

### 2.2 🔴 CRITICAL — `check()` in `mainPlayer()` will crash the app.

`data/player/PlayerManager.kt:97`

```kotlin
check(budget.acquireFullscreen()) { "Fullscreen decoder budget unavailable" }
```

`check` throws `IllegalStateException`. `acquireFullscreen()` returns `false` when `mode == MULTIVIEW`. `releaseMultiView()` → `releaseMultiViewInternal(keepBudget = false)` → `budget.releaseMultiView()` only resets when `mode == MULTIVIEW`, so normally this holds. But `PlayerBudget` methods are `@Synchronized` on the *budget*, while `PlayerManager` has no lock at all — a multi-view teardown racing a Watch-Next deep link (`MainActivity.onNewIntent` → nav → `PlayerRoute` → `bind`) can interleave and throw. `mainPlayer()` is called from `play()`, `zap()`, and `attachablePlayer()` chains — all on the main thread, all uncaught.

**Fix** — degrade instead of dying:

```kotlin
private fun mainPlayer(kind: EngineKind): ExoPlayer {
    if (!budget.acquireFullscreen()) {
        releaseMultiView()
        if (!budget.acquireFullscreen()) {
            Timber.w("Decoder budget stuck in %s; forcing reset", budget.mode)
            budget.emergencyReleaseAll()      // already exists, currently unused
            check(budget.acquireFullscreen()) { "Decoder budget unrecoverable" }
        }
    }
    // …
}
```

`emergencyReleaseAll()` is defined in `PlayerBudget.kt:110` and **never called anywhere** — it was written for exactly this and left unwired.

### 2.3 🟠 MODERATE — Live retry runs on the main thread with unsynchronised maps.

`PlayerManager.kt:400-440`. `scheduleLiveRetry` reads/writes `liveRetryRunnables` and `liveRetryAttempts` (plain `IdentityHashMap`) from the main-thread `Handler`, but `cancelLiveRetry()` is called from `play()`, `zap()`, and `releaseMain()`, which are invoked from ViewModel coroutines that are *not* guaranteed main-dispatched (`viewModelScope` defaults to `Dispatchers.Main.immediate`, so mostly safe — but `PlayerManager` is a `@Singleton` also touched by `MainActivity.onStop()` and the Watch-Next path). Note `httpByPlayer` **is** correctly wrapped in `synchronized(...)` while these two are not — an inconsistency that reads like an oversight.

**Fix:**

```kotlin
private val retryLock = Any()
private val liveRetryAttempts = IdentityHashMap<ExoPlayer, Int>()
private val liveRetryRunnables = IdentityHashMap<ExoPlayer, Runnable>()

private fun scheduleLiveRetry(player: ExoPlayer, role: LivePlayerRole) {
    if (!isCurrentLivePlayer(player, role)) return
    val attempt = synchronized(retryLock) {
        if (liveRetryRunnables.containsKey(player)) return
        ((liveRetryAttempts[player] ?: 0) + 1).also { liveRetryAttempts[player] = it }
    }
    // …
    synchronized(retryLock) { liveRetryRunnables[player] = retry }
    retryHandler.postDelayed(retry, waitMs)
}
```

### 2.4 🟠 MODERATE — Retry gives up after 5 attempts and never resumes on network return.

`PlayerManager.kt:404` caps at 5 attempts (max backoff 10s → ~20s total) then sets `_error.value = "Live stream disconnected. Press Retry to reconnect."` and stops. This is the Wi-Fi↔mobile-data handover case from §5: a 30-second tunnel or an AP roam permanently kills playback and demands a manual button press.

Also note this string is **hardcoded English** while every sibling error correctly uses `context.getString(R.string.…)` — a localization regression.

**Fix** — register a network callback and auto-resume:

```kotlin
// PlayerManager
private val connectivity by lazy { context.getSystemService(ConnectivityManager::class.java) }
private var awaitingNetwork = false

private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
        if (!awaitingNetwork) return
        awaitingNetwork = false
        retryHandler.post {
            main?.let { p ->
                cancelLiveRetry(p)
                if (_target.value?.kind.equals("LIVE", true)) scheduleLiveRetry(p, LivePlayerRole.MAIN)
            }
        }
    }
}

init { connectivity.registerDefaultNetworkCallback(networkCallback) }

// in scheduleLiveRetry, replace the give-up branch:
if (attempt > 5) {
    liveRetryAttempts.remove(player)
    if (role == LivePlayerRole.MAIN) {
        awaitingNetwork = true
        _error.value = context.getString(R.string.player_error_live_disconnected)
    }
    return
}
```

`RecordingService.kt:63` already does exactly this for recordings — the pattern exists in the codebase, it just was not applied to playback.

### 2.5 🟢 GOOD — Tunneling is correctly gated; no mobile breakage.

`applyTunneling` (`PlayerManager.kt:932`) defaults **off** for both `liveTunneling` and `vodTunneling` (`AppSettings.kt:34,41`), is opt-in via settings, passes `kind = null` (→ disabled) for preview and multi-view players, and is wrapped in `runCatching`. It correctly uses `DefaultTrackSelector.Parameters.Builder().setTunnelingEnabled()` rather than the base `TrackSelectionParameters`, with a defensive `is` check for the non-`DefaultTrackSelector` case — this is the exact `ClassCastException` the brief worried about, and it is already handled.

### 2.6 🟢 GOOD — Audio focus.

`handleAudioFocus = true` for fullscreen/preview, explicitly `false` for multi-view tiles (`PlayerManager.kt:582`) so 4 tiles do not fight over focus. `setHandleAudioBecomingNoisy(true)` is set. ExoPlayer abandons focus on `release()`, and all paths release. Correct.

### 2.7 — Buffer management (`StreamCacheManager` absent)

No local timeshift cache exists, so no cache-related leak is possible. The `DefaultLoadControl` tuning in `loadControlFor()` is genuinely well-considered: preview gets 2–5s, multi-view uses `MultiViewPlaybackPolicy.bufferProfile(n)` with `setPrioritizeTimeOverSizeThresholds(true)`, and low-RAM live deliberately avoids starving to 2–5s. No ANR risk — no blocking I/O on the main thread in the player path.

**Note:** `preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)` (`PlayerManager.kt:900`) is applied to fullscreen VOD on *all* devices including low-RAM. Gate it:

```kotlin
if (role == PlayerRole.FULLSCREEN && kind == EngineKind.VOD && !LowRam.isLowRam) {
    player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)
}
```

---

## 3. TV & Mobile UI/UX Performance

### 3.1 🟠 MODERATE — One real focus trap in the player.

`PlayerScreen.kt:442-467`. The root `Box` is `.focusable()` with an `onPreviewKeyEvent` that returns `true` for DPAD_UP/DOWN when `state.isLive` (zap), and the fallback `else` branch calls `vm.bumpOverlay()`. Combined with `PlayerSeekUi.kt:171` also using `onPreviewKeyEvent` for LEFT/RIGHT, a user whose focus lands on the seek bar while `state.overlay == true` and `state.duration == 0` (still preparing) hits `PlayerScreen.kt:190`:

```kotlin
if (state.target == null || (state.seekable && state.duration <= 0L)) {
    return@PlayerScreen true      // swallows the key, no focus move, no action
}
```

LEFT/RIGHT are consumed and nothing happens — focus is stuck until the stream prepares. On a dead stream that is forever; only BACK escapes. The comment says this guards against remote key repeat racing the first frame, which is valid, but the swallow should be time-boxed.

**Fix:**

```kotlin
// PlayerScreen.kt — add a preparation deadline
var preparingSince by remember(state.target?.id) { mutableLongStateOf(SystemClock.uptimeMillis()) }
val preparingTooLong = SystemClock.uptimeMillis() - preparingSince > 4_000L

if (state.target == null || (state.seekable && state.duration <= 0L && !preparingTooLong)) {
    return@PlayerScreen true
}
// after 4s, fall through so D-pad resumes normal focus navigation
```

### 3.2 🔴 CRITICAL — Touch targets are below the 48dp minimum.

Every interactive control is hand-sized and several are under Material's 48dp / WCAG 2.5.5 floor:

| Component | File | Effective size |
|---|---|---|
| `PlayerControlIcon` (secondary) | `PlayerSeekUi.kt:150` | **46dp** |
| Seek bar hit area | `PlayerSeekUi.kt:63` | **28dp** tall |
| `FocusButton` | `Components.kt:704` | text + `vertical = 9.dp` ≈ **38dp** |
| Guide row | `GuideScreen.kt:408` | **34dp** |
| Multi-view tile badge | `MultiViewScreen.kt:128` | **23dp** |
| Home chrome row | `HomeLiveChrome.kt:229` | **38dp** |

On TV this is irrelevant (focus-driven). On a phone these are genuinely hard to hit and will fail an accessibility scan.

**Fix** — expand the *touch* area without changing the *visual* size, form-factor aware:

```kotlin
// New in FocusKit.kt
fun Modifier.touchTarget(min: Dp = 48.dp): Modifier = composed {
    if (LocalFormFactor.current == FormFactor.TV) this
    else this.sizeIn(minWidth = min, minHeight = min)
}
```

```kotlin
// PlayerSeekUi.kt:150
val diameter = if (primary) 58.dp else 46.dp
Box(
    modifier
        .size(diameter)
        .touchTarget()            // ← 48dp floor on touch, untouched on TV
        .onFocusChanged { focused = it.isFocused }
        // …
)

// PlayerSeekUi.kt:63 — seek bar
BoxWithConstraints(
    modifier
        .fillMaxWidth()
        .height(28.dp)
        .touchTarget(min = 48.dp)   // taller grab area, 4dp/8dp track still drawn inside
)
```

### 3.3 🟠 MODERATE — Whole-state copies force full-screen recomposition.

`PlayerUiState` has **40 fields** (`PlayerViewModel.kt:46-85`) in a single `MutableStateFlow`, and the position loop rewrites it 4× per second:

```kotlin
// PlayerViewModel.kt:840
_state.value = _state.value.copy(
    position = position, duration = duration,
    bufferedPosition = buffered, isBuffering = buffering,
)
```

`PlayerScreen` collects this one object, so every tick invalidates every composable reading `state` — including the 8 `PlayerControlIcon`s, the title block, and the channel logo, none of which depend on position. On a low-end TV this is a measurable 4 Hz recomposition storm behind live video.

**Fix** — split the high-frequency slice into its own flow:

```kotlin
// PlayerViewModel.kt
data class PlaybackProgress(
    val position: Long = 0, val duration: Long = 0,
    val bufferedPosition: Long = 0, val isBuffering: Boolean = false,
)

private val _progress = MutableStateFlow(PlaybackProgress())
val progress: StateFlow<PlaybackProgress> = _progress

private fun startPositionUpdates() {
    positionJob?.cancel()
    positionJob = viewModelScope.launch {
        while (true) {
            val p = playerManager.attachablePlayer() ?: break
            _progress.value = PlaybackProgress(
                position = runCatching { p.currentPosition.coerceAtLeast(0L) }.getOrNull() ?: break,
                duration = runCatching { p.duration.takeUnless { it == C.TIME_UNSET || it < 0 } ?: 0L }.getOrNull() ?: break,
                bufferedPosition = runCatching { p.bufferedPosition.coerceAtLeast(0L) }.getOrDefault(0L),
                isBuffering = runCatching { p.playbackState == Player.STATE_BUFFERING }.getOrDefault(false),
            )
            delay(250)
        }
    }
}
```

Then pass `progress` only to the seek bar and time labels:

```kotlin
// PlayerScreen.kt — read it lazily so only the bar recomposes
PlayerSeekBar(
    played = { progress.position / progress.duration.coerceAtLeast(1L).toFloat() },
    buffered = { progress.bufferedPosition / progress.duration.coerceAtLeast(1L).toFloat() },
    // …
)
```

Also stop the loop when the overlay is hidden and the screen is not visible — currently it runs at 4 Hz even in PiP with no UI to update.

### 3.4 🟠 MODERATE — Unstable `List<T>` parameters defeat skipping.

`GuideRow.programs: List<Program>` (`Models.kt:426`), `PlayerUiState.multiViewReplaceSlots: List<Channel?>`, `onlineSubtitles: List<OnlineSubtitleHit>`, `Program.categories: List<String>`, `VodItem.genres/cast: List<String>`. The Compose compiler treats `kotlin.collections.List` as **unstable**, so every composable taking one is non-skippable. You have 22 `@Immutable`/`@Stable` annotations already, so the concept is understood — it just was not applied to the collection-bearing models.

You already emit compiler reports (`composeCompiler { reportsDestination = … }` in `app/build.gradle.kts`) — read them, they will list exactly these.

**Fix — cheapest path,** a stability config file (no dependency, no API change):

```
# app/compose_stability.conf
com.nova.iptv.domain.model.*
kotlinx.collections.immutable.*
java.time.*
```

```kotlin
// app/build.gradle.kts
composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
    stabilityConfigurationFile = rootProject.layout.projectDirectory.file("app/compose_stability.conf")
}
```

**Fix — correct path,** `kotlinx-collections-immutable` on the hot models:

```kotlin
@Immutable
data class GuideRow(
    val channel: Channel,
    val programs: ImmutableList<Program>,
    val now: Program?,
)
```

### 3.5 🟢 GOOD — Recomposition hygiene elsewhere.

`GuideViewModel` composes flows with `distinctUntilChanged()` + `flatMapLatest` + `stateIn(WhileSubscribed(5_000))` throughout — textbook. `PlayerScreen` uses `collectAsStateWithLifecycle()`. `remember(context) { context.findMainActivity() }` correctly memoises the activity walk. `HomeViewModel.focusChannel` debounces D-pad movement with `delay(90)` + job cancellation.

---

## 4. Concurrency & State Management

### 4.1 🟢 GOOD — No `GlobalScope`, no unscoped launches.

```
grep -rn "GlobalScope" app/src/main → 0 matches
```

All 6 long-lived scopes use `CoroutineScope(SupervisorJob() + Dispatchers.IO)` and are owned by singletons or services with explicit teardown: `NovaApplication:55`, `SettingsRepository:49`, `PlaylistImporter:59`, `RevenueCatBillingGateway:48`, `RecordingService:58` (cancelled in `onDestroy:181`), `ReminderWorker:288`. ViewModels use `viewModelScope` exclusively, with 9 nullable `Job` fields in `PlayerViewModel` all cancelled before reassignment. `collectAsStateWithLifecycle` is used in the player; `MainActivity:68` uses plain `collectAsState` on two trivial `MutableStateFlow`s, which is harmless.

`RecordingService.onDestroy` is careful — it cancels `activeCall` per session *before* `scope.cancel()`, and the comment at line 158 shows deliberate reasoning about not cancelling `job` (which would kill the finalizer).

### 4.2 🔴 CRITICAL — N+1 EPG queries on the Home channel list.

`HomeScreen.kt:633,681` wires `onVisible = onChannelVisible` → `HomeViewModel.prefetchChannelEpg` (`HomeViewModel.kt:427`):

```kotlin
fun prefetchChannelEpg(id: String) {
    if (hasUsableEpg(id) || nowNext.value.containsKey(id)) return
    viewModelScope.launch {
        var value = epg.nowAndNext(id, System.currentTimeMillis())   // 2 queries
        if (value.now == null && value.next == null) {
            fetchXtreamShortEpg(id)                                  // + HTTP call
            value = epg.nowAndNext(id, System.currentTimeMillis())   // 2 more
        }
        nowNext.value = nowNext.value + (id to value)                // full map copy
    }
}
```

`EpgRepository.nowAndNext` issues **two** separate queries (`programs().now()` + `programs().next()`). This fires **per visible channel**, one coroutine each. Fling a 5,000-channel list and you get hundreds of concurrent coroutines, each doing 2–4 Room queries, each doing a full `Map` copy-on-write (`nowNext.value + (id to value)` — O(n) per insert, so O(n²) across a scroll), plus potential per-channel Xtream HTTP calls. This is the single worst performance defect in the codebase and it is far worse on a phone, where more rows fit per screen.

By contrast `GuideViewModel` does this **correctly** — one `epg.observeGuideWindow(playlistId, group, favoritesOnly, fromMs, toMs)` for the whole grid, then `programs.groupBy(Program::channelId)` in memory. The Guide has no N+1; Home does.

**Fix** — batch it. Add a windowed DAO query:

```kotlin
// data/local/dao/Daos.kt — ProgramDao
@Query("""
    SELECT * FROM programs
    WHERE channelId IN (:channelIds) AND endMs > :nowMs AND startMs < :horizonMs
    ORDER BY channelId, startMs
""")
suspend fun nowNextForChannels(
    channelIds: List<String>, nowMs: Long, horizonMs: Long,
): List<ProgramEntity>
```

The existing `Index("channelId")` and `Index(value = ["startMs","endMs"])` (`Entities.kt:212-213`) already cover this. Add a composite for the exact access path:

```kotlin
// Entities.kt — programs table
indices = [
    Index(value = ["id"], unique = true),
    Index("channelId"),
    Index(value = ["channelId", "startMs", "endMs"]),   // ← new, covers the batch query
    Index(value = ["startMs", "endMs"]),
    Index("title"),
    Index(value = ["sourceId", "syncToken"]),
]
```

Then debounce-and-batch in the ViewModel:

```kotlin
// HomeViewModel.kt
private val epgRequests = MutableSharedFlow<String>(extraBufferCapacity = 512)

init {
    viewModelScope.launch {
        epgRequests
            .filterNot { hasUsableEpg(it) || nowNext.value.containsKey(it) }
            .chunkedTimeout(size = 60, timeoutMs = 120)   // small helper below
            .collect { ids ->
                val now = System.currentTimeMillis()
                val rows = epg.nowNextForChannels(ids.distinct(), now, now + 6 * 3_600_000L)
                nowNext.value = nowNext.value + rows      // ONE map copy per batch
            }
    }
}

fun prefetchChannelEpg(id: String) { epgRequests.tryEmit(id) }
```

This turns hundreds of coroutines and thousands of queries into one query per ~120ms scroll window.

### 4.3 🟠 MODERATE — Room indexing gaps on the hottest sort.

`Daos.kt:56,59,62` — the primary channel-list query runs on every Home render:

```sql
SELECT * FROM channels WHERE playlistId = :playlistId AND hidden = 0
ORDER BY userOrder, number, name
```

Indices on `channels` are `playlistId`, `groupName`, `favorite`, `epgId` (`Entities.kt:80-84`) — all single-column. SQLite can use `playlistId` for the filter but must then **sort the entire result set** (`userOrder, number, name`) with a temp b-tree. On a 20k-channel playlist that is a full sort on every query, on the main-thread-adjacent Room dispatcher.

**Fix** — a covering composite index matching filter + sort order exactly:

```kotlin
// Entities.kt — channels table
indices = [
    Index(value = ["id"], unique = true),
    Index("playlistId"),
    Index(value = ["playlistId", "hidden", "userOrder", "number", "name"]),  // ← new
    Index("groupName"),
    Index(value = ["playlistId", "groupName", "hidden"]),                     // ← new, for channelsByGroup
    Index("favorite"),
    Index(value = ["playlistId", "favorite", "hidden"]),                      // ← new, for favorites()
    Index("epgId"),
    Index(value = ["playlistId", "streamUrl", "name"]),
]
```

Bump the schema to 15 with a migration that only adds indices (no data movement):

```kotlin
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_hidden_userOrder_number_name ON channels(playlistId, hidden, userOrder, number, name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_groupName_hidden ON channels(playlistId, groupName, hidden)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_favorite_hidden ON channels(playlistId, favorite, hidden)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_programs_channelId_startMs_endMs ON programs(channelId, startMs, endMs)")
    }
}
```

### 4.4 🟢 GOOD — No mutex deadlock (the "dual-stripe" is a two-mutex repository).

`StreamResolver.kt` does not exist. The closest match is `RecordingRepository` with `scheduleMutex` + `controlMutex`. I traced every acquisition:

- 13 functions take `scheduleMutex`; **none** of their bodies acquire `controlMutex`.
- `stop()` (line 452) and `delete()` (line 529) take `controlMutex`; `delete()` nests `scheduleMutex` at line 539.

So the only nesting order observed is **`controlMutex` → `scheduleMutex`**, consistently, in one place. There is no reverse-order path, therefore no lock-ordering deadlock. Internal helpers are correctly suffixed `…Locked` (`advanceRecurringLocked`, `materializeRuleLocked`) and never re-acquire — which matters because `kotlinx.coroutines.sync.Mutex` is **not reentrant** and would self-deadlock. This is well done.

**One risk worth documenting:** the convention is load-bearing but unenforced. A future edit adding `controlMutex` inside a `scheduleMutex` body introduces an instant deadlock. Add a comment at the declaration:

```kotlin
// data/recordings/RecordingRepository.kt:75
// LOCK ORDER: controlMutex → scheduleMutex. Never acquire in reverse.
// Mutex is NOT reentrant: helpers that run under a lock are suffixed `…Locked`
// and must never re-acquire.
private val scheduleMutex = Mutex()
private val controlMutex = Mutex()
```

---

## 5. Edge Cases & Error Recovery

### 5.1 Network resiliency — see §2.4

Recordings handle network transitions properly (`RecordingService.kt:63-80`, `registerDefaultNetworkCallback`, unregistered at line 178). **Playback does not.** Live streams get 5 blind retries over ~20s then a dead-end error. Mobile-data↔Wi-Fi handover typically exceeds that window. Fix in §2.4.

### 5.2 🟠 MODERATE — PiP does not auto-enter; users lose playback on Home press.

`MainActivity.kt:118` explicitly sets `setAutoEnterEnabled(false)`, and there is **no `onUserLeaveHint()` override** (verified: zero matches). PiP only triggers from an explicit remote button (`RemoteButtonAction.PICTURE_IN_PICTURE`). On a phone, pressing Home or swiping up kills playback instead of entering PiP — the single most-expected mobile behaviour.

The `onStop()` handling is thoughtful (`isChangingConfigurations || isInPictureInPictureMode` keeps the player alive, with a comment about TV firmware), so the plumbing is ready — the trigger is just missing.

**Fix:**

```kotlin
// MainActivity.kt
override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    if (!playerManager.isPlaying.value) return
    if (!supportsPlayerPictureInPicture() || isInPictureInPictureMode) return
    // TV launchers also fire onUserLeaveHint; only auto-PiP on touch devices.
    if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return
    enterPlayerPictureInPicture(playerManager.target.value?.title.orEmpty())
}
```

And on API 31+, prefer the system-managed path for a seamless animation — set `setAutoEnterEnabled(true)` on phones while the player is foregrounded, keeping `false` on TV:

```kotlin
// MainActivity.kt:118
if (Build.VERSION.SDK_INT >= 31) {
    val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    setAutoEnterEnabled(!isTv)
    setSeamlessResizeEnabled(true)
}
```

### 5.3 🟠 MODERATE — Process-death restore is incomplete.

`lastChannelId` / `previousChannelId` / `lastPlaylistId` persist to DataStore (`SettingsRepository.kt:129`), and VOD/episode resume positions flow through `WatchHistory` + `PlayTarget.resumeMs`. But:

- **No `SavedStateHandle` anywhere.** `PlayerViewModel` is constructed purely from Hilt dependencies; after process death `PlayerUiState` resets entirely.
- `PlayerScreen.kt` re-binds from the nav argument (`LaunchedEffect(target.id, …) { vm.bind(target) }`), so nav-arg restoration does the heavy lifting — which works, because `PlayTarget` is a nav argument.
- The gap is **live** playback: `lastChannelId` is written, but nothing reads it on cold start to resume the last channel. `NovaApplication.kt:82` only *clears* it on reset.

**Fix** — inject `SavedStateHandle` for the in-flight position so an OS kill mid-movie does not lose the last ≤10s:

```kotlin
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    // …existing
) : ViewModel() {

    init {
        saved.get<Long>(KEY_POSITION)?.let { restored ->
            viewModelScope.launch { playerManager.attachablePlayer()?.seekTo(restored) }
        }
    }

    private fun startPositionUpdates() {
        positionJob = viewModelScope.launch {
            while (true) {
                // …existing
                saved[KEY_POSITION] = position        // survives process death
                delay(250)
            }
        }
    }

    private companion object { const val KEY_POSITION = "player_position_ms" }
}
```

---

## Top 3 highest-ROI improvements

### 1. Unlock orientation and add a `FormFactor` breakpoint — *unblocks the entire mobile/tablet market*

One manifest line (`screenOrientation="sensorLandscape"`) currently makes this a TV app that happens to install on phones. Removing it plus adding the ~40-line `FormFactor.kt` from §1.2, the `touchTarget()` modifier from §3.2, and adaptive widths on the three fixed-dp panels converts the app from "unusable on phones" to "genuinely usable on phones." Roughly a day's work; it is the difference between one form factor and three. Nothing else on this list matters commercially until this ships.

**Order:** manifest → `FormFactor.kt` → `touchTarget()` → panel widths → collapse Home split-pane on compact.

### 2. Batch the Home EPG prefetch — *kills the worst performance defect on every device*

§4.2 is a real N+1 with O(n²) map copies and unbounded coroutine fan-out on the most-used screen. The fix is one DAO query, one composite index, and a ~15-line batching collector, and the correct pattern already exists in `GuideViewModel` to copy from. Expect a dramatic improvement in Home fling smoothness on 5k+ channel playlists — worse on phones today precisely because more rows are visible. Pair it with the §4.3 index migration (schema 14 → 15, index-only, zero data risk) in the same change.

### 3. Make playback survive the network — *the #1 driver of IPTV churn*

§2.4: today a 20-second connectivity gap ends the session with a manual-retry dead end. Register a `ConnectivityManager.NetworkCallback` and auto-resume — the exact pattern is already implemented in `RecordingService.kt:63`, so this is copy-adapt, not design. While in the file, fix the hardcoded English error string and wire the orphaned `emergencyReleaseAll()` into `mainPlayer()` (§2.2) to remove a live crash path. Highest user-visible reliability gain per line changed, and it matters most on mobile data where drops are constant.

---

## Severity summary

| # | Severity | Issue | Location |
|---|---|---|---|
| 1.1 | 🔴 Critical | App-wide landscape lock | `AndroidManifest.xml:67` |
| 1.2 | 🔴 Critical | No responsive layout logic at all | app-wide |
| 2.2 | 🔴 Critical | `check()` crash on decoder budget race | `PlayerManager.kt:97` |
| 3.2 | 🔴 Critical | Touch targets below 48dp | `PlayerSeekUi.kt`, `Components.kt`, `GuideScreen.kt` |
| 4.2 | 🔴 Critical | N+1 EPG queries + O(n²) map copies | `HomeViewModel.kt:427` |
| 1.4 | 🟠 Moderate | Double tap invocation on touch | `FocusKit.kt:233` |
| 2.3 | 🟠 Moderate | Unsynchronised retry maps | `PlayerManager.kt:400` |
| 2.4 | 🟠 Moderate | No network-aware resume; hardcoded string | `PlayerManager.kt:404` |
| 3.1 | 🟠 Moderate | Focus trap while duration unset | `PlayerScreen.kt:190` |
| 3.3 | 🟠 Moderate | 40-field state copied at 4 Hz | `PlayerViewModel.kt:840` |
| 3.4 | 🟠 Moderate | Unstable `List<T>` in models | `Models.kt` |
| 4.3 | 🟠 Moderate | Missing composite indices | `Entities.kt:79-84` |
| 5.2 | 🟠 Moderate | No auto-PiP on mobile | `MainActivity.kt:118` |
| 5.3 | 🟠 Moderate | No `SavedStateHandle` | `PlayerViewModel.kt` |
| 1.3 | 🟡 Minor | Near-zero Material usage (by design) | app-wide |
| 2.7 | 🟡 Minor | VOD preload ungated on low-RAM | `PlayerManager.kt:900` |
| 4.4 | 🟡 Minor | Lock order unenforced by comment | `RecordingRepository.kt:75` |

**Verified-good:** decoder budget/lifecycle, audio focus, tunneling gating (incl. the `ClassCastException` guard), coroutine scoping (no `GlobalScope`), mutex lock ordering, Guide-grid query design, buffer profiles.
