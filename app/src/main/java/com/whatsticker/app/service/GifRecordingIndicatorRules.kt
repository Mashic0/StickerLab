package com.whatsticker.app.service

const val GIF_RECORDING_MAX_DURATION_MS = 10_000L

data class RecordingTime(val secondsRemaining: Int, val completeLabel: String)

/** Countdown for the GIF recording indicator; [elapsedMs] is monotonic time supplied by the caller. */
fun remainingRecordingTime(
    elapsedMs: Long,
    maxDurationMs: Long = GIF_RECORDING_MAX_DURATION_MS
): RecordingTime {
    val remainingMs = (maxDurationMs - elapsedMs).coerceIn(0L, maxDurationMs)
    val seconds = ((remainingMs + 999L) / 1000L).toInt()
    val label = "$seconds s"
    return RecordingTime(seconds, label)
}

private const val MIN_COMPACT_TEXT_SP = 12f
private const val MIN_COMPACT_HEIGHT_DP = 40f
private const val MIN_COMPACT_PADDING_DP = 8f

enum class PillEdge { Top, Bottom }

sealed class GifPillPlacement {
    data class Complete(val bounds: IntRect, val edge: PillEdge) : GifPillPlacement()
    data class Compact(val bounds: IntRect, val edge: PillEdge) : GifPillPlacement()
    data object Omitted : GifPillPlacement()
}

fun validCompactPillMetrics(textSizeSp: Float, visibleHeightDp: Float, internalPaddingDp: Float): Boolean =
    textSizeSp >= MIN_COMPACT_TEXT_SP &&
        visibleHeightDp >= MIN_COMPACT_HEIGHT_DP &&
        internalPaddingDp >= MIN_COMPACT_PADDING_DP

private fun intersects(a: IntRect, b: IntRect): Boolean =
    a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

/** Tries complete top, complete bottom, compact top, compact bottom; the first valid one wins. */
fun decideGifPillPlacement(
    selectedArea: IntRect,
    completePillSize: IntSize,
    compactPillSize: IntSize,
    screenSize: IntSize,
    floatingButtonBounds: IntRect,
    cutoutExclusions: List<IntRect> = emptyList(),
    outsideGapPx: Int = 0
): GifPillPlacement {
    fun candidate(size: IntSize, edge: PillEdge): IntRect? {
        if (size.width <= 0 || size.height <= 0) return null
        if (size.width > screenSize.width || size.height > screenSize.height) return null
        val centerX = (selectedArea.left + selectedArea.right) / 2
        val left = (centerX - size.width / 2).coerceIn(0, screenSize.width - size.width)
        val top = when (edge) {
            PillEdge.Top -> selectedArea.top - outsideGapPx - size.height
            PillEdge.Bottom -> selectedArea.bottom + outsideGapPx
        }
        val bounds = IntRect(left, top, left + size.width, top + size.height)
        val inScreen = bounds.top >= 0 && bounds.bottom <= screenSize.height
        val clear = !intersects(bounds, floatingButtonBounds) &&
            cutoutExclusions.none { intersects(bounds, it) }
        return bounds.takeIf { inScreen && clear }
    }

    for (edge in PillEdge.entries) {
        candidate(completePillSize, edge)?.let { return GifPillPlacement.Complete(it, edge) }
    }
    for (edge in PillEdge.entries) {
        candidate(compactPillSize, edge)?.let { return GifPillPlacement.Compact(it, edge) }
    }
    return GifPillPlacement.Omitted
}

sealed class GifIndicatorGeometry {
    data class Aligned(
        val localArea: IntRect,
        val veilRects: List<IntRect>,
        val contourRects: List<IntRect>
    ) : GifIndicatorGeometry()
    data object IndicatorUnavailable : GifIndicatorGeometry()
    data object CropInvalid : GifIndicatorGeometry()
}

private fun IntRect.isEmpty(): Boolean = width <= 0 || height <= 0

/**
 * Maps the crop area (capture-image coordinates) to the indicator window's local coordinates.
 * Screen and image sizes must match those at recording start, otherwise the crop is invalid.
 * A smaller measurable window is allowed; the mapped area is clipped to its available bounds.
 */
fun validateGifIndicatorGeometry(
    areaInCaptureImage: IntRect,
    captureImageSizeAtStart: IntSize,
    captureImageSizeNow: IntSize,
    screenSizeAtStart: IntSize,
    screenSizeNow: IntSize,
    indicatorWindowOriginOnScreen: IntPoint?,
    indicatorWindowSize: IntSize?,
    contourWidthPx: Int,
    contourGapPx: Int
): GifIndicatorGeometry {
    if (screenSizeNow != screenSizeAtStart || captureImageSizeNow != captureImageSizeAtStart) {
        return GifIndicatorGeometry.CropInvalid
    }
    val img = captureImageSizeAtStart
    val screen = screenSizeAtStart
    if (img.width <= 0 || img.height <= 0 || screen.width <= 0 || screen.height <= 0) {
        return GifIndicatorGeometry.CropInvalid
    }
    val a = areaInCaptureImage
    if (a.isEmpty() || a.left < 0 || a.top < 0 || a.right > img.width || a.bottom > img.height) {
        return GifIndicatorGeometry.CropInvalid
    }
    if (indicatorWindowOriginOnScreen == null || indicatorWindowSize == null ||
        indicatorWindowSize.width <= 0 || indicatorWindowSize.height <= 0
    ) {
        return GifIndicatorGeometry.IndicatorUnavailable
    }

    fun floorScale(v: Int, num: Int, den: Int) = (v.toLong() * num / den).toInt()
    fun ceilScale(v: Int, num: Int, den: Int) = ((v.toLong() * num + den - 1) / den).toInt()
    val ox = indicatorWindowOriginOnScreen.x
    val oy = indicatorWindowOriginOnScreen.y
    val mapped = IntRect(
        floorScale(a.left, screen.width, img.width) - ox,
        floorScale(a.top, screen.height, img.height) - oy,
        ceilScale(a.right, screen.width, img.width) - ox,
        ceilScale(a.bottom, screen.height, img.height) - oy
    )
    val w = indicatorWindowSize.width
    val h = indicatorWindowSize.height
    val local = IntRect(
        mapped.left.coerceAtLeast(0),
        mapped.top.coerceAtLeast(0),
        mapped.right.coerceAtMost(w),
        mapped.bottom.coerceAtMost(h)
    )
    if (local.isEmpty()) {
        return GifIndicatorGeometry.IndicatorUnavailable
    }

    val veil = listOf(
        IntRect(0, 0, w, local.top),
        IntRect(0, local.bottom, w, h),
        IntRect(0, local.top, local.left, local.bottom),
        IntRect(local.right, local.top, w, local.bottom)
    ).filterNot { it.isEmpty() }

    val g = contourGapPx
    val t = contourWidthPx
    val contour = if (t <= 0 || g < 0) emptyList() else buildList {
        val xStart = (local.left - g - t).coerceAtLeast(0)
        val xEnd = (local.right + g + t).coerceAtMost(w)
        if (local.top - g - t >= 0) add(IntRect(xStart, local.top - g - t, xEnd, local.top - g))
        if (local.bottom + g + t <= h) add(IntRect(xStart, local.bottom + g, xEnd, local.bottom + g + t))
        if (local.left - g - t >= 0) add(IntRect(local.left - g - t, local.top, local.left - g, local.bottom))
        if (local.right + g + t <= w) add(IntRect(local.right + g, local.top, local.right + g + t, local.bottom))
    }
    return GifIndicatorGeometry.Aligned(local, veil, contour)
}
