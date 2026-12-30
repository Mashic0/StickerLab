package com.whatsticker.app.service

data class FrameCaptureRecord(val frameIndex: Int, val timestampMs: Long)

fun isFrameElapsedWithinRecordingWindow(
    frameElapsedMs: Long,
    maxDurationMs: Long = GIF_RECORDING_MAX_DURATION_MS,
    stopElapsedMs: Long? = null
): Boolean =
    frameElapsedMs >= 0L &&
        frameElapsedMs < maxDurationMs &&
        isFrameBeforeOwnStop(frameElapsedMs, stopElapsedMs)

fun isFrameBeforeOwnStop(frameElapsedMs: Long, stopElapsedMs: Long?): Boolean =
    stopElapsedMs == null || frameElapsedMs < stopElapsedMs

fun isFrameWithinRecordingWindow(
    frameTimestampMs: Long,
    recordingStartMs: Long,
    maxDurationMs: Long = GIF_RECORDING_MAX_DURATION_MS,
    stopRequestedMs: Long? = null
): Boolean {
    if (frameTimestampMs < recordingStartMs) return false
    val stopElapsedMs = stopRequestedMs?.let { it - recordingStartMs }
    return isFrameElapsedWithinRecordingWindow(
        frameElapsedMs = frameTimestampMs - recordingStartMs,
        maxDurationMs = maxDurationMs,
        stopElapsedMs = stopElapsedMs
    )
}

fun filterFramesInWindow(
    frames: List<FrameCaptureRecord>,
    recordingStartMs: Long,
    stopRequestedMs: Long?,
    maxDurationMs: Long = GIF_RECORDING_MAX_DURATION_MS
): List<FrameCaptureRecord> = frames.filter { frame ->
    isFrameWithinRecordingWindow(
        frameTimestampMs = frame.timestampMs,
        recordingStartMs = recordingStartMs,
        maxDurationMs = maxDurationMs,
        stopRequestedMs = stopRequestedMs
    )
}
