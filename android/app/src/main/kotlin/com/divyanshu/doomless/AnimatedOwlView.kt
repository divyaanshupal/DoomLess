package com.divyanshu.doomless

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom Canvas Owl mascot matching Doomless's vector owl aesthetic, with
 * breathing float, periodic eye blink, wing flutter, and interactive hold ring.
 */
class AnimatedOwlView(context: Context) : View(context) {

    private var isDark = false
    private var platform = "youtube" // "instagram" or "youtube"
    private var ringSweep = 0f
    private var popScale = 0f
    private var floatPhase = 0f
    private var blinkProgress = 0f // 0 = open, 1 = closed
    private var wingLift = 0f
    private var unlockHoldProgress = 0f

    private var entranceAnimator: AnimatorSet? = null
    private var floatAnimator: ValueAnimator? = null
    private var blinkAnimator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val accentWingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val beakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F4A93B")
    }
    private val eyelidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val ringRect = RectF()
    private val tempPath = Path()

    fun configure(isDark: Boolean, platform: String) {
        this.isDark = isDark
        this.platform = platform
        invalidate()
    }

    fun setUnlockHoldProgress(progress: Float) {
        unlockHoldProgress = progress.coerceIn(0f, 1f)
        wingLift = unlockHoldProgress * 1.15f
        invalidate()
    }

    fun startAnimations() {
        stopAnimations()

        val popAnim = ValueAnimator.ofFloat(0.65f, 1f).apply {
            duration = 520L
            interpolator = OvershootInterpolator(1.35f)
            addUpdateListener {
                popScale = it.animatedValue as Float
                invalidate()
            }
        }

        val sweepAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 820L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                ringSweep = it.animatedValue as Float
                invalidate()
            }
        }

        val wingBurstAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 650L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                if (unlockHoldProgress == 0f) {
                    wingLift = it.animatedValue as Float * 0.65f
                }
            }
        }

        entranceAnimator = AnimatorSet().apply {
            playTogether(popAnim, sweepAnim, wingBurstAnim)
            start()
        }

        floatAnimator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                floatPhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        blinkAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3400L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val t = it.animatedValue as Float
                // Brief natural blink between 84%..93% of each cycle
                blinkProgress = when {
                    t in 0.84f..0.885f -> (t - 0.84f) / 0.045f
                    t in 0.885f..0.93f -> 1f - ((t - 0.885f) / 0.045f)
                    else -> 0f
                }.coerceIn(0f, 1f)
            }
            start()
        }
    }

    fun stopAnimations() {
        entranceAnimator?.cancel()
        floatAnimator?.cancel()
        blinkAnimator?.cancel()
        entranceAnimator = null
        floatAnimator = null
        blinkAnimator = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopAnimations()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) * 0.43f
        val stroke = radius * 0.075f

        val isInsta = platform == "instagram"
        val primaryOwlColor = if (isInsta) Color.parseColor("#F48FB1") else Color.parseColor("#64B5F6")
        val deepOwlColor = if (isInsta) Color.parseColor("#E91E63") else Color.parseColor("#2196F3")
        val pupilColor = if (isInsta) Color.parseColor("#2B0A18") else Color.parseColor("#0A192B")
        val activeGreen = if (isDark) Color.parseColor("#4ADE80") else Color.parseColor("#16A34A")

        // Subtle inner surface disc matching Doomless cards
        haloPaint.color = if (isDark) Color.parseColor("#1A1A1A") else Color.parseColor("#F7F7F5")
        canvas.drawCircle(cx, cy, radius - stroke * 0.6f, haloPaint)

        // Ring track
        trackPaint.strokeWidth = stroke
        trackPaint.color = if (isDark) Color.parseColor("#2A2A2A") else Color.parseColor("#EEEEEE")
        ringRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawOval(ringRect, trackPaint)

        // Outer checkpoint sweep ring
        progressPaint.strokeWidth = stroke
        progressPaint.color = if (isDark) Color.parseColor("#F2F2F2") else Color.parseColor("#1A1A1A")
        canvas.drawArc(ringRect, -90f, 360f * ringSweep, false, progressPaint)

        // Interactive green hold ring layered smoothly on top when holding Unlock
        if (unlockHoldProgress > 0.01f) {
            progressPaint.color = activeGreen
            canvas.drawArc(ringRect, -90f, 360f * unlockHoldProgress, false, progressPaint)
        }

        // Draw owl centered in 24x24 normalized space
        val floatOffset = sin(floatPhase) * (radius * 0.04f)
        val scale = (radius * 1.18f / 24f) * (if (popScale > 0f) popScale else 1f)

        canvas.save()
        canvas.translate(cx, cy + floatOffset)
        canvas.scale(scale, scale)
        canvas.translate(-12f, -12f)

        bodyPaint.color = primaryOwlColor
        accentWingPaint.color = deepOwlColor
        pupilPaint.color = pupilColor

        // Left & right wings with gentle flap offset
        val wingDeltaY = -wingLift * 1.6f
        val wingDeltaX = -wingLift * 1.2f

        tempPath.reset()
        tempPath.moveTo(7f, 10f)
        tempPath.cubicTo(5f + wingDeltaX, 11f + wingDeltaY, 4.5f + wingDeltaX, 14f + wingDeltaY, 5.5f + wingDeltaX, 17f + wingDeltaY)
        tempPath.cubicTo(7f, 16f, 8f, 13.5f, 8f, 10.5f)
        tempPath.close()
        canvas.drawPath(tempPath, accentWingPaint)

        tempPath.reset()
        tempPath.moveTo(17f, 10f)
        tempPath.cubicTo(19f - wingDeltaX, 11f + wingDeltaY, 19.5f - wingDeltaX, 14f + wingDeltaY, 18.5f - wingDeltaX, 17f + wingDeltaY)
        tempPath.cubicTo(17f, 16f, 16f, 13.5f, 16f, 10.5f)
        tempPath.close()
        canvas.drawPath(tempPath, accentWingPaint)

        // Owl body
        tempPath.reset()
        tempPath.moveTo(12f, 3f)
        tempPath.cubicTo(8.5f, 3f, 6f, 6f, 6f, 11f)
        tempPath.cubicTo(6f, 17f, 8.5f, 21.5f, 12f, 21.5f)
        tempPath.cubicTo(15.5f, 21.5f, 18f, 17f, 18f, 11f)
        tempPath.cubicTo(18f, 6f, 15.5f, 3f, 12f, 3f)
        tempPath.close()
        canvas.drawPath(tempPath, bodyPaint)

        // Ear tufts
        tempPath.reset()
        tempPath.moveTo(8f, 4f)
        tempPath.lineTo(9.3f, 1.5f)
        tempPath.lineTo(10.3f, 4.6f)
        tempPath.close()
        canvas.drawPath(tempPath, accentWingPaint)

        tempPath.reset()
        tempPath.moveTo(16f, 4f)
        tempPath.lineTo(14.7f, 1.5f)
        tempPath.lineTo(13.7f, 4.6f)
        tempPath.close()
        canvas.drawPath(tempPath, accentWingPaint)

        // Eyes (with smooth blink)
        val eyeScaleY = (1f - blinkProgress * 0.88f).coerceAtLeast(0.12f)
        val gazeX = sin(floatPhase * 0.5f) * 0.35f

        drawOwlEye(canvas, 9.5f, 11f, eyeScaleY, gazeX, pupilColor)
        drawOwlEye(canvas, 14.5f, 11f, eyeScaleY, gazeX, pupilColor)

        // Beak
        tempPath.reset()
        tempPath.moveTo(11f, 14f)
        tempPath.lineTo(13f, 14f)
        tempPath.lineTo(12f, 16f)
        tempPath.close()
        canvas.drawPath(tempPath, beakPaint)

        // Feet
        canvas.drawOval(8.2f, 20.0f, 10.8f, 21.8f, beakPaint)
        canvas.drawOval(13.2f, 20.0f, 15.8f, 21.8f, beakPaint)

        canvas.restore()
    }

    private fun drawOwlEye(
        canvas: Canvas,
        eyeCx: Float,
        eyeCy: Float,
        scaleY: Float,
        gazeX: Float,
        pupilColor: Int
    ) {
        if (scaleY <= 0.2f) {
            eyelidPaint.color = pupilColor
            eyelidPaint.strokeWidth = 0.7f
            canvas.drawLine(eyeCx - 2.0f, eyeCy, eyeCx + 2.0f, eyeCy, eyelidPaint)
            return
        }
        canvas.save()
        canvas.scale(1f, scaleY, eyeCx, eyeCy)
        canvas.drawCircle(eyeCx, eyeCy, 2.6f, eyeWhitePaint)
        canvas.drawCircle(eyeCx + gazeX, eyeCy, 1.1f, pupilPaint)
        canvas.restore()
    }
}
