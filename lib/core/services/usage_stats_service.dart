import 'package:flutter/services.dart';
import 'package:distract/core/constants/app_channels.dart';

/// Bridge to Android UsageStatsManager via MainActivity usage channel.
class UsageStatsService {
  static const MethodChannel _channel = MethodChannel(AppChannels.usage);

  static Future<bool> hasUsagePermission() async {
    return await _channel.invokeMethod<bool>('hasUsagePermission') ?? false;
  }

  static Future<void> openUsageSettings() async {
    await _channel.invokeMethod('openUsageSettings');
  }

  static Future<List<Map<dynamic, dynamic>>> getDailyUsage() async {
    final List<dynamic> data =
        await _channel.invokeMethod<List<dynamic>>('getDailyUsage') ?? [];
    return data.cast<Map<dynamic, dynamic>>();
  }
}
