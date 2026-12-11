package com.whatsticker.app.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * Non-touchable view that paints a uniform veil outside the recorded area plus an
 * exterior contour. The area interior is never drawn so captured pixels stay untouched.
 */
class GifRecordingIndicatorView(context: Context) : View(context) {

    private var localArea: IntRect? = null
    private var veilRects: List<IntRect> = emptyList()
    private var contourRects: List<IntRect> = emptyList()

    private val veilPaint = Paint().apply {
        color = VEIL_COLOR
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    private val contourPaint = Paint().apply {
        color = CONTOUR_COLOR
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    fun setGeometry(localArea: IntRect, veilRects: List<IntRect>, contourRects: List<IntRect>) {
        if (this.localArea == localArea &&
            this.veilRects == veilRects &&
            this.contourRects == contourRects
        ) return
        this.localArea = localArea
        this.veilRects = veilRects.toList()
        this.contourRects = contourRects.toList()
        invalidate()
    }

    fun clearGeometry() {
        if (localArea == null && veilRects.isEmpty() && contourRects.isEmpty()) return
        localArea = null
        veilRects = emptyList()
        contourRects = emptyList()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        veilRects.forEach { canvas.drawRect(it.toRectF(), veilPaint) }
        contourRects.forEach { canvas.drawRect(it.toRectF(), contourPaint) }
    }

    private fun IntRect.toRectF() =
        android.graphics.RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

    companion object {
        // Same veil as CropOverlaySelectionView.dimPaint
        val VEIL_COLOR: Int = Color.argb(170, 0, 0, 0)
        // Same accent as CropOverlaySelectionView.borderPaint (WhatsApp green)
        const val CONTOUR_COLOR: Int = 0xFF25D366.toInt()
    }
}
