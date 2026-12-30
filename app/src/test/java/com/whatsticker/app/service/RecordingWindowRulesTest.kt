package com.whatsticker.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingWindowRulesTest {

    private data class WindowCase(
        val elapsedMs: Long,
        val stopElapsedMs: Long?,
        val expected: Boolean
    )

    @Test
    fun frameElapsedWindow_table_hasStrictUpperBoundary() {
        val cases = listOf(
            WindowCase(-1L, null, false),
            WindowCase(0L, null, true),
            WindowCase(9_999L, null, true),
            WindowCase(10_000L, null, false),
            WindowCase(10_001L, null, false),
            WindowCase(4_345L, 4_346L, true),
            WindowCase(4_346L, 4_346L, false),
            WindowCase(4_373L, 4_346L, false),
            WindowCase(9_999L, 10_500L, true),
            WindowCase(10_000L, 10_500L, false)
        )

        cases.forEach { case ->
            assertEquals(
                "elapsed=${case.elapsedMs}, stop=${case.stopElapsedMs}",
                case.expected,
                isFrameElapsedWithinRecordingWindow(case.elapsedMs, stopElapsedMs = case.stopElapsedMs)
            )
        }
    }

    @Test
    fun frameTimestampWindow_usesRecordingStartAndStopInstant() {
        val startMs = 50_000L
        assertTrue(isFrameWithinRecordingWindow(50_000L, startMs))
        assertTrue(isFrameWithinRecordingWindow(59_999L, startMs))
        assertFalse(isFrameWithinRecordingWindow(60_000L, startMs))
        assertFalse(isFrameWithinRecordingWindow(49_999L, startMs))
        assertTrue(isFrameWithinRecordingWindow(54_345L, startMs, stopRequestedMs = 54_346L))
        assertFalse(isFrameWithinRecordingWindow(54_346L, startMs, stopRequestedMs = 54_346L))
    }

    @Test
    fun stopWindow_excludesFrameAtAndAfterStop() {
        assertTrue(isFrameBeforeOwnStop(4_345L, 4_346L))
        assertFalse(isFrameBeforeOwnStop(4_346L, 4_346L))
        assertFalse(isFrameBeforeOwnStop(4_373L, 4_346L))
        assertTrue(isFrameBeforeOwnStop(4_373L, null))
    }

    @Test
    fun filterFramesInWindow_preservesOnlyStrictlyValidFrames() {
        val startMs = 20_000L
        val frames = listOf(
            FrameCaptureRecord(0, 19_999L),
            FrameCaptureRecord(1, 20_000L),
            FrameCaptureRecord(2, 24_345L),
            FrameCaptureRecord(3, 24_346L),
            FrameCaptureRecord(4, 30_000L),
            FrameCaptureRecord(5, 30_001L)
        )

        assertEquals(
            listOf(FrameCaptureRecord(1, 20_000L), FrameCaptureRecord(2, 24_345L)),
            filterFramesInWindow(frames, startMs, stopRequestedMs = 24_346L)
        )
    }
}
