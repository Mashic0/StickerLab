package com.whatsticker.app.service

enum class OwnStopReason {
    DurationLimit,
    UserStopClick
}

sealed interface RecordingStopState {
    data object Idle : RecordingStopState
    data object Recording : RecordingStopState
    data class OwnStopRequested(val reason: OwnStopReason) : RecordingStopState
}

enum class ProjectionStopClassification {
    Consequence,
    ExternalRevocation
}

enum class RecordingCloseReason {
    DurationLimit,
    UserStopClick,
    ProjectionStopped
}

sealed interface RecordingCloseDisposition {
    data object Save : RecordingCloseDisposition

    /** Every discard always shows a specific text; the service never overrides it. */
    sealed interface Discard : RecordingCloseDisposition

    data object DiscardExternalRevocation : Discard

    data object DiscardNoFrames : Discard

    /** RF-16: the crop was invalidated by a geometry change (spec 007 RF-17). */
    data object DiscardGeometryChanged : Discard

    data object DiscardNoMotion : Discard
}

/** Single source of truth for the text shown to the user when a recording is discarded. */
fun recordingDiscardMessage(disposition: RecordingCloseDisposition.Discard): String =
    when (disposition) {
        RecordingCloseDisposition.DiscardExternalRevocation -> "No se pudo completar la captura"
        RecordingCloseDisposition.DiscardNoFrames -> "No se pudo grabar el GIF"
        RecordingCloseDisposition.DiscardGeometryChanged -> "No se pudo determinar el área"
        RecordingCloseDisposition.DiscardNoMotion -> "El área no contiene movimiento"
    }

fun requestOwnStop(
    state: RecordingStopState,
    reason: OwnStopReason
): RecordingStopState = when (state) {
    RecordingStopState.Recording -> RecordingStopState.OwnStopRequested(reason)
    RecordingStopState.Idle,
    is RecordingStopState.OwnStopRequested -> state
}

fun classifyProjectionStop(state: RecordingStopState): ProjectionStopClassification = when (state) {
    is RecordingStopState.OwnStopRequested -> ProjectionStopClassification.Consequence
    RecordingStopState.Idle,
    RecordingStopState.Recording -> ProjectionStopClassification.ExternalRevocation
}

fun resolveRecordingCloseDisposition(
    stopState: RecordingStopState,
    closeReason: RecordingCloseReason,
    framesCount: Int,
    allFramesIdentical: Boolean,
    geometryValid: Boolean
): RecordingCloseDisposition {
    if (closeReason == RecordingCloseReason.ProjectionStopped &&
        classifyProjectionStop(stopState) == ProjectionStopClassification.ExternalRevocation
    ) {
        return RecordingCloseDisposition.DiscardExternalRevocation
    }
    if (!geometryValid) {
        return RecordingCloseDisposition.DiscardGeometryChanged
    }
    if (framesCount <= 0 || stopState == RecordingStopState.Idle) {
        return RecordingCloseDisposition.DiscardNoFrames
    }
    if (framesCount == 1 || allFramesIdentical) {
        return RecordingCloseDisposition.DiscardNoMotion
    }
    return RecordingCloseDisposition.Save
}
