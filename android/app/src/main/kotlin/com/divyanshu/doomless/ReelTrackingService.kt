package com.divyanshu.doomless

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class ReelTrackingService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var overlayView: LinearLayout? = null
    private var counterTextView: TextView? = null
    private var birdIconView: ImageView? = null
    private var blockOverlayManager: BlockOverlayManager? = null

    private val instaTracker = InstagramTracker()
    private val ytTracker = YouTubeTracker()

    @Volatile private var instaCount = 0
    @Volatile private var youtubeCount = 0
    @Volatile private var currentPackageName = ""
    @Volatile private var lastCheckedDate: String? = null
    private var lastScrollTime = 0L
    private var lastUiCheckTime = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor = Executors.newSingleThreadExecutor()

    private val batchConfigReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = BatchManager.getState(this@ReelTrackingService)
            if (!state.isBlocked) {
                blockOverlayManager?.hide()
                val activePkg = currentPackageName
                if (instaTracker.isTargetPlatform(activePkg) || ytTracker.isTargetPlatform(activePkg)) {
                    val rootNode = rootInActiveWindow
                    if (rootNode != null) {
                        workerExecutor.execute {
                            try {
                                val inReels = checkIsReelsLayout(rootNode, activePkg)
                                mainHandler.post {
                                    if (inReels) {
                                        if (overlayView == null) showFloatingBirdOverlay()
                                        updateOverlayUI()
                                    }
                                }
                            } finally {
                                rootNode.safeRecycle()
                            }
                        }
                    }
                }
            } else {
                val activePkg = currentPackageName
                if (instaTracker.isTargetPlatform(activePkg) || ytTracker.isTargetPlatform(activePkg)) {
                    hideFloatingBirdOverlay()
                    showBlockOverlayForPackage(state, activePkg)
                }
            }
        }
    }

    private val pendingYtSettleRunnable = Runnable {
        workerExecutor.execute {
            val activePkg = currentPackageName
            if (!ytTracker.isTargetPlatform(activePkg)) return@execute
            if (BatchManager.getState(this@ReelTrackingService).isBlocked) return@execute

            val rootNode = rootInActiveWindow ?: return@execute
            try {
                if (ytTracker.evaluateSettle(rootNode) == SwipeOutcome.COUNTED) {
                    youtubeCount++
                    lastScrollTime = System.currentTimeMillis()
                    saveAndBroadcastCount()
                    handlePostIncrementBlocking(activePkg)
                }
            } finally {
                rootNode.safeRecycle()
            }
        }
    }

    private val doomlessForegroundReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            currentPackageName = packageName
            mainHandler.removeCallbacks(pendingYtSettleRunnable)
            hideFloatingBirdOverlay()
            mainHandler.post { blockOverlayManager?.hide() }
        }
    }

    companion object {
        private const val YT_SETTLE_DELAY_MS = 220L
        const val ACTION_BATCH_CONFIG_UPDATED = "com.example.distract.BATCH_CONFIG_UPDATED"
        const val ACTION_DOOMLESS_FOREGROUND = "com.example.distract.DOOMLESS_FOREGROUND"
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        blockOverlayManager = BlockOverlayManager(this)

        val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
        instaCount = prefs.getInt("insta_count", 0)
        youtubeCount = prefs.getInt("youtube_count", 0)
        lastCheckedDate = prefs.getString("last_tracked_date", null)
        checkMidnightReset()

        val batchFilter = IntentFilter(ACTION_BATCH_CONFIG_UPDATED)
        val fgFilter = IntentFilter(ACTION_DOOMLESS_FOREGROUND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(batchConfigReceiver, batchFilter, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(doomlessForegroundReceiver, fgFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(batchConfigReceiver, batchFilter)
            registerReceiver(doomlessForegroundReceiver, fgFilter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        hideFloatingBirdOverlay()
        blockOverlayManager?.hide()
        try {
            unregisterReceiver(batchConfigReceiver)
        } catch (_: Exception) {
            // Receiver not registered
        }
        try {
            unregisterReceiver(doomlessForegroundReceiver)
        } catch (_: Exception) {
            // Receiver not registered
        }
        workerExecutor.shutdownNow()
    }

    @Synchronized
    private fun checkMidnightReset() {
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (currentDate == lastCheckedDate) return

        val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
        val savedDate = prefs.getString("last_tracked_date", currentDate)
        lastCheckedDate = currentDate

        // If the date has changed, save previous day's total and reset counters & batch unlock state
        if (currentDate != savedDate) {
            val historyStr = prefs.getString("weekly_history", "{}") ?: "{}"
            val historyObj = JSONObject(historyStr)

            val totalYesterday = instaCount + youtubeCount
            historyObj.put(savedDate, totalYesterday)

            prefs.edit()
                .putString("weekly_history", historyObj.toString())
                .putString("last_tracked_date", currentDate)
                .putInt("insta_count", 0)
                .putInt("youtube_count", 0)
                .apply()

            instaCount = 0
            youtubeCount = 0
            BatchManager.resetForNewDay(this)
            mainHandler.post { blockOverlayManager?.hide() }
            saveAndBroadcastCount()
        } else if (!prefs.contains("last_tracked_date")) {
            prefs.edit().putString("last_tracked_date", currentDate).apply()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val eventPackage = event.packageName?.toString() ?: return

        // Ignore events emitted by our own floating counter pill & blocker overlay windows
        if (eventPackage == "com.divyanshu.doomless" || eventPackage == "com.example.distract") return

        if (currentPackageName.isEmpty() &&
            (instaTracker.isTargetPlatform(eventPackage) || ytTracker.isTargetPlatform(eventPackage))
        ) {
            currentPackageName = eventPackage
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (eventPackage == "com.android.systemui") return

            // If our focusable blocker overlay is currently on top and user switches to
            // a non-target app (e.g. Launcher / Recents / WhatsApp), dismiss the blocker.
            if (blockOverlayManager?.isShowing() == true &&
                !instaTracker.isTargetPlatform(eventPackage) &&
                !ytTracker.isTargetPlatform(eventPackage)
            ) {
                currentPackageName = eventPackage
                mainHandler.removeCallbacks(pendingYtSettleRunnable)
                hideFloatingBirdOverlay()
                mainHandler.post { blockOverlayManager?.hide() }
                workerExecutor.execute {
                    instaTracker.reset()
                    ytTracker.reset()
                }
                return
            }

            val activeWindow = rootInActiveWindow
            val actualActivePackage = activeWindow?.packageName?.toString() ?: eventPackage
            activeWindow?.safeRecycle()

            if (actualActivePackage == "com.android.systemui") return
            if (actualActivePackage == "com.divyanshu.doomless" || actualActivePackage == "com.example.distract") return

            currentPackageName = actualActivePackage

            if (!instaTracker.isTargetPlatform(currentPackageName) && !ytTracker.isTargetPlatform(currentPackageName)) {
                mainHandler.removeCallbacks(pendingYtSettleRunnable)
                hideFloatingBirdOverlay()
                mainHandler.post { blockOverlayManager?.hide() }
                workerExecutor.execute {
                    instaTracker.reset()
                    ytTracker.reset()
                }
                return
            }
        }

        val activePkg = currentPackageName
        if (!instaTracker.isTargetPlatform(activePkg) && !ytTracker.isTargetPlatform(activePkg)) return

        checkMidnightReset()

        // Block immediately on opening or interacting with YouTube / Instagram once batch limit is hit
        val batchState = BatchManager.getState(this)
        if (batchState.isBlocked) {
            mainHandler.removeCallbacks(pendingYtSettleRunnable)
            hideFloatingBirdOverlay()
            if (blockOverlayManager?.isShowing() != true) {
                showBlockOverlayForPackage(batchState, activePkg)
            }
            return
        } else if (blockOverlayManager?.isShowing() == true) {
            mainHandler.post { blockOverlayManager?.hide() }
        }

        // UI Presence Scanner with Visibility Check
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastUiCheckTime > 500) {
            lastUiCheckTime = currentTime
            val rootNode = rootInActiveWindow
            if (rootNode != null) {
                workerExecutor.execute {
                    try {
                        val inReels = checkIsReelsLayout(rootNode, activePkg)
                        if (inReels && ytTracker.isTargetPlatform(activePkg) && !ytTracker.hasBaseline()) {
                            ytTracker.captureBaselineIfReady(rootNode)
                        } else if (!inReels) {
                            mainHandler.removeCallbacks(pendingYtSettleRunnable)
                            if (instaTracker.isTargetPlatform(activePkg) && !instaTracker.hasAnyReelsHierarchy(rootNode)) {
                                instaTracker.reset()
                            } else if (ytTracker.isTargetPlatform(activePkg) && !ytTracker.hasAnyShortsHierarchy(rootNode)) {
                                ytTracker.reset()
                            }
                        }

                        mainHandler.post {
                            if (inReels && !BatchManager.getState(this@ReelTrackingService).isBlocked) {
                                if (overlayView == null) showFloatingBirdOverlay()
                                updateOverlayUI()
                            } else {
                                hideFloatingBirdOverlay()
                            }
                        }
                    } finally {
                        rootNode.safeRecycle()
                    }
                }
            }
        }

        // Scroll Tracking Logic (extract event data synchronously before framework recycles event)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val snapshot = ScrollEventSnapshot.from(event)
            val sourceNode = event.source
            val rootNode = rootInActiveWindow
            if (rootNode == null) {
                sourceNode?.safeRecycle()
                return
            }

            workerExecutor.execute {
                try {
                    if (BatchManager.getState(this@ReelTrackingService).isBlocked) {
                        return@execute
                    }

                    if (instaTracker.isTargetPlatform(activePkg)) {
                        if (System.currentTimeMillis() - lastScrollTime > 300) {
                            if (instaTracker.checkForNewSwipe(rootNode, snapshot)) {
                                instaCount++
                                lastScrollTime = System.currentTimeMillis()
                                saveAndBroadcastCount()
                                handlePostIncrementBlocking(activePkg)
                            }
                        }
                    } else if (ytTracker.isTargetPlatform(activePkg)) {
                        mainHandler.removeCallbacks(pendingYtSettleRunnable)
                        when (ytTracker.evaluateSwipe(rootNode, snapshot, sourceNode)) {
                            SwipeOutcome.COUNTED -> {
                                youtubeCount++
                                lastScrollTime = System.currentTimeMillis()
                                saveAndBroadcastCount()
                                handlePostIncrementBlocking(activePkg)
                            }
                            SwipeOutcome.PENDING_SETTLE -> {
                                mainHandler.postDelayed(pendingYtSettleRunnable, YT_SETTLE_DELAY_MS)
                            }
                            SwipeOutcome.BASELINE_SET,
                            SwipeOutcome.IGNORED -> Unit
                        }
                    }
                } finally {
                    sourceNode?.safeRecycle()
                    rootNode.safeRecycle()
                }
            }
        }
    }

    private fun handlePostIncrementBlocking(activePkg: String) {
        val updatedState = BatchManager.getState(this)
        if (updatedState.isBlocked) {
            hideFloatingBirdOverlay()
            showBlockOverlayForPackage(updatedState, activePkg)
        } else {
            updateOverlayUI()
        }
    }

    private fun showBlockOverlayForPackage(state: BatchState, pkg: String) {
        val platform = if (instaTracker.isTargetPlatform(pkg)) "instagram" else "youtube"
        mainHandler.post {
            blockOverlayManager?.show(
                state = state,
                platform = platform,
                onUnlockNext = {
                    workerExecutor.execute {
                        val unlockedState = BatchManager.unlockNextBatch(this@ReelTrackingService)
                        saveAndBroadcastCount()
                        mainHandler.post {
                            if (!unlockedState.isBlocked) {
                                blockOverlayManager?.hide()
                            }
                        }
                        val rootNode = rootInActiveWindow
                        if (rootNode != null) {
                            try {
                                val inReels = checkIsReelsLayout(rootNode, currentPackageName)
                                mainHandler.post {
                                    if (inReels && !unlockedState.isBlocked) {
                                        if (overlayView == null) showFloatingBirdOverlay()
                                        updateOverlayUI()
                                    }
                                }
                            } finally {
                                rootNode.safeRecycle()
                            }
                        }
                    }
                },
                onStepAway = {
                    blockOverlayManager?.hide()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                },
                onOpenDoomless = {
                    blockOverlayManager?.hide()
                    val intent = Intent(this@ReelTrackingService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra("open_settings", true)
                    }
                    startActivity(intent)
                }
            )
        }
    }

    private fun checkIsReelsLayout(node: AccessibilityNodeInfo, pkg: String): Boolean {
        return when (pkg) {
            instaTracker.packageName -> instaTracker.hasReelsNodes(node)
            ytTracker.packageName -> ytTracker.isInShortsLayout(node)
            else -> false
        }
    }

    private fun showFloatingBirdOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        params.x = 0
        params.y = 170

        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((20 * density).toInt(), (12 * density).toInt(), (24 * density).toInt(), (12 * density).toInt())
            background = buildGlassBackground()
            elevation = 6 * density
        }

        val icon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((26 * density).toInt(), (26 * density).toInt())
            setImageResource(
                if (instaTracker.isTargetPlatform(currentPackageName)) R.drawable.ic_owl_insta
                else R.drawable.ic_owl_youtube
            )
        }
        container.addView(icon)
        birdIconView = icon

        val counter = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding((10 * density).toInt(), 0, 0, 0)
        }
        container.addView(counter)
        counterTextView = counter

        overlayView = container
        try {
            windowManager?.addView(overlayView, params)
            updateOverlayUI()
        } catch (_: Exception) {
            overlayView = null
            counterTextView = null
            birdIconView = null
        }
    }

    private fun buildGlassBackground(): Drawable {
        val frostedFill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 100f
            setColor(Color.argb(70, 255, 255, 255))
        }
        val frostedBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 100f
            setStroke(2, Color.argb(90, 255, 255, 255))
        }
        return LayerDrawable(arrayOf<Drawable>(frostedFill, frostedBorder))
    }

    private fun hideFloatingBirdOverlay() {
        val hideAction = Runnable {
            overlayView?.let {
                try {
                    windowManager?.removeView(it)
                } catch (_: Exception) {
                    // Already removed
                }
            }
            overlayView = null
            counterTextView = null
            birdIconView = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            hideAction.run()
        } else {
            mainHandler.post(hideAction)
        }
    }

    private fun updateOverlayUI() {
        val updateAction = Runnable {
            val isInsta = instaTracker.isTargetPlatform(currentPackageName)
            birdIconView?.setImageResource(
                if (isInsta) R.drawable.ic_owl_insta else R.drawable.ic_owl_youtube
            )

            if (isInsta) counterTextView?.text = "$instaCount"
            else if (ytTracker.isTargetPlatform(currentPackageName)) counterTextView?.text = "$youtubeCount"
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            updateAction.run()
        } else {
            mainHandler.post(updateAction)
        }
    }

    private fun saveAndBroadcastCount() {
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        lastCheckedDate = currentDate
        getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE).edit()
            .putInt("insta_count", instaCount)
            .putInt("youtube_count", youtubeCount)
            .putString("last_tracked_date", currentDate)
            .apply()

        val intent = Intent("com.example.distract.UPDATE_COUNT")
        intent.setPackage(packageName)
        intent.putExtra("insta", instaCount)
        intent.putExtra("yt", youtubeCount)
        sendBroadcast(intent)
    }

    override fun onInterrupt() {
        mainHandler.removeCallbacks(pendingYtSettleRunnable)
        blockOverlayManager?.hide()
    }
}
