package com.whatsticker.app.domain.whatsapp

/** Storage side: evaluations of the packs, reloaded from their current data on every call. */
interface PackExportGateway {
    /** Current evaluation of the pack identified by [packId], or null when it no longer exists. */
    suspend fun assessPack(packId: String): PackExportAssessment?

    /** Current evaluation of every pack. */
    suspend fun assessAllPacks(): List<PackExportAssessment>
}

/** Device side: installation and resolution of the target apps at the moment of the call. */
interface WhatsAppTargetGateway {
    fun probeTargets(): List<TargetProbe>
}

/** What a request to add a pack leads to. Nothing is opened until a [ReadyToLaunch] is acted upon. */
sealed interface PreparationResult {
    /** RF-1 and RF-4: the pack no longer exists or is not exportable, so no request is started. */
    data class Invalid(val error: PackExportError) : PreparationResult

    /** RF-16: no target app can receive the pack. */
    data object Unavailable : PreparationResult

    /** RF-14: both apps are available and the person has to choose one before anything is opened. */
    data class ChooseTarget(val targets: List<WhatsAppTarget>) : PreparationResult

    /** RF-17: the official activity of [target] may be opened for the pack as it is right now. */
    data class ReadyToLaunch(val target: WhatsAppTarget, val packId: String, val packName: String) : PreparationResult

    /** RF-18: the app chosen in the dialog is no longer available, so nothing is opened. */
    data class TargetUnavailable(val target: WhatsAppTarget) : PreparationResult

    /** Text the person reads when the request stops here, or null while the flow continues. */
    val message: String?
        get() = when (this) {
            is Invalid -> packExportMessage(error)
            Unavailable -> NO_TARGET_AVAILABLE_MESSAGE
            is TargetUnavailable -> transferMessage(TransferOutcome.NotStarted, target, null)
            is ChooseTarget, is ReadyToLaunch -> null
        }
}

/**
 * Single preparation path for the list and the detail screen (RNF-3). It reloads the pack on every
 * call, never trusts a state computed to draw the screen, and creates no intent: the adapter that
 * opens the target app only receives a [PreparationResult.ReadyToLaunch].
 */
class PrepareWhatsAppTransferUseCase(
    private val packs: PackExportGateway,
    private val targets: WhatsAppTargetGateway
) {
    /**
     * RF-1: the pack is evaluated again on each call. A missing or not exportable pack stops the
     * request before any target is consulted (RF-4). Without a [preferredTarget] the result follows
     * the number of available apps (RF-14 to RF-16); with one, the chosen app is probed again and it
     * is only prepared if it is still available (RF-17, RF-18).
     */
    suspend fun prepare(packId: String, preferredTarget: WhatsAppTarget? = null): PreparationResult {
        val assessment = packs.assessPack(packId)
        if (assessment == null || assessment.pack.pack.id != packId) {
            return PreparationResult.Invalid(PackExportError.PackMissing)
        }
        assessment.error?.let { return PreparationResult.Invalid(it) }

        val available = availableTargets(targets.probeTargets())
        if (preferredTarget != null) {
            return if (preferredTarget in available) {
                readyToLaunch(preferredTarget, assessment)
            } else {
                PreparationResult.TargetUnavailable(preferredTarget)
            }
        }
        return when (available.size) {
            2 -> PreparationResult.ChooseTarget(available)
            1 -> readyToLaunch(available.single(), assessment)
            else -> PreparationResult.Unavailable
        }
    }

    private fun readyToLaunch(target: WhatsAppTarget, assessment: PackExportAssessment) =
        PreparationResult.ReadyToLaunch(target, assessment.pack.pack.id, assessment.pack.pack.name)
}
