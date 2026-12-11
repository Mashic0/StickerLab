package com.whatsticker.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

class GifRecordingIndicatorRulesTest {

    private data class Case(val elapsedMs: Long, val seconds: Int, val label: String)

    @Test
    fun remainingRecordingTime_table() {
        val cases = listOf(
            Case(-1, 10, "10 s"),
            Case(0, 10, "10 s"),
            Case(999, 10, "10 s"),
            Case(1000, 9, "9 s"),
            Case(1001, 9, "9 s"),
            Case(8999, 2, "2 s"),
            Case(9000, 1, "1 s"),
            Case(9999, 1, "1 s"),
            Case(10000, 0, "0 s"),
            Case(10001, 0, "0 s"),
            Case(Long.MAX_VALUE, 0, "0 s")
        )
        cases.forEach { c ->
            val result = remainingRecordingTime(c.elapsedMs)
            assertEquals("seconds @${c.elapsedMs}", c.seconds, result.secondsRemaining)
            assertEquals("label @${c.elapsedMs}", c.label, result.completeLabel)
        }
    }

    private val screen = IntSize(1000, 2000)
    private val complete = IntSize(300, 100)
    private val compact = IntSize(100, 60)
    private val farButton = IntRect(900, 1900, 1000, 2000)

    private fun place(
        area: IntRect,
        complete: IntSize = this.complete,
        compact: IntSize = this.compact,
        screen: IntSize = this.screen,
        button: IntRect = farButton,
        cutouts: List<IntRect> = emptyList(),
        gap: Int = 0
    ) = decideGifPillPlacement(area, complete, compact, screen, button, cutouts, gap)

    private val middleArea = IntRect(400, 800, 600, 1200)

    @Test
    fun placement_bothValid_completeTop() {
        assertEquals(
            GifPillPlacement.Complete(IntRect(350, 700, 650, 800), PillEdge.Top),
            place(middleArea)
        )
    }

    @Test
    fun placement_gapIsApplied() {
        assertEquals(
            GifPillPlacement.Complete(IntRect(350, 690, 650, 790), PillEdge.Top),
            place(middleArea, gap = 10)
        )
    }

    @Test
    fun placement_onlyBottomValid_completeBottom() {
        val area = IntRect(400, 50, 600, 500)
        assertEquals(
            GifPillPlacement.Complete(IntRect(350, 500, 650, 600), PillEdge.Bottom),
            place(area)
        )
    }

    @Test
    fun placement_nearLeftEdge_shiftsMinimally() {
        val area = IntRect(0, 800, 100, 1200)
        assertEquals(
            GifPillPlacement.Complete(IntRect(0, 700, 300, 800), PillEdge.Top),
            place(area)
        )
    }

    @Test
    fun placement_nearRightEdge_shiftsMinimally() {
        val area = IntRect(900, 800, 1000, 1200)
        assertEquals(
            GifPillPlacement.Complete(IntRect(700, 700, 1000, 800), PillEdge.Top),
            place(area)
        )
    }

    @Test
    fun placement_completeTooWide_fallsBackToCompact() {
        val result = place(middleArea, complete = IntSize(1200, 100))
        assertEquals(GifPillPlacement.Compact(IntRect(450, 740, 550, 800), PillEdge.Top), result)
    }

    @Test
    fun placement_completeTooTall_fallsBackToCompact() {
        val area = IntRect(400, 100, 600, 1900)
        val result = place(area, complete = IntSize(300, 150))
        assertEquals(GifPillPlacement.Compact(IntRect(450, 40, 550, 100), PillEdge.Top), result)
    }

    @Test
    fun placement_compactOnlyTop() {
        val area = IntRect(400, 100, 600, 1960)
        val result = place(area, complete = IntSize(300, 150))
        assertEquals(GifPillPlacement.Compact(IntRect(450, 40, 550, 100), PillEdge.Top), result)
    }

    @Test
    fun placement_compactOnlyBottom() {
        val area = IntRect(400, 30, 600, 1900)
        val result = place(area, complete = IntSize(300, 150))
        assertEquals(GifPillPlacement.Compact(IntRect(450, 1900, 550, 1960), PillEdge.Bottom), result)
    }

    @Test
    fun placement_buttonOverlapsTop_usesBottom() {
        val button = IntRect(300, 720, 400, 780)
        assertEquals(
            GifPillPlacement.Complete(IntRect(350, 1200, 650, 1300), PillEdge.Bottom),
            place(middleArea, button = button)
        )
    }

    @Test
    fun placement_buttonOverlapsBoth_omitted() {
        val both = IntRect(450, 700, 500, 1300)
        assertEquals(GifPillPlacement.Omitted, place(middleArea, button = both))
    }

    @Test
    fun placement_cutoutOnTop_usesBottom() {
        val cutout = IntRect(0, 650, 1000, 760)
        assertEquals(
            GifPillPlacement.Complete(IntRect(350, 1200, 650, 1300), PillEdge.Bottom),
            place(middleArea, cutouts = listOf(cutout))
        )
    }

    @Test
    fun placement_pillExactlyScreenSize_onlyFitsIfAreaLeavesNoRoom_omitted() {
        val area = IntRect(400, 800, 600, 1200)
        val result = place(
            area,
            complete = IntSize(1000, 2000),
            compact = IntSize(1000, 2000)
        )
        assertEquals(GifPillPlacement.Omitted, result)
    }

    @Test
    fun placement_pillExactlyScreenWidth_fitsHorizontally() {
        val result = place(middleArea, complete = IntSize(1000, 100))
        assertEquals(GifPillPlacement.Complete(IntRect(0, 700, 1000, 800), PillEdge.Top), result)
    }

    @Test
    fun placement_pillLargerThanScreen_omitted() {
        val result = place(
            middleArea,
            complete = IntSize(1100, 2100),
            compact = IntSize(1100, 2100)
        )
        assertEquals(GifPillPlacement.Omitted, result)
    }

    @Test
    fun placement_areaFillsScreen_omitted() {
        assertEquals(GifPillPlacement.Omitted, place(IntRect(0, 0, 1000, 2000)))
    }

    private data class MetricCase(val sp: Float, val height: Float, val padding: Float, val valid: Boolean)

    @Test
    fun compactMetrics_table() {
        val cases = listOf(
            MetricCase(12f, 40f, 8f, true),
            MetricCase(11.9f, 40f, 8f, false),
            MetricCase(12f, 39.9f, 8f, false),
            MetricCase(12f, 40f, 7.9f, false),
            MetricCase(11.9f, 39.9f, 7.9f, false),
            MetricCase(16f, 48f, 12f, true),
            MetricCase(12f, 41f, 8f, true)
        )
        cases.forEach { c ->
            assertEquals("$c", c.valid, validCompactPillMetrics(c.sp, c.height, c.padding))
        }
    }

    @Test
    fun remainingRecordingTime_neverIncreasesAndStaysInRange() {
        var previous = 10
        for (ms in -500L..11_000L step 50L) {
            val s = remainingRecordingTime(ms).secondsRemaining
            assert(s in 0..10 && s <= previous)
            previous = s
        }
    }

    private val fullScreen = IntSize(1080, 2340)
    private fun geo(
        area: IntRect,
        img: IntSize = fullScreen,
        imgNow: IntSize = img,
        scr: IntSize = fullScreen,
        scrNow: IntSize = scr,
        origin: IntPoint? = IntPoint(0, 0),
        win: IntSize? = scrNow
    ) = validateGifIndicatorGeometry(area, img, imgNow, scr, scrNow, origin, win, 4, 2)

    private fun rectsOverlap(a: IntRect, b: IntRect) =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun assertDisjoint(r: GifIndicatorGeometry) {
        val g = r as GifIndicatorGeometry.Aligned
        (g.veilRects + g.contourRects).forEach { assertEquals(false, rectsOverlap(it, g.localArea)) }
        for (i in g.veilRects.indices) for (j in i + 1 until g.veilRects.size) {
            assertEquals(false, rectsOverlap(g.veilRects[i], g.veilRects[j]))
        }
    }

    @Test fun identityKeepsAreaAndIsDisjoint() {
        val area = IntRect(100, 200, 500, 700)
        val r = geo(area)
        assertEquals(area, (r as GifIndicatorGeometry.Aligned).localArea)
        assertEquals(4, r.veilRects.size)
        assertEquals(4, r.contourRects.size)
        assertDisjoint(r)
    }

    @Test fun scalesImageToScreen() {
        val r = geo(IntRect(0, 1200, 540, 2400), img = IntSize(1080, 2400)) as GifIndicatorGeometry.Aligned
        assertEquals(IntRect(0, 1170, 540, 2340), r.localArea)
        assertDisjoint(r)
    }

    @Test fun smallerWindowKeepsEmulatorGeometryAligned() {
        val screen = IntSize(1080, 2400)
        val area = IntRect(270, 930, 810, 1470)
        val result = validateGifIndicatorGeometry(
            area,
            screen,
            screen,
            screen,
            screen,
            IntPoint(0, 0),
            IntSize(1080, 2337),
            4,
            2
        ) as GifIndicatorGeometry.Aligned

        assertEquals(area, result.localArea)
        assertEquals(4, result.veilRects.size)
        assertEquals(4, result.contourRects.size)
        assertDisjoint(result)
    }

    @Test fun subtractsShiftedWindowOrigin() {
        val screen = IntSize(1080, 2400)
        val result = validateGifIndicatorGeometry(
            IntRect(270, 930, 810, 1470),
            screen,
            screen,
            screen,
            screen,
            IntPoint(0, 63),
            IntSize(1080, 2337),
            4,
            2
        ) as GifIndicatorGeometry.Aligned

        assertEquals(IntRect(270, 867, 810, 1407), result.localArea)
        assertEquals(4, result.veilRects.size)
        assertEquals(4, result.contourRects.size)
        assertDisjoint(result)
    }

    @Test fun clipsAreaAboveWindowAndOmitsClippedContourSide() {
        val screen = IntSize(1080, 2400)
        val result = validateGifIndicatorGeometry(
            IntRect(270, 30, 810, 300),
            screen,
            screen,
            screen,
            screen,
            IntPoint(0, 63),
            IntSize(1080, 2337),
            4,
            2
        ) as GifIndicatorGeometry.Aligned

        assertEquals(IntRect(270, 0, 810, 237), result.localArea)
        assertEquals(3, result.veilRects.size)
        assertEquals(3, result.contourRects.size)
        assertEquals(false, result.contourRects.any { it.bottom <= result.localArea.top })
        assertDisjoint(result)
    }

    @Test fun areaEntirelyOutsideWindowIsUnavailable() {
        val screen = IntSize(1080, 2400)
        assertEquals(
            GifIndicatorGeometry.IndicatorUnavailable,
            validateGifIndicatorGeometry(
                IntRect(270, 0, 810, 50),
                screen,
                screen,
                screen,
                screen,
                IntPoint(0, 63),
                IntSize(1080, 2337),
                4,
                2
            )
        )
    }

    @Test fun nullOrNonPositiveWindowIsUnavailable() {
        val a = IntRect(100, 200, 500, 700)
        assertEquals(GifIndicatorGeometry.IndicatorUnavailable, geo(a, origin = null))
        assertEquals(GifIndicatorGeometry.IndicatorUnavailable, geo(a, win = null))
        assertEquals(GifIndicatorGeometry.IndicatorUnavailable, geo(a, win = IntSize(0, 100)))
        assertEquals(GifIndicatorGeometry.IndicatorUnavailable, geo(a, win = IntSize(100, -1)))
    }

    @Test fun changesInvalidateCrop() {
        val a = IntRect(100, 200, 500, 700)
        assertEquals(GifIndicatorGeometry.CropInvalid, geo(a, scrNow = IntSize(2340, 1080)))
        assertEquals(GifIndicatorGeometry.CropInvalid, geo(a, imgNow = IntSize(1080, 2400)))
        assertEquals(GifIndicatorGeometry.CropInvalid, geo(IntRect(10, 10, 10, 50)))
        assertEquals(GifIndicatorGeometry.CropInvalid, geo(IntRect(10, 10, 2000, 50)))
        assertEquals(GifIndicatorGeometry.CropInvalid, geo(IntRect(-1, 10, 50, 50)))
    }

    @Test fun edgeTouchingOmitsContourSides() {
        val top = geo(IntRect(100, 0, 500, 700)) as GifIndicatorGeometry.Aligned
        assertEquals(3, top.contourRects.size)
        assertEquals(3, top.veilRects.size)
        assertDisjoint(top)
        val full = geo(IntRect(0, 0, 1080, 2340)) as GifIndicatorGeometry.Aligned
        assertEquals(0, full.contourRects.size)
        assertEquals(0, full.veilRects.size)
        val bl = geo(IntRect(0, 1000, 500, 2340)) as GifIndicatorGeometry.Aligned
        assertEquals(2, bl.contourRects.size)
        assertDisjoint(bl)
    }

    @Test fun gestureThreshold() {
        assertEquals(ButtonGesture.Tap, classifyFloatingButtonGesture(0f, 0f))
        assertEquals(ButtonGesture.Tap, classifyFloatingButtonGesture(9.9f, 0f))
        assertEquals(ButtonGesture.Tap, classifyFloatingButtonGesture(10f, -10f))
        assertEquals(ButtonGesture.Drag, classifyFloatingButtonGesture(10.1f, 0f))
        assertEquals(ButtonGesture.Drag, classifyFloatingButtonGesture(0f, -10.1f))
        assertEquals(ButtonGesture.Drag, classifyFloatingButtonGesture(-10.1f, 10.1f))
        for (d in listOf(0f, 9.9f, 10f, 10.1f, -10f, -10.1f)) {
            assertEquals(
                classifyFloatingButtonGesture(d, 0f) == ButtonGesture.Drag,
                isEffectiveDrag(d, 0f, 10)
            )
        }
    }

    @Test fun remainingRecordingTime_extraBoundaries() {
        assertEquals(RecordingTime(10, "10 s"), remainingRecordingTime(0))
        assertEquals(RecordingTime(9, "9 s"), remainingRecordingTime(1999))
        assertEquals(RecordingTime(8, "8 s"), remainingRecordingTime(2000))
        assertEquals(RecordingTime(1, "1 s"), remainingRecordingTime(9500))
    }

    @Test fun disjointnessTable_alignedGeometryAndPillNeverTouchSelectedArea() {
        val screens = listOf(IntSize(1080, 2340), IntSize(1080, 2400))
        val pills = listOf(
            IntSize(300, 100) to IntSize(100, 60),
            IntSize(600, 200) to IntSize(200, 120),
            IntSize(1080, 300) to IntSize(1080, 150)
        )
        screens.forEach { s ->
            val w = s.width
            val h = s.height
            val areas = listOf(
                IntRect(w / 4, h / 4, w * 3 / 4, h * 3 / 4),
                IntRect(0, h / 3, w / 3, h * 2 / 3),
                IntRect(w * 2 / 3, h / 3, w, h * 2 / 3),
                IntRect(w / 3, 0, w * 2 / 3, h / 3),
                IntRect(w / 3, h * 2 / 3, w * 2 / 3, h),
                IntRect(0, 0, w / 2, h / 2),
                IntRect(1, 1, w - 1, h - 1),
                IntRect(0, 0, w, h - 1),
                IntRect(w / 2, h / 2, w / 2 + 20, h / 2 + 20)
            )
            areas.forEach { area ->
                val r = validateGifIndicatorGeometry(area, s, s, s, s, IntPoint(0, 0), s, 4, 2)
                val g = r as GifIndicatorGeometry.Aligned
                val rects = g.veilRects + g.contourRects
                rects.forEach { assertEquals("$s $area $it", false, rectsOverlap(it, g.localArea)) }
                var x = g.localArea.left
                while (x < g.localArea.right) {
                    var y = g.localArea.top
                    while (y < g.localArea.bottom) {
                        val covered = rects.any { x >= it.left && x < it.right && y >= it.top && y < it.bottom }
                        assertEquals("covered ($x,$y) $s $area", false, covered)
                        y += 37
                    }
                    x += 37
                }
                pills.forEach { (c, k) ->
                    val p = decideGifPillPlacement(g.localArea, c, k, s, IntRect(w - 120, h - 300, w - 20, h - 200), emptyList(), 6)
                    val bounds = when (p) {
                        is GifPillPlacement.Complete -> p.bounds
                        is GifPillPlacement.Compact -> p.bounds
                        GifPillPlacement.Omitted -> null
                    }
                    if (bounds != null) {
                        assertEquals("pill $s $area $bounds", false, rectsOverlap(bounds, area))
                        assertEquals(true, bounds.left >= 0 && bounds.top >= 0 && bounds.right <= w && bounds.bottom <= h)
                    }
                }
            }
        }
    }
}


