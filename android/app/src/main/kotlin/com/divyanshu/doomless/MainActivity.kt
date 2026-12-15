package com.divyanshu.doomless

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val CHANNEL = "com.example.distract/channel"
    private val USAGE_CHANNEL = "com.example.distract/usage"
    private var methodChannel: MethodChannel? = null

    private val countUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val insta = intent.getIntExtra("insta", 0)
            val yt = intent.getIntExtra("yt", 0)
            val batchState = BatchManager.toMap(BatchManager.getState(this@MainActivity))
            val data = mapOf(
                "insta" to insta,
                "yt" to yt,
                "batchState" to batchState
            )
            methodChannel?.invokeMethod("onScrollUpdated", data)
        }
    }

    override fun onResume() {
        super.onResume()
        val intent = Intent(ReelTrackingService.ACTION_DOOMLESS_FOREGROUND)
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_settings", false)) {
            intent.removeExtra("open_settings")
            methodChannel?.invokeMethod("openSettingsTab", null)
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        // ==========================================
        // 1. REELS TRACKER & BATCH GUARD BRIDGE
        // ==========================================
        methodChannel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL)
        methodChannel?.setMethodCallHandler { call, result ->
            when (call.method) {
                "isAccessibilityEnabled" -> result.success(isAccessibilityServiceEnabled(this))
                "isOverlayEnabled" -> result.success(Settings.canDrawOverlays(this))
                "openAccessibilitySettings" -> {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    result.success(true)
                }
                "openOverlaySettings" -> {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                    result.success(true)
                }
                "getInitialCount" -> {
                    val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
                    val data = mapOf(
                        "insta" to prefs.getInt("insta_count", 0),
                        "yt" to prefs.getInt("youtube_count", 0)
                    )
                    result.success(data)
                }
                "getScrollHistory" -> {
                    val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
                    val historyJson = prefs.getString("weekly_history", "{}")
                    result.success(historyJson)
                }
                "getBatchState" -> {
                    result.success(BatchManager.toMap(BatchManager.getState(this)))
                }
                "saveBatchConfig" -> {
                    val enabled = call.argument<Boolean>("enabled") ?: false
                    val rawList = call.argument<List<Any>>("batches") ?: emptyList()
                    val batches = rawList.mapNotNull { (it as? Number)?.toInt() }
                    val state = BatchManager.saveConfig(this, enabled, batches)
                    sendBatchConfigUpdatedBroadcast()
                    result.success(BatchManager.toMap(state))
                }
                "unlockNextBatch" -> {
                    val state = BatchManager.unlockNextBatch(this)
                    sendBatchConfigUpdatedBroadcast()
                    result.success(BatchManager.toMap(state))
                }
                "setDarkMode" -> {
                    val isDark = call.argument<Boolean>("isDark") ?: false
                    BatchManager.setDarkMode(this, isDark)
                    sendBatchConfigUpdatedBroadcast()
                    result.success(true)
                }
                "consumeOpenSettings" -> {
                    val shouldOpen = intent?.getBooleanExtra("open_settings", false) ?: false
                    intent?.removeExtra("open_settings")
                    result.success(shouldOpen)
                }
                else -> result.notImplemented()
            }
        }

        // ==========================================
        // 2. APP USAGE STATS BRIDGE
        // ==========================================
        val usageChannel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, USAGE_CHANNEL)
        val appUsageManager = AppUsageManager(this)

        usageChannel.setMethodCallHandler { call, result ->
            when (call.method) {
                "hasUsagePermission" -> result.success(appUsageManager.hasUsagePermission())
                "openUsageSettings" -> {
                    appUsageManager.openUsageSettings()
                    result.success(true)
                }
                "getDailyUsage" -> {
                    Thread {
                        val usageData = appUsageManager.getDailyUsage()
                        runOnUiThread { result.success(usageData) }
                    }.start()
                }
                else -> result.notImplemented()
            }
        }

        // Register the broadcast receiver
        val filter = IntentFilter("com.example.distract.UPDATE_COUNT")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(countUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(countUpdateReceiver, filter)
        }
    }

    private fun sendBatchConfigUpdatedBroadcast() {
        val intent = Intent(ReelTrackingService.ACTION_BATCH_CONFIG_UPDATED)
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(countUpdateReceiver)
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        var accessibilityEnabled = 0
        val service = context.packageName + "/" + ReelTrackingService::class.java.canonicalName
        try {
            accessibilityEnabled = Settings.Secure.getInt(
                context.applicationContext.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED
            )
        } catch (e: Settings.SettingNotFoundException) {
            // Ignore
        }
        if (accessibilityEnabled == 1) {
            val settingValue = Settings.Secure.getString(
                context.applicationContext.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
            if (settingValue != null) {
                return settingValue.contains(service)
            }
        }
        return false
    }
}
