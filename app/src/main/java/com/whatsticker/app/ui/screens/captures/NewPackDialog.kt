package com.whatsticker.app.ui.screens.captures

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.domain.pack.PackType
import com.whatsticker.app.domain.pack.resolveCreationType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPackDialog(
    sourceCaptures: List<CapturedSticker>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, publisher: String, type: PackType) -> Unit
) {
    val initialStickerCount = sourceCaptures.size
    // Deduced from the source captures; null when there are none (the user must choose)
    val deducedType = resolveCreationType(sourceCaptures, null)
    var chosenType by remember { mutableStateOf<PackType?>(null) }
    val finalType = resolveCreationType(sourceCaptures, chosenType)
    var packName by remember { mutableStateOf("") }
    var publisherName by remember { mutableStateOf("StickerLab User") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "Crear Nuevo Paquete", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (initialStickerCount > 0)
                        "Se asignarán las $initialStickerCount captura(s) seleccionada(s) a este nuevo paquete."
                    else
                        "Ingresa los datos del nuevo paquete para comenzar a añadirle stickers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (deducedType == null) {
                    val options = listOf(PackType.ANIMATED to "Animado", PackType.STATIC to "Estático")
                    Text(
                        text = "Tipo de paquete *",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { index, (type, label) ->
                            SegmentedButton(
                                selected = chosenType == type,
                                onClick = { chosenType = type },
                                shape = SegmentedButtonDefaults.itemShape(index, options.size)
                            ) {
                                Text(label)
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Tipo: " + if (deducedType == PackType.ANIMATED) "Animado" else "Estático",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                OutlinedTextField(
                    value = packName,
                    onValueChange = {
                        packName = it
                        if (errorMessage != null) errorMessage = null
                    },
                    label = { Text("Nombre del paquete *") },
                    placeholder = { Text("Ej: Memes Divertidos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = publisherName,
                    onValueChange = { publisherName = it },
                    label = { Text("Autor / Creador *") },
                    placeholder = { Text("Tu nombre o apodo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = finalType != null,
                onClick = {
                    if (packName.isBlank()) {
                        errorMessage = "El nombre del paquete es obligatorio"
                    } else if (publisherName.isBlank()) {
                        errorMessage = "El nombre del creador es obligatorio"
                    } else {
                        finalType?.let { onConfirm(packName.trim(), publisherName.trim(), it) }
                    }
                }
            ) {
                Text("Crear Paquete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
