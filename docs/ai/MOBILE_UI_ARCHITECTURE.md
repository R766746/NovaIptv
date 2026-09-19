# Mobile UI Architecture Audit & Implementation Plan

## A. Current Architecture
The repository has successfully completed the domain extraction phase. All data/infrastructure layers are safely isolated behind pure Kotlin interfaces in `:core-domain`. The presentation layer in `:app` currently houses the Android TV specific UI (Compose) and ViewModels. The ViewModels (`HomeViewModel`, `SettingsViewModel`, etc.) are 100% decoupled from concrete repositories and strictly consume pure domain contracts.

## B. Current TV Presentation
The TV UI relies heavily on D-pad semantics:
- `NovaNavHost` handles root routing and intercepts TV-specific hardware keys (`KEYCODE_GUIDE`, `KEYCODE_MENU`).
- Screens like `HomeScreen` use complex, multi-pane focus layouts (`CategoryPane`, `GroupPane`) driven by `FocusRequester` and `rememberFocusRestorer`.
- Components rely on `TvLazyColumn` and custom `dpadClickable` modifiers for leanback interaction.

## C. Proposed Mobile Presentation
Mobile requires a genuinely touch-first interaction model:
- Replace the D-pad side-panes with standard Material 3 navigation (Bottom Navigation for phones, Navigation Rail for tablets).
- Replace `TvLazyColumn` with standard `LazyColumn` / `LazyVerticalGrid` optimized for fast touch scrolling and swipe gestures.
- Use standard Material 3 TextFields that natively summon the software keyboard on focus.

## D. Shared vs Platform-Specific Responsibilities
- **Shared**: All domain contracts, ViewModels, Hilt Modules, Room DAOs, Media3 playback adapters, and pure utilities.
- **TV-Only**: `NovaNavHost`, `HomeScreen`, `PlayerScreen` (TV specific chrome), `CategoryPane`, Focus management components.
- **Mobile-Only**: `MobileNavHost`, `MobileHomeScreen`, touch-optimized player chrome, adaptive scaffolds (Bottom Bar / Nav Rail).

## E. Navigation Strategy
Following the master directive to detect form-factor near the root, we will branch the application at the top level.
In `MainActivity.kt` or `NovaApp()`:
```kotlin
if (isTvDevice(context)) {
    TvNavHost(...) // The existing NovaNavHost
} else {
    MobileNavHost(...) // The new touch-first NavHost
}
```
This isolates the TV routing from the Mobile routing completely, preventing `if(isTv)` scattered across individual screens.

## F. Phone/Tablet Strategy
Inside `MobileNavHost`, we will use Compose Material 3's adaptive layout principles. We will implement a `MobileScaffold` that reads the `WindowWidthSizeClass`. If the width is Compact (phones), it displays a `NavigationBar` (bottom bar). If Medium/Expanded (tablets/foldables), it displays a `NavigationRail` on the side.

## G. Playback Integration
The mobile application will re-use the exact same `PlayerViewModel` and `Media3PlaybackAdapter`. However, mobile will require its own `MobilePlayerScreen` to provide touch-friendly playback controls (tap to show/hide controls, double-tap to seek, swipe for volume/brightness), while the TV continues to use `PlayerScreen` (D-pad optimized).

## H. Risks
1. **ViewModel State Duplication**: Both NavHosts will need to pass the same startup targets and lifecycle events to the ViewModels.
2. **PlayerViewModel Size**: It is currently ~1,140 lines. We are forbidden from splitting it immediately, but wiring touch gestures into its current state flow might expose complexity.
3. **Hardware Keys vs Gestures**: `MainActivity` currently intercepts some hardware keys and manages PiP specifically for TV. Mobile PiP transitions differ slightly.

## I. Recommended Implementation Phases
1. **Phase 1: Mobile Presentation Foundation**: Establish the root form-factor routing (`isTvDevice`), create `MobileNavHost`, and implement the adaptive `MobileScaffold` (BottomBar / NavRail) with placeholder screens.
2. **Phase 2: Mobile Home & Catalogs**: Implement touch-optimized `MobileHomeScreen` and Live/VOD grids, binding to the existing `HomeViewModel`.
3. **Phase 3: Mobile Search & Settings**: Implement touch-friendly search and settings screens.
4. **Phase 4: Mobile Player UX**: Implement `MobilePlayerScreen` with gesture-based controls binding to the existing `PlayerViewModel`.

## J. Verification Gates
- **Compilation**: Must pass `./gradlew :app:assembleDebug`.
- **TV Regression**: The existing TV UI must function exactly as it did before.
- **Purity**: No new Android modules created yet.
- **Touch**: Mobile screens must accurately respond to standard Compose touch inputs.

---

### Architecture Decision Rule Answer
**Can a mobile UI be implemented using the existing domain contracts and ViewModels without moving Room, repositories, Media3, or other infrastructure into new modules?**
**YES.** We will proceed without creating new modules like `:app-mobile` or `:core-ui` for now. The branch will happen at the Compose Navigation root within the existing `:app` module.
