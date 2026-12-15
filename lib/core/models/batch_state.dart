/// Represents the daily scroll batch configuration and active lock state.
class BatchState {
  final bool enabled;
  final List<int> batches;
  final int unlockedBatchIndex;
  final int totalSwipes;
  final int currentBatchLimit;
  final int previousBatchLimit;
  final bool isBlocked;
  final bool hasNextBatch;
  final int nextBatchSize;
  final int activeBatchNumber;
  final bool isDarkMode;

  const BatchState({
    required this.enabled,
    required this.batches,
    required this.unlockedBatchIndex,
    required this.totalSwipes,
    required this.currentBatchLimit,
    required this.previousBatchLimit,
    required this.isBlocked,
    required this.hasNextBatch,
    required this.nextBatchSize,
    required this.activeBatchNumber,
    required this.isDarkMode,
  });

  factory BatchState.initial() => const BatchState(
        enabled: false,
        batches: [30, 20, 10],
        unlockedBatchIndex: 0,
        totalSwipes: 0,
        currentBatchLimit: 30,
        previousBatchLimit: 0,
        isBlocked: false,
        hasNextBatch: true,
        nextBatchSize: 20,
        activeBatchNumber: 1,
        isDarkMode: false,
      );

  factory BatchState.fromMap(Map<dynamic, dynamic> map) {
    final rawBatches = (map['batches'] as List<dynamic>?) ?? const [30, 20, 10];
    final parsedBatches = rawBatches
        .map((e) => (e as num).toInt())
        .where((e) => e > 0)
        .toList();
    final safeBatches = parsedBatches.isEmpty ? const [30, 20, 10] : parsedBatches;

    return BatchState(
      enabled: (map['enabled'] as bool?) ?? false,
      batches: safeBatches,
      unlockedBatchIndex: ((map['unlockedBatchIndex'] as num?) ?? 0).toInt(),
      totalSwipes: ((map['totalSwipes'] as num?) ?? 0).toInt(),
      currentBatchLimit: ((map['currentBatchLimit'] as num?) ?? safeBatches.first).toInt(),
      previousBatchLimit: ((map['previousBatchLimit'] as num?) ?? 0).toInt(),
      isBlocked: (map['isBlocked'] as bool?) ?? false,
      hasNextBatch: (map['hasNextBatch'] as bool?) ?? false,
      nextBatchSize: ((map['nextBatchSize'] as num?) ?? 0).toInt(),
      activeBatchNumber: ((map['activeBatchNumber'] as num?) ?? 1).toInt(),
      isDarkMode: (map['isDarkMode'] as bool?) ?? false,
    );
  }

  int get totalBudget => batches.fold(0, (sum, b) => sum + b);

  int get currentBatchTarget {
    if (batches.isEmpty) return 0;
    final idx = unlockedBatchIndex.clamp(0, batches.length - 1);
    return batches[idx];
  }

  int get swipesInCurrentBatch {
    final target = currentBatchTarget;
    if (target <= 0) return 0;
    return (totalSwipes - previousBatchLimit).clamp(0, target);
  }

  int get remainingInCurrentBatch {
    final target = currentBatchTarget;
    if (target <= 0) return 0;
    return (currentBatchLimit - totalSwipes).clamp(0, target);
  }

  double get currentBatchProgress {
    final target = currentBatchTarget;
    if (target <= 0) return 0.0;
    return (swipesInCurrentBatch / target).clamp(0.0, 1.0);
  }
}
