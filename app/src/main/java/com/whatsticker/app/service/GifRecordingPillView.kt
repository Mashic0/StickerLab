package com.whatsticker.app.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Countdown pill for GIF recording. Complete form shows "N s"; compact form shows only N.
 * Draws and consumes touches only: no click/long-click actions, no service logic.
 */
class GifRecordingPillView(context: Context) : View(context) {

    private var time = RecordingTime(0, "0 s")
    private var compact = false

    private val density = context.resources.displayMetrics.density
    private val scaledDensity = density * context.resources.configuration.fontScale

    private val completeTextPx = COMPLETE_TEXT_SP * scaledDensity
    private val compactTextPx = COMPACT_TEXT_SP * scaledDensity
    private val completePaddingPx = COMPLETE_PADDING_DP * density
    private val compactPaddingPx = COMPACT_PADDING_DP * density
    private val completeHeightPx = COMPLETE_HEIGHT_DP * density
    private val compactHeightPx = COMPACT_HEIGHT_DP * density

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GifRecordingIndicatorView.VEIL_COLOR
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    init {
        // Compact minimums from the spec; the view must never go below them.
        check(
            validCompactPillMetrics(
                textSizeSp = COMPACT_TEXT_SP,
                visibleHeightDp = COMPACT_HEIGHT_DP,
                internalPaddingDp = COMPACT_PADDING_DP
            )
        )
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isClickable = false
        isLongClickable = false
        isFocusable = false
        updateDescription()
    }

    fun setRecordingTime(time: RecordingTime) {
        if (this.time == time) return
        this.time = time
        updateDescription()
        requestLayout()
        invalidate()
    }

    fun setCompact(compact: Boolean) {
        if (this.compact == compact) return
        this.compact = compact
        requestLayout()
        invalidate()
    }

    /**
     * Pixel sizes of both presentations, computed from this view's own Context metrics
     * (density, font scale) and the current time text, so the service can feed them to
     * decideGifPillPlacement before attaching the view. Widths are clamped to [maxWidth]/[maxHeight].
     */
    fun measurePill(maxWidth: Int, maxHeight: Int): Pair<IntSize, IntSize> {
        val complete = sizeFor(compact = false)
        val compactSize = sizeFor(compact = true)
        fun IntSize.clamped() = IntSize(minOf(width, maxWidth), minOf(height, maxHeight))
        return complete.clamped() to compactSize.clamped()
    }

    private fun sizeFor(compact: Boolean): IntSize {
        val paint = Paint(textPaint).apply { textSize = if (compact) compactTextPx else completeTextPx }
        val padding = if (compact) compactPaddingPx else completePaddingPx
        val minHeight = if (compact) compactHeightPx else completeHeightPx
        val text = displayText(compact)
        val textWidth = paint.measureText(text)
        val metrics = paint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        val width = maxOf(textWidth + 2 * padding, minHeight)
        val height = maxOf(textHeight + 2 * padding, minHeight)
        return IntSize(Math.ceil(width.toDouble()).toInt(), Math.ceil(height.toDouble()).toInt())
    }

    private fun displayText(compact: Boolean): String =
        if (compact) time.secondsRemaining.toString() else time.completeLabel

    private fun updateDescription() {
        // Value and unit in Spanish, independent of color; no per-second announcements.
        contentDescription = time.completeLabel
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = sizeFor(compact)
        setMeasuredDimension(
            resolveSize(size.width, widthMeasureSpec),
            resolveSize(size.height, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), h / 2f, h / 2f, backgroundPaint)
        textPaint.textSize = if (compact) compactTextPx else completeTextPx
        val baseline = h / 2f - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
        canvas.drawText(displayText(compact), w / 2f, baseline, textPaint)
    }

    /** Consumes the whole gesture with no effect, so nothing below or the floating button reacts. */
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    companion object {
        private const val COMPLETE_TEXT_SP = 16f
        private const val COMPLETE_PADDING_DP = 10f
        private const val COMPLETE_HEIGHT_DP = 44f
        private const val COMPACT_TEXT_SP = 12f
        private const val COMPACT_PADDING_DP = 8f
        private const val COMPACT_HEIGHT_DP = 40f
    }
}
