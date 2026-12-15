import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:distract/app/app.dart';
import 'package:distract/core/constants/app_channels.dart';
import 'package:distract/core/services/native_tracker_service.dart';
import 'package:distract/core/theme/app_theme.dart';

export 'package:distract/app/app.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final prefs = await SharedPreferences.getInstance();
  final bool hasConsented =
      prefs.getBool(AppPrefKeys.accessibilityConsented) ?? false;

  final bool isAccessibilityEnabled =
      await NativeTrackerService.isAccessibilityEnabled();

  try {
    final batchState = await NativeTrackerService.getBatchState();
    themeModeNotifier.value =
        batchState.isDarkMode ? ThemeMode.dark : ThemeMode.light;
  } catch (_) {}

  // Only navigate straight to Dashboard if user consented AND permission is currently active
  final bool shouldGoToDashboard = hasConsented && isAccessibilityEnabled;

  runApp(MyApp(shouldGoToDashboard: shouldGoToDashboard));
}
