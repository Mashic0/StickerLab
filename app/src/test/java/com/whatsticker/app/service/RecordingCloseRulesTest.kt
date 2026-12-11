package com.whatsticker.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import com.whatsticker.app.util.OptimizedWebpEncodingResult
import com.whatsticker.app.util.optimizedEncodingFailureMessage

class RecordingCloseRulesTest {

    private data class ProjectionStopCase(
        val name: String,
        val state: RecordingStopState,
        val expected: ProjectionStopClassification
    )

    private data class CloseCase(
        val name: String,
        val stopState: RecordingStopState,
        val closeReason: RecordingCloseReason,
        val framesCount: Int,
        val allFramesIdentical: Boolean,
        val geometryValid: Boolean,
        val expected: RecordingCloseDisposition
    )

    @Test
    fun projectionStopClassification_table_appliesOwnStopPrecedence() {
        val timerStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.DurationLimit
        )
        val userStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.UserStopClick
        )
        val cases = listOf(
            ProjectionStopCase(
                "timer stop followed by system event",
                timerStop,
                ProjectionStopClassification.Consequence
            ),
            ProjectionStopCase(
                "manual stop followed by system event",
                userStop,
                ProjectionStopClassification.Consequence
            ),
            ProjectionStopCase(
                "system event without own stop",
                RecordingStopState.Recording,
                ProjectionStopClassification.ExternalRevocation
            ),
            ProjectionStopCase(
                "simultaneous own stop and system event",
                requestOwnStop(RecordingStopState.Recording, OwnStopReason.DurationLimit),
                ProjectionStopClassification.Consequence
            ),
            ProjectionStopCase(
                "late repeated system event after own stop",
                timerStop,
                ProjectionStopClassification.Consequence
            )
        )

        cases.forEach { case ->
            assertEquals(case.name, case.expected, classifyProjectionStop(case.state))
        }

        assertEquals(
            "a repeated event must keep the consequence decision",
            ProjectionStopClassification.Consequence,
            classifyProjectionStop(timerStop)
        )
    }

    @Test
    fun ownStopTransition_table_isSharedAndIdempotentForTimerAndUser() {
        val timerStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.DurationLimit
        )
        val userStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.UserStopClick
        )

        assertEquals(OwnStopReason.DurationLimit, (timerStop as RecordingStopState.OwnStopRequested).reason)
        assertEquals(OwnStopReason.UserStopClick, (userStop as RecordingStopState.OwnStopRequested).reason)
        assertSame(timerStop, requestOwnStop(timerStop, OwnStopReason.UserStopClick))
        assertSame(RecordingStopState.Idle, requestOwnStop(RecordingStopState.Idle, OwnStopReason.DurationLimit))
        assertEquals(
            ProjectionStopClassification.Consequence,
            classifyProjectionStop(timerStop)
        )
        assertEquals(
            ProjectionStopClassification.Consequence,
            classifyProjectionStop(userStop)
        )
    }

    @Test
    fun discardMessages_matchTheTextShownToTheUser() {
        // Exact texts the service passes to cleanupAfterGif for every discard cause.
        assertEquals(
            "No se pudo completar la captura",
            recordingDiscardMessage(RecordingCloseDisposition.DiscardExternalRevocation)
        )
        assertEquals(
            "No se pudo grabar el GIF",
            recordingDiscardMessage(RecordingCloseDisposition.DiscardNoFrames)
        )
        assertEquals(
            "No se pudo determinar el área",
            recordingDiscardMessage(RecordingCloseDisposition.DiscardGeometryChanged)
        )
        assertEquals(
            "El área no contiene movimiento",
            recordingDiscardMessage(RecordingCloseDisposition.DiscardNoMotion)
        )

        // Encoding failures shown by the service after the quality ladder gives up.
        assertEquals(
            null,
            optimizedEncodingFailureMessage(OptimizedWebpEncodingResult.Success(ByteArray(0), 60))
        )
        assertEquals(
            "No se pudo generar el GIF (máximo 500 KB)",
            optimizedEncodingFailureMessage(OptimizedWebpEncodingResult.ExceedsLimit)
        )
        assertEquals(
            "No se pudo generar el GIF (máximo 500 KB)",
            optimizedEncodingFailureMessage(OptimizedWebpEncodingResult.Failure)
        )
        assertEquals(
            "Tiempo de procesamiento excedido",
            optimizedEncodingFailureMessage(OptimizedWebpEncodingResult.TimedOut)
        )
    }

    @Test
    fun closeDisposition_table_resolvesSaveAndDiscardCauses() {
        val timerStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.DurationLimit
        )
        val userStop = requestOwnStop(
            RecordingStopState.Recording,
            OwnStopReason.UserStopClick
        )
        val cases = listOf(
            CloseCase(
                "timer closure followed by projection stop saves",
                timerStop,
                RecordingCloseReason.ProjectionStopped,
                framesCount = 2,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.Save
            ),
            CloseCase(
                "manual closure followed by projection stop saves",
                userStop,
                RecordingCloseReason.ProjectionStopped,
                framesCount = 3,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.Save
            ),
            CloseCase(
                "projection stop before own stop is external",
                RecordingStopState.Recording,
                RecordingCloseReason.ProjectionStopped,
                framesCount = 3,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.DiscardExternalRevocation
            ),
            CloseCase(
                "valid timer closure saves",
                timerStop,
                RecordingCloseReason.DurationLimit,
                framesCount = 2,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.Save
            ),
            CloseCase(
                "valid manual closure saves",
                userStop,
                RecordingCloseReason.UserStopClick,
                framesCount = 2,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.Save
            ),
            CloseCase(
                "empty sequence is discarded",
                timerStop,
                RecordingCloseReason.DurationLimit,
                framesCount = 0,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.DiscardNoFrames
            ),
            CloseCase(
                "geometry change is discarded",
                userStop,
                RecordingCloseReason.UserStopClick,
                framesCount = 2,
                allFramesIdentical = false,
                geometryValid = false,
                expected = RecordingCloseDisposition.DiscardGeometryChanged
            ),
            CloseCase(
                "geometry change wins over an empty sequence",
                userStop,
                RecordingCloseReason.UserStopClick,
                framesCount = 0,
                allFramesIdentical = false,
                geometryValid = false,
                expected = RecordingCloseDisposition.DiscardGeometryChanged
            ),
            CloseCase(
                "single frame has no detectable movement",
                timerStop,
                RecordingCloseReason.DurationLimit,
                framesCount = 1,
                allFramesIdentical = false,
                geometryValid = true,
                expected = RecordingCloseDisposition.DiscardNoMotion
            ),
            CloseCase(
                "identical frames have no movement",
                userStop,
                RecordingCloseReason.UserStopClick,
                framesCount = 4,
                allFramesIdentical = true,
                geometryValid = true,
                expected = RecordingCloseDisposition.DiscardNoMotion
            )
        )

        cases.forEach { case ->
            val actual = resolveRecordingCloseDisposition(
                stopState = case.stopState,
                closeReason = case.closeReason,
                framesCount = case.framesCount,
                allFramesIdentical = case.allFramesIdentical,
                geometryValid = case.geometryValid
            )
            assertEquals(case.name, case.expected, actual)
        }
    }
}
