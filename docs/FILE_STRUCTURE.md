# Doomless (Mindful Scrolls) — Codebase Structure & File Documentation

**Package / Application ID:** `com.divyanshu.doomless`  
**Stack:** Flutter (Dart) + Android Native (Kotlin `AccessibilityService`, `WindowManager` overlay, `UsageStatsManager`)

---

## 1. Directory Structure Overview

```text
distract/
├── lib/
│   ├── main.dart                                  # App entry point & startup permission check
│   ├── app/
│   │   └── app.dart                               # Root MaterialApp & Splash -> initial screen routing
│   ├── core/
│   │   ├── constants/
│   │   │   └── app_channels.dart                  # MethodChannel names & SharedPreferences keys
│   │   ├── services/
│   │   │   ├── native_tracker_service.dart        # Bridge to Android Accessibility/Overlay/Scroll channel
│   │   │   └── usage_stats_service.dart           # Bridge to Android UsageStatsManager channel
│   │   └── theme/
│   │       └── app_theme.dart                     # Global ThemeMode notifier, AppColors palette, AppTheme
│   └── features/
│       ├── splash/
│       │   └── splash_screen.dart                 # Animated splash screen & custom document/check logo
│       ├── onboarding/
│       │   └── accessibility_consent_screen.dart  # Accessibility prominent disclosure & consent screen
│       ├── dashboard/
│       │   └── dashboard_screen.dart              # Main shell (bottom nav, Home tab, permissions modal)
│       ├── stats/
│       │   ├── stats_screen.dart                  # Insights tab (mini stats, 7-day trend, daily app usage)
│       │   └── widgets/
│       │       └── weekly_line_chart.dart         # Interactive 7-day scroll chart & custom painter
│       └── settings/
│           └── settings_screen.dart               # Settings tab placeholder
├── android/app/src/main/
│   ├── AndroidManifest.xml                        # App permissions, MainActivity, ReelTrackingService
│   ├── kotlin/com/divyanshu/doomless/
│   │   ├── MainActivity.kt                        # FlutterEngine MethodChannels & broadcast listener
│   │   ├── ReelTrackingService.kt                 # AccessibilityService, midnight reset, floating overlay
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
  - Reads `accessibility_consented` from `SharedPreferences` and queries `NativeTrackerService.isAccessibilityEnabled()`.
  - Launches `MyApp(shouldGoToDashboard: ...)` so returning users with active accessibility permission go straight to the Dashboard after splash, while others see the Accessibility consent screen.
- **`lib/app/app.dart`**
  - Defines `MyApp`, which sets up `MaterialApp` with `_navigatorKey` and starts on `SplashScreen`.
  - When `SplashScreen.onDone` fires, performs a fade transition to either `DashboardScreen` or `AccessibilityConsentScreen`.

### Core (`lib/core/`)
- **`lib/core/constants/app_channels.dart`**
  - Centralizes platform MethodChannel names (`AppChannels.tracker = 'com.example.distract/channel'`, `AppChannels.usage = 'com.example.distract/usage'`) and preference keys (`AppPrefKeys.accessibilityConsented = 'accessibility_consented'`).
- **`lib/core/services/native_tracker_service.dart`**
  - Encapsulates all communication over `com.example.distract/channel`:
    - `isAccessibilityEnabled()` / `isOverlayEnabled()`
    - `openAccessibilitySettings()` / `openOverlaySettings()`
    - `getInitialCount()` (fetches today's `{insta, yt}` counts)
    - `getScrollHistory()` (parses `weekly_history` JSON into `Map<String, int>`)
    - `setScrollUpdateHandler(...)` (listens to `onScrollUpdated` pushed from `MainActivity.kt`)
- **`lib/core/services/usage_stats_service.dart`**
  - Encapsulates all communication over `com.example.distract/usage`:
    - `hasUsagePermission()`
    - `openUsageSettings()`
    - `getDailyUsage()` (returns list of `{appName, minutes}` maps sorted descending)
- **`lib/core/theme/app_theme.dart`**
  - Defines the global `themeModeNotifier` (`ValueNotifier<ThemeMode>`).
  - Provides `AppColors` (light & dark color tokens: `bg`, `surface`, `card`, `textPrimary`, `textSecondary`, `textMuted`, `border`, `activeGreen`, etc.) and `AppTheme.build(Brightness)`.

### Features (`lib/features/`)
- **`lib/features/splash/splash_screen.dart`**
  - Fullscreen immersive ~2.4s animated splash screen (`Mindful Scrolls`, `SCROLL WITH INTENTION`, `v1.0.0`).
  - Uses `AnimationController`s for fade/slide entrance, progress bar fill, and exit fade, plus `_LogoPainter` for the custom vector logo.
- **`lib/features/onboarding/accessibility_consent_screen.dart`**
  - Google Play–compliant prominent disclosure screen explaining why Doomless needs the Accessibility Service API (`Installed Apps`, `Screen Content & User Activity`, local-only processing).
  - Clicking **Agree & Enable** persists `accessibility_consented = true`, opens Android Accessibility Settings, and navigates to `DashboardScreen`. Clicking **Cancel** exits the app.
- **`lib/features/dashboard/dashboard_screen.dart`**
  - Main app container with `WidgetsBindingObserver` (refreshes counts, history, and permissions whenever the app resumes).
  - Shows a non-dismissible **Permissions needed** modal dialog if either Accessibility or Overlay permission is missing.
  - Hosts the bottom navigation bar (`Home`, `Stats`, `Settings`) with `AnimatedSwitcher`.
  - Renders the **Home** tab: theme toggle header, Total Swipes hero card, Platform Breakdown (`Instagram Reels`, `YouTube Shorts`), and clickable Permission status cards.
- **`lib/features/stats/stats_screen.dart`**
  - **Insights** tab displaying:
    - 3 summary cards: `Est. time spent` (`totalCount * 15s`), `Goal time saved` (against a `60m` daily goal), and `vs yesterday` percentage trend.
    - `WeeklyLineChart` for the past 7 days.
    - **True App Usage (Today)** section backed by `UsageStatsService` (shows a Usage Access prompt card if permission isn't granted, otherwise a ranked list of app usage bars).
- **`lib/features/stats/widgets/weekly_line_chart.dart`**
  - Renders the 7-day scroll count chart using `_LineChartPainter` with interactive day tap tooltips.
- **`lib/features/settings/settings_screen.dart`**
  - Placeholder screen (`Settings Coming Soon`) for the Settings tab.

---

## 3. Android Native Layer (`android/app/src/main/`)

- **`AndroidManifest.xml`**
  - Declares permissions: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, and `PACKAGE_USAGE_STATS`.
  - Registers `MainActivity` and `ReelTrackingService` (`BIND_ACCESSIBILITY_SERVICE`).
- **`kotlin/com/divyanshu/doomless/MainActivity.kt`**
  - Sets up both Flutter MethodChannels (`com.example.distract/channel` and `com.example.distract/usage`).
  - Reads `ReelPrefs` (`insta_count`, `youtube_count`, `weekly_history`) and checks `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`.
  - Registers a `BroadcastReceiver` for `com.example.distract.UPDATE_COUNT` and forwards live count updates to Flutter via `onScrollUpdated`.
- **`kotlin/com/divyanshu/doomless/ReelTrackingService.kt`**
  - Core `AccessibilityService` running in the background on a single-threaded worker executor:
    - **Midnight Reset (`checkMidnightReset`):** Detects date changes, stores the previous day's total in `weekly_history` JSON inside `ReelPrefs`, resets daily counters to `0`, and broadcasts updates.
    - **Layout Visibility Detection:** Periodically checks `rootInActiveWindow` (`checkIsReelsLayout`) to verify the user is actively viewing Instagram Reels or YouTube Shorts, captures the initial YouTube Short baseline, resets trackers when leaving Reels/Shorts, and shows/hides the floating pill overlay (`WindowManager` with `TYPE_APPLICATION_OVERLAY`).
    - **Swipe Counting & Settle Verification:** Snapshots `AccessibilityEvent` fields and `event.source` synchronously before dispatching to the worker thread, delegates to `InstagramTracker` or `YouTubeTracker`, schedules a `220ms` delayed settle check (`pendingYtSettleRunnable`) when a Shorts scroll is still mid-animation, updates the overlay UI, persists to `ReelPrefs`, and broadcasts `com.example.distract.UPDATE_COUNT`.
- **`kotlin/com/divyanshu/doomless/TrackingEngines.kt`**
  - Defines `PlatformTracker`, `ScrollEventSnapshot`, `SwipeOutcome`, `ScrollDirection`, and platform-specific implementations:
    - `InstagramTracker`: Matches `com.instagram.android`, checks `RecyclerView`/`ViewPager` + `clips_video_container` presence, and counts strictly forward `fromIndex` increments without lowering `lastIndex` on reverse scrolls (`n -> n-1 -> n`).
    - `YouTubeTracker`: Matches `com.google.android.youtube` and enforces strict Shorts-only counting:
      - Verifies the scroll event source (`isShortsPagerSource`) belongs to the Shorts container (`reel_recycler` / `reel_viewer`) rather than a comments/chip `RecyclerView`.
      - Blocks increments whenever comment panels, bottom sheets, or comment composer prompts (`Add a comment`, `engagement_panel_*`, `bottom_sheet`, etc.) are visible (`isCommentOrSheetOpen`).
      - Confirms the Short is completely scrolled/settled (`inspectSettledShort` checking viewport coverage + `fromIndex == toIndex`) before counting, preventing partial-scroll or snap-back false positives.
      - Tracks `maxIndex`, scroll direction (`scrollDeltaY` + index delta), and `seenVideoSignatures` so reverse scrolling (`n -> n-1 -> n-2`) and returning forward to already-viewed Shorts (`n-2 -> n-1 -> n`) never double-count.
- **`kotlin/com/divyanshu/doomless/AppUsage.kt`**
  - `AppUsageManager` checks `AppOpsManager.OPSTR_GET_USAGE_STATS`, opens Usage Access settings, and queries `UsageStatsManager.queryUsageStats(INTERVAL_DAILY, ...)` from 12:00 AM today for non-system apps (plus YouTube/Instagram) used >1 minute.
- **`res/xml/accessibility_service_config.xml` & `res/values/strings.xml`**
  - Configures the accessibility service to listen to `typeViewScrolled`, `typeWindowStateChanged`, and `typeWindowContentChanged`, retrieve interactive windows/content, report view IDs (`flagReportViewIds`), and display the service description in Android Settings.

---

## 4. Other Project Files

- **`pubspec.yaml`**: Project metadata (`distract`, version `1.0.0+8`), dependencies (`google_fonts`, `shared_preferences`, `cupertino_icons`), and `flutter_launcher_icons` configuration.
- **`index.html`**: Standalone HTML Privacy Policy page detailing local storage and Accessibility Service usage.
- **`android/app/build.gradle.kts`**: Android build config (`applicationId = "com.divyanshu.doomless"`, release signing via `key.properties`, minification/shrinking enabled).
- **`test/widget_test.dart`**: Default Flutter template widget test (references `MyApp(shouldGoToDashboard: false)`).
