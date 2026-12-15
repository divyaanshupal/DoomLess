import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/models/batch_state.dart';
import 'package:distract/core/services/native_tracker_service.dart';
import 'package:distract/core/theme/app_theme.dart';
import 'package:distract/core/widgets/app_toggle.dart';
import 'package:distract/features/dashboard/widgets/batch_progress_card.dart';
import 'package:distract/features/settings/settings_screen.dart';
import 'package:distract/features/stats/stats_screen.dart';

class DashboardScreen extends StatefulWidget {
  const DashboardScreen({super.key});

  @override
  State<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends State<DashboardScreen>
    with WidgetsBindingObserver {
  int _instaCount = 0;
  int _ytCount = 0;
  int get _totalCount => _instaCount + _ytCount;

  bool _isAccessibilityEnabled = false;
  bool _isOverlayEnabled = false;
  int _selectedNav = 0;
  bool _isDialogOpen = false;

  Map<String, int> _weeklyHistory = {};
  int _yesterdayCount = 0;
  BatchState _batchState = BatchState.initial();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _initializeData();

    NativeTrackerService.setMethodHandlers(
      onScrollUpdated: (insta, yt, batchState) {
        if (!mounted) return;
        setState(() {
          _instaCount = insta;
          _ytCount = yt;
          if (batchState != null) {
            _batchState = batchState;
          }
        });
      },
      onOpenSettingsTab: () {
        if (!mounted) return;
        setState(() => _selectedNav = 2);
      },
    );
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _initializeData();
    }
  }

  Future<void> _initializeData() async {
    bool acc = false;
    bool overlay = false;
    int insta = 0;
    int yt = 0;
    Map<String, int> history = {};
    int yesterdayTotal = 0;
    BatchState batchState = _batchState;
    bool openSettings = false;

    try {
      acc = await NativeTrackerService.isAccessibilityEnabled();
      overlay = await NativeTrackerService.isOverlayEnabled();

      final counts = await NativeTrackerService.getInitialCount();
      insta = counts.insta;
      yt = counts.yt;

      history = await NativeTrackerService.getScrollHistory();
      if (history.isNotEmpty) {
        final yesterday = DateTime.now().subtract(const Duration(days: 1));
        final yesterdayStr =
            "${yesterday.year}-${yesterday.month.toString().padLeft(2, '0')}-${yesterday.day.toString().padLeft(2, '0')}";
        yesterdayTotal = history[yesterdayStr] ?? 0;
      }

      batchState = await NativeTrackerService.getBatchState();
      openSettings = await NativeTrackerService.consumeOpenSettings();
    } catch (e) {
      debugPrint("Error fetching data: $e");
    }

    if (mounted) {
      themeModeNotifier.value =
          batchState.isDarkMode ? ThemeMode.dark : ThemeMode.light;
      setState(() {
        _isAccessibilityEnabled = acc;
        _isOverlayEnabled = overlay;
        _instaCount = insta;
        _ytCount = yt;
        _weeklyHistory = history;
        _yesterdayCount = yesterdayTotal;
        _batchState = batchState;
        if (openSettings) {
          _selectedNav = 2;
        }
      });

      if (!acc || !overlay) {
        if (!_isDialogOpen) {
          WidgetsBinding.instance.addPostFrameCallback((_) {
            _showPermissionOnboardingDialog();
          });
        }
      } else {
        if (_isDialogOpen) {
          Navigator.of(context, rootNavigator: true).pop();
          _isDialogOpen = false;
        }
      }
    }
  }

  Future<void> _saveBatchConfig(bool enabled, List<int> batches) async {
    final updated = await NativeTrackerService.saveBatchConfig(
      enabled: enabled,
      batches: batches,
    );
    if (mounted) {
      setState(() => _batchState = updated);
    }
  }

  Future<void> _unlockNextBatch() async {
    final updated = await NativeTrackerService.unlockNextBatch();
    if (mounted) {
      setState(() => _batchState = updated);
    }
  }

  Future<void> _toggleDarkMode(bool isDark) async {
    themeModeNotifier.value = isDark ? ThemeMode.dark : ThemeMode.light;
    await NativeTrackerService.setDarkMode(isDark);
  }

  void _showPermissionOnboardingDialog() {
    final colors = AppColors.current();
    _isDialogOpen = true;
    showDialog(
      context: context,
      barrierDismissible: false,
      barrierColor: Colors.black.withOpacity(0.45),
      builder: (context) => PopScope(
        canPop: false,
        child: Dialog(
          backgroundColor: Colors.transparent,
          insetPadding: const EdgeInsets.symmetric(horizontal: 24),
          child: Container(
            padding: const EdgeInsets.fromLTRB(24, 28, 24, 20),
            decoration: BoxDecoration(
              color: colors.card,
              borderRadius: BorderRadius.circular(24),
              border: Border.all(color: colors.border),
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  width: 52,
                  height: 52,
                  decoration: BoxDecoration(
                    color: colors.surface,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: colors.border),
                  ),
                  child: Icon(
                    Icons.shield_outlined,
                    color: colors.textPrimary,
                    size: 24,
                  ),
                ),
                const SizedBox(height: 18),
                Text(
                  'Permissions needed',
                  style: GoogleFonts.dmSans(
                    fontSize: 19,
                    fontWeight: FontWeight.w600,
                    letterSpacing: -0.3,
                    color: colors.textPrimary,
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  'Doomless requires two permission of Accessibility Service to read screen nodes and overlay permission to display the floating counter . No personal data ever leaves your device',
                  style: GoogleFonts.dmSans(
                    fontSize: 13.5,
                    height: 1.45,
                    color: colors.textSecondary,
                  ),
                ),
                const SizedBox(height: 20),
                _buildDialogPermissionRow(
                  colors: colors,
                  icon: Icons.track_changes_rounded,
                  label: 'Accessibility access',
                ),
                const SizedBox(height: 10),
                _buildDialogPermissionRow(
                  colors: colors,
                  icon: Icons.layers_rounded,
                  label: 'Display over other apps',
                ),
                const SizedBox(height: 24),
                Row(
                  children: [
                    Expanded(
                      child: TextButton(
                        style: TextButton.styleFrom(
                          padding: const EdgeInsets.symmetric(vertical: 14),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                        ),
                        onPressed: () => SystemNavigator.pop(),
                        child: Text(
                          'Not now',
                          style: GoogleFonts.dmSans(
                            fontSize: 14,
                            fontWeight: FontWeight.w500,
                            color: colors.textSecondary,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: ElevatedButton(
                        style: ElevatedButton.styleFrom(
                          backgroundColor: colors.textPrimary,
                          foregroundColor: colors.bg,
                          elevation: 0,
                          padding: const EdgeInsets.symmetric(vertical: 14),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                        ),
                        onPressed: () {
                          if (!_isAccessibilityEnabled) {
                            NativeTrackerService.openAccessibilitySettings();
                          } else if (!_isOverlayEnabled) {
                            NativeTrackerService.openOverlaySettings();
                          }
                        },
                        child: Text(
                          'Continue',
                          style: GoogleFonts.dmSans(
                            fontSize: 14,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    ).then((_) {
      _isDialogOpen = false;
    });
  }

  Widget _buildDialogPermissionRow({
    required AppColors colors,
    required IconData icon,
    required String label,
  }) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: colors.border),
      ),
      child: Row(
        children: [
          Icon(icon, size: 17, color: colors.textSecondary),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              label,
              style: GoogleFonts.dmSans(
                fontSize: 13.5,
                fontWeight: FontWeight.w500,
                color: colors.textPrimary,
              ),
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<ThemeMode>(
      valueListenable: themeModeNotifier,
      builder: (context, _, __) {
        final colors = AppColors.current();
        return Scaffold(
          backgroundColor: colors.bg,
          body: SafeArea(
            child: Column(
              children: [
                Expanded(
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 300),
                    switchInCurve: Curves.easeOutCubic,
                    switchOutCurve: Curves.easeInCubic,
                    transitionBuilder:
                        (Widget child, Animation<double> animation) {
                      return FadeTransition(
                        opacity: animation,
                        child: ScaleTransition(
                          scale: Tween<double>(
                            begin: 0.96,
                            end: 1.0,
                          ).animate(animation),
                          child: child,
                        ),
                      );
                    },
                    child: _buildCurrentTab(colors),
                  ),
                ),
                _buildBottomNav(colors),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _buildCurrentTab(AppColors colors) {
    if (_selectedNav == 0) {
      return _buildHomeContent(colors, key: const ValueKey('homeTab'));
    } else if (_selectedNav == 1) {
      return StatsScreen(
        key: const ValueKey('statsTab'),
        themeNotifier: themeModeNotifier,
        totalCount: _totalCount,
        yesterdayCount: _yesterdayCount,
        weeklyHistory: _weeklyHistory,
      );
    } else {
      return SettingsScreen(
        key: const ValueKey('settingsTab'),
        batchState: _batchState,
        onSaveBatchConfig: _saveBatchConfig,
        onUnlockNextBatch: _unlockNextBatch,
        onToggleDarkMode: _toggleDarkMode,
      );
    }
  }

  Widget _buildHomeContent(AppColors colors, {Key? key}) {
    return Column(
      key: key,
      children: [
        _buildHeader(colors),
        Expanded(
          child: SingleChildScrollView(
            physics: const BouncingScrollPhysics(),
            padding: const EdgeInsets.fromLTRB(20, 24, 20, 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _buildCounterCard(colors),
                const SizedBox(height: 14),
                BatchProgressCard(
                  batchState: _batchState,
                  onConfigure: () => setState(() => _selectedNav = 2),
                  onUnlockNext: _unlockNextBatch,
                ),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'Platform Breakdown'),
                const SizedBox(height: 12),
                _buildPlatformStatRow(
                  colors: colors,
                  title: 'Instagram Reels',
                  icon: Icons.camera_alt_rounded,
                  count: _instaCount,
                ),
                const SizedBox(height: 10),
                _buildPlatformStatRow(
                  colors: colors,
                  title: 'YouTube Shorts',
                  icon: Icons.play_circle_fill_rounded,
                  count: _ytCount,
                ),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'Permissions'),
                const SizedBox(height: 12),
                _buildPermissionCard(
                  colors: colors,
                  title: 'Background tracker',
                  subtitle: _isAccessibilityEnabled
                      ? 'Active'
                      : 'Needs accessibility permission',
                  icon: Icons.track_changes_rounded,
                  isEnabled: _isAccessibilityEnabled,
                  onTap: () => NativeTrackerService.openAccessibilitySettings(),
                ),
                const SizedBox(height: 10),
                _buildPermissionCard(
                  colors: colors,
                  title: 'Floating overlay',
                  subtitle: _isOverlayEnabled
                      ? 'Active'
                      : 'Needs display over other apps',
                  icon: Icons.layers_rounded,
                  isEnabled: _isOverlayEnabled,
                  onTap: () => NativeTrackerService.openOverlaySettings(),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildHeader(AppColors colors) {
    final isDark = colors.isDark;
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 0),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'TODAY',
                style: GoogleFonts.dmSans(
                  fontSize: 11,
                  fontWeight: FontWeight.w500,
                  letterSpacing: 1.2,
                  color: colors.textMuted,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                'DoomScrolls',
                style: GoogleFonts.dmSans(
                  fontSize: 26,
                  fontWeight: FontWeight.w600,
                  letterSpacing: -0.5,
                  color: colors.textPrimary,
                ),
              ),
            ],
          ),
          const Spacer(),
          GestureDetector(
            onTap: () => _toggleDarkMode(!isDark),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 200),
              width: 40,
              height: 40,
              decoration: BoxDecoration(
                color: colors.surface,
                shape: BoxShape.circle,
                border: Border.all(color: colors.border),
              ),
              child: Icon(
                isDark ? Icons.light_mode_rounded : Icons.dark_mode_rounded,
                color: colors.textSecondary,
                size: 18,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildCounterCard(AppColors colors) {
    return AnimatedContainer(
      duration: const Duration(milliseconds: 250),
      width: double.infinity,
      padding: const EdgeInsets.symmetric(vertical: 36, horizontal: 24),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(24),
        border: Border.all(color: colors.border),
      ),
      child: Column(
        children: [
          Text(
            'TOTAL SWIPES',
            style: GoogleFonts.dmSans(
              fontSize: 10,
              fontWeight: FontWeight.w500,
              letterSpacing: 1.1,
              color: colors.textMuted,
            ),
          ),
          const SizedBox(height: 12),
          Text(
            '$_totalCount',
            style: GoogleFonts.dmSans(
              fontSize: 80,
              fontWeight: FontWeight.w700,
              letterSpacing: -4,
              color: colors.textPrimary,
              height: 1,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'combined across platforms',
            style: GoogleFonts.dmSans(
              fontSize: 13,
              color: colors.textMuted,
              fontWeight: FontWeight.w400,
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildSectionLabel(AppColors colors, String text) {
    return Text(
      text.toUpperCase(),
      style: GoogleFonts.dmSans(
        fontSize: 10,
        fontWeight: FontWeight.w500,
        letterSpacing: 1.1,
        color: colors.textMuted,
      ),
    );
  }

  Widget _buildPlatformStatRow({
    required AppColors colors,
    required String title,
    required IconData icon,
    required int count,
  }) {
    return AnimatedContainer(
      duration: const Duration(milliseconds: 200),
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
      decoration: BoxDecoration(
        color: colors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: colors.border),
      ),
      child: Row(
        children: [
          AnimatedContainer(
            duration: const Duration(milliseconds: 200),
            width: 42,
            height: 42,
            decoration: BoxDecoration(
              color: colors.surface,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: colors.border),
            ),
            child: Icon(icon, color: colors.textSecondary, size: 20),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Text(
              title,
              style: GoogleFonts.dmSans(
                fontSize: 15,
                fontWeight: FontWeight.w500,
                color: colors.textPrimary,
              ),
            ),
          ),
          Text(
            count.toString(),
            style: GoogleFonts.dmSans(
              fontSize: 20,
              fontWeight: FontWeight.w600,
              color: colors.textPrimary,
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPermissionCard({
    required AppColors colors,
    required String title,
    required String subtitle,
    required IconData icon,
    required bool isEnabled,
    required VoidCallback onTap,
  }) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        decoration: BoxDecoration(
          color: isEnabled ? colors.activeGreenBg : colors.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: isEnabled ? colors.activeGreenBorder : colors.border,
          ),
        ),
        child: Row(
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 200),
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: isEnabled ? colors.activeGreenBg : colors.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(
                  color: isEnabled ? colors.activeGreenBorder : colors.border,
                ),
              ),
              child: Icon(
                icon,
                color: isEnabled ? colors.activeGreen : colors.textSecondary,
                size: 20,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: GoogleFonts.dmSans(
                      fontSize: 15,
                      fontWeight: FontWeight.w500,
                      color: colors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    subtitle,
                    style: GoogleFonts.dmSans(
                      fontSize: 12,
                      color: isEnabled ? colors.activeGreen : colors.textMuted,
                      fontWeight: FontWeight.w400,
                    ),
                  ),
                ],
              ),
            ),
            AppToggle(isOn: isEnabled),
          ],
        ),
      ),
    );
  }

  Widget _buildBottomNav(AppColors colors) {
    final items = [
      (Icons.home_rounded, 'Home'),
      (Icons.bar_chart_rounded, 'Stats'),
      (Icons.settings_rounded, 'Settings'),
    ];
    return AnimatedContainer(
      duration: const Duration(milliseconds: 250),
      decoration: BoxDecoration(
        color: colors.bg,
        border: Border(top: BorderSide(color: colors.border)),
      ),
      padding: const EdgeInsets.fromLTRB(20, 12, 20, 16),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceAround,
        children: List.generate(items.length, (i) {
          final selected = _selectedNav == i;
          return GestureDetector(
            onTap: () {
              setState(() => _selectedNav = i);
            },
            behavior: HitTestBehavior.opaque,
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 150),
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              decoration: BoxDecoration(
                color: selected ? colors.surface : Colors.transparent,
                borderRadius: BorderRadius.circular(12),
              ),
              child: Row(
                children: [
                  Icon(
                    items[i].$1,
                    size: 20,
                    color: selected ? colors.textPrimary : colors.textMuted,
                  ),
                  if (selected) ...[
                    const SizedBox(width: 6),
                    Text(
                      items[i].$2,
                      style: GoogleFonts.dmSans(
                        fontSize: 13,
                        fontWeight: FontWeight.w500,
                        color: colors.textPrimary,
                      ),
                    ),
                  ],
                ],
              ),
            ),
          );
        }),
      ),
    );
  }
}
