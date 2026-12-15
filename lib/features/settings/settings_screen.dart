import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/theme/app_theme.dart';

class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final colors = AppColors.current();
    return Center(
      child: Text(
        'Settings Coming Soon',
        style: GoogleFonts.dmSans(color: colors.textPrimary, fontSize: 16),
      ),
    );
  }
}
