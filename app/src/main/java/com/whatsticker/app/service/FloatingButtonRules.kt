package com.whatsticker.app.service

import kotlin.math.abs

const val FLOATING_BUTTON_DRAG_THRESHOLD_PX = 10
const val GIF_RECORDING_INDICATOR_LAYER_PRIORITY = 10
const val FLOATING_BUTTON_LAYER_PRIORITY = 20

data class Point(val x: Int, val y: Int)

enum class FloatingButtonState {
    Available,
    AwaitingPermission,
    SelectingArea,
    StaticCapture,
    GifRecording,
    GifFinishing,
    Removed
}

data class FloatingButtonPresentation(
    val showLoader: Boolean,
    val showCameraIcon: Boolean,
    val showPauseIcon: Boolean,
    val canInitiateCapture: Boolean,
    val canStopRecording: Boolean,
    val allowDrag: Boolean,
    val allowDiscardZone: Boolean
)

sealed interface FloatingButtonTouchEvent {
    data object Press : FloatingButtonTouchEvent
    data class Move(val deltaXPx: Float, val deltaYPx: Float) : FloatingButtonTouchEvent
    data class Release(val deltaXPx: Float, val deltaYPx: Float) : FloatingButtonTouchEvent
}

enum class FloatingButtonGestureAction {
    IgnoreCapture,
    Drag,
    NoOp,
    Click
}

data class FloatingButtonModeOffDecision(
    val cancelSaving: Boolean,
    val removeTemporaryFiles: Boolean,
    val resultingState: FloatingButtonState,
    val userMessage: String?
)

fun resolveFloatingButtonPresentation(state: FloatingButtonState): FloatingButtonPresentation =
    when (state) {
        FloatingButtonState.GifFinishing -> FloatingButtonPresentation(
            showLoader = true,
            showCameraIcon = false,
            showPauseIcon = false,
            canInitiateCapture = false,
            canStopRecording = false,
            allowDrag = true,
            allowDiscardZone = false
        )
        FloatingButtonState.GifRecording -> FloatingButtonPresentation(
            showLoader = false,
            showCameraIcon = false,
            showPauseIcon = true,
            canInitiateCapture = false,
            canStopRecording = true,
            allowDrag = true,
            allowDiscardZone = false
        )
        FloatingButtonState.Available -> FloatingButtonPresentation(
            showLoader = false,
            showCameraIcon = true,
            showPauseIcon = false,
            canInitiateCapture = true,
            canStopRecording = false,
            allowDrag = true,
            allowDiscardZone = true
        )
        FloatingButtonState.AwaitingPermission,
        FloatingButtonState.SelectingArea,
        FloatingButtonState.StaticCapture,
        FloatingButtonState.Removed -> FloatingButtonPresentation(
            showLoader = false,
            showCameraIcon = state != FloatingButtonState.Removed,
            showPauseIcon = false,
            canInitiateCapture = false,
            canStopRecording = false,
            allowDrag = false,
            allowDiscardZone = false
        )
    }

/**
 * Accessible announcement of the floating button. The pause icon is only visual, so the
 * description names the action a tap performs while a GIF is being recorded.
 */
fun floatingButtonContentDescription(state: FloatingButtonState): String = when (state) {
    FloatingButtonState.GifFinishing -> "Guardando…"
    FloatingButtonState.GifRecording -> "Detener grabación"
    else -> "Capturar pantalla"
}

fun canTransitionFloatingButtonState(
    from: FloatingButtonState,
    to: FloatingButtonState
): Boolean = when (from) {
    FloatingButtonState.Available -> to == FloatingButtonState.AwaitingPermission
    FloatingButtonState.AwaitingPermission -> to in setOf(
        FloatingButtonState.SelectingArea,
        FloatingButtonState.Available,
        FloatingButtonState.Removed
    )
    FloatingButtonState.SelectingArea -> to in setOf(
        FloatingButtonState.StaticCapture,
        FloatingButtonState.GifRecording,
        FloatingButtonState.Available,
        FloatingButtonState.Removed
    )
    FloatingButtonState.StaticCapture -> to in setOf(
        FloatingButtonState.Available,
        FloatingButtonState.Removed
    )
    FloatingButtonState.GifRecording -> to in setOf(
        FloatingButtonState.GifFinishing,
        FloatingButtonState.Available,
        FloatingButtonState.Removed
    )
    FloatingButtonState.GifFinishing -> to in setOf(
        FloatingButtonState.Available,
        FloatingButtonState.Removed
    )
    FloatingButtonState.Removed -> to == FloatingButtonState.Available
}

fun resolveFloatingButtonGesture(
    state: FloatingButtonState,
    event: FloatingButtonTouchEvent
): FloatingButtonGestureAction {
    val presentation = resolveFloatingButtonPresentation(state)
    val isDrag = when (event) {
        FloatingButtonTouchEvent.Press -> false
        is FloatingButtonTouchEvent.Move -> isEffectiveDrag(
            event.deltaXPx,
            event.deltaYPx,
            FLOATING_BUTTON_DRAG_THRESHOLD_PX
        )
        is FloatingButtonTouchEvent.Release -> isEffectiveDrag(
            event.deltaXPx,
            event.deltaYPx,
            FLOATING_BUTTON_DRAG_THRESHOLD_PX
        )
    }
    if (isDrag) return if (presentation.allowDrag) FloatingButtonGestureAction.Drag else FloatingButtonGestureAction.NoOp
    if (event === FloatingButtonTouchEvent.Press) {
        return if (state == FloatingButtonState.GifFinishing) {
            FloatingButtonGestureAction.IgnoreCapture
        } else {
            FloatingButtonGestureAction.NoOp
        }
    }
    if (event !is FloatingButtonTouchEvent.Release) return FloatingButtonGestureAction.NoOp

    return when (state) {
        FloatingButtonState.GifFinishing -> FloatingButtonGestureAction.IgnoreCapture
        FloatingButtonState.Available,
        FloatingButtonState.GifRecording -> FloatingButtonGestureAction.Click
        FloatingButtonState.AwaitingPermission,
        FloatingButtonState.SelectingArea,
        FloatingButtonState.StaticCapture,
        FloatingButtonState.Removed -> FloatingButtonGestureAction.NoOp
    }
}

fun resolveFloatingButtonModeOff(
    state: FloatingButtonState,
    captureModeDisabled: Boolean = true
): FloatingButtonModeOffDecision {
    if (!captureModeDisabled) {
        return FloatingButtonModeOffDecision(
            cancelSaving = false,
            removeTemporaryFiles = false,
            resultingState = state,
            userMessage = null
        )
    }
    val isFinishing = state == FloatingButtonState.GifFinishing
    return FloatingButtonModeOffDecision(
        cancelSaving = isFinishing,
        removeTemporaryFiles = isFinishing,
        resultingState = FloatingButtonState.Removed,
        userMessage = if (isFinishing) "Captura cancelada" else null
    )
}

/** True only when movement exceeds [thresholdPx] (strictly) on at least one axis. */
fun isEffectiveDrag(deltaX: Int, deltaY: Int, thresholdPx: Int): Boolean =
    abs(deltaX) > thresholdPx || abs(deltaY) > thresholdPx

/** Same strict semantics as the Int overload, without truncating sub-pixel movement. */
fun isEffectiveDrag(deltaX: Float, deltaY: Float, thresholdPx: Int): Boolean =
    classifyFloatingButtonGesture(deltaX, deltaY, thresholdPx) == ButtonGesture.Drag

/** Tap unless some axis moved strictly more than [thresholdPx] (exactly the threshold is a Tap). */
fun classifyFloatingButtonGesture(
    deltaX: Float,
    deltaY: Float,
    thresholdPx: Int = FLOATING_BUTTON_DRAG_THRESHOLD_PX
): ButtonGesture =
    if (abs(deltaX) > thresholdPx || abs(deltaY) > thresholdPx) ButtonGesture.Drag else ButtonGesture.Tap

/**
 * Returns the nearest top-left position that keeps the whole button inside [usableBounds].
 * If the area is smaller than the button on an axis, the button is pinned to the
 * left/top edge of the bounds so its top-left corner stays visible.
 */
fun clampButtonPosition(position: Point, buttonSize: Int, usableBounds: IntRect): Point {
    val maxX = maxOf(usableBounds.left, usableBounds.right - buttonSize)
    val maxY = maxOf(usableBounds.top, usableBounds.bottom - buttonSize)
    return Point(
        x = position.x.coerceIn(usableBounds.left, maxX),
        y = position.y.coerceIn(usableBounds.top, maxY)
    )
}

/** Geometric center of the button; uses integer division, so odd sizes round down. */
fun buttonCenter(position: Point, buttonSize: Int): Point =
    Point(position.x + buttonSize / 2, position.y + buttonSize / 2)

/** Left and top edges are inside the zone; right and bottom edges are outside. */
fun isPointInDiscardZone(point: Point, discardBounds: IntRect): Boolean =
    point.x >= discardBounds.left && point.x < discardBounds.right &&
        point.y >= discardBounds.top && point.y < discardBounds.bottom

fun canShowDiscardZone(state: FloatingButtonState): Boolean =
    resolveFloatingButtonPresentation(state).allowDiscardZone
