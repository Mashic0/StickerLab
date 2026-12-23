package com.whatsticker.app.domain.whatsapp

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RF-1, RF-4 and RF-13 to RF-18: the single preparation path shared by the list and the detail. */
class PrepareWhatsAppTransferUseCaseTest {

    private val whatsapp = WhatsAppTarget.WHATSAPP
    private val business = WhatsAppTarget.WHATSAPP_BUSINESS

    private fun pack(id: String = "pack_1", name: String = "Mis stickers") = PackWithStickers(
        pack = StickerPack(
            id = id,
            name = name,
            publisher = "María López",
            trayImagePath = "/data/stickers/tray_$id.webp"
        ),
        stickers = (1L..3L).map { CapturedSticker(id = it, filePath = "/data/stickers/sticker_$it.webp", packId = id) }
    )

    private fun exportable(id: String = "pack_1", name: String = "Mis stickers") =
        PackExportAssessment(pack(id, name), normalizedEmojis = emptyMap(), error = null)

    private fun notExportable(error: PackExportError) = PackExportAssessment(pack(), emptyMap(), error)

    private fun installedAndResolving(vararg targets: WhatsAppTarget) =
        targets.map { TargetProbe(it, installed = true, resolvesOfficialActivity = true, resolvedPackageName = it.packageName) }

    private fun noLongerResolving(target: WhatsAppTarget) =
        TargetProbe(target, installed = true, resolvesOfficialActivity = false, resolvedPackageName = null)

    /** Answers with a replaceable current state and records every call. */
    private class FakePackGateway(var current: PackExportAssessment?) : PackExportGateway {
        val assessedPackIds = mutableListOf<String>()
        var assessAllCalls = 0

        override suspend fun assessPack(packId: String): PackExportAssessment? {
            assessedPackIds += packId
            return current
        }

        override suspend fun assessAllPacks(): List<PackExportAssessment> {
            assessAllCalls++
            return listOfNotNull(current)
        }
    }

    /** Answers with the probes of the moment and counts the calls. */
    private class FakeTargetGateway(var probes: List<TargetProbe>) : WhatsAppTargetGateway {
        var calls = 0

        override fun probeTargets(): List<TargetProbe> {
            calls++
            return probes
        }
    }

    private fun prepare(useCase: PrepareWhatsAppTransferUseCase, packId: String = "pack_1", preferredTarget: WhatsAppTarget? = null) =
        runBlocking { useCase.prepare(packId, preferredTarget) }

    // ---- Current state of the pack (RF-1, RF-4) ----

    @Test
    fun prepare_reloadsThePackOnEveryAttemptInsteadOfReusingWhatTheScreenSaw() {
        val packs = FakePackGateway(exportable())
        val useCase = PrepareWhatsAppTransferUseCase(packs, FakeTargetGateway(installedAndResolving(whatsapp)))

        assertEquals(PreparationResult.ReadyToLaunch(whatsapp, "pack_1", "Mis stickers"), prepare(useCase))

        // One sticker is removed after the first attempt: the next attempt must notice it.
        packs.current = notExportable(PackExportError.StickerCount(2))

        assertEquals(PreparationResult.Invalid(PackExportError.StickerCount(2)), prepare(useCase))
        assertEquals(listOf("pack_1", "pack_1"), packs.assessedPackIds)
    }

    @Test
    fun prepare_aPackThatNoLongerExistsIsRejectedBeforeAnyTargetIsConsulted() {
        val targets = FakeTargetGateway(installedAndResolving(whatsapp))
        val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(current = null), targets)

        val result = prepare(useCase)

        assertEquals(PreparationResult.Invalid(PackExportError.PackMissing), result)
        assertEquals(packExportMessage(PackExportError.PackMissing), result.message)
        assertEquals(0, targets.calls)
    }

    @Test
    fun prepare_anAssessmentOfAnotherPackIsTreatedAsAMissingPack() {
        val packs = FakePackGateway(exportable(id = "pack_2"))
        val targets = FakeTargetGateway(installedAndResolving(whatsapp))
        val useCase = PrepareWhatsAppTransferUseCase(packs, targets)

        assertEquals(PreparationResult.Invalid(PackExportError.PackMissing), prepare(useCase, packId = "pack_1"))
        assertEquals(0, targets.calls)
    }

    @Test
    fun prepare_rejectsANotExportablePackBeforeAnyTargetIsConsulted() {
        val causes = listOf(
            PackExportError.StickerCount(2),
            PackExportError.Metadata(PackMetadataField.EMOJIS),
            PackExportError.DuplicateAssetName,
            PackExportError.AssetMissing(PackAssetKind.ICON),
            PackExportError.AssetTooLarge(PackAssetKind.STICKER),
            PackExportError.WrongDimensions(PackAssetKind.STICKER)
        )
        causes.forEach { cause ->
            val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
            val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(notExportable(cause)), targets)

            val result = prepare(useCase, preferredTarget = whatsapp)

            assertEquals(cause.toString(), PreparationResult.Invalid(cause), result)
            assertEquals(cause.toString(), packExportMessage(cause), result.message)
            assertEquals(cause.toString(), 0, targets.calls)
        }
    }

    // ---- Choice of the target app (RF-13 to RF-16) ----

    @Test
    fun prepare_withBothAppsAvailableAsksThePersonToChoose() {
        val useCase = PrepareWhatsAppTransferUseCase(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(business, whatsapp))
        )

        val result = prepare(useCase)

        assertEquals(PreparationResult.ChooseTarget(listOf(whatsapp, business)), result)
    }

    @Test
    fun prepare_withASingleAppAvailablePreparesItDirectly() {
        listOf(whatsapp, business).forEach { onlyOne ->
            val useCase = PrepareWhatsAppTransferUseCase(
                FakePackGateway(exportable()),
                FakeTargetGateway(installedAndResolving(onlyOne))
            )

            assertEquals(
                onlyOne.toString(),
                PreparationResult.ReadyToLaunch(onlyOne, "pack_1", "Mis stickers"),
                prepare(useCase)
            )
        }
    }

    @Test
    fun prepare_withBothInstalledButOnlyBusinessResolvingPreparesBusinessWithoutAsking() {
        val probes = listOf(noLongerResolving(whatsapp), installedAndResolving(business).single())
        val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(exportable()), FakeTargetGateway(probes))

        assertEquals(PreparationResult.ReadyToLaunch(business, "pack_1", "Mis stickers"), prepare(useCase))
    }

    @Test
    fun prepare_withNoAppAvailableIsUnavailable() {
        val probes = listOf(noLongerResolving(whatsapp), noLongerResolving(business))
        val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(exportable()), FakeTargetGateway(probes))

        val result = prepare(useCase)

        assertEquals(PreparationResult.Unavailable, result)
        assertEquals(NO_TARGET_AVAILABLE_MESSAGE, result.message)
    }

    @Test
    fun prepare_readyToLaunchCarriesTheIdentifierAndTheNameThePackHasNow() {
        val packs = FakePackGateway(exportable())
        val useCase = PrepareWhatsAppTransferUseCase(packs, FakeTargetGateway(installedAndResolving(whatsapp)))

        assertEquals(PreparationResult.ReadyToLaunch(whatsapp, "pack_1", "Mis stickers"), prepare(useCase))

        packs.current = exportable(name = "Stickers renombrados")

        assertEquals(PreparationResult.ReadyToLaunch(whatsapp, "pack_1", "Stickers renombrados"), prepare(useCase))
    }

    // ---- Confirmation of a chosen app (RF-17, RF-18) ----

    @Test
    fun prepare_aChosenAppIsCheckedAgainBeforeAnythingIsPrepared() {
        val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
        val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(exportable()), targets)
        assertEquals(PreparationResult.ChooseTarget(listOf(whatsapp, business)), prepare(useCase))

        // WhatsApp stops resolving between the dialog and the choice.
        targets.probes = listOf(noLongerResolving(whatsapp), installedAndResolving(business).single())

        assertEquals(PreparationResult.TargetUnavailable(whatsapp), prepare(useCase, preferredTarget = whatsapp))
        assertEquals(
            PreparationResult.ReadyToLaunch(business, "pack_1", "Mis stickers"),
            prepare(useCase, preferredTarget = business)
        )
        assertEquals(3, targets.calls)
    }

    @Test
    fun prepare_aChosenAppThatIsGoneIsNeverReplacedByTheOtherOne() {
        val probes = listOf(installedAndResolving(business).single())
        val useCase = PrepareWhatsAppTransferUseCase(FakePackGateway(exportable()), FakeTargetGateway(probes))

        val result = prepare(useCase, preferredTarget = whatsapp)

        assertEquals(PreparationResult.TargetUnavailable(whatsapp), result)
        assertEquals(transferMessage(TransferOutcome.NotStarted, whatsapp, null), result.message)
    }

    @Test
    fun prepare_aPackThatStopsBeingExportableBeforeTheConfirmationIsRejected() {
        val packs = FakePackGateway(exportable())
        val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
        val useCase = PrepareWhatsAppTransferUseCase(packs, targets)
        assertEquals(PreparationResult.ChooseTarget(listOf(whatsapp, business)), prepare(useCase))

        packs.current = notExportable(PackExportError.AssetMissing(PackAssetKind.STICKER))

        assertEquals(
            PreparationResult.Invalid(PackExportError.AssetMissing(PackAssetKind.STICKER)),
            prepare(useCase, preferredTarget = business)
        )
        assertEquals(1, targets.calls)
    }

    @Test
    fun prepare_askingToChooseLaunchesNothingUntilThePersonConfirmsAnApp() {
        val packs = FakePackGateway(exportable())
        val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
        val useCase = PrepareWhatsAppTransferUseCase(packs, targets)

        val result = prepare(useCase)

        assertEquals(PreparationResult.ChooseTarget(listOf(whatsapp, business)), result)
        assertNull(result.message)
        // A cancelled dialog simply never confirms: no further lookup and nothing to launch.
        assertEquals(listOf("pack_1"), packs.assessedPackIds)
        assertEquals(1, targets.calls)
    }

    @Test
    fun prepare_eachAttemptEvaluatesTheRequestedPackOnceAndNeverLoadsEveryPack() {
        val packs = FakePackGateway(exportable())
        val useCase = PrepareWhatsAppTransferUseCase(packs, FakeTargetGateway(installedAndResolving(whatsapp)))

        prepare(useCase, packId = "pack_7")
        prepare(useCase, packId = "pack_7", preferredTarget = whatsapp)

        assertEquals(listOf("pack_7", "pack_7"), packs.assessedPackIds)
        assertEquals(0, packs.assessAllCalls)
    }

    // ---- Messages of each outcome (RNF-2) ----

    @Test
    fun preparationResult_messageIsTheSpanishTextOfTheOutcomeOrNullWhileTheFlowContinues() {
        assertEquals(packExportMessage(PackExportError.PackMissing), PreparationResult.Invalid(PackExportError.PackMissing).message)
        assertEquals(NO_TARGET_AVAILABLE_MESSAGE, PreparationResult.Unavailable.message)
        assertEquals(
            transferMessage(TransferOutcome.NotStarted, business, null),
            PreparationResult.TargetUnavailable(business).message
        )
        assertNull(PreparationResult.ChooseTarget(listOf(whatsapp, business)).message)
        assertNull(PreparationResult.ReadyToLaunch(whatsapp, "pack_1", "Mis stickers").message)

        val stopped = listOf(
            PreparationResult.Invalid(PackExportError.PackMissing),
            PreparationResult.Unavailable,
            PreparationResult.TargetUnavailable(business)
        )
        stopped.forEach { outcome ->
            assertTrue(outcome.toString(), outcome.message.orEmpty().contains("paquete"))
        }
    }
}
