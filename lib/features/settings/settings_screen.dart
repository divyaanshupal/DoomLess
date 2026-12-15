import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/models/batch_state.dart';
import 'package:distract/core/theme/app_theme.dart';
import 'package:distract/core/widgets/app_toggle.dart';

class SettingsScreen extends StatefulWidget {
  final BatchState batchState;
  final Future<void> Function(bool enabled, List<int> batches) onSaveBatchConfig;
  final Future<void> Function() onUnlockNextBatch;
  final Future<void> Function(bool isDark) onToggleDarkMode;

  const SettingsScreen({
    super.key,
    required this.batchState,
    required this.onSaveBatchConfig,
    required this.onUnlockNextBatch,
    required this.onToggleDarkMode,
  });

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  static const List<List<int>> _presets = [
    [30, 20, 10],
    [20, 15, 10],
    [15, 15, 15],
  ];

  bool _isPresetSelected(List<int> preset) {
    final current = widget.batchState.batches;
    if (current.length != preset.length) return false;
    for (int i = 0; i < current.length; i++) {
      if (current[i] != preset[i]) return false;
    }
    return true;
  }

  String _checkpointSummary(List<int> batches) {
    int sum = 0;
    final points = <int>[];
    for (final b in batches) {
      sum += b;
      points.add(sum);
    }
    return points.join(' → ');
  }

  Future<void> _updateBatchValue(int index, int newValue) async {
    final updated = List<int>.from(widget.batchState.batches);
    updated[index] = newValue.clamp(1, 500);
    await widget.onSaveBatchConfig(widget.batchState.enabled, updated);
  }

  Future<void> _removeBatch(int index) async {
    if (widget.batchState.batches.length <= 1) return;
    final updated = List<int>.from(widget.batchState.batches)..removeAt(index);
    await widget.onSaveBatchConfig(widget.batchState.enabled, updated);
  }

  Future<void> _showBatchNumberDialog({
    required AppColors colors,
    required String title,
    required int initialValue,
    required Future<void> Function(int value) onConfirm,
  }) async {
    final selected = await showDialog<int>(
      context: context,
      barrierColor: Colors.black.withOpacity(0.45),
      builder: (_) => _BatchNumberDialog(
        colors: colors,
        title: title,
        initialValue: initialValue,
      ),
    );

    if (selected != null) {
      await onConfirm(selected);
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = AppColors.current();
    final batch = widget.batchState;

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
                _buildSectionLabel(colors, 'Scroll Batches'),
                const SizedBox(height: 12),
                _buildBatchToggleCard(colors, batch),
                const SizedBox(height: 12),
                _buildBatchBuilderCard(colors, batch),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'Appearance'),
                const SizedBox(height: 12),
                _buildThemeCard(colors),
                const SizedBox(height: 28),
                _buildSectionLabel(colors, 'Privacy'),
                const SizedBox(height: 12),
                _buildAboutCard(colors),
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
              Icons.tune_rounded,
              color: colors.textPrimary,
              size: 18,
            ),
          ),
          const SizedBox(width: 12),
          Text(
            'Settings',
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

  Widget _buildBatchToggleCard(AppColors colors, BatchState batch) {
    final enabled = batch.enabled;
    return GestureDetector(
      onTap: () {
        HapticFeedback.selectionClick();
        widget.onSaveBatchConfig(!enabled, batch.batches);
      },
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        decoration: BoxDecoration(
          color: enabled ? colors.activeGreenBg : colors.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: enabled ? colors.activeGreenBorder : colors.border,
          ),
        ),
        child: Row(
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 200),
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: enabled ? colors.activeGreenBg : colors.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(
                  color: enabled ? colors.activeGreenBorder : colors.border,
                ),
              ),
              child: Icon(
                Icons.shield_moon_outlined,
                color: enabled ? colors.activeGreen : colors.textSecondary,
                size: 20,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Batch Guard',
                    style: GoogleFonts.dmSans(
                      fontSize: 15,
                      fontWeight: FontWeight.w500,
                      color: colors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    enabled
                        ? 'Blocks YouTube & Instagram at each limit'
                        : 'Enable sequential scroll checkpoints',
                    style: GoogleFonts.dmSans(
                      fontSize: 12,
                      color: enabled ? colors.activeGreen : colors.textMuted,
                    ),
                  ),
                ],
              ),
            ),
            AppToggle(isOn: enabled),
          ],
        ),
      ),
    );
  }

  Widget _buildBatchBuilderCard(AppColors colors, BatchState batch) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: colors.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: colors.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  'Daily Checkpoints',
                  style: GoogleFonts.dmSans(
                    fontSize: 15,
                    fontWeight: FontWeight.w600,
                    color: colors.textPrimary,
                  ),
                ),
              ),
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 4,
                ),
                decoration: BoxDecoration(
                  color: colors.surface,
                  borderRadius: BorderRadius.circular(8),
                  border: Border.all(color: colors.border),
                ),
                child: Text(
                  '${batch.totalBudget} total',
                  style: GoogleFonts.dmSans(
                    fontSize: 11.5,
                    fontWeight: FontWeight.w600,
                    color: colors.textPrimary,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),

          // Quick Presets
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: _presets.map((preset) {
              final selected = _isPresetSelected(preset);
              return GestureDetector(
                onTap: () {
                  HapticFeedback.selectionClick();
                  widget.onSaveBatchConfig(true, preset);
                },
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 180),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 11,
                    vertical: 6,
                  ),
                  decoration: BoxDecoration(
                    color: selected ? colors.textPrimary : colors.surface,
                    borderRadius: BorderRadius.circular(10),
                    border: Border.all(
                      color: selected ? colors.textPrimary : colors.border,
                    ),
                  ),
                  child: Text(
                    preset.join(' · '),
                    style: GoogleFonts.dmSans(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: selected ? colors.bg : colors.textSecondary,
                    ),
                  ),
                ),
              );
            }).toList(),
          ),
          const SizedBox(height: 16),

          // Individual Batch Rows
          ...List.generate(batch.batches.length, (i) {
            final size = batch.batches[i];
            final isCompleted = batch.enabled && i < batch.unlockedBatchIndex;
            final isActive = batch.enabled && i == batch.unlockedBatchIndex;

            return Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 10,
                ),
                decoration: BoxDecoration(
                  color: colors.surface,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(
                    color: isCompleted
                        ? colors.activeGreenBorder
                        : isActive
                            ? colors.textPrimary
                            : colors.border,
                  ),
                ),
                child: Row(
                  children: [
                    Container(
                      width: 26,
                      height: 26,
                      decoration: BoxDecoration(
                        color: isCompleted ? colors.activeGreenBg : colors.card,
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: isCompleted
                              ? colors.activeGreenBorder
                              : colors.border,
                        ),
                      ),
                      child: Center(
                        child: Text(
                          isCompleted ? '✓' : '${i + 1}',
                          style: GoogleFonts.dmSans(
                            fontSize: 11.5,
                            fontWeight: FontWeight.w700,
                            color: isCompleted
                                ? colors.activeGreen
                                : colors.textPrimary,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: GestureDetector(
                        onTap: () => _showBatchNumberDialog(
                          colors: colors,
                          title: 'Batch ${i + 1} Limit',
                          initialValue: size,
                          onConfirm: (val) => _updateBatchValue(i, val),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Batch ${i + 1}',
                              style: GoogleFonts.dmSans(
                                fontSize: 13.5,
                                fontWeight: FontWeight.w600,
                                color: colors.textPrimary,
                              ),
                            ),
                            Text(
                              'Tap number to edit',
                              style: GoogleFonts.dmSans(
                                fontSize: 11,
                                color: colors.textMuted,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    _buildStepButton(
                      colors: colors,
                      icon: Icons.remove_rounded,
                      onTap: () {
                        if (size > 5) {
                          _updateBatchValue(i, size - 5);
                        } else if (size > 1) {
                          _updateBatchValue(i, 1);
                        }
                      },
                    ),
                    GestureDetector(
                      onTap: () => _showBatchNumberDialog(
                        colors: colors,
                        title: 'Batch ${i + 1} Limit',
                        initialValue: size,
                        onConfirm: (val) => _updateBatchValue(i, val),
                      ),
                      child: Container(
                        constraints: const BoxConstraints(minWidth: 44),
                        alignment: Alignment.center,
                        child: Text(
                          '$size',
                          style: GoogleFonts.dmSans(
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            color: colors.textPrimary,
                          ),
                        ),
                      ),
                    ),
                    _buildStepButton(
                      colors: colors,
                      icon: Icons.add_rounded,
                      onTap: () => _updateBatchValue(i, size + 5),
                    ),
                    if (batch.batches.length > 1) ...[
                      const SizedBox(width: 6),
                      GestureDetector(
                        onTap: () => _removeBatch(i),
                        child: Padding(
                          padding: const EdgeInsets.all(4),
                          child: Icon(
                            Icons.close_rounded,
                            size: 16,
                            color: colors.textMuted,
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            );
          }),

          if (batch.batches.length < 8) ...[
            const SizedBox(height: 4),
            GestureDetector(
              onTap: () => _showBatchNumberDialog(
                colors: colors,
                title: 'Add Batch ${batch.batches.length + 1}',
                initialValue: 10,
                onConfirm: (val) async {
                  final updated = List<int>.from(batch.batches)..add(val);
                  await widget.onSaveBatchConfig(true, updated);
                },
              ),
              child: Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(vertical: 12),
                decoration: BoxDecoration(
                  color: colors.card,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: colors.border),
                ),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Icon(
                      Icons.add_rounded,
                      size: 17,
                      color: colors.textPrimary,
                    ),
                    const SizedBox(width: 6),
                    Text(
                      'Add Batch',
                      style: GoogleFonts.dmSans(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: colors.textPrimary,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],

          const SizedBox(height: 14),
          Text(
            'Checkpoints: ${_checkpointSummary(batch.batches)} swipes  ·  Today: ${batch.totalSwipes}',
            style: GoogleFonts.dmSans(
              fontSize: 12,
              color: colors.textSecondary,
            ),
          ),

          if (batch.enabled && batch.isBlocked && batch.hasNextBatch) ...[
            const SizedBox(height: 12),
            SizedBox(
              width: double.infinity,
              child: ElevatedButton(
                style: ElevatedButton.styleFrom(
                  backgroundColor: colors.textPrimary,
                  foregroundColor: colors.bg,
                  elevation: 0,
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
                onPressed: () {
                  HapticFeedback.mediumImpact();
                  widget.onUnlockNextBatch();
                },
                child: Text(
                  'Unlock Batch ${batch.activeBatchNumber + 1} (+${batch.nextBatchSize} swipes)',
                  style: GoogleFonts.dmSans(
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildStepButton({
    required AppColors colors,
    required IconData icon,
    required VoidCallback onTap,
  }) {
    return GestureDetector(
      onTap: () {
        HapticFeedback.selectionClick();
        onTap();
      },
      child: Container(
        width: 30,
        height: 30,
        decoration: BoxDecoration(
          color: colors.card,
          shape: BoxShape.circle,
          border: Border.all(color: colors.border),
        ),
        child: Icon(icon, size: 16, color: colors.textPrimary),
      ),
    );
  }

  Widget _buildThemeCard(AppColors colors) {
    final isDark = colors.isDark;
    return GestureDetector(
      onTap: () {
        HapticFeedback.selectionClick();
        widget.onToggleDarkMode(!isDark);
      },
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        decoration: BoxDecoration(
          color: colors.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: colors.border),
        ),
        child: Row(
          children: [
            Container(
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: colors.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: colors.border),
              ),
              child: Icon(
                isDark ? Icons.dark_mode_rounded : Icons.light_mode_rounded,
                color: colors.textSecondary,
                size: 20,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Dark Mode',
                    style: GoogleFonts.dmSans(
                      fontSize: 15,
                      fontWeight: FontWeight.w500,
                      color: colors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    isDark ? 'Active across app & blocker' : 'Light minimal theme',
                    style: GoogleFonts.dmSans(
                      fontSize: 12,
                      color: colors.textMuted,
                    ),
                  ),
                ],
              ),
            ),
            AppToggle(isOn: isDark),
          ],
        ),
      ),
    );
  }

  Widget _buildAboutCard(AppColors colors) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: colors.border),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(
            Icons.verified_user_outlined,
            size: 18,
            color: colors.textSecondary,
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              'Doomless v1.0.0 · All swipe tracking and batch blocking runs 100% locally on your device.',
              style: GoogleFonts.dmSans(
                fontSize: 12.5,
                height: 1.45,
                color: colors.textSecondary,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _BatchNumberDialog extends StatefulWidget {
  final AppColors colors;
  final String title;
  final int initialValue;

  const _BatchNumberDialog({
    required this.colors,
    required this.title,
    required this.initialValue,
  });

  @override
  State<_BatchNumberDialog> createState() => _BatchNumberDialogState();
}

class _BatchNumberDialogState extends State<_BatchNumberDialog> {
  late final TextEditingController _controller;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: widget.initialValue.toString());
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final colors = widget.colors;
    return Dialog(
      backgroundColor: Colors.transparent,
      insetPadding: const EdgeInsets.symmetric(horizontal: 28),
      child: Container(
        padding: const EdgeInsets.fromLTRB(22, 24, 22, 20),
        decoration: BoxDecoration(
          color: colors.card,
          borderRadius: BorderRadius.circular(22),
          border: Border.all(color: colors.border),
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              widget.title,
              style: GoogleFonts.dmSans(
                fontSize: 18,
                fontWeight: FontWeight.w600,
                color: colors.textPrimary,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              'Swipes allowed before pausing YouTube & Instagram',
              style: GoogleFonts.dmSans(
                fontSize: 12.5,
                color: colors.textSecondary,
              ),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: _controller,
              autofocus: true,
              keyboardType: TextInputType.number,
              inputFormatters: [FilteringTextInputFormatter.digitsOnly],
              style: GoogleFonts.dmSans(
                fontSize: 22,
                fontWeight: FontWeight.w700,
                color: colors.textPrimary,
              ),
              decoration: InputDecoration(
                filled: true,
                fillColor: colors.surface,
                suffixText: 'swipes',
                suffixStyle: GoogleFonts.dmSans(
                  fontSize: 13,
                  color: colors.textMuted,
                ),
                contentPadding: const EdgeInsets.symmetric(
                  horizontal: 16,
                  vertical: 14,
                ),
                enabledBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: BorderSide(color: colors.border),
                ),
                focusedBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: BorderSide(color: colors.textPrimary),
                ),
              ),
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              children: [10, 15, 20, 30, 50].map((quick) {
                return GestureDetector(
                  onTap: () => _controller.text = quick.toString(),
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 6,
                    ),
                    decoration: BoxDecoration(
                      color: colors.surface,
                      borderRadius: BorderRadius.circular(10),
                      border: Border.all(color: colors.border),
                    ),
                    child: Text(
                      '$quick',
                      style: GoogleFonts.dmSans(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w600,
                        color: colors.textPrimary,
                      ),
                    ),
                  ),
                );
              }).toList(),
            ),
            const SizedBox(height: 20),
            Row(
              children: [
                Expanded(
                  child: TextButton(
                    onPressed: () => Navigator.of(context).pop(),
                    child: Text(
                      'Cancel',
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
                      padding: const EdgeInsets.symmetric(vertical: 13),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    onPressed: () {
                      final parsed = int.tryParse(_controller.text.trim());
                      if (parsed != null && parsed > 0) {
                        Navigator.of(context).pop(parsed.clamp(1, 500));
                      }
                    },
                    child: Text(
                      'Save',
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
    );
  }
}
