import 'package:flutter/material.dart';
import 'package:distract/core/theme/app_theme.dart';

class AppToggle extends StatelessWidget {
  final bool isOn;

  const AppToggle({super.key, required this.isOn});

  @override
  Widget build(BuildContext context) {
    final colors = AppColors.current();
    return AnimatedContainer(
      duration: const Duration(milliseconds: 200),
      width: 46,
      height: 27,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(14),
        color: isOn ? colors.activeGreen : colors.border,
      ),
      child: Stack(
        alignment: Alignment.center,
        children: [
          AnimatedAlign(
            duration: const Duration(milliseconds: 200),
            curve: Curves.easeInOut,
            alignment: isOn ? Alignment.centerRight : Alignment.centerLeft,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 3),
              child: Container(
                width: 21,
                height: 21,
                decoration: const BoxDecoration(
                  color: Colors.white,
                  shape: BoxShape.circle,
                  boxShadow: [
                    BoxShadow(
                      color: Color(0x33000000),
                      blurRadius: 4,
                      offset: Offset(0, 1),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
