import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/services/usage_stats_service.dart';
import 'package:distract/core/theme/app_theme.dart';
import 'package:distract/features/stats/widgets/weekly_line_chart.dart';

class StatsScreen extends StatefulWidget {
  final ValueNotifier<ThemeMode> themeNotifier;
  final int totalCount;
  final int yesterdayCount;
  final Map<String, int> weeklyHistory;

  const StatsScreen({
    super.key,
    required this.themeNotifier,
    required this.totalCount,
    required this.yesterdayCount,
    required this.weeklyHistory,
  });

  @override
  State<StatsScreen> createState() => _StatsScreenState();
}

class _StatsScreenState extends State<StatsScreen> with WidgetsBindingObserver {
  bool _hasPermission = false;
  List<Map<dynamic, dynamic>> _appUsageList = [];
  bool _isLoading = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _loadUsageData();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _loadUsageData();
    }
  }

  Future<void> _loadUsageData() async {
    setState(() => _isLoading = true);
    try {
      final bool hasPerm = await UsageStatsService.hasUsagePermission();
      if (hasPerm) {
        final data = await UsageStatsService.getDailyUsage();
        setState(() {
          _appUsageList = data;
        });
      }
      setState(() {
        _hasPermission = hasPerm;
        _isLoading = false;
      });
    } catch (e) {
      debugPrint('Usage stats error: $e');
      setState(() => _isLoading = false);
    }
  }

  AppColors get _colors =>
      AppColors(widget.themeNotifier.value == ThemeMode.dark);

  String _formatTime(int minutes) {
    if (minutes < 60) return '${minutes}m';
    final int h = minutes ~/ 60;
    final int m = minutes % 60;
    return '${h}h ${m}m';
  }

  String _getEstimatedScrollTime() {
    final int totalSeconds = widget.totalCount * 15;
    final int minutes = totalSeconds ~/ 60;

    if (minutes == 0 && widget.totalCount > 0) return '<1m';
    return _formatTime(minutes);
  }

  String _getTimeSaved() {
    const int dailyGoalMinutes = 60;
    final int estimatedMinutesSpent = (widget.totalCount * 15) ~/ 60;
    final int minutesSaved = dailyGoalMinutes - estimatedMinutesSpent;

    if (minutesSaved <= 0) return '0m';
    return _formatTime(minutesSaved);
  }

  String _getTrendText() {
    if (widget.yesterdayCount == 0) {
      return widget.totalCount > 0 ? '↑100%' : '--';
    }

    final int diff = widget.totalCount - widget.yesterdayCount;
    final int percent = ((diff.abs() / widget.yesterdayCount) * 100).toInt();
    final String sign = diff >= 0 ? '↑' : '↓';
    return '$sign$percent%';
  }

  void _showInfoDialog(String title, String description) {
    final colors = _colors;
    showDialog(
      context: context,
      barrierColor: Colors.black.withOpacity(0.45),
      builder: (context) => Dialog(
        backgroundColor: Colors.transparent,
        insetPadding: const EdgeInsets.symmetric(horizontal: 24),
        child: Container(
          padding: const EdgeInsets.fromLTRB(24, 28, 24, 24),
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
                width: 48,
                height: 48,
                decoration: BoxDecoration(
                  color: colors.surface,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: colors.border),
                ),
                child: Icon(
                  Icons.info_outline_rounded,
                  color: colors.textPrimary,
                  size: 22,
                ),
              ),
              const SizedBox(height: 18),
              Text(
                title,
                style: GoogleFonts.dmSans(
                  fontSize: 19,
                  fontWeight: FontWeight.w600,
                  letterSpacing: -0.3,
                  color: colors.textPrimary,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                description,
                style: GoogleFonts.dmSans(
                  fontSize: 14,
                  height: 1.45,
                  color: colors.textSecondary,
                ),
              ),
              const SizedBox(height: 24),
              SizedBox(
                width: double.infinity,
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
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(
                    'Got it',
                    style: GoogleFonts.dmSans(
                      fontSize: 14,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final colors = _colors;
    return Column(
      children: [
        _buildHeader(colors),
        Expanded(
          child: SingleChildScrollView(
            physics: const BouncingScrollPhysics(),
            padding: const EdgeInsets.fromLTRB(20, 24, 20, 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _buildMiniStats(colors),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'Past 7 Days'),
                const SizedBox(height: 12),
                WeeklyLineChart(
                  totalCount: widget.totalCount,
                  weeklyHistory: widget.weeklyHistory,
                ),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'True App Usage (Today)'),
                const SizedBox(height: 12),
                _isLoading
                    ? Center(
                        child: Padding(
                          padding: const EdgeInsets.all(20),
                          child: CircularProgressIndicator(
                            color: colors.accent,
                          ),
                        ),
                      )
                    : !_hasPermission
                        ? _buildPermissionRequest(colors)
                        : _buildStatsList(colors),
              ],
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildHeader(AppColors colors) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 0),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          Container(
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: colors.surface,
              shape: BoxShape.circle,
              border: Border.all(color: colors.border),
            ),
            child: Icon(
              Icons.bar_chart_rounded,
              color: colors.textPrimary,
              size: 18,
            ),
          ),
          const SizedBox(width: 12),
          Text(
            'Insights',
            style: GoogleFonts.dmSans(
              fontSize: 26,
              fontWeight: FontWeight.w600,
              letterSpacing: -0.5,
              color: colors.textPrimary,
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

  Widget _buildMiniStats(AppColors colors) {
    return Row(
      children: [
        _buildMiniStatCard(
          colors: colors,
          value: _getEstimatedScrollTime(),
          label: 'Est. time spent',
          dialogTitle: 'Estimated Time',
          dialogBody:
              'This is an estimate calculated by assuming an average of 15 seconds spent per swipe/video on short-form platforms.',
        ),
        const SizedBox(width: 10),
        _buildMiniStatCard(
          colors: colors,
          value: _getTimeSaved(),
          label: 'Goal time saved',
          dialogTitle: 'Time Saved',
          dialogBody:
              'This is calculated based on a healthy daily limit of 60 minutes of screen time. Every minute you stay under this limit is counted as time saved.',
        ),
        const SizedBox(width: 10),
        _buildMiniStatCard(
          colors: colors,
          value: _getTrendText(),
          label: 'vs yesterday',
        ),
      ],
    );
  }

  Widget _buildMiniStatCard({
    required AppColors colors,
    required String value,
    required String label,
    String? dialogTitle,
    String? dialogBody,
  }) {
    return Expanded(
      child: GestureDetector(
        onTap: dialogBody != null
            ? () => _showInfoDialog(dialogTitle ?? label, dialogBody)
            : null,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 250),
          padding: const EdgeInsets.symmetric(vertical: 14, horizontal: 8),
          decoration: BoxDecoration(
            color: colors.surface,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: colors.border),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              Text(
                value,
                style: GoogleFonts.dmSans(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                  color: colors.textPrimary,
                  letterSpacing: -0.5,
                ),
              ),
              const SizedBox(height: 2),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    label,
                    textAlign: TextAlign.center,
                    style: GoogleFonts.dmSans(
                      fontSize: 9,
                      color: colors.textMuted,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  if (dialogBody != null) ...[
                    const SizedBox(width: 3),
                    Icon(
                      Icons.info_outline_rounded,
                      size: 10,
                      color: colors.textMuted,
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPermissionRequest(AppColors colors) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(24),
      decoration: BoxDecoration(
        color: colors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: colors.border),
      ),
      child: Column(
        children: [
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: colors.surface,
              shape: BoxShape.circle,
            ),
            child: Icon(
              Icons.pie_chart_outline_rounded,
              size: 32,
              color: colors.textSecondary,
            ),
          ),
          const SizedBox(height: 16),
          Text(
            'Unlock App Usage',
            style: GoogleFonts.dmSans(
              fontSize: 16,
              fontWeight: FontWeight.w600,
              color: colors.textPrimary,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'Grant Usage Access to see exactly how much time you spend on each app.',
            textAlign: TextAlign.center,
            style: GoogleFonts.dmSans(
              fontSize: 13,
              color: colors.textSecondary,
              height: 1.4,
            ),
          ),
          const SizedBox(height: 20),
          SizedBox(
            width: double.infinity,
            child: ElevatedButton(
              style: ElevatedButton.styleFrom(
                backgroundColor: colors.textPrimary,
                foregroundColor: colors.bg,
                elevation: 0,
                padding: const EdgeInsets.symmetric(vertical: 14),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
              onPressed: () => UsageStatsService.openUsageSettings(),
              child: Text(
                'Grant Permission',
                style: GoogleFonts.dmSans(fontWeight: FontWeight.w600),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildStatsList(AppColors colors) {
    if (_appUsageList.isEmpty) {
      return Container(
        width: double.infinity,
        padding: const EdgeInsets.all(32),
        decoration: BoxDecoration(
          color: colors.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: colors.border),
        ),
        child: Center(
          child: Text(
            'No app usage recorded today yet.',
            style: GoogleFonts.dmSans(color: colors.textSecondary),
          ),
        ),
      );
    }

    final int maxMinutes =
        _appUsageList.isNotEmpty ? _appUsageList.first['minutes'] as int : 1;

    return Container(
      decoration: BoxDecoration(
        color: colors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: colors.border),
      ),
      child: ListView.separated(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: _appUsageList.length,
        separatorBuilder: (context, index) =>
            Divider(height: 1, color: colors.border, indent: 20, endIndent: 20),
        itemBuilder: (context, index) {
          final app = _appUsageList[index];
          final String name = app['appName'] as String;
          final int mins = app['minutes'] as int;
          final double percentage = (mins / maxMinutes).clamp(0.0, 1.0);

          return Padding(
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Text(
                      name,
                      style: GoogleFonts.dmSans(
                        fontWeight: FontWeight.w500,
                        fontSize: 14,
                        color: colors.textPrimary,
                      ),
                    ),
                    Text(
                      _formatTime(mins),
                      style: GoogleFonts.dmSans(
                        fontWeight: FontWeight.w600,
                        fontSize: 14,
                        color: colors.textPrimary,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Stack(
                  children: [
                    Container(
                      height: 6,
                      decoration: BoxDecoration(
                        color: colors.surface,
                        borderRadius: BorderRadius.circular(3),
                      ),
                    ),
                    FractionallySizedBox(
                      widthFactor: percentage,
                      child: Container(
                        height: 6,
                        decoration: BoxDecoration(
                          color: colors.accent,
                          borderRadius: BorderRadius.circular(3),
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}
