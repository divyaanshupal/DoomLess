/// Channel names and SharedPreferences keys used across the app.
class AppChannels {
  AppChannels._();

  /// MethodChannel for accessibility, overlay, and reel/short scroll tracking.
  static const String tracker = 'com.example.distract/channel';

  /// MethodChannel for Android UsageStatsManager queries.
  static const String usage = 'com.example.distract/usage';
}

class AppPrefKeys {
  AppPrefKeys._();

  /// Tracks whether the user agreed to the Accessibility disclosure screen.
  static const String accessibilityConsented = 'accessibility_consented';
}
