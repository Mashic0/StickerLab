package com.whatsticker.app.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whatsticker.app.domain.whatsapp.TransferUiState
import com.whatsticker.app.ui.screens.packs.WhatsAppTransferViewModel
import com.whatsticker.app.util.WhatsAppStickerUtil
import kotlinx.coroutines.flow.collect

/** Extra key of the activity result data with the technical validation error (never shown). */
private const val VALIDATION_ERROR_EXTRA = "validation_error"

/**
 * Shared wrapper of a screen for the WhatsApp transfer (spec 009, RF-14 to RF-23). It owns the
 * single launcher of the screen, the target dialog and the one-shot messages of the ViewModel,
 * and gives the wrapped content the `onAddToWhatsApp(packId)` callback.
 */
@Composable
fun WhatsAppTransferHost(
    content: @Composable (onAddToWhatsApp: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val viewModel: WhatsAppTransferViewModel = viewModel(
        factory = WhatsAppTransferViewModel.Factory(context)
    )

    val uiState by viewModel.uiState.collectAsState()

    // Single launcher per screen: the result is delivered to the ViewModel.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val validationError = result.data?.getStringExtra(VALIDATION_ERROR_EXTRA)
        viewModel.onActivityResult(result.resultCode, validationError)
    }

    // Avisos: each message of the ViewModel is shown once.
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    // Lanzamiento: each launch request is consumed once.
    LaunchedEffect(viewModel) {
        viewModel.launchRequests.collect { request ->
            try {
                val intent = WhatsAppStickerUtil.createLaunchIntent(
                    request.target,
                    request.packId,
                    request.packName
                )
                // The state must be AwaitingResult before launching (RF-19).
                viewModel.onLaunchStarted()
                launcher.launch(intent)
            } catch (_: Exception) {
                viewModel.onLaunchFailed()
            }
        }
    }

    val choosingTarget = uiState as? TransferUiState.ChoosingTarget
    if (choosingTarget != null) {
        AlertDialog(
            onDismissRequest = { viewModel.onDialogCancelled() },
            title = {
                Text(text = "Elige dónde añadir el paquete", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    choosingTarget.targets.forEach { target ->
                        Surface(
                            onClick = { viewModel.onTargetChosen(target) },
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = target.displayName,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.onDialogCancelled() }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // The wrapped screen receives the callback to add a pack to WhatsApp.
    content { packId -> viewModel.onAddToWhatsApp(packId) }
}
