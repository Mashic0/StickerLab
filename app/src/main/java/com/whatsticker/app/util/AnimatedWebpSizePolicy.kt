package com.whatsticker.app.util

const val ANIMATED_WEBP_MAX_SIZE_BYTES: Int = 500 * 1024
const val ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES: Int = 400 * 1024
const val ANIMATED_WEBP_TIME_BUDGET_MS: Long = 30_000L

sealed interface QualitySelectionResult {
    data class Success(val quality: Int, val sizeBytes: Int) : QualitySelectionResult
    data class ExceedsLimit(val minQuality: Int, val lastSizeBytes: Int) : QualitySelectionResult
    data object TimedOut : QualitySelectionResult
    data object Failure : QualitySelectionResult

    companion object {
        val Timeout: QualitySelectionResult = TimedOut
    }
}

fun resolveOptimizedQuality(
    sizeAtQuality: (quality: Int) -> Int?,
    maxSizeBytes: Int = ANIMATED_WEBP_MAX_SIZE_BYTES,
    headroomThresholdBytes: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES
): QualitySelectionResult = AnimatedWebpSizePolicy.resolveOptimizedQuality(
    sizeAtQuality = sizeAtQuality,
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes
)

fun resolveOptimizedQualityFromBoundarySizes(
    sizeAtQuality60: Int,
    sizeAtQuality90: Int? = null,
    maxSizeBytes: Int = ANIMATED_WEBP_MAX_SIZE_BYTES,
    headroomThresholdBytes: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES
): QualitySelectionResult = AnimatedWebpSizePolicy.resolveOptimizedQualityFromBoundarySizes(
    sizeAtQuality60 = sizeAtQuality60,
    sizeAtQuality90 = sizeAtQuality90,
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes
)

fun resolveOptimizedQualityFromMeasuredSizes(
    measuredSizes: Map<Int, Int>,
    maxSizeBytes: Int = ANIMATED_WEBP_MAX_SIZE_BYTES,
    headroomThresholdBytes: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES
): QualitySelectionResult = AnimatedWebpSizePolicy.resolveOptimizedQualityFromMeasuredSizes(
    measuredSizes = measuredSizes,
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes
)

fun optimizedQualityProbePlan(
    sizeAtQuality60: Int,
    maxSizeBytes: Int = ANIMATED_WEBP_MAX_SIZE_BYTES,
    headroomThresholdBytes: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES
): List<Int> = AnimatedWebpSizePolicy.optimizedQualityProbePlan(
    sizeAtQuality60 = sizeAtQuality60,
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes
)

fun evaluateOptimizedQualityWithBudget(
    maxSizeBytes: Int = ANIMATED_WEBP_MAX_SIZE_BYTES,
    headroomThresholdBytes: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES,
    timeBudgetMs: Long = ANIMATED_WEBP_TIME_BUDGET_MS,
    currentTimeMs: () -> Long,
    encodeAtQuality: (quality: Int) -> Int?
): QualitySelectionResult = AnimatedWebpSizePolicy.evaluateOptimizedQualityWithBudget(
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes,
    timeBudgetMs = timeBudgetMs,
    currentTimeMs = currentTimeMs,
    encodeAtQuality = encodeAtQuality
)

object AnimatedWebpSizePolicy {
    const val MAX_SIZE_BYTES: Int = ANIMATED_WEBP_MAX_SIZE_BYTES
    const val HEADROOM_THRESHOLD_BYTES: Int = ANIMATED_WEBP_HEADROOM_THRESHOLD_BYTES
    const val TIME_BUDGET_MS: Long = ANIMATED_WEBP_TIME_BUDGET_MS

    data class Picked(val quality: Int, val sizeBytes: Int)

    fun optimizedQualityProbePlan(
        sizeAtQuality60: Int,
        maxSizeBytes: Int = MAX_SIZE_BYTES,
        headroomThresholdBytes: Int = HEADROOM_THRESHOLD_BYTES
    ): List<Int> = when {
        sizeAtQuality60 <= headroomThresholdBytes -> listOf(60, 90)
        sizeAtQuality60 <= maxSizeBytes -> listOf(60)
        else -> listOf(60, 50, 40, 30)
    }

    fun resolveOptimizedQualityFromBoundarySizes(
        sizeAtQuality60: Int,
        sizeAtQuality90: Int? = null,
        maxSizeBytes: Int = MAX_SIZE_BYTES,
        headroomThresholdBytes: Int = HEADROOM_THRESHOLD_BYTES
    ): QualitySelectionResult {
        return when {
            sizeAtQuality60 <= headroomThresholdBytes -> {
                val sizeAt90 = sizeAtQuality90 ?: return QualitySelectionResult.Failure
                if (sizeAt90 <= maxSizeBytes) {
                    QualitySelectionResult.Success(90, sizeAt90)
                } else {
                    QualitySelectionResult.Success(60, sizeAtQuality60)
                }
            }
            sizeAtQuality60 <= maxSizeBytes -> {
                QualitySelectionResult.Success(60, sizeAtQuality60)
            }
            else -> QualitySelectionResult.Failure
        }
    }

    fun resolveOptimizedQuality(
        sizeAtQuality: (quality: Int) -> Int?,
        maxSizeBytes: Int = MAX_SIZE_BYTES,
        headroomThresholdBytes: Int = HEADROOM_THRESHOLD_BYTES
    ): QualitySelectionResult {
        val sizeAt60 = sizeAtQuality(60) ?: return QualitySelectionResult.Failure
        if (sizeAt60 <= headroomThresholdBytes) {
            val sizeAt90 = sizeAtQuality(90) ?: return QualitySelectionResult.Failure
            return if (sizeAt90 <= maxSizeBytes) {
                QualitySelectionResult.Success(90, sizeAt90)
            } else {
                QualitySelectionResult.Success(60, sizeAt60)
            }
        }
        if (sizeAt60 <= maxSizeBytes) {
            return QualitySelectionResult.Success(60, sizeAt60)
        }

        for (quality in listOf(50, 40, 30)) {
            val size = sizeAtQuality(quality) ?: return QualitySelectionResult.Failure
            if (size <= maxSizeBytes) {
                return QualitySelectionResult.Success(quality, size)
            }
            if (quality == 30) {
                return QualitySelectionResult.ExceedsLimit(quality, size)
            }
        }
        return QualitySelectionResult.Failure
    }

    fun resolveOptimizedQualityFromMeasuredSizes(
        measuredSizes: Map<Int, Int>,
        maxSizeBytes: Int = MAX_SIZE_BYTES,
        headroomThresholdBytes: Int = HEADROOM_THRESHOLD_BYTES
    ): QualitySelectionResult = resolveOptimizedQuality(
        sizeAtQuality = measuredSizes::get,
        maxSizeBytes = maxSizeBytes,
        headroomThresholdBytes = headroomThresholdBytes
    )

    fun evaluateOptimizedQualityWithBudget(
        maxSizeBytes: Int = MAX_SIZE_BYTES,
        headroomThresholdBytes: Int = HEADROOM_THRESHOLD_BYTES,
        timeBudgetMs: Long = TIME_BUDGET_MS,
        currentTimeMs: () -> Long,
        encodeAtQuality: (quality: Int) -> Int?
    ): QualitySelectionResult {
        val startedAtMs = currentTimeMs()
        var timedOut = false

        val result = resolveOptimizedQuality(
            sizeAtQuality = { quality ->
                if (timedOut || !canAttemptNextQuality(startedAtMs, currentTimeMs(), timeBudgetMs)) {
                    timedOut = true
                    null
                } else {
                    val size = encodeAtQuality(quality)
                    if (!canAttemptNextQuality(startedAtMs, currentTimeMs(), timeBudgetMs)) {
                        timedOut = true
                    }
                    size
                }
            },
            maxSizeBytes = maxSizeBytes,
            headroomThresholdBytes = headroomThresholdBytes
        )

        return if (timedOut) QualitySelectionResult.TimedOut else result
    }

    fun canAttemptNextQuality(
        startedAtMs: Long,
        currentTimeMs: Long,
        timeBudgetMs: Long = TIME_BUDGET_MS
    ): Boolean = currentTimeMs - startedAtMs in 0 until timeBudgetMs

    fun pickFirstFittingQuality(
        qualities: List<Int>,
        maxSizeBytes: Int,
        sizeAtQuality: (Int) -> Int?
    ): Picked? {
        for (quality in qualities) {
            val size = sizeAtQuality(quality) ?: continue
            if (size <= maxSizeBytes) {
                return Picked(quality = quality, sizeBytes = size)
            }
        }
        return null
    }
}
