package com.divyanshu.doomless

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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

    private val instaTracker = InstagramTracker()
    private val ytTracker = YouTubeTracker()

    @Volatile private var instaCount = 0
    @Volatile private var youtubeCount = 0
    @Volatile private var currentPackageName = ""
    private var lastScrollTime = 0L
    private var lastUiCheckTime = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor = Executors.newSingleThreadExecutor()

    private val pendingYtSettleRunnable = Runnable {
        workerExecutor.execute {
            if (!ytTracker.isTargetPlatform(currentPackageName)) return@execute
            val rootNode = rootInActiveWindow ?: return@execute
            try {
                if (ytTracker.evaluateSettle(rootNode) == SwipeOutcome.COUNTED) {
                    youtubeCount++
                    lastScrollTime = System.currentTimeMillis()
                    updateOverlayUI()
                    saveAndBroadcastCount()
                }
            } finally {
                rootNode.safeRecycle()
            }
        }
    }

    companion object {
        private const val YT_SETTLE_DELAY_MS = 220L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
        instaCount = prefs.getInt("insta_count", 0)
        youtubeCount = prefs.getInt("youtube_count", 0)
        checkMidnightReset()
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        hideFloatingBirdOverlay()
        workerExecutor.shutdownNow()
    }

    @Synchronized
    private fun checkMidnightReset() {
        val prefs = getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE)
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val savedDate = prefs.getString("last_tracked_date", currentDate)

        // If the date has changed, save previous day's total and reset counters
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
            saveAndBroadcastCount()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val eventPackage = event.packageName?.toString() ?: return

        if (eventPackage == "com.divyanshu.doomless" || eventPackage == "com.example.distract") return

        if (currentPackageName.isEmpty() &&
            (instaTracker.isTargetPlatform(eventPackage) || ytTracker.isTargetPlatform(eventPackage))
        ) {
            currentPackageName = eventPackage
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val activeWindow = rootInActiveWindow
            val actualActivePackage = activeWindow?.packageName?.toString() ?: eventPackage
            activeWindow?.safeRecycle()

            if (actualActivePackage == "com.android.systemui") return

            currentPackageName = actualActivePackage

            if (!instaTracker.isTargetPlatform(currentPackageName) && !ytTracker.isTargetPlatform(currentPackageName)) {
                mainHandler.removeCallbacks(pendingYtSettleRunnable)
                hideFloatingBirdOverlay()
                workerExecutor.execute {
                    instaTracker.reset()
                    ytTracker.reset()
                }
                return
            }
        }

        val activePkg = currentPackageName
        if (!instaTracker.isTargetPlatform(activePkg) && !ytTracker.isTargetPlatform(activePkg)) return

        // UI Presence Scanner with Visibility Check
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastUiCheckTime > 500) {
            lastUiCheckTime = currentTime
            val rootNode = rootInActiveWindow
            if (rootNode != null) {
                workerExecutor.execute {
                    try {
                        checkMidnightReset()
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
                            if (inReels) {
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
                    checkMidnightReset()

                    if (instaTracker.isTargetPlatform(activePkg)) {
                        if (System.currentTimeMillis() - lastScrollTime > 300) {
                            if (instaTracker.checkForNewSwipe(rootNode, snapshot)) {
                                instaCount++
                                lastScrollTime = System.currentTimeMillis()
                                updateOverlayUI()
                                saveAndBroadcastCount()
                            }
                        }
                    } else if (ytTracker.isTargetPlatform(activePkg)) {
                        mainHandler.removeCallbacks(pendingYtSettleRunnable)
                        when (ytTracker.evaluateSwipe(rootNode, snapshot, sourceNode)) {
                            SwipeOutcome.COUNTED -> {
                                youtubeCount++
                                lastScrollTime = System.currentTimeMillis()
                                updateOverlayUI()
                                saveAndBroadcastCount()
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
        windowManager?.addView(overlayView, params)
        updateOverlayUI()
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
        mainHandler.post {
            overlayView?.let { windowManager?.removeView(it) }
            overlayView = null
            counterTextView = null
            birdIconView = null
        }
    }

    private fun updateOverlayUI() {
        mainHandler.post {
            val isInsta = instaTracker.isTargetPlatform(currentPackageName)
            birdIconView?.setImageResource(
                if (isInsta) R.drawable.ic_owl_insta else R.drawable.ic_owl_youtube
            )

            if (isInsta) counterTextView?.text = "$instaCount"
            else if (ytTracker.isTargetPlatform(currentPackageName)) counterTextView?.text = "$youtubeCount"
        }
    }

    private fun saveAndBroadcastCount() {
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        getSharedPreferences("ReelPrefs", Context.MODE_PRIVATE).edit()
            .putInt("insta_count", instaCount)
            .putInt("youtube_count", youtubeCount)
            .putString("last_tracked_date", currentDate)
            .apply()

        val intent = Intent("com.example.distract.UPDATE_COUNT")
        intent.putExtra("insta", instaCount)
        intent.putExtra("yt", youtubeCount)
        sendBroadcast(intent)
    }

    override fun onInterrupt() {
        mainHandler.removeCallbacks(pendingYtSettleRunnable)
    }
}
