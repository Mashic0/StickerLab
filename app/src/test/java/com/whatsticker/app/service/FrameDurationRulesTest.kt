package com.whatsticker.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameDurationRulesTest {

    @Test
    fun regularThirteenFps_instantsCoverExactlyTenSeconds() {
        val captureInstantsMs = (0 until 130).map { index -> index * 1000L / 13 }

        val durationsMs = calculateFrameDurationsMs(captureInstantsMs, 10_000L)

        assertEquals(130, durationsMs.size)
        assertEquals(10_000L, durationsMs.sum())
        assertTrue(durationsMs.all { it in 76L..77L })
    }

    @Test
    fun captureGaps_preserveRealPaceWithoutDuplicatingFrames() {
        val captureInstantsMs = listOf(0L, 400L, 800L, 1_200L, 1_600L, 2_000L, 2_400L, 2_800L, 3_200L, 3_600L)

        val durationsMs = calculateFrameDurationsMs(captureInstantsMs, 4_000L)

        assertEquals(captureInstantsMs.size, durationsMs.size)
        assertEquals(4_000L, durationsMs.sum())
        assertTrue(durationsMs.all { it == 400L })
    }

    @Test
    fun manualStop_preservesExactTotalDuration() {
        val durationsMs = calculateFrameDurationsMs(
            listOf(0L, 410L, 1_200L, 2_450L, 3_900L),
            4_350L
        )

        assertEquals(4_350L, durationsMs.sum())
        assertEquals(listOf(410L, 790L, 1_250L, 1_450L, 450L), durationsMs)
    }

    @Test
    fun repeatedInstants_applyMinimumAndPreserveTotal() {
        val durationsMs = calculateFrameDurationsMs(
            listOf(0L, 400L, 400L, 1_200L),
            1_600L
        )

        assertEquals(1_600L, durationsMs.sum())
        assertEquals(listOf(400L, 1L, 799L, 400L), durationsMs)
        assertTrue(durationsMs.all { it >= MIN_FRAME_DURATION_MS })
    }

    @Test
    fun lastFrameAtWindowEnd_getsMinimumWithoutLosingDuration() {
        val durationsMs = calculateFrameDurationsMs(
            listOf(0L, 800L, 1_600L),
            1_600L
        )

        assertEquals(1_600L, durationsMs.sum())
        assertEquals(listOf(800L, 799L, 1L), durationsMs)
    }

    @Test
    fun singleFrame_coversWholeWindow() {
        assertEquals(
            listOf(4_350L),
            calculateFrameDurationsMs(listOf(0L), 4_350L)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun decreasingInstants_areRejected() {
        calculateFrameDurationsMs(listOf(0L, 500L, 400L), 1_000L)
    }
}
