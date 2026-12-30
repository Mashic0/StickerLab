package com.whatsticker.app.domain.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RF-13 to RF-23: target availability, result classification, messages and UI transitions. */
class WhatsAppTransferRulesTest {

    private val whatsapp = WhatsAppTarget.WHATSAPP
    private val business = WhatsAppTarget.WHATSAPP_BUSINESS

    private fun probe(
        target: WhatsAppTarget,
        installed: Boolean,
        resolves: Boolean,
        resolvedPackageName: String? = if (resolves) target.packageName else null
    ) = TargetProbe(target, installed, resolves, resolvedPackageName)

    private fun resultOf(resultCode: Int, validationError: String?) =
        transferMessage(classifyActivityResult(resultCode, validationError), whatsapp, validationError)

    // ---- Targets and availability (RF-13 to RF-16) ----

    @Test
    fun targets_carryTheOfficialPackagesAndTheirSpanishNames() {
        assertEquals(listOf("com.whatsapp", "com.whatsapp.w4b"), WhatsAppTarget.entries.map { it.packageName })
        assertEquals(listOf("WhatsApp", "WhatsApp Business"), WhatsAppTarget.entries.map { it.displayName })
    }

    @Test
    fun availableTargets_requiresInstalledResolvingAndResolvingItsOwnPackage() {
        listOf(whatsapp, business).forEach { target ->
            listOf(false, true).forEach { installed ->
                listOf(false, true).forEach { resolves ->
                    listOf(false, true).forEach { ownPackage ->
                        val probe = probe(target, installed, resolves, if (ownPackage) target.packageName else "com.other.app")
                        val expected = installed && resolves && ownPackage

                        assertEquals(
                            "$target installed=$installed resolves=$resolves ownPackage=$ownPackage",
                            expected,
                            probe.isAvailable
                        )
                        assertEquals(
                            if (expected) listOf(target) else emptyList<WhatsAppTarget>(),
                            availableTargets(listOf(probe))
                        )
                    }
                }
            }
        }
    }

    @Test
    fun availableTargets_rejectsAResolutionInsideTheOtherTarget() {
        val crossResolved = listOf(
            probe(whatsapp, installed = true, resolves = true, resolvedPackageName = "com.whatsapp.w4b"),
            probe(business, installed = true, resolves = true, resolvedPackageName = "com.whatsapp")
        )

        assertTrue(availableTargets(crossResolved).isEmpty())
    }

    @Test
    fun availableTargets_bothAvailableOrOnlyOneOrNone() {
        val both = listOf(probe(whatsapp, true, true), probe(business, true, true))
        assertEquals(listOf(whatsapp, business), availableTargets(both))

        // Both installed, but only WhatsApp Business resolves the official activity.
        val onlyBusiness = listOf(probe(whatsapp, true, false), probe(business, true, true))
        assertEquals(listOf(business), availableTargets(onlyBusiness))

        val onlyWhatsapp = listOf(probe(whatsapp, true, true), probe(business, false, false))
        assertEquals(listOf(whatsapp), availableTargets(onlyWhatsapp))

        val noneInstalled = listOf(probe(whatsapp, false, false), probe(business, false, false))
        val installedWithoutResolution = listOf(probe(whatsapp, true, false), probe(business, true, false))
        assertTrue(availableTargets(noneInstalled).isEmpty())
        assertTrue(availableTargets(installedWithoutResolution).isEmpty())
        assertTrue(availableTargets(emptyList()).isEmpty())
    }

    @Test
    fun availableTargets_ignoresMissingProbesAndKeepsADeterministicOrder() {
        assertEquals(listOf(business), availableTargets(listOf(probe(business, true, true))))
        assertEquals(
            listOf(whatsapp, business),
            availableTargets(listOf(probe(business, true, true), probe(whatsapp, true, true)))
        )
    }

    // ---- Result classification (RF-20 to RF-23) ----

    @Test
    fun classifyActivityResult_resultOkIsAcceptedWhateverTheDataSays() {
        val contradictoryExtras = listOf(null, "", "   ", "Sticker pack is not valid", "already_added")
        contradictoryExtras.forEach { extra ->
            assertEquals("validation_error=$extra", TransferOutcome.Accepted, classifyActivityResult(-1, extra))
        }
    }

    @Test
    fun classifyActivityResult_canceledWithANonEmptyErrorIsARejectionByValidation() {
        assertEquals(TransferOutcome.RejectedByValidation, classifyActivityResult(0, "Sticker pack is not valid"))
        assertEquals(TransferOutcome.RejectedByValidation, classifyActivityResult(0, "  Sticker pack is not valid \n"))
    }

    @Test
    fun classifyActivityResult_canceledWithoutDetailIsNotAddedWithoutDetail() {
        listOf(null, "", "   ", "\n\t").forEach { extra ->
            assertEquals("validation_error=$extra", TransferOutcome.NotAddedWithoutDetail, classifyActivityResult(0, extra))
        }
    }

    @Test
    fun classifyActivityResult_anyOtherCodeIsAnUnrecognizedResult() {
        val extras = listOf(null, "", "   ", "success", "already_added", "Sticker pack is not valid")
        listOf(1, 2, -2, 100, Int.MIN_VALUE, Int.MAX_VALUE).forEach { code ->
            extras.forEach { extra ->
                assertEquals(
                    "code=$code validation_error=$extra",
                    TransferOutcome.UnrecognizedResult(code),
                    classifyActivityResult(code, extra)
                )
            }
        }
    }

    @Test
    fun classifyActivityResult_neverAcceptsBecauseOfAnExtraAlone() {
        assertEquals(TransferOutcome.UnrecognizedResult(1), classifyActivityResult(1, "success"))
        assertEquals(TransferOutcome.UnrecognizedResult(1), classifyActivityResult(1, null))
        assertNotEquals(TransferOutcome.Accepted, classifyActivityResult(0, "success"))
        assertNotEquals(TransferOutcome.Accepted, classifyActivityResult(0, "already_added"))
    }

    // ---- Validation reasons (RF-21) ----

    @Test
    fun validationReasonOf_recognizesTheKnownTopics() {
        val known = mapOf(
            "Sticker pack must contain between 3 and 30 stickers" to ValidationReason.STICKER_COUNT,
            "Sticker count is below the minimum" to ValidationReason.STICKER_COUNT,
            "Too many stickers in the pack" to ValidationReason.STICKER_COUNT,
            "Sticker file size exceeds the limit" to ValidationReason.FILE_SIZE,
            "Sticker is larger than 100 KB" to ValidationReason.FILE_SIZE,
            "Image dimensions must be 512x512" to ValidationReason.DIMENSIONS,
            "Sticker image must be 512 x 512 pixels" to ValidationReason.DIMENSIONS,
            "Tray icon must be 96 x 96 pixels" to ValidationReason.TRAY_ICON,
            "sticker_pack_icon is invalid" to ValidationReason.TRAY_ICON,
            "Animated sticker pack must contain animated stickers" to ValidationReason.ANIMATION,
            "sticker_pack_name must not be empty" to ValidationReason.METADATA,
            "Publisher email is invalid" to ValidationReason.METADATA,
            "sticker_emoji is missing" to ValidationReason.METADATA,
            "android_play_store_link must point to play.google.com" to ValidationReason.METADATA
        )
        known.forEach { (text, reason) -> assertEquals(text, reason, validationReasonOf(text)) }
    }

    @Test
    fun validationReasonOf_fallsBackToUnknown() {
        listOf("", "   ", "Sticker pack is not valid", "Unexpected internal failure").forEach { text ->
            assertEquals(text, ValidationReason.UNKNOWN, validationReasonOf(text))
        }
    }

    // ---- Messages (RF-16, RF-18, RF-20 to RF-23) ----

    @Test
    fun transferMessage_acceptedSaysThePackIsAvailableInTheChosenApp() {
        val message = transferMessage(TransferOutcome.Accepted, whatsapp, "Sticker pack is not valid")
        assertTrue(message, message.contains("disponible") && message.contains("WhatsApp"))
        assertTrue(message, !message.contains("Business") && !message.contains("rechaz"))

        val businessMessage = transferMessage(TransferOutcome.Accepted, business, null)
        assertTrue(businessMessage, businessMessage.contains("disponible") && businessMessage.contains("WhatsApp Business"))
    }

    @Test
    fun transferMessage_notAddedWithoutDetailIsExactlyTheNotice() {
        listOf(whatsapp, business, null).forEach { target ->
            val message = transferMessage(TransferOutcome.NotAddedWithoutDetail, target, null)
            assertEquals("No se añadió el paquete", message)
        }
    }

    @Test
    fun transferMessage_rejectionExplainsEachKnownReasonInSpanish() {
        fun messageFor(validationError: String) =
            transferMessage(TransferOutcome.RejectedByValidation, whatsapp, validationError)

        val count = messageFor("Sticker pack must contain between 3 and 30 stickers")
        assertTrue(count, count.contains("rechazó") && count.contains("3") && count.contains("30") && count.contains("sticker"))
        val size = messageFor("Sticker file size exceeds the limit")
        assertTrue(size, size.contains("100 KB") && size.contains("500 KB"))
        val dimensions = messageFor("Image dimensions must be 512x512")
        assertTrue(dimensions, dimensions.contains("512") && dimensions.contains("96"))
        val icon = messageFor("Tray icon must be 96 x 96 pixels")
        assertTrue(icon, icon.contains("icono") && icon.contains("50 KB"))
        val animation = messageFor("Animated sticker pack must contain animated stickers")
        assertTrue(animation, animation.contains("animaci"))
        val metadata = messageFor("sticker_pack_name must not be empty")
        assertTrue(metadata, metadata.contains("nombre") && metadata.contains("emojis"))
    }

    @Test
    fun transferMessage_rejectionNamesTheAppThatRejectedThePack() {
        val message = transferMessage(TransferOutcome.RejectedByValidation, business, "Sticker pack is not valid")

        assertTrue(message, message.startsWith("WhatsApp Business rechazó el paquete"))
    }

    @Test
    fun transferMessage_rejectionWithoutAKnownReasonIsGenericButStillExplainsTheRejection() {
        val message = transferMessage(TransferOutcome.RejectedByValidation, whatsapp, "Unexpected internal failure")

        assertTrue(message, message.contains("rechazó el paquete"))
        assertTrue(message, message.contains("intenta"))
        assertFalse(message, message.contains("Unexpected internal failure"))
    }

    @Test
    fun transferMessage_rejectionWithoutErrorTextIsStillARejection() {
        listOf(null, "", "   ").forEach { extra ->
            val message = transferMessage(TransferOutcome.RejectedByValidation, whatsapp, extra)
            assertTrue(message, message.contains("rechazó el paquete"))
        }
    }

    @Test
    fun transferMessage_unrecognizedResultSaysTheAdditionCouldNotBeConfirmed() {
        val message = transferMessage(TransferOutcome.UnrecognizedResult(7), business, "success")

        assertTrue(message, message.contains("confirmar") && message.contains("WhatsApp Business"))
        assertTrue(message, !message.contains("disponible") && !message.contains("rechazó") && !message.contains("No se añadió"))
    }

    @Test
    fun transferMessage_notStartedSaysTheAppCouldNotBeOpened() {
        val message = transferMessage(TransferOutcome.NotStarted, whatsapp, null)

        assertTrue(message, message.contains("No se pudo abrir") && message.contains("WhatsApp"))
        assertTrue(message, !message.contains("disponible") && !message.contains("Enviando"))
    }

    @Test
    fun transferMessage_worksWithoutAKnownTarget() {
        listOf(
            TransferOutcome.NotStarted,
            TransferOutcome.Accepted,
            TransferOutcome.RejectedByValidation,
            TransferOutcome.NotAddedWithoutDetail,
            TransferOutcome.UnrecognizedResult(1)
        ).forEach { outcome ->
            val message = transferMessage(outcome, null, "Sticker pack is not valid")
            assertTrue(outcome.toString(), message.isNotBlank())
        }
    }

    @Test
    fun transferMessage_neverLeaksTechnicalText() {
        val technical = listOf("validation_error", "RESULT_", "Exception", "null", "Sticker pack is not valid", "Unexpected")
        val outcomes = listOf(
            TransferOutcome.NotStarted,
            TransferOutcome.Accepted,
            TransferOutcome.RejectedByValidation,
            TransferOutcome.NotAddedWithoutDetail,
            TransferOutcome.UnrecognizedResult(1)
        )
        outcomes.forEach { outcome ->
            listOf(whatsapp, null).forEach { target ->
                val message = transferMessage(outcome, target, "Sticker pack is not valid")
                technical.forEach { assertTrue("«$it» in «$message»", !message.contains(it, ignoreCase = true)) }
            }
        }
    }

    @Test
    fun transferMessage_onlyAnAcceptedResultAnnouncesSuccess() {
        val notAccepted = listOf(
            TransferOutcome.NotStarted,
            TransferOutcome.RejectedByValidation,
            TransferOutcome.NotAddedWithoutDetail,
            TransferOutcome.UnrecognizedResult(1)
        )
        notAccepted.forEach { outcome ->
            val message = transferMessage(outcome, whatsapp, "Sticker pack is not valid")
            assertTrue(outcome.toString(), !message.contains("disponible") && !message.contains("quedó"))
        }
    }

    // ---- UI transitions (RF-14, RF-16, RF-18, RF-19) ----

    private fun step(state: TransferUiState, event: TransferEvent) = reduceTransfer(state, event)

    @Test
    fun reduce_anAddRequestStartsValidationFromIdleOrFromTheDialog() {
        assertEquals(TransferStep(TransferUiState.Validating, null), step(TransferUiState.Idle, TransferEvent.AddRequested))
        assertEquals(
            TransferStep(TransferUiState.Validating, null),
            step(TransferUiState.ChoosingTarget(listOf(whatsapp, business)), TransferEvent.AddRequested)
        )
    }

    @Test
    fun reduce_repeatedRequestsAreIgnoredWhileTheFlowIsBusy() {
        val busy = listOf(
            TransferUiState.Validating,
            TransferUiState.ReadyToLaunch(whatsapp),
            TransferUiState.AwaitingResult(whatsapp)
        )
        busy.forEach { state ->
            assertEquals(TransferStep(state, null), step(state, TransferEvent.AddRequested))
        }
    }

    @Test
    fun reduce_anInvalidPackReturnsToIdleWithItsCause() {
        val cause = PackExportError.StickerCount(2)

        val result = step(TransferUiState.Validating, TransferEvent.PackRejected(cause))

        assertEquals(TransferUiState.Idle, result.state)
        assertEquals(packExportMessage(cause), result.message)
    }

    @Test
    fun reduce_twoAvailableTargetsOpenTheDialogWithoutOpeningAnyApp() {
        val result = step(
            TransferUiState.Validating,
            TransferEvent.TargetsResolved(listOf(whatsapp, business))
        )

        assertEquals(TransferUiState.ChoosingTarget(listOf(whatsapp, business)), result.state)
        assertNull(result.message)
    }

    @Test
    fun reduce_aSingleTargetGoesStraightToLaunchEvenWhenItIsBusiness() {
        assertEquals(
            TransferStep(TransferUiState.ReadyToLaunch(business), null),
            step(TransferUiState.Validating, TransferEvent.TargetsResolved(listOf(business)))
        )
        assertEquals(
            TransferStep(TransferUiState.ReadyToLaunch(whatsapp), null),
            step(TransferUiState.Validating, TransferEvent.TargetsResolved(listOf(whatsapp)))
        )
    }

    @Test
    fun reduce_noAvailableTargetReturnsToIdleWithTheInstallNotice() {
        val result = step(TransferUiState.Validating, TransferEvent.TargetsResolved(emptyList()))

        assertEquals(TransferUiState.Idle, result.state)
        assertEquals(NO_TARGET_AVAILABLE_MESSAGE, result.message)
        assertTrue(result.message!!, result.message.contains("instala") && result.message.contains("actualiza"))
        assertTrue(result.message!!, result.message.contains("WhatsApp Business"))
    }

    @Test
    fun reduce_cancellingTheDialogReturnsToIdleWithoutAnyMessage() {
        val result = step(TransferUiState.ChoosingTarget(listOf(whatsapp, business)), TransferEvent.DialogCancelled)

        assertEquals(TransferStep(TransferUiState.Idle, null), result)
    }

    @Test
    fun reduce_launchingOnlyWaitsForTheResultWithoutAnnouncingAnything() {
        val result = step(TransferUiState.ReadyToLaunch(business), TransferEvent.LaunchStarted)

        assertEquals(TransferStep(TransferUiState.AwaitingResult(business), null), result)
    }

    @Test
    fun reduce_aLaunchFailureIsReportedAsNotStarted() {
        val expected = TransferStep(TransferUiState.Idle, transferMessage(TransferOutcome.NotStarted, business, null))
        assertEquals(expected, step(TransferUiState.ReadyToLaunch(business), TransferEvent.LaunchFailed))
        assertEquals(expected, step(TransferUiState.AwaitingResult(business), TransferEvent.LaunchFailed))
    }

    @Test
    fun reduce_aResultReturnsToIdleWithItsMessage() {
        val awaiting = TransferUiState.AwaitingResult(business)
        fun resultStep(resultCode: Int, validationError: String?) =
            step(awaiting, TransferEvent.ResultReceived(resultCode, validationError)).let { it.state to it.message }

        val accepted = resultStep(-1, "Sticker pack is not valid")
        assertEquals(TransferUiState.Idle, accepted.first)
        assertEquals(transferMessage(TransferOutcome.Accepted, business, "Sticker pack is not valid"), accepted.second)

        assertEquals(TransferUiState.Idle to "No se añadió el paquete", resultStep(0, null))
        assertEquals(TransferUiState.Idle to "No se añadió el paquete", resultStep(0, "   "))

        val rejected = resultStep(0, "Sticker pack is not valid")
        assertEquals(TransferUiState.Idle, rejected.first)
        assertEquals(transferMessage(TransferOutcome.RejectedByValidation, business, "Sticker pack is not valid"), rejected.second)

        val unrecognized = resultStep(7, null)
        assertEquals(TransferUiState.Idle, unrecognized.first)
        assertEquals(transferMessage(TransferOutcome.UnrecognizedResult(7), business, null), unrecognized.second)
    }

    @Test
    fun reduce_aResultThatNoRequestIsWaitingForIsIgnored() {
        val notWaiting = listOf(
            TransferUiState.Idle,
            TransferUiState.Validating,
            TransferUiState.ChoosingTarget(listOf(whatsapp, business)),
            TransferUiState.ReadyToLaunch(whatsapp)
        )
        notWaiting.forEach { state ->
            assertEquals(TransferStep(state, null), step(state, TransferEvent.ResultReceived(-1, null)))
        }
    }

    @Test
    fun reduce_eventsThatDoNotApplyToTheStateLeaveItUntouched() {
        val choosing = TransferUiState.ChoosingTarget(listOf(whatsapp, business))
        val ignored = listOf(
            TransferUiState.Idle to TransferEvent.DialogCancelled,
            TransferUiState.Idle to TransferEvent.LaunchStarted,
            TransferUiState.Idle to TransferEvent.LaunchFailed,
            TransferUiState.Idle to TransferEvent.PackRejected(PackExportError.StickerCount(2)),
            TransferUiState.Idle to TransferEvent.TargetsResolved(listOf(whatsapp)),
            TransferUiState.Validating to TransferEvent.DialogCancelled,
            TransferUiState.Validating to TransferEvent.LaunchStarted,
            TransferUiState.Validating to TransferEvent.LaunchFailed,
            choosing to TransferEvent.LaunchStarted,
            choosing to TransferEvent.LaunchFailed,
            choosing to TransferEvent.PackRejected(PackExportError.StickerCount(2)),
            TransferUiState.ReadyToLaunch(whatsapp) to TransferEvent.DialogCancelled,
            TransferUiState.ReadyToLaunch(whatsapp) to TransferEvent.PackRejected(PackExportError.StickerCount(2)),
            TransferUiState.ReadyToLaunch(whatsapp) to TransferEvent.TargetsResolved(listOf(whatsapp)),
            TransferUiState.AwaitingResult(whatsapp) to TransferEvent.DialogCancelled,
            TransferUiState.AwaitingResult(whatsapp) to TransferEvent.LaunchStarted,
            TransferUiState.AwaitingResult(whatsapp) to TransferEvent.PackRejected(PackExportError.StickerCount(2)),
            TransferUiState.AwaitingResult(whatsapp) to TransferEvent.TargetsResolved(listOf(whatsapp))
        )
        ignored.forEach { (state, event) ->
            assertEquals("$event on $state", TransferStep(state, null), step(state, event))
        }
    }

    @Test
    fun reduce_nothingIsAnnouncedBeforeTheResultArrives() {
        var state: TransferUiState = TransferUiState.Idle
        val messages = mutableListOf<String>()
        fun apply(event: TransferEvent) {
            val next = reduceTransfer(state, event)
            state = next.state
            next.message?.let(messages::add)
        }

        apply(TransferEvent.AddRequested)
        assertEquals(TransferUiState.Validating, state)
        apply(TransferEvent.TargetsResolved(listOf(whatsapp, business)))
        apply(TransferEvent.DialogCancelled)
        assertEquals(TransferUiState.Idle, state)
        apply(TransferEvent.AddRequested)
        apply(TransferEvent.TargetsResolved(listOf(whatsapp)))
        apply(TransferEvent.LaunchStarted)
        assertEquals(TransferUiState.AwaitingResult(whatsapp), state)

        assertTrue(messages.toString(), messages.isEmpty())
    }

    @Test
    fun resultCodes_matchTheOfficialActivityConstants() {
        assertEquals(-1, ACTIVITY_RESULT_OK)
        assertEquals(0, ACTIVITY_RESULT_CANCELED)
    }
}
