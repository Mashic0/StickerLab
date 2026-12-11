package com.whatsticker.app.service

const val MIN_FRAME_DURATION_MS = 1L

fun calculateFrameDurationsMs(
    captureInstantsMs: List<Long>,
    totalDurationMs: Long
): List<Long> {
    if (captureInstantsMs.isEmpty()) return emptyList()
    require(totalDurationMs > 0L) { "Total duration must be positive" }
    require(totalDurationMs >= captureInstantsMs.size.toLong() * MIN_FRAME_DURATION_MS) {
        "Total duration is too short for the minimum frame duration"
    }
    require(captureInstantsMs.first() >= 0L) { "Capture instants cannot be negative" }
    require(captureInstantsMs.all { it <= totalDurationMs }) {
        "Capture instants cannot exceed the total duration"
    }
    require(captureInstantsMs.zipWithNext().all { (current, next) -> next >= current }) {
        "Capture instants must be ordered"
    }

    val frameStartsMs = listOf(0L) + captureInstantsMs.drop(1)
    val frameEndsMs = frameStartsMs.drop(1) + totalDurationMs
    val durationsMs = frameEndsMs.indices
        .map { index -> frameEndsMs[index] - frameStartsMs[index] }
        .toMutableList()

    for (index in 0 until durationsMs.lastIndex) {
        if (durationsMs[index] < MIN_FRAME_DURATION_MS) {
            val deficit = MIN_FRAME_DURATION_MS - durationsMs[index]
            durationsMs[index] = MIN_FRAME_DURATION_MS
            durationsMs[index + 1] -= deficit
        }
    }
    for (index in durationsMs.lastIndex downTo 1) {
        if (durationsMs[index] < MIN_FRAME_DURATION_MS) {
            val deficit = MIN_FRAME_DURATION_MS - durationsMs[index]
            durationsMs[index] = MIN_FRAME_DURATION_MS
            durationsMs[index - 1] -= deficit
        }
    }

    check(durationsMs.all { it >= MIN_FRAME_DURATION_MS })
    check(durationsMs.sum() == totalDurationMs)
    return durationsMs
}
