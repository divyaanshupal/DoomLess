import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:distract/core/constants/app_channels.dart';

/// Bridge to Android native ReelTrackingService & MainActivity tracker channel.
class NativeTrackerService {
  static const MethodChannel _channel = MethodChannel(AppChannels.tracker);

  static Future<bool> isAccessibilityEnabled() async {
    try {
      return await _channel.invokeMethod<bool>('isAccessibilityEnabled') ??
          false;
    } catch (e) {
      debugPrint('Error checking accessibility status: $e');
      return false;
    }
  }

  static Future<bool> isOverlayEnabled() async {
    return await _channel.invokeMethod<bool>('isOverlayEnabled') ?? false;
  }

  static Future<void> openAccessibilitySettings() async {
    try {
      await _channel.invokeMethod('openAccessibilitySettings');
    } catch (e) {
      debugPrint('Error opening accessibility settings: $e');
    }
  }

  static Future<void> openOverlaySettings() async {
    try {
      await _channel.invokeMethod('openOverlaySettings');
    } catch (e) {
      debugPrint('Error opening overlay settings: $e');
    }
  }

  static Future<({int insta, int yt})> getInitialCount() async {
    final dynamic data = await _channel.invokeMethod('getInitialCount');
    if (data is Map) {
      return (
        insta: (data['insta'] as int?) ?? 0,
        yt: (data['yt'] as int?) ?? 0,
      );
    }
    return (insta: 0, yt: 0);
  }

  static Future<Map<String, int>> getScrollHistory() async {
    final String? historyJson = await _channel.invokeMethod<String>(
      'getScrollHistory',
    );
    if (historyJson == null) return {};
    final decoded = jsonDecode(historyJson) as Map<String, dynamic>;
    return decoded.map((key, value) => MapEntry(key, value as int));
  }

  static void setScrollUpdateHandler(
    void Function(int insta, int yt) onScrollUpdated,
  ) {
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'onScrollUpdated') {
        try {
          if (call.arguments is Map) {
            final args = call.arguments as Map;
            final insta = (args['insta'] as int?) ?? 0;
            final yt = (args['yt'] as int?) ?? 0;
            onScrollUpdated(insta, yt);
          }
        } catch (e) {
          debugPrint('Update error: $e');
        }
      }
    });
  }
}
