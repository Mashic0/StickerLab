package com.whatsticker.app.service

import android.graphics.Rect

enum class CaptureType {
    STATIC,
    GIF
}

data class CaptureSession(
    val type: CaptureType,
    /** Final crop rectangle in captured-image pixel coordinates only (already converted and clamped). */
    val area: Rect,
    /** In-memory snapshot: real screen size when the area was confirmed. Not persisted. */
    val screenSizeAtStart: IntSize = IntSize(0, 0),
    /** In-memory snapshot: MediaProjection image size when the area was confirmed. Not persisted. */
    val captureImageSizeAtStart: IntSize = IntSize(0, 0)
)
