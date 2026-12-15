package com.divyanshu.doomless

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen native checkpoint blocker displayed over YouTube/Instagram
 * when a scroll batch limit is reached.
 */
class BlockOverlayManager(private val context: Context) {

    private var windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var rootView: FrameLayout? = null
    private var owlView: AnimatedOwlView? = null
    private var titleText: TextView? = null
    private var eyebrowText: TextView? = null
    private var subtitleText: TextView? = null
    private var statsText: TextView? = null
    private var hintText: TextView? = null
    private var batchStepperRow: LinearLayout? = null
    private var holdProgressFill: View? = null
    private var unlockLabel: TextView? = null

    private var holdAnimator: ValueAnimator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var currentPlatform: String = "youtube"

    fun isShowing(): Boolean = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        state: BatchState,
        platform: String,
        onUnlockNext: () -> Unit,
        onStepAway: () -> Unit,
        onOpenDoomless: () -> Unit
    ) {
        currentPlatform = platform
        if (rootView != null) {
            bindState(state, platform, onUnlockNext, onStepAway, onOpenDoomless)
            return
        }

        val density = context.resources.displayMetrics.density
        val isDark = state.isDarkMode
        val bgColor = if (isDark) Color.parseColor("#111111") else Color.parseColor("#FFFFFF")
        val surfaceColor = if (isDark) Color.parseColor("#1A1A1A") else Color.parseColor("#F7F7F5")
        val borderColor = if (isDark) Color.parseColor("#2A2A2A") else Color.parseColor("#EEEEEE")
        val textPrimary = if (isDark) Color.parseColor("#F2F2F2") else Color.parseColor("#1A1A1A")
        val textSecondary = if (isDark) Color.parseColor("#9A9A9A") else Color.parseColor("#6B6B6B")
        val textMuted = if (isDark) Color.parseColor("#5A5A5A") else Color.parseColor("#A0A0A0")
        val activeGreen = if (isDark) Color.parseColor("#4ADE80") else Color.parseColor("#16A34A")

        val overlayRoot = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    onStepAway()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(bgColor)
            isFocusableInTouchMode = true
            alpha = 0f
            requestFocus()
        }

        val contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((24 * density).toInt(), (54 * density).toInt(), (24 * density).toInt(), (36 * density).toInt())
        }

        // Top app paused badge
        val platformChip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 100f * density
                setColor(surfaceColor)
                setStroke((1 * density).toInt(), borderColor)
            }
        }

        val dotColor = if (platform == "instagram") Color.parseColor("#E91E63") else Color.parseColor("#2196F3")
        val statusDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams((7 * density).toInt(), (7 * density).toInt()).apply {
                marginEnd = (8 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(dotColor)
            }
        }
        platformChip.addView(statusDot)

        val eyebrow = TextView(context).apply {
            textSize = 11f
            setTextColor(textSecondary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.12f
        }
        eyebrowText = eyebrow
        platformChip.addView(eyebrow)
        contentColumn.addView(platformChip, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // Top spacer
        contentColumn.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))

        // Animated Owl centerpiece
        val owl = AnimatedOwlView(context).apply {
            configure(isDark, platform)
        }
        owlView = owl
        val owlSize = (164 * density).toInt()
        contentColumn.addView(owl, LinearLayout.LayoutParams(owlSize, owlSize))

        val spacerAfterOwl = View(context)
        contentColumn.addView(spacerAfterOwl, LinearLayout.LayoutParams(1, (26 * density).toInt()))

        // Headline
        val headline = TextView(context).apply {
            textSize = 26f
            setTextColor(textPrimary)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            letterSpacing = -0.02f
        }
        titleText = headline
        contentColumn.addView(headline, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // Subtitle
        val subtitle = TextView(context).apply {
            textSize = 14.5f
            setTextColor(textSecondary)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.35f)
            setPadding((8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt(), 0)
        }
        subtitleText = subtitle
        contentColumn.addView(subtitle, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // Batch stepper card
        val stepperCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setColor(surfaceColor)
                setStroke((1 * density).toInt(), borderColor)
            }
        }

        val stepperRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        batchStepperRow = stepperRow
        stepperCard.addView(stepperRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val stats = TextView(context).apply {
            textSize = 12f
            setTextColor(textMuted)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, (10 * density).toInt(), 0, 0)
        }
        statsText = stats
        stepperCard.addView(stats)

        contentColumn.addView(stepperCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (24 * density).toInt()
        })

        // Bottom spacer
        contentColumn.addView(View(context), LinearLayout.LayoutParams(1, 0, 1.2f))

        // Helper hint above buttons
        val hint = TextView(context).apply {
            textSize = 12f
            setTextColor(textMuted)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        hintText = hint
        contentColumn.addView(hint, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // Primary Tactile Hold-to-Unlock Container (or Manage Batches button when exhausted)
        val primaryContainer = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * density
                setColor(textPrimary)
            }
            clipToOutline = true
        }

        val fillView = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * density
                setColor(activeGreen)
            }
            pivotX = 0f
            scaleX = 0f
        }
        holdProgressFill = fillView
        primaryContainer.addView(fillView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val primaryText = TextView(context).apply {
            textSize = 15f
            setTextColor(bgColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        unlockLabel = primaryText
        primaryContainer.addView(primaryText, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        contentColumn.addView(primaryContainer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (54 * density).toInt()
        ))

        // Secondary Quiet Step Away Button
        val stepAwayBtn = TextView(context).apply {
            text = "Step Away"
            textSize = 14.5f
            setTextColor(textSecondary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * density
                setColor(Color.TRANSPARENT)
                setStroke((1 * density).toInt(), borderColor)
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onStepAway()
            }
        }
        contentColumn.addView(stepAwayBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (50 * density).toInt()
        ).apply {
            topMargin = (10 * density).toInt()
        })

        overlayRoot.addView(contentColumn, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val layoutFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            layoutFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        rootView = overlayRoot
        bindState(state, platform, onUnlockNext, onStepAway, onOpenDoomless)

        try {
            windowManager?.addView(overlayRoot, params)
            requestTransientAudioFocus()
            overlayRoot.animate()
                .alpha(1f)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            owl.startAnimations()
        } catch (_: Exception) {
            cleanupReferences()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindState(
        state: BatchState,
        platform: String,
        onUnlockNext: () -> Unit,
        onStepAway: () -> Unit,
        onOpenDoomless: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        val isDark = state.isDarkMode
        val surfaceColor = if (isDark) Color.parseColor("#1A1A1A") else Color.parseColor("#F7F7F5")
        val cardColor = if (isDark) Color.parseColor("#1E1E1E") else Color.parseColor("#FFFFFF")
        val borderColor = if (isDark) Color.parseColor("#2A2A2A") else Color.parseColor("#EEEEEE")
        val textPrimary = if (isDark) Color.parseColor("#F2F2F2") else Color.parseColor("#1A1A1A")
        val textMuted = if (isDark) Color.parseColor("#5A5A5A") else Color.parseColor("#A0A0A0")
        val activeGreen = if (isDark) Color.parseColor("#4ADE80") else Color.parseColor("#16A34A")
        val activeGreenBg = if (isDark) Color.parseColor("#143320") else Color.parseColor("#E9F8EE")

        owlView?.configure(isDark, platform)

        val appLabel = if (platform == "instagram") "INSTAGRAM" else "YOUTUBE"
        if (state.hasNextBatch) {
            eyebrowText?.text = "$appLabel PAUSED · CHECKPOINT ${state.activeBatchNumber} OF ${state.batches.size}"
            titleText?.text = "Batch ${state.activeBatchNumber} Complete"
            subtitleText?.text =
                "You've scrolled ${state.totalSwipes} Reels & Shorts today. Pause for a moment before unlocking Batch ${state.activeBatchNumber + 1}."
            hintText?.text = "Press & hold for 1 second to unlock"
            unlockLabel?.text = "Hold to Unlock Batch ${state.activeBatchNumber + 1} (+${state.nextBatchSize})"
        } else {
            eyebrowText?.text = "$appLabel PAUSED · DAILY LIMIT"
            titleText?.text = "All Batches Complete"
            subtitleText?.text =
                "You've finished all ${state.batches.size} scroll batches (${state.totalSwipes} swipes) for today."
            hintText?.text = "Open Doomless to add a bonus batch if needed"
            unlockLabel?.text = "Manage Batches in Doomless"
        }

        statsText?.text = "Instagram ${state.instaCount}  ·  YouTube ${state.ytCount}"

        // Populate visual batch stepper pills
        val stepper = batchStepperRow
        if (stepper != null) {
            stepper.removeAllViews()
            state.batches.forEachIndexed { index, batchSize ->
                val isCompleted = index <= state.unlockedBatchIndex
                val isNext = index == state.unlockedBatchIndex + 1

                val chip = TextView(context).apply {
                    text = if (isCompleted) "✓ $batchSize" else "$batchSize"
                    textSize = 12f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setPadding((11 * density).toInt(), (6 * density).toInt(), (11 * density).toInt(), (6 * density).toInt())
                    setTextColor(
                        when {
                            isCompleted -> activeGreen
                            isNext -> textPrimary
                            else -> textMuted
                        }
                    )
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 10f * density
                        setColor(if (isCompleted) activeGreenBg else cardColor)
                        setStroke(
                            (1 * density).toInt(),
                            when {
                                isCompleted -> activeGreen
                                isNext -> textPrimary
                                else -> borderColor
                            }
                        )
                    }
                }
                stepper.addView(chip)

                if (index < state.batches.lastIndex) {
                    val arrow = TextView(context).apply {
                        text = "→"
                        textSize = 11f
                        setTextColor(textMuted)
                        setPadding((6 * density).toInt(), 0, (6 * density).toInt(), 0)
                    }
                    stepper.addView(arrow)
                }
            }
        }

        val primaryBtn = unlockLabel?.parent as? View ?: return
        if (state.hasNextBatch) {
            primaryBtn.setOnClickListener(null)
            primaryBtn.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startHoldUnlock(v, onUnlockNext)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (holdAnimator != null && (holdProgressFill?.scaleX ?: 0f) < 1f) {
                            hintText?.text = "Keep holding briefly to unlock"
                        }
                        cancelHoldUnlock()
                        true
                    }
                    else -> false
                }
            }
        } else {
            primaryBtn.setOnTouchListener(null)
            primaryBtn.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onOpenDoomless()
            }
        }
    }

    private fun startHoldUnlock(targetView: View, onUnlockNext: () -> Unit) {
        cancelHoldUnlock()
        targetView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        var unlocked = false

        holdAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val progress = anim.animatedValue as Float
                holdProgressFill?.pivotX = 0f
                holdProgressFill?.scaleX = progress
                owlView?.setUnlockHoldProgress(progress)

                if (progress >= 1f && !unlocked) {
                    unlocked = true
                    targetView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onUnlockNext()
                }
            }
            start()
        }
    }

    private fun cancelHoldUnlock() {
        holdAnimator?.cancel()
        holdAnimator = null
        holdProgressFill?.scaleX = 0f
        owlView?.setUnlockHoldProgress(0f)
    }

    fun hide() {
        cancelHoldUnlock()
        owlView?.stopAnimations()
        val view = rootView
        if (view != null) {
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
                // Already removed
            }
        }
        abandonTransientAudioFocus()
        cleanupReferences()
    }

    private fun cleanupReferences() {
        rootView = null
        owlView = null
        titleText = null
        eyebrowText = null
        subtitleText = null
        statsText = null
        hintText = null
        batchStepperRow = null
        holdProgressFill = null
        unlockLabel = null
    }

    private fun requestTransientAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
    }

    private fun abandonTransientAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }
}
