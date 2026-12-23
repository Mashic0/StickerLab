package com.whatsticker.app.ui.screens.packs

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import com.whatsticker.app.domain.whatsapp.ACTIVITY_RESULT_OK
import com.whatsticker.app.domain.whatsapp.NO_TARGET_AVAILABLE_MESSAGE
import com.whatsticker.app.domain.whatsapp.TransferUiState
import com.whatsticker.app.domain.whatsapp.TargetProbe
import com.whatsticker.app.domain.whatsapp.WhatsAppTarget
import com.whatsticker.app.domain.whatsapp.PackExportAssessment
import com.whatsticker.app.domain.whatsapp.PackExportError
import com.whatsticker.app.domain.whatsapp.PackExportGateway
import com.whatsticker.app.domain.whatsapp.PrepareWhatsAppTransferUseCase
import com.whatsticker.app.domain.whatsapp.WhatsAppTargetGateway
import com.whatsticker.app.domain.whatsapp.packExportMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** RF-14 to RF-23: the ViewModel wiring of the pure transitions of the WhatsApp transfer rules. */
class WhatsAppTransferViewModelTest {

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

    private fun notExportable(error: PackExportError) =
        PackExportAssessment(pack(), normalizedEmojis = emptyMap(), error = error)

    private fun installedAndResolving(vararg targets: WhatsAppTarget) =
        targets.map { TargetProbe(it, installed = true, resolvesOfficialActivity = true, resolvedPackageName = it.packageName) }

    private fun noLongerResolving(target: WhatsAppTarget) =
        TargetProbe(target, installed = true, resolvesOfficialActivity = false, resolvedPackageName = null)

    /** Answers with a replaceable current state. */
    private class FakePackGateway(var current: PackExportAssessment?) : PackExportGateway {
        override suspend fun assessPack(packId: String): PackExportAssessment? = current

        override suspend fun assessAllPacks(): List<PackExportAssessment> = listOfNotNull(current)
    }

    /** Answers with the probes of the moment and counts the calls. */
    private class FakeTargetGateway(var probes: List<TargetProbe>) : WhatsAppTargetGateway {
        var calls = 0

        override fun probeTargets(): List<TargetProbe> {
            calls++
            return probes
        }
    }

    private fun createViewModel(packs: PackExportGateway, targets: WhatsAppTargetGateway) =
        WhatsAppTransferViewModel(
            PrepareWhatsAppTransferUseCase(packs, targets),
            scope = CoroutineScope(Dispatchers.Unconfined)
        )

    private fun firstMessage(viewModel: WhatsAppTransferViewModel): String =
        runBlocking { viewModel.messages.first() }

    // ---- No target available (RF-16) ----

    @Test
    fun onAddToWhatsApp_withoutAvailableTargets_isIdleAndShowsTheInstallMessage() {
        val viewModel = createViewModel(FakePackGateway(exportable()), FakeTargetGateway(emptyList()))

        viewModel.onAddToWhatsApp("pack_1")

        assertEquals(TransferUiState.Idle, viewModel.uiState.value)
        assertEquals(NO_TARGET_AVAILABLE_MESSAGE, firstMessage(viewModel))
    }

    // ---- A single target prepares it directly (RF-15) ----

    @Test
    fun onAddToWhatsApp_withASingleTarget_becomesReadyToLaunchAndEmitsTheLaunchRequest() {
        val viewModel = createViewModel(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(whatsapp))
        )

        viewModel.onAddToWhatsApp("pack_1")

        assertEquals(TransferUiState.ReadyToLaunch(whatsapp), viewModel.uiState.value)
        val request = runBlocking { viewModel.launchRequests.first() }
        assertEquals(whatsapp, request.target)
        assertEquals("pack_1", request.packId)
        assertEquals("Mis stickers", request.packName)
    }

    // ---- Both targets ask for a choice (RF-14) ----

    @Test
    fun onAddToWhatsApp_withBothTargets_showsTheChoiceWithoutLaunchRequest() {
        val viewModel = createViewModel(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(whatsapp, business))
        )

        viewModel.onAddToWhatsApp("pack_1")

        assertEquals(TransferUiState.ChoosingTarget(listOf(whatsapp, business)), viewModel.uiState.value)
        val request = runBlocking { withTimeoutOrNull(50) { viewModel.launchRequests.first() } }
        assertNull(request)
    }

    // ---- Re-validation of a chosen target (RF-17, RF-18) ----

    @Test
    fun onTargetChosen_withTheTargetStillAvailable_becomesReadyToLaunchWithThatTarget() {
        val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
        val viewModel = createViewModel(FakePackGateway(exportable()), targets)

        viewModel.onAddToWhatsApp("pack_1")
        viewModel.onTargetChosen(whatsapp)

        assertEquals(TransferUiState.ReadyToLaunch(whatsapp), viewModel.uiState.value)
        val request = runBlocking { viewModel.launchRequests.first() }
        assertEquals(whatsapp, request.target)
    }

    @Test
    fun onTargetChosen_whenTheTargetIsUnavailable_returnsIdleWithNotStartedMessage() {
        val targets = FakeTargetGateway(installedAndResolving(whatsapp, business))
        val viewModel = createViewModel(FakePackGateway(exportable()), targets)

        viewModel.onAddToWhatsApp("pack_1")
        targets.probes = listOf(noLongerResolving(whatsapp), installedAndResolving(business).single())
        viewModel.onTargetChosen(whatsapp)

        assertEquals(TransferUiState.Idle, viewModel.uiState.value)
        assertEquals(
            "No se pudo abrir WhatsApp para añadir el paquete. Vuelve a intentarlo.",
            firstMessage(viewModel)
        )
    }

    // ---- Dialog cancellation (RF-14) ----

    @Test
    fun onDialogCancelled_fromChoosingTarget_returnsIdleWithoutMessage() {
        val viewModel = createViewModel(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(whatsapp, business))
        )

        viewModel.onAddToWhatsApp("pack_1")
        viewModel.onDialogCancelled()

        assertEquals(TransferUiState.Idle, viewModel.uiState.value)
        val message = runBlocking { withTimeoutOrNull(50) { viewModel.messages.first() } }
        assertNull(message)
    }

    // ---- Launch and activity result (RF-19 to RF-23) ----

    @Test
    fun launchFlow_withResultOk_returnsIdleWithTheAcceptedMessage() {
        val viewModel = createViewModel(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(whatsapp))
        )

        viewModel.onAddToWhatsApp("pack_1")
        viewModel.onLaunchStarted()
        assertEquals(TransferUiState.AwaitingResult(whatsapp), viewModel.uiState.value)

        viewModel.onActivityResult(ACTIVITY_RESULT_OK, null)

        assertEquals(TransferUiState.Idle, viewModel.uiState.value)
        assertEquals("El paquete quedó disponible en WhatsApp.", firstMessage(viewModel))
    }

    @Test
    fun onActivityResult_outsideAwaitingResult_isIgnored() {
        val viewModel = createViewModel(
            FakePackGateway(exportable()),
            FakeTargetGateway(installedAndResolving(whatsapp))
        )

        viewModel.onAddToWhatsApp("pack_1")

        viewModel.onActivityResult(ACTIVITY_RESULT_OK, null)

        assertEquals(TransferUiState.ReadyToLaunch(whatsapp), viewModel.uiState.value)
        val message = runBlocking { withTimeoutOrNull(50) { viewModel.messages.first() } }
        assertNull(message)
    }

    // ---- A pack that is not exportable (RF-1, RF-4) ----

    @Test
    fun onAddToWhatsApp_withAnInvalidPack_returnsIdleWithThePackMessage() {
        val viewModel = createViewModel(
            FakePackGateway(notExportable(PackExportError.StickerCount(2))),
            FakeTargetGateway(emptyList())
        )

        viewModel.onAddToWhatsApp("pack_1")

        assertEquals(TransferUiState.Idle, viewModel.uiState.value)
        assertEquals(packExportMessage(PackExportError.StickerCount(2)), firstMessage(viewModel))
    }
}
