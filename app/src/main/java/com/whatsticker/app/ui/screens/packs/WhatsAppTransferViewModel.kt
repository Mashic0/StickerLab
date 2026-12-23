package com.whatsticker.app.ui.screens.packs

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.whatsticker.app.data.repository.StickerPackRepository
import com.whatsticker.app.domain.whatsapp.PreparationResult
import com.whatsticker.app.domain.whatsapp.PrepareWhatsAppTransferUseCase
import com.whatsticker.app.domain.whatsapp.TransferEvent
import com.whatsticker.app.domain.whatsapp.TransferStep
import com.whatsticker.app.domain.whatsapp.TransferUiState
import com.whatsticker.app.domain.whatsapp.WhatsAppTarget
import com.whatsticker.app.domain.whatsapp.reduceTransfer
import com.whatsticker.app.util.ContextWhatsAppTargetGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Pending launch request built from a [PreparationResult.ReadyToLaunch]. The host creates the
 * official intent from it and then notifies the ViewModel that the launch started.
 */
data class WhatsAppTransferLaunchRequest(
    val target: WhatsAppTarget,
    val packId: String,
    val packName: String
)

/**
 * ViewModel of the shared WhatsApp transfer host (spec 009, RF-14 to RF-23). It owns the UI state,
 * the one-shot messages and the one-shot launch requests, and drives the single preparation path
 * of [PrepareWhatsAppTransferUseCase], so list and detail share it without duplicating the
 * transition rules of [reduceTransfer].
 */
class WhatsAppTransferViewModel(
    private val useCase: PrepareWhatsAppTransferUseCase,
    scope: CoroutineScope? = null
) : ViewModel() {

    /** Factory for `viewModel(factory = ...)`: builds the default adapters from [context]. */
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WhatsAppTransferViewModel.create(context) as T
    }

    private val coroutineScope: CoroutineScope = scope ?: viewModelScope

    private val _uiState = MutableStateFlow<TransferUiState>(TransferUiState.Idle)
    val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()

    // One-shot messages: each message is delivered to the collector exactly once.
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    // One-shot launch requests: each ready-to-launch request is delivered exactly once.
    private val launchChannel = Channel<WhatsAppTransferLaunchRequest>(Channel.BUFFERED)
    val launchRequests: Flow<WhatsAppTransferLaunchRequest> = launchChannel.receiveAsFlow()

    private var pendingPackId: String? = null
    private var preparationJob: Job? = null
    private var preparationGeneration: Int = 0

    /**
     * Requests the transfer of [packId]. Only from [TransferUiState.Idle] or
     * [TransferUiState.ChoosingTarget]; from [TransferUiState.Validating] and the states after a
     * launch nothing changes.
     */
    fun onAddToWhatsApp(packId: String) {
        val current = currentState()
        if (current !is TransferUiState.Idle && current !is TransferUiState.ChoosingTarget) return
        dispatch(reduceTransfer(current, TransferEvent.AddRequested))
        pendingPackId = packId
        requestPreparation(packId, null)
    }

    /**
     * Re-validates with the target chosen in the dialog (RF-17): the pack and the chosen target
     * are checked again before anything is opened.
     */
    fun onTargetChosen(target: WhatsAppTarget) {
        val current = currentState()
        if (current !is TransferUiState.ChoosingTarget) return
        val packId = pendingPackId ?: return
        dispatch(reduceTransfer(current, TransferEvent.AddRequested))
        requestPreparation(packId, target)
    }

    /** Cancels the dialog: back to Idle, without launching anything and without any message (RF-14). */
    fun onDialogCancelled() {
        dispatch(reduceTransfer(currentState(), TransferEvent.DialogCancelled))
    }

    /** Notifies the host that the launch was started; the state goes to AwaitingResult (RF-19). */
    fun onLaunchStarted() {
        dispatch(reduceTransfer(currentState(), TransferEvent.LaunchStarted))
    }

    /** Notifies the host that the launch failed; the state goes back to Idle with a message (RF-18). */
    fun onLaunchFailed() {
        dispatch(reduceTransfer(currentState(), TransferEvent.LaunchFailed))
    }

    /**
     * Delivers the result of the activity. Only from AwaitingResult; any other result is ignored.
     */
    fun onActivityResult(resultCode: Int, validationError: String?) {
        dispatch(reduceTransfer(currentState(), TransferEvent.ResultReceived(resultCode, validationError)))
    }

    private fun currentState(): TransferUiState = _uiState.value

    private fun requestPreparation(packId: String, preferredTarget: WhatsAppTarget?) {
        // A slow preparation must not overwrite a later request.
        preparationJob?.cancel()
        val generation = ++preparationGeneration
        preparationJob = coroutineScope.launch {
            val result = useCase.prepare(packId, preferredTarget)
            if (generation != preparationGeneration) return@launch
            handlePreparationResult(result)
        }
    }

    private fun handlePreparationResult(result: PreparationResult) {
        when (result) {
            is PreparationResult.Invalid ->
                dispatch(reduceTransfer(currentState(), TransferEvent.PackRejected(result.error)))
            PreparationResult.Unavailable ->
                dispatch(reduceTransfer(currentState(), TransferEvent.TargetsResolved(emptyList())))
            is PreparationResult.ChooseTarget ->
                dispatch(reduceTransfer(currentState(), TransferEvent.TargetsResolved(result.targets)))
            is PreparationResult.ReadyToLaunch -> {
                dispatch(TransferStep(TransferUiState.ReadyToLaunch(result.target), null))
                launchChannel.trySend(
                    WhatsAppTransferLaunchRequest(result.target, result.packId, result.packName)
                )
            }
            is PreparationResult.TargetUnavailable ->
                dispatch(TransferStep(TransferUiState.Idle, result.message))
        }
    }

    /** Applies a transition step: updates the state and emits its message once. */
    private fun dispatch(step: TransferStep) {
        _uiState.value = step.state
        if (step.message != null) {
            messageChannel.trySend(step.message)
        }
    }

    companion object {

        /** Creates the ViewModel with the default adapters: repository and device target probes. */
        fun create(context: Context): WhatsAppTransferViewModel =
            WhatsAppTransferViewModel(
                PrepareWhatsAppTransferUseCase(
                    StickerPackRepository.getInstance(context),
                    ContextWhatsAppTargetGateway(context)
                )
            )
    }
}
