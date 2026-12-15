package com.divyanshu.doomless

import android.content.Context
import org.json.JSONArray

data class BatchState(
    val enabled: Boolean,
    val batches: List<Int>,
    val unlockedBatchIndex: Int,
    val totalSwipes: Int,
    val instaCount: Int,
    val ytCount: Int,
    val currentBatchLimit: Int,
    val previousBatchLimit: Int,
    val isBlocked: Boolean,
    val hasNextBatch: Boolean,
    val nextBatchSize: Int,
    val activeBatchNumber: Int,
    val isDarkMode: Boolean
)

object BatchManager {
    private const val PREFS_NAME = "ReelPrefs"
    private const val KEY_BATCH_ENABLED = "batch_enabled"
    private const val KEY_BATCH_LIST = "batch_list"
    private const val KEY_UNLOCKED_BATCH_INDEX = "unlocked_batch_index"
    private const val KEY_IS_DARK_MODE = "is_dark_mode"
    private const val KEY_INSTA_COUNT = "insta_count"
    private const val KEY_YT_COUNT = "youtube_count"

    private val DEFAULT_BATCHES = listOf(30, 20, 10)

    @Synchronized
    fun getState(context: Context): BatchState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_BATCH_ENABLED, false)
        val batches = parseBatches(prefs.getString(KEY_BATCH_LIST, null))
        val rawIndex = prefs.getInt(KEY_UNLOCKED_BATCH_INDEX, 0)
        val safeIndex = rawIndex.coerceIn(0, batches.lastIndex)

        val insta = prefs.getInt(KEY_INSTA_COUNT, 0)
        val yt = prefs.getInt(KEY_YT_COUNT, 0)
        val total = insta + yt

        var previousLimit = 0
        for (i in 0 until safeIndex) {
            previousLimit += batches[i]
        }
        val currentLimit = previousLimit + batches[safeIndex]

        val isBlocked = enabled && total >= currentLimit
        val hasNext = safeIndex + 1 < batches.size
        val nextBatchSize = if (hasNext) batches[safeIndex + 1] else 0
        val isDark = prefs.getBoolean(KEY_IS_DARK_MODE, false)

        return BatchState(
            enabled = enabled,
            batches = batches,
            unlockedBatchIndex = safeIndex,
            totalSwipes = total,
            instaCount = insta,
            ytCount = yt,
            currentBatchLimit = currentLimit,
            previousBatchLimit = previousLimit,
            isBlocked = isBlocked,
            hasNextBatch = hasNext,
            nextBatchSize = nextBatchSize,
            activeBatchNumber = safeIndex + 1,
            isDarkMode = isDark
        )
    }

    @Synchronized
    fun saveConfig(context: Context, enabled: Boolean, rawBatches: List<Int>): BatchState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sanitized = rawBatches.filter { it > 0 }.take(8)
        val finalBatches = if (sanitized.isEmpty()) DEFAULT_BATCHES else sanitized

        val insta = prefs.getInt(KEY_INSTA_COUNT, 0)
        val yt = prefs.getInt(KEY_YT_COUNT, 0)
        val total = insta + yt

        // Place unlockedBatchIndex at the first checkpoint not yet exceeded by today's swipes,
        // or the last batch if today's total already reached the full budget.
        var newIndex = finalBatches.lastIndex
        var cumulative = 0
        for (i in finalBatches.indices) {
            cumulative += finalBatches[i]
            if (total < cumulative) {
                newIndex = i
                break
            }
        }

        val json = JSONArray(finalBatches).toString()
        prefs.edit()
            .putBoolean(KEY_BATCH_ENABLED, enabled)
            .putString(KEY_BATCH_LIST, json)
            .putInt(KEY_UNLOCKED_BATCH_INDEX, newIndex)
            .apply()

        return getState(context)
    }

    @Synchronized
    fun unlockNextBatch(context: Context): BatchState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val state = getState(context)
        if (state.hasNextBatch) {
            prefs.edit()
                .putInt(KEY_UNLOCKED_BATCH_INDEX, state.unlockedBatchIndex + 1)
                .apply()
        }
        return getState(context)
    }

    @Synchronized
    fun resetForNewDay(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_UNLOCKED_BATCH_INDEX, 0).apply()
    }

    @Synchronized
    fun setDarkMode(context: Context, isDark: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_IS_DARK_MODE, isDark).apply()
    }

    fun toMap(state: BatchState): Map<String, Any> {
        return mapOf(
            "enabled" to state.enabled,
            "batches" to state.batches,
            "unlockedBatchIndex" to state.unlockedBatchIndex,
            "totalSwipes" to state.totalSwipes,
            "currentBatchLimit" to state.currentBatchLimit,
            "previousBatchLimit" to state.previousBatchLimit,
            "isBlocked" to state.isBlocked,
            "hasNextBatch" to state.hasNextBatch,
            "nextBatchSize" to state.nextBatchSize,
            "activeBatchNumber" to state.activeBatchNumber,
            "isDarkMode" to state.isDarkMode
        )
    }

    private fun parseBatches(rawJson: String?): List<Int> {
        if (rawJson.isNullOrBlank()) return DEFAULT_BATCHES
        return try {
            val arr = JSONArray(rawJson)
            val parsed = mutableListOf<Int>()
            for (i in 0 until arr.length()) {
                val value = arr.optInt(i, 0)
                if (value > 0) parsed.add(value)
            }
            if (parsed.isEmpty()) DEFAULT_BATCHES else parsed
        } catch (_: Exception) {
            DEFAULT_BATCHES
        }
    }
}
