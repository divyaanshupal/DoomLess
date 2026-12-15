import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:distract/app/app.dart';
import 'package:distract/core/constants/app_channels.dart';
import 'package:distract/core/services/native_tracker_service.dart';

export 'package:distract/app/app.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final prefs = await SharedPreferences.getInstance();
  final bool hasConsented =
      prefs.getBool(AppPrefKeys.accessibilityConsented) ?? false;

  final bool isAccessibilityEnabled =
      await NativeTrackerService.isAccessibilityEnabled();

  // Only navigate straight to Dashboard if user consented AND permission is currently active
  final bool shouldGoToDashboard = hasConsented && isAccessibilityEnabled;

  runApp(MyApp(shouldGoToDashboard: shouldGoToDashboard));
}
