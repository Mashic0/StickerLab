package com.whatsticker.app.domain.whatsapp

/**
 * Pure rules of a transfer to WhatsApp (spec 009, RF-13 to RF-23): which target apps are available,
 * how the result of the official activity is classified, the message shown for each outcome and the
 * UI transitions around a request. Nothing here talks to Android: the device is described by
 * [TargetProbe] values and the activity result by its code and `validation_error`.
 */

/** Result codes of the official activity, with the same values as android.app.Activity. */
const val ACTIVITY_RESULT_OK = -1
const val ACTIVITY_RESULT_CANCELED = 0

/** Application that can receive a sticker pack. */
enum class WhatsAppTarget(val packageName: String, val displayName: String) {
    WHATSAPP(WHATSAPP_PACKAGE_NAME, "WhatsApp"),
    WHATSAPP_BUSINESS(WHATSAPP_BUSINESS_PACKAGE_NAME, "WhatsApp Business")
}

/** What the device reported about one target while a request was being prepared. */
data class TargetProbe(
    val target: WhatsAppTarget,
    val installed: Boolean,
    val resolvesOfficialActivity: Boolean,
    val resolvedPackageName: String?
) {
    /** RF-13: installed, official activity resolved, and resolved inside the target's own package. */
    val isAvailable: Boolean
        get() = installed && resolvesOfficialActivity && resolvedPackageName == target.packageName
}

/**
 * RF-13: targets that are available, in a fixed order that carries no preference. A target without
 * a probe is not available.
 */
fun availableTargets(probes: List<TargetProbe>): List<WhatsAppTarget> =
    WhatsAppTarget.entries.filter { target -> probes.any { it.target == target && it.isAvailable } }

/** How a transfer attempt ended. */
sealed interface TransferOutcome {
    /** RF-18: the chosen app could not be opened, so the request never started. */
    data object NotStarted : TransferOutcome

    /** RF-20: `RESULT_OK`, whatever the returned data and extras are. */
    data object Accepted : TransferOutcome

    /** RF-21: `RESULT_CANCELED` with a `validation_error` that is not empty once trimmed. */
    data object RejectedByValidation : TransferOutcome

    /** RF-22: `RESULT_CANCELED` without data or without a usable `validation_error`. */
    data object NotAddedWithoutDetail : TransferOutcome

    /** RF-23: any result code other than `RESULT_OK` and `RESULT_CANCELED`. */
    data class UnrecognizedResult(val resultCode: Int) : TransferOutcome
}

/**
 * RF-20 to RF-23: the result code alone decides. `validation_error` is only read when the code is
 * `RESULT_CANCELED`, so no extra can turn another code into an acceptance.
 */
fun classifyActivityResult(resultCode: Int, validationError: String?): TransferOutcome = when (resultCode) {
    ACTIVITY_RESULT_OK -> TransferOutcome.Accepted
    ACTIVITY_RESULT_CANCELED ->
        if (validationError.isNullOrBlank()) {
            TransferOutcome.NotAddedWithoutDetail
        } else {
            TransferOutcome.RejectedByValidation
        }
    else -> TransferOutcome.UnrecognizedResult(resultCode)
}

/** Topics of a `validation_error` that can be explained to the person. */
enum class ValidationReason {
    STICKER_COUNT,
    FILE_SIZE,
    DIMENSIONS,
    TRAY_ICON,
    ANIMATION,
    METADATA,
    UNKNOWN
}

private val STICKER_COUNT_KEYWORDS = listOf(
    "count", "number of stickers", "at least 3", "at most 30", "up to 30", "30 stickers",
    "more than 30", "fewer than 3", "less than 3", "too few", "too many"
)
private val DIMENSION_KEYWORDS = listOf("dimension", "pixel", "512")
private val FILE_SIZE_KEYWORDS = listOf("size", "kb", "kilobyte", "bytes", "too large", "exceeds")
private val METADATA_KEYWORDS = listOf(
    "identifier", "name", "publisher", "email", "website", "link", "url", "emoji", "metadata", "version",
    "license", "privacy"
)

/**
 * RF-21: topic of a technical [validationError], or [ValidationReason.UNKNOWN] when it does not
 * match any known topic. The official texts are not published as a fixed list, so the topic is
 * recognized by keywords; whatever is not recognized gets the generic rejection message.
 */
fun validationReasonOf(validationError: String?): ValidationReason {
    val text = validationError?.trim()?.lowercase().orEmpty()
    if (text.isEmpty()) return ValidationReason.UNKNOWN
    return when {
        "tray" in text || "icon" in text -> ValidationReason.TRAY_ICON
        DIMENSION_KEYWORDS.any { it in text } -> ValidationReason.DIMENSIONS
        "animat" in text -> ValidationReason.ANIMATION
        STICKER_COUNT_KEYWORDS.any { it in text } -> ValidationReason.STICKER_COUNT
        FILE_SIZE_KEYWORDS.any { it in text } -> ValidationReason.FILE_SIZE
        METADATA_KEYWORDS.any { it in text } -> ValidationReason.METADATA
        else -> ValidationReason.UNKNOWN
    }
}

/** RF-22: the only text shown when the pack was not added and no reason was given. */
const val NOT_ADDED_MESSAGE = "No se añadió el paquete"

/** RF-16: no target app can receive the pack. */
const val NO_TARGET_AVAILABLE_MESSAGE =
    "Para añadir el paquete, instala o actualiza WhatsApp o WhatsApp Business."

/**
 * The single place that turns a [TransferOutcome] into the Spanish text the person reads.
 * [target] names the app in the message; the technical [validationError] is never shown and only
 * serves to choose the explanation of a rejection.
 */
fun transferMessage(outcome: TransferOutcome, target: WhatsAppTarget?, validationError: String?): String {
    val app = target?.displayName ?: "la aplicación de mensajería"
    return when (outcome) {
        TransferOutcome.NotStarted -> "No se pudo abrir $app para añadir el paquete. Vuelve a intentarlo."

        TransferOutcome.Accepted -> "El paquete quedó disponible en $app."

        TransferOutcome.NotAddedWithoutDetail -> NOT_ADDED_MESSAGE

        TransferOutcome.RejectedByValidation -> {
            val who = target?.displayName ?: "La aplicación de mensajería"
            "$who rechazó el paquete: ${rejectionExplanation(validationReasonOf(validationError))}"
        }

        is TransferOutcome.UnrecognizedResult ->
            "No se pudo confirmar que el paquete se añadiera a $app. Puedes volver a intentarlo."
    }
}

/** Explanation in Spanish of why the target app rejected the pack. */
private fun rejectionExplanation(reason: ValidationReason): String = when (reason) {
    ValidationReason.STICKER_COUNT ->
        "la cantidad de stickers no es válida. Un paquete necesita entre $MIN_STICKERS_PER_PACK " +
            "y $MAX_STICKERS_PER_PACK stickers."

    ValidationReason.FILE_SIZE ->
        "algún sticker pesa más de lo permitido. El máximo es de ${MAX_STATIC_STICKER_BYTES / 1024} KB " +
            "para stickers estáticos y de ${MAX_ANIMATED_STICKER_BYTES / 1024} KB para animados."

    ValidationReason.DIMENSIONS ->
        "algún sticker o el icono no tiene el tamaño exigido. Los stickers deben medir " +
            "$REQUIRED_STICKER_SIZE × $REQUIRED_STICKER_SIZE píxeles y el icono $REQUIRED_ICON_SIZE × $REQUIRED_ICON_SIZE."

    ValidationReason.TRAY_ICON ->
        "el icono del paquete no es válido. Debe ser una imagen estática de " +
            "$REQUIRED_ICON_SIZE × $REQUIRED_ICON_SIZE píxeles y pesar como máximo ${MAX_ICON_BYTES / 1024} KB."

    ValidationReason.ANIMATION ->
        "la animación de algún sticker no es válida para WhatsApp."

    ValidationReason.METADATA ->
        "algún dato del paquete, como su nombre, editor, enlaces o emojis, no es válido."

    ValidationReason.UNKNOWN ->
        "no cumplía algún requisito y no se pudo añadir. Revisa sus stickers y vuelve a intentarlo."
}

/** Screen state of a transfer, shared by every entry point. */
sealed interface TransferUiState {
    data object Idle : TransferUiState
    data object Validating : TransferUiState
    /** RF-14: both apps are available and nothing has been opened yet. */
    data class ChoosingTarget(val targets: List<WhatsAppTarget>) : TransferUiState
    data class ReadyToLaunch(val target: WhatsAppTarget) : TransferUiState
    /** RF-19: the request is open and no result has arrived, so nothing can be announced. */
    data class AwaitingResult(val target: WhatsAppTarget) : TransferUiState
}

/** What happened around a request and may change the [TransferUiState]. */
sealed interface TransferEvent {
    data object AddRequested : TransferEvent
    data class PackRejected(val error: PackExportError) : TransferEvent
    data class TargetsResolved(val available: List<WhatsAppTarget>) : TransferEvent
    data object DialogCancelled : TransferEvent
    data object LaunchStarted : TransferEvent
    data object LaunchFailed : TransferEvent
    data class ResultReceived(val resultCode: Int, val validationError: String?) : TransferEvent
}

/** State after an event and the message to show once, or null when there is nothing to say. */
data class TransferStep(val state: TransferUiState, val message: String?)

/**
 * Applies [event] to [state]. An event that does not apply to the current state changes nothing and
 * produces no message, so a stray result can never announce success and a repeated request cannot
 * restart a flow that is already running.
 */
fun reduceTransfer(state: TransferUiState, event: TransferEvent): TransferStep {
    val next: Pair<TransferUiState, String?>? = when (event) {
        TransferEvent.AddRequested -> when (state) {
            // From the dialog, the chosen app is validated again before anything is opened.
            TransferUiState.Idle, is TransferUiState.ChoosingTarget -> TransferUiState.Validating to null
            else -> null
        }

        is TransferEvent.PackRejected ->
            if (state == TransferUiState.Validating) TransferUiState.Idle to packExportMessage(event.error) else null

        is TransferEvent.TargetsResolved -> if (state != TransferUiState.Validating) {
            null
        } else {
            val available = event.available.distinct()
            when (available.size) {
                2 -> TransferUiState.ChoosingTarget(available) to null
                1 -> TransferUiState.ReadyToLaunch(available.single()) to null
                else -> TransferUiState.Idle to NO_TARGET_AVAILABLE_MESSAGE
            }
        }

        TransferEvent.DialogCancelled ->
            if (state is TransferUiState.ChoosingTarget) TransferUiState.Idle to null else null

        TransferEvent.LaunchStarted ->
            if (state is TransferUiState.ReadyToLaunch) TransferUiState.AwaitingResult(state.target) to null else null

        TransferEvent.LaunchFailed -> when (state) {
            is TransferUiState.ReadyToLaunch ->
                TransferUiState.Idle to transferMessage(TransferOutcome.NotStarted, state.target, null)
            is TransferUiState.AwaitingResult ->
                TransferUiState.Idle to transferMessage(TransferOutcome.NotStarted, state.target, null)
            else -> null
        }

        is TransferEvent.ResultReceived ->
            if (state is TransferUiState.AwaitingResult) {
                val outcome = classifyActivityResult(event.resultCode, event.validationError)
                TransferUiState.Idle to transferMessage(outcome, state.target, event.validationError)
            } else {
                null
            }
    }
    return if (next == null) TransferStep(state, null) else TransferStep(next.first, next.second)
}
