import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

/// Global theme mode notifier shared across splash, onboarding, and dashboard.
final ValueNotifier<ThemeMode> themeModeNotifier = ValueNotifier(
  ThemeMode.light,
);

/// Centralized color palette for light and dark themes.
class AppColors {
  final bool isDark;

  const AppColors(this.isDark);

  factory AppColors.current() =>
      AppColors(themeModeNotifier.value == ThemeMode.dark);

  Color get bg => isDark ? const Color(0xFF111111) : const Color(0xFFFFFFFF);
  Color get surface =>
      isDark ? const Color(0xFF1A1A1A) : const Color(0xFFF7F7F5);
  Color get card => isDark ? const Color(0xFF1E1E1E) : const Color(0xFFFFFFFF);
  Color get splashLogoSurface =>
      isDark ? const Color(0xFF1E1E1E) : const Color(0xFFF7F7F5);

  Color get textPrimary =>
      isDark ? const Color(0xFFF2F2F2) : const Color(0xFF1A1A1A);
  Color get textSecondary =>
      isDark ? const Color(0xFF9A9A9A) : const Color(0xFF6B6B6B);
  Color get textMuted =>
      isDark ? const Color(0xFF5A5A5A) : const Color(0xFFA0A0A0);

  Color get border =>
      isDark ? const Color(0xFF2A2A2A) : const Color(0xFFEEEEEE);

  Color get activeGreen =>
      isDark ? const Color(0xFF4ADE80) : const Color(0xFF16A34A);
  Color get activeGreenBg =>
      activeGreen.withOpacity(isDark ? 0.08 : 0.07);
  Color get activeGreenBorder =>
      activeGreen.withOpacity(isDark ? 0.2 : 0.25);

  Color get alertRed =>
      isDark ? const Color(0xFFF87171) : const Color(0xFFE24B4A);
  Color get alertRedBg =>
      alertRed.withOpacity(isDark ? 0.10 : 0.07);
  Color get alertRedBorder =>
      alertRed.withOpacity(isDark ? 0.26 : 0.24);

  Color get accent => textPrimary;
}

/// Application ThemeData factory.
class AppTheme {
  AppTheme._();

  static ThemeData build(Brightness brightness) {
    final isDark = brightness == Brightness.dark;
    final colors = AppColors(isDark);
    final textTheme = GoogleFonts.dmSansTextTheme(
      ThemeData(brightness: brightness).textTheme,
    );

    return ThemeData(
      brightness: brightness,
      textTheme: textTheme,
      scaffoldBackgroundColor: colors.bg,
      colorScheme: ColorScheme(
        brightness: brightness,
        primary: colors.textPrimary,
        onPrimary: colors.bg,
        secondary: isDark ? const Color(0xFF1E1E1E) : const Color(0xFFF7F7F5),
        onSecondary: colors.textPrimary,
        surface: colors.card,
        onSurface: colors.textPrimary,
        error: const Color(0xFFE24B4A),
        onError: const Color(0xFFFFFFFF),
      ),
      useMaterial3: true,
    );
  }
}
