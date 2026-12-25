package com.edgevolume.slider

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Pill-shaped volume bar shown next to the edge strip while sliding.
 * The fill level animates smoothly between volume steps.
 */
class VolumeIndicatorView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC202124.toInt() }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3D5AFE.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 13 * density
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val clip = Path()

    /** 0f..1f, animated */
    private var level = 0f
    private var percentText = "0"
    private var animator: ValueAnimator? = null

    fun setLevel(fraction: Float, animate: Boolean) {
        percentText = (fraction * 100).toInt().toString()
        animator?.cancel()
        if (!animate) {
            level = fraction
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(level, fraction).apply {
            duration = 120
            interpolator = DecelerateInterpolator()
            addUpdateListener { level = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val textArea = 24 * density
        val barTop = textArea
        val radius = w / 2f

        // Dark background behind label + bar so it reads on any wallpaper
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)
        rect.set(0f, barTop, w, h)

        // Fill (clipped to the pill shape so the top edge stays rounded)
        clip.reset()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        val fillTop = h - (h - barTop) * level
        canvas.drawRect(0f, fillTop, w, h, fillPaint)
        canvas.restore()

        // Percentage label above the bar
        canvas.drawText(percentText, w / 2f, textArea - 8 * density, textPaint)
    }
}
