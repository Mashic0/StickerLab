package com.whatsticker.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedWebpSizePolicyTest {

    @Test
    fun resolveOptimizedQuality_withHeadroomAdoptsQuality90WhenItFits() {
        val result = AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(
            sizeAtQuality60 = 350_000,
            sizeAtQuality90 = AnimatedWebpSizePolicy.MAX_SIZE_BYTES
        )

        assertEquals(
            QualitySelectionResult.Success(90, AnimatedWebpSizePolicy.MAX_SIZE_BYTES),
            result
        )
        assertEquals(listOf(60, 90), AnimatedWebpSizePolicy.optimizedQualityProbePlan(350_000))
    }

    @Test
    fun resolveOptimizedQuality_withHeadroomKeeps60When90ExceedsLimit() {
        val result = AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(
            sizeAtQuality60 = 350_000,
            sizeAtQuality90 = AnimatedWebpSizePolicy.MAX_SIZE_BYTES + 1
        )

        assertEquals(QualitySelectionResult.Success(60, 350_000), result)
    }

    @Test
    fun resolveOptimizedQuality_withoutHeadroomAdopts60WithoutTrying90() {
        val attempts = mutableListOf<Int>()

        val result = AnimatedWebpSizePolicy.resolveOptimizedQuality(
            sizeAtQuality = { quality ->
                attempts += quality
                mapOf(60 to AnimatedWebpSizePolicy.HEADROOM_THRESHOLD_BYTES + 1)[quality]
            }
        )

        assertEquals(
            QualitySelectionResult.Success(
                60,
                AnimatedWebpSizePolicy.HEADROOM_THRESHOLD_BYTES + 1
            ),
            result
        )
        assertEquals(listOf(60), attempts)
    }

    @Test
    fun resolveOptimizedQuality_descendsInExactOrderAndUsesT1MeasuredSizes() {
        val measuredSizes = mapOf(
            60 to 563_978,
            50 to 518_868,
            40 to 457_848
        )
        val attempts = mutableListOf<Int>()

        val result = AnimatedWebpSizePolicy.resolveOptimizedQuality(
            sizeAtQuality = { quality ->
                attempts += quality
                measuredSizes[quality]
            }
        )

        assertEquals(QualitySelectionResult.Success(40, 457_848), result)
        assertEquals(listOf(60, 50, 40), attempts)
        assertEquals(
            listOf(60, 50, 40, 30),
            AnimatedWebpSizePolicy.optimizedQualityProbePlan(measuredSizes.getValue(60))
        )
    }

    @Test
    fun resolveOptimizedQuality_adopts30WhenOnlyMinimumQualityFits() {
        val measuredSizes = mapOf(
            60 to 700_000,
            50 to 650_000,
            40 to 600_000,
            30 to AnimatedWebpSizePolicy.MAX_SIZE_BYTES
        )

        assertEquals(
            QualitySelectionResult.Success(30, AnimatedWebpSizePolicy.MAX_SIZE_BYTES),
            AnimatedWebpSizePolicy.resolveOptimizedQualityFromMeasuredSizes(measuredSizes)
        )
    }

    @Test
    fun resolveOptimizedQuality_returnsExceedsLimitWhenQuality30IsStillTooLarge() {
        val attempts = mutableListOf<Int>()
        val lastSize = AnimatedWebpSizePolicy.MAX_SIZE_BYTES + 1

        val result = AnimatedWebpSizePolicy.resolveOptimizedQuality(
            sizeAtQuality = { quality ->
                attempts += quality
                lastSize
            }
        )

        assertEquals(QualitySelectionResult.ExceedsLimit(30, lastSize), result)
        assertEquals(listOf(60, 50, 40, 30), attempts)
    }

    @Test
    fun resolveOptimizedQuality_includesExactHeadroomAndSizeBoundaries() {
        assertEquals(
            QualitySelectionResult.Success(90, AnimatedWebpSizePolicy.MAX_SIZE_BYTES),
            AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(
                sizeAtQuality60 = AnimatedWebpSizePolicy.HEADROOM_THRESHOLD_BYTES,
                sizeAtQuality90 = AnimatedWebpSizePolicy.MAX_SIZE_BYTES
            )
        )
        assertEquals(
            listOf(60),
            AnimatedWebpSizePolicy.optimizedQualityProbePlan(AnimatedWebpSizePolicy.MAX_SIZE_BYTES)
        )
        assertEquals(
            QualitySelectionResult.Success(60, AnimatedWebpSizePolicy.MAX_SIZE_BYTES),
            AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(
                sizeAtQuality60 = AnimatedWebpSizePolicy.MAX_SIZE_BYTES,
                sizeAtQuality90 = null
            )
        )
    }

    @Test
    fun evaluateOptimizedQualityWithBudget_stopsAtTimeoutWithoutFurtherAttempts() {
        var now = 0L
        val attempts = mutableListOf<Int>()

        val result = AnimatedWebpSizePolicy.evaluateOptimizedQualityWithBudget(
            timeBudgetMs = AnimatedWebpSizePolicy.TIME_BUDGET_MS,
            currentTimeMs = { now }
        ) { quality ->
            attempts += quality
            now = AnimatedWebpSizePolicy.TIME_BUDGET_MS
            600_000
        }

        assertEquals(QualitySelectionResult.TimedOut, result)
        assertEquals(listOf(60), attempts)
    }

    @Test
    fun evaluateOptimizedQualityWithBudget_followsPlanWithinBudget() {
        var now = 1_000L
        val measuredSizes = mapOf(60 to 563_978, 50 to 518_868, 40 to 457_848)
        val attempts = mutableListOf<Int>()

        val result = AnimatedWebpSizePolicy.evaluateOptimizedQualityWithBudget(
            currentTimeMs = { now },
            encodeAtQuality = { quality ->
                attempts += quality
                now += 1_000L
                measuredSizes[quality]
            }
        )

        assertEquals(QualitySelectionResult.Success(40, 457_848), result)
        assertEquals(listOf(60, 50, 40), attempts)
    }

    @Test
    fun optimizedQualityProbePlans_neverContain80Or70() {
        val sizes = listOf(
            0,
            AnimatedWebpSizePolicy.HEADROOM_THRESHOLD_BYTES,
            AnimatedWebpSizePolicy.HEADROOM_THRESHOLD_BYTES + 1,
            AnimatedWebpSizePolicy.MAX_SIZE_BYTES,
            AnimatedWebpSizePolicy.MAX_SIZE_BYTES + 1
        )

        sizes.forEach { size ->
            val plan = AnimatedWebpSizePolicy.optimizedQualityProbePlan(size)
            assertFalse("80 must not be planned for $size", 80 in plan)
            assertFalse("70 must not be planned for $size", 70 in plan)
        }

        var quality90WasAvailable = false
        val result = AnimatedWebpSizePolicy.resolveOptimizedQuality(
            sizeAtQuality = { quality ->
                assertTrue("unexpected quality $quality", quality in listOf(60, 90, 50, 40, 30))
                if (quality == 90) quality90WasAvailable = true
                600_000
            }
        )

        assertEquals(QualitySelectionResult.ExceedsLimit(30, 600_000), result)
        assertFalse(quality90WasAvailable)
    }

    @Test
    fun resolveOptimizedQuality_returnsFailureWhenRequiredMeasurementIsMissing() {
        assertEquals(
            QualitySelectionResult.Failure,
            AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(sizeAtQuality60 = 350_000)
        )
        assertEquals(
            QualitySelectionResult.Failure,
            AnimatedWebpSizePolicy.resolveOptimizedQualityFromMeasuredSizes(mapOf(60 to 600_000))
        )
    }

    @Test
    fun pickFirstFittingQuality_preservesExistingGenericBehavior() {
        val picked = AnimatedWebpSizePolicy.pickFirstFittingQuality(
            qualities = listOf(90, 80, 70),
            maxSizeBytes = AnimatedWebpSizePolicy.MAX_SIZE_BYTES
        ) { quality ->
            when (quality) {
                90 -> 600 * 1024
                80 -> 500 * 1024
                else -> 300 * 1024
            }
        }

        assertEquals(80, picked?.quality)
        assertEquals(500 * 1024, picked?.sizeBytes)
    }

    @Test
    fun pickFirstFittingQuality_skipsMissingSizesAndReturnsNullWhenNoneFits() {
        val picked = AnimatedWebpSizePolicy.pickFirstFittingQuality(
            qualities = listOf(90, 80, 70),
            maxSizeBytes = AnimatedWebpSizePolicy.MAX_SIZE_BYTES
        ) { quality -> if (quality == 90) null else 600_000 }

        assertNull(picked)
    }
}
