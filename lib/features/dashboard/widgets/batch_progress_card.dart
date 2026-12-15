import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:distract/core/models/batch_state.dart';
import 'package:distract/core/theme/app_theme.dart';

class BatchProgressCard extends StatelessWidget {
  final BatchState batchState;
  final VoidCallback onConfigure;
  final VoidCallback onUnlockNext;

  const BatchProgressCard({
    super.key,
    required this.batchState,
    required this.onConfigure,
    required this.onUnlockNext,
  });

  @override
  Widget build(BuildContext context) {
    final colors = AppColors.current();
    if (!batchState.enabled) {
      return _buildDisabledCard(colors);
    }
    return _buildActiveCard(colors);
  }

  Widget _buildDisabledCard(AppColors colors) {
    return GestureDetector(
      onTap: onConfigure,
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
                Icons.donut_large_rounded,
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
                    'Scroll Batches',
                    style: GoogleFonts.dmSans(
                      fontSize: 15,
                      fontWeight: FontWeight.w500,
                      color: colors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Set checkpoints (e.g. 30 · 20 · 10) to pause apps',
                    style: GoogleFonts.dmSans(
                      fontSize: 12,
                      color: colors.textMuted,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
              decoration: BoxDecoration(
                color: colors.surface,
                borderRadius: BorderRadius.circular(10),
                border: Border.all(color: colors.border),
              ),
              child: Text(
                'Set Up',
                style: GoogleFonts.dmSans(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: colors.textPrimary,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildActiveCard(AppColors colors) {
    final isBlocked = batchState.isBlocked;
    final statusColor = isBlocked ? colors.alertRed : colors.activeGreen;
    final cardBg = isBlocked ? colors.alertRedBg : colors.card;
    final cardBorder = isBlocked ? colors.alertRedBorder : colors.border;

    return AnimatedContainer(
      duration: const Duration(milliseconds: 250),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: cardBg,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 7,
                height: 7,
                decoration: BoxDecoration(
                  color: statusColor,
                  shape: BoxShape.circle,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  isBlocked
                      ? 'BATCH ${batchState.activeBatchNumber} LIMIT HIT'
                      : 'BATCH ${batchState.activeBatchNumber} OF ${batchState.batches.length}',
                  style: GoogleFonts.dmSans(
                    fontSize: 10.5,
                    fontWeight: FontWeight.w600,
                    letterSpacing: 1.1,
                    color: isBlocked ? colors.alertRed : colors.textMuted,
                  ),
                ),
              ),
              Text(
                '${batchState.swipesInCurrentBatch} / ${batchState.currentBatchTarget}',
                style: GoogleFonts.dmSans(
                  fontSize: 13,
                  fontWeight: FontWeight.w700,
                  color: colors.textPrimary,
                ),
              ),
              const SizedBox(width: 10),
              GestureDetector(
                onTap: onConfigure,
                child: Container(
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
                    'Edit',
                    style: GoogleFonts.dmSans(
                      fontSize: 11,
                      fontWeight: FontWeight.w600,
                      color: colors.textSecondary,
                    ),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          // Segmented multi-batch progress track
          Row(
            children: List.generate(batchState.batches.length, (i) {
              final size = batchState.batches[i];
              final isPast = i < batchState.unlockedBatchIndex;
              final isCurrent = i == batchState.unlockedBatchIndex;
              final fillFactor = isPast
                  ? 1.0
                  : isCurrent
                      ? batchState.currentBatchProgress
                      : 0.0;
              final fillColor = isPast
                  ? colors.activeGreen
                  : isBlocked
                      ? colors.alertRed
                      : colors.textPrimary;

              return Expanded(
                flex: size.clamp(5, 100),
                child: Padding(
                  padding: EdgeInsets.only(
                    right: i < batchState.batches.length - 1 ? 5 : 0,
                  ),
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(4),
                    child: Stack(
                      children: [
                        Container(
                          height: 7,
                          color: colors.surface,
                        ),
                        FractionallySizedBox(
                          widthFactor: fillFactor,
                          child: AnimatedContainer(
                            duration: const Duration(milliseconds: 250),
                            height: 7,
                            color: fillColor,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
          ),
          const SizedBox(height: 12),

          // Batch checkpoint chips
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: List.generate(batchState.batches.length, (i) {
              final size = batchState.batches[i];
              final isPast = i < batchState.unlockedBatchIndex;
              final isCurrent = i == batchState.unlockedBatchIndex;

              final label = isPast
                  ? '✓ $size'
                  : isCurrent
                      ? '${batchState.swipesInCurrentBatch}/$size'
                      : '$size';

              return Container(
                padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                decoration: BoxDecoration(
                  color: isPast ? colors.activeGreenBg : colors.surface,
                  borderRadius: BorderRadius.circular(8),
                  border: Border.all(
                    color: isPast
                        ? colors.activeGreenBorder
                        : isCurrent
                            ? (isBlocked ? colors.alertRed : colors.textPrimary)
                            : colors.border,
                  ),
                ),
                child: Text(
                  label,
                  style: GoogleFonts.dmSans(
                    fontSize: 11.5,
                    fontWeight: isCurrent ? FontWeight.w700 : FontWeight.w500,
                    color: isPast
                        ? colors.activeGreen
                        : isCurrent
                            ? colors.textPrimary
                            : colors.textMuted,
                  ),
                ),
              );
            }),
          ),

          if (isBlocked) ...[
            const SizedBox(height: 14),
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
                  if (batchState.hasNextBatch) {
                    onUnlockNext();
                  } else {
                    onConfigure();
                  }
                },
                child: Text(
                  batchState.hasNextBatch
                      ? 'Unlock Batch ${batchState.activeBatchNumber + 1} (+${batchState.nextBatchSize} swipes)'
                      : 'Add Bonus Batch',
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
}
