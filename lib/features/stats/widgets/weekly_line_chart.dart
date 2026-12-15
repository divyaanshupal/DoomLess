import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/theme/app_theme.dart';

class WeeklyLineChart extends StatefulWidget {
  final int totalCount;
  final Map<String, int> weeklyHistory;

  const WeeklyLineChart({
    super.key,
    required this.totalCount,
    required this.weeklyHistory,
  });

  @override
  State<WeeklyLineChart> createState() => _WeeklyLineChartState();
}

class _WeeklyLineChartState extends State<WeeklyLineChart> {
  int? _selectedChartIndex;

  String _getDayInitial(int weekday) {
    const days = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
    return days[weekday - 1];
  }

  @override
  Widget build(BuildContext context) {
    final colors = AppColors.current();
    final List<int> counts = [];
    final List<String> labels = [];

    for (int i = 6; i >= 0; i--) {
      final date = DateTime.now().subtract(Duration(days: i));
      final dateStr =
          "${date.year}-${date.month.toString().padLeft(2, '0')}-${date.day.toString().padLeft(2, '0')}";
      counts.add(
        i == 0 ? widget.totalCount : (widget.weeklyHistory[dateStr] ?? 0),
      );
      labels.add(_getDayInitial(date.weekday));
    }

    int maxCount = counts.reduce((curr, next) => curr > next ? curr : next);
    if (maxCount == 0) maxCount = 1;

    return AnimatedContainer(
      duration: const Duration(milliseconds: 200),
      height: 240,
      padding: const EdgeInsets.fromLTRB(16, 24, 16, 12),
      decoration: BoxDecoration(
        color: colors.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: colors.border),
      ),
      child: LayoutBuilder(
        builder: (context, constraints) {
          final double chartWidth = constraints.maxWidth;
          final double chartHeight = constraints.maxHeight - 24;
          final double stepX = chartWidth / counts.length;

          return Stack(
            clipBehavior: Clip.none,
            children: [
              CustomPaint(
                size: Size(chartWidth, chartHeight),
                painter: _LineChartPainter(
                  counts: counts,
                  maxCount: maxCount,
                  lineColor: colors.textPrimary,
                  cardColor: colors.card,
                ),
              ),
              for (int i = 0; i < counts.length; i++) ...[
                Positioned(
                  bottom: -20,
                  left: (i * stepX) + (stepX / 2) - 10,
                  width: 20,
                  child: Text(
                    labels[i],
                    textAlign: TextAlign.center,
                    style: GoogleFonts.dmSans(
                      fontSize: 11,
                      color: (i == counts.length - 1)
                          ? colors.textPrimary
                          : colors.textMuted,
                      fontWeight: (i == counts.length - 1)
                          ? FontWeight.w700
                          : FontWeight.w500,
                    ),
                  ),
                ),
                Positioned(
                  left: i * stepX,
                  top: 0,
                  width: stepX,
                  height: constraints.maxHeight,
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: () {
                      setState(() {
                        _selectedChartIndex =
                            _selectedChartIndex == i ? null : i;
                      });
                    },
                  ),
                ),
                if (_selectedChartIndex == i)
                  Positioned(
                    left: (i * stepX) + (stepX / 2) - 25,
                    top:
                        chartHeight -
                        10 -
                        ((counts[i] / maxCount) * (chartHeight - 20)) -
                        42,
                    child: IgnorePointer(
                      child: AnimatedOpacity(
                        opacity: 1.0,
                        duration: const Duration(milliseconds: 200),
                        child: Container(
                          width: 50,
                          padding: const EdgeInsets.symmetric(vertical: 6),
                          decoration: BoxDecoration(
                            color: colors.textPrimary,
                            borderRadius: BorderRadius.circular(8),
                            boxShadow: [
                              BoxShadow(
                                color: Colors.black.withOpacity(0.15),
                                blurRadius: 8,
                                offset: const Offset(0, 4),
                              ),
                            ],
                          ),
                          child: Text(
                            '${counts[i]}',
                            textAlign: TextAlign.center,
                            style: GoogleFonts.dmSans(
                              color: colors.bg,
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ],
          );
        },
      ),
    );
  }
}

class _LineChartPainter extends CustomPainter {
  final List<int> counts;
  final int maxCount;
  final Color lineColor;
  final Color cardColor;

  _LineChartPainter({
    required this.counts,
    required this.maxCount,
    required this.lineColor,
    required this.cardColor,
  });

  @override
  void paint(Canvas canvas, Size size) {
    if (counts.isEmpty) return;

    final linePaint = Paint()
      ..color = lineColor
      ..strokeWidth = 2.5
      ..style = PaintingStyle.stroke
      ..strokeCap = StrokeCap.round;

    final path = Path();
    final double stepX = size.width / counts.length;
    final List<Offset> points = [];

    for (int i = 0; i < counts.length; i++) {
      final double x = (i * stepX) + (stepX / 2);
      final double usableHeight = size.height - 20;
      final double y =
          size.height - 10 - ((counts[i] / maxCount) * usableHeight);

      points.add(Offset(x, y));

      if (i == 0) {
        path.moveTo(x, y);
      } else {
        path.lineTo(x, y);
      }
    }

    canvas.drawPath(path, linePaint);

    final dotOuterPaint = Paint()
      ..color = lineColor
      ..style = PaintingStyle.fill;
    final dotInnerPaint = Paint()
      ..color = cardColor
      ..style = PaintingStyle.fill;

    for (var point in points) {
      canvas.drawCircle(point, 5.5, dotOuterPaint);
      canvas.drawCircle(point, 3.0, dotInnerPaint);
    }
  }

  @override
  bool shouldRepaint(covariant _LineChartPainter oldDelegate) =>
      oldDelegate.counts != counts || oldDelegate.maxCount != maxCount;
}
