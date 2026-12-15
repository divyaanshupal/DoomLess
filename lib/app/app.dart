import 'package:flutter/material.dart';
import 'package:distract/features/dashboard/dashboard_screen.dart';
import 'package:distract/features/onboarding/accessibility_consent_screen.dart';
import 'package:distract/features/splash/splash_screen.dart';

class MyApp extends StatelessWidget {
  final bool shouldGoToDashboard;

  MyApp({super.key, required this.shouldGoToDashboard});

  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey<NavigatorState>();

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      navigatorKey: _navigatorKey,
      debugShowCheckedModeBanner: false,
      title: 'Doomless',
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.deepPurple),
      ),
      home: SplashScreen(
        onDone: () {
          _navigatorKey.currentState?.pushReplacement(
            PageRouteBuilder(
              pageBuilder: (_, __, ___) => shouldGoToDashboard
                  ? const DashboardScreen()
                  : const AccessibilityConsentScreen(),
              transitionDuration: const Duration(milliseconds: 300),
              transitionsBuilder: (_, anim, __, child) =>
                  FadeTransition(opacity: anim, child: child),
            ),
          );
        },
      ),
    );
  }
}
