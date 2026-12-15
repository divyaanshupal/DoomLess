# Doomless (Mindful Scrolls) — Codebase Structure & File Documentation

**Package / Application ID:** `com.divyanshu.doomless`  
**Stack:** Flutter (Dart) + Android Native (Kotlin `AccessibilityService`, `WindowManager` overlay, `UsageStatsManager`)

---

## 1. Directory Structure Overview

```text
distract/
├── lib/
│   ├── main.dart                                  # App entry point, startup permission & theme check
│   ├── app/
│   │   └── app.dart                               # Root MaterialApp & Splash -> initial screen routing
│   ├── core/
│   │   ├── constants/
│   │   │   └── app_channels.dart                  # MethodChannel names & SharedPreferences keys
│   │   ├── models/
│   │   │   └── batch_state.dart                   # Scroll Batch quota & unlock state model
│   │   ├── services/
│   │   │   ├── native_tracker_service.dart        # Bridge to Android Accessibility/Overlay/Batch channel
│   │   │   └── usage_stats_service.dart           # Bridge to Android UsageStatsManager channel
│   │   ├── theme/
│   │   │   └── app_theme.dart                     # Global ThemeMode notifier, AppColors palette, AppTheme
│   │   └── widgets/
│   │       └── app_toggle.dart                    # Reusable animated pill toggle switch
│   └── features/
│       ├── splash/
│       │   └── splash_screen.dart                 # Animated splash screen & custom document/check logo
│       ├── onboarding/
│       │   └── accessibility_consent_screen.dart  # Accessibility prominent disclosure & consent screen
│       ├── dashboard/
│       │   ├── dashboard_screen.dart              # Main shell (bottom nav, Home tab, permissions modal)
│       │   └── widgets/
│       │       └── batch_progress_card.dart       # Home card showing active scroll batch progress & unlock CTA
│       ├── stats/
│       │   ├── stats_screen.dart                  # Insights tab (mini stats, 7-day trend, daily app usage)
│       │   └── widgets/
│       │       └── weekly_line_chart.dart         # Interactive 7-day scroll chart & custom painter
│       └── settings/
│           └── settings_screen.dart               # Batch manager (presets, add/edit batches), theme & privacy
├── android/app/src/main/
│   ├── AndroidManifest.xml                        # App permissions, MainActivity, ReelTrackingService
│   ├── kotlin/com/divyanshu/doomless/
│   │   ├── MainActivity.kt                        # FlutterEngine MethodChannels & broadcast listener
│   │   ├── BatchManager.kt                        # Scroll batch config, cumulative thresholds & unlock logic
│   │   ├── AnimatedOwlView.kt                     # Custom Canvas Owl mascot with blink, float & hold ring
│   │   ├── BlockOverlayManager.kt                 # Full-screen WindowManager checkpoint blocker & hold-to-unlock
│   │   ├── ReelTrackingService.kt                 # AccessibilityService, midnight reset, overlay & blocking
│   │   ├── TrackingEngines.kt                     # Instagram Reels & YouTube Shorts swipe detectors
│   │   └── AppUsage.kt                            # Daily foreground app usage aggregator
│   └── res/
│       ├── xml/accessibility_service_config.xml   # Accessibility event types & retrieval flags
│       ├── values/strings.xml                     # Accessibility service user-facing description
│       └── drawable/ic_owl_insta.xml, ic_owl_youtube.xml, ic_bird.xml
├── docs/
│   └── FILE_STRUCTURE.md                          # This documentation file
├── index.html                                     # Hosted Privacy Policy page
├── pubspec.yaml                                   # Flutter dependencies & launcher icon config
└── analysis_options.yaml                          # Dart static analyzer lint rules
```

---

## 2. Flutter Layer (`lib/`)

### Entry & App Shell
- **`lib/main.dart`**
  - Initializes Flutter bindings (`WidgetsFlutterBinding.ensureInitialized()`).
  - Reads `accessibility_consented` from `SharedPreferences`, checks `NativeTrackerService.isAccessibilityEnabled()`, and restores the saved Light/Dark preference via `NativeTrackerService.getBatchState()`.
  - Launches `MyApp(shouldGoToDashboard: ...)` so returning users with active accessibility permission go straight to the Dashboard after splash, while others see the Accessibility consent screen.
- **`lib/app/app.dart`**
  - Defines `MyApp`, which sets up `MaterialApp` with `_navigatorKey` and starts on `SplashScreen`.
  - When `SplashScreen.onDone` fires, performs a fade transition to either `DashboardScreen` or `AccessibilityConsentScreen`.

### Core (`lib/core/`)
- **`lib/core/constants/app_channels.dart`**
  - Centralizes platform MethodChannel names (`AppChannels.tracker = 'com.example.distract/channel'`, `AppChannels.usage = 'com.example.distract/usage'`) and preference keys (`AppPrefKeys.accessibilityConsented = 'accessibility_consented'`).
- **`lib/core/models/batch_state.dart`**
  - Defines `BatchState` (`enabled`, `batches`, `unlockedBatchIndex`, `totalSwipes`, `currentBatchLimit`, `previousBatchLimit`, `isBlocked`, `hasNextBatch`, `nextBatchSize`, `activeBatchNumber`, `isDarkMode`) along with progress and remaining swipe helpers.
- **`lib/core/services/native_tracker_service.dart`**
  - Encapsulates all communication over `com.example.distract/channel`:
    - `isAccessibilityEnabled()` / `isOverlayEnabled()`
    - `openAccessibilitySettings()` / `openOverlaySettings()`
    - `getInitialCount()` / `getScrollHistory()`
    - `getBatchState()`, `saveBatchConfig(...)`, `unlockNextBatch()`, `setDarkMode(...)`, `consumeOpenSettings()`
    - `setMethodHandlers(...)` (listens to `onScrollUpdated` and `openSettingsTab` pushed from `MainActivity.kt`)
- **`lib/core/services/usage_stats_service.dart`**
  - Encapsulates all communication over `com.example.distract/usage`:
    - `hasUsagePermission()`, `openUsageSettings()`, `getDailyUsage()`
- **`lib/core/theme/app_theme.dart`**
  - Defines the global `themeModeNotifier` (`ValueNotifier<ThemeMode>`).
  - Provides `AppColors` (light & dark color tokens including `alertRed` tokens) and `AppTheme.build(Brightness)`.
- **`lib/core/widgets/app_toggle.dart`**
  - Shared `AppToggle` animated pill switch reused across Home permission cards and Settings cards.

### Features (`lib/features/`)
- **`lib/features/splash/splash_screen.dart`**
  - Fullscreen immersive ~2.4s animated splash screen (`Mindful Scrolls`, `SCROLL WITH INTENTION`, `v1.0.0`) with `_LogoPainter`.
- **`lib/features/onboarding/accessibility_consent_screen.dart`**
  - Prominent disclosure screen explaining why Doomless needs the Accessibility Service API (`Installed Apps`, `Screen Content & User Activity`, local-only processing).
- **`lib/features/dashboard/dashboard_screen.dart`**
  - Main app container with `WidgetsBindingObserver`, live count/batch listener, non-dismissible permissions modal, bottom navigation (`Home`, `Stats`, `Settings`), and the **Home** tab (`TOTAL SWIPES` card, `BatchProgressCard`, `Platform Breakdown`, `Permissions`).
- **`lib/features/dashboard/widgets/batch_progress_card.dart`**
  - Displays either a `Set Up` prompt when Batch Guard is off, or a live segmented multi-batch progress bar, checkpoint chips (`✓ 30`, `18/20`, `10`), and an inline unlock button when blocked.
- **`lib/features/stats/stats_screen.dart` & `lib/features/stats/widgets/weekly_line_chart.dart`**
  - **Insights** tab displaying estimated time spent, goal time saved, trend vs yesterday, interactive 7-day chart (`WeeklyLineChart`), and **True App Usage (Today)**.
- **`lib/features/settings/settings_screen.dart`**
  - Full **Settings & Scroll Batches** manager: Batch Guard toggle, quick presets (`30 · 20 · 10`, `20 · 15 · 10`, `15 · 15 · 15`), per-batch `-5`/`+5` steppers, tap-to-edit custom batch dialog (`_BatchNumberDialog`), `+ Add Batch`, cumulative checkpoint summary, Dark Mode toggle synced to native blocker, and local privacy info.

---

## 3. Android Native Layer (`android/app/src/main/`)

- **`AndroidManifest.xml`**
  - Declares permissions: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, and `PACKAGE_USAGE_STATS`.
  - Registers `MainActivity` and `ReelTrackingService` (`BIND_ACCESSIBILITY_SERVICE`).
- **`kotlin/com/divyanshu/doomless/MainActivity.kt`**
  - Sets up both Flutter MethodChannels (`com.example.distract/channel` and `com.example.distract/usage`), exposes batch configuration/unlock/theme methods, broadcasts `BATCH_CONFIG_UPDATED` to `ReelTrackingService`, handles `open_settings` deep-link intent from the blocker, and forwards `onScrollUpdated` (with `batchState`) to Flutter.
- **`kotlin/com/divyanshu/doomless/BatchManager.kt`**
  - Single source of truth in `ReelPrefs` for `batch_enabled`, `batch_list` (JSON array), `unlocked_batch_index`, and `is_dark_mode`. Computes cumulative limits (`batches[0..unlockedBatchIndex]`), `isBlocked`, `hasNextBatch`, and handles midnight resets and mid-day batch edits.
- **`kotlin/com/divyanshu/doomless/AnimatedOwlView.kt`**
  - Custom Canvas `View` rendering Doomless's Owl mascot (matching `ic_owl_insta`/`ic_owl_youtube` vector art) inside a progress ring with entrance overshoot, gentle float, natural eye blinks, wing flutter, and interactive hold-to-unlock ring feedback.
- **`kotlin/com/divyanshu/doomless/BlockOverlayManager.kt`**
  - Full-screen `WindowManager` (`TYPE_APPLICATION_OVERLAY`) checkpoint blocker matching the app's Light/Dark palette. Pauses background media via transient audio focus, captures Back key to exit home, displays batch stepper pills and `AnimatedOwlView`, and provides a `900ms` tactile hold-to-unlock button (or `Manage Batches in Doomless` when all daily batches are complete) plus a `Step Away` button.
- **`kotlin/com/divyanshu/doomless/ReelTrackingService.kt`**
  - Core `AccessibilityService` running on a single-threaded worker executor:
    - **Batch Enforcement:** Immediately blocks Instagram and YouTube with `BlockOverlayManager` whenever opening or interacting with them while `BatchState.isBlocked` is true, or the instant a swipe hits the active batch limit; unblocks immediately upon unlocking the next batch or midnight reset.
    - **Midnight Reset (`checkMidnightReset`):** Saves previous day's total in `weekly_history`, resets daily counters and `unlocked_batch_index`, and hides any active block overlay.
    - **Layout Visibility & Swipe Counting:** Manages the floating counter pill in Reels/Shorts, captures `ScrollEventSnapshot` + `event.source` synchronously before worker processing, and schedules a `220ms` settle check for YouTube Shorts.
- **`kotlin/com/divyanshu/doomless/TrackingEngines.kt`**
  - `InstagramTracker` & `YouTubeTracker`:
    - `InstagramTracker`: Strictly tracks forward `fromIndex` increments in Instagram Reels without lowering `lastIndex` on reverse scrolls.
    - `YouTubeTracker`: Verifies the scroll event source is the Shorts pager (`isShortsPagerSource`), ignores scrolls when comments/bottom sheets are open (`isCommentOrSheetOpen`), waits for complete scroll settle (`inspectSettledShort`), and tracks `maxIndex`, scroll direction, and `seenVideoSignatures` so reverse scrolls (`n -> n-1 -> n-2`) and revisits (`n-2 -> n-1 -> n`) never double-count.
- **`kotlin/com/divyanshu/doomless/AppUsage.kt`**
  - `AppUsageManager` checks `AppOpsManager.OPSTR_GET_USAGE_STATS` and queries `UsageStatsManager` for today's foreground usage (>1 minute).
- **`res/xml/accessibility_service_config.xml` & `res/values/strings.xml`**
  - Configures accessibility event types, interactive window retrieval, `flagReportViewIds`, and service description.

---

## 4. Other Project Files

- **`pubspec.yaml`**: Project metadata (`distract`, version `1.0.0+8`), dependencies (`google_fonts`, `shared_preferences`, `cupertino_icons`), and `flutter_launcher_icons` configuration.
- **`index.html`**: Standalone HTML Privacy Policy page detailing local storage and Accessibility Service usage.
- **`android/app/build.gradle.kts`**: Android build config (`applicationId = "com.divyanshu.doomless"`, release signing via `key.properties`, minification/shrinking enabled).
- **`test/widget_test.dart`**: Default Flutter template widget test (references `MyApp(shouldGoToDashboard: false)`).
