package com.whatsticker.app.ui.screens.captures

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.domain.pack.PackType

@Composable
fun AssignToPackDialog(
    compatiblePacks: List<PackWithStickers>,
    sourceType: PackType?,
    onDismiss: () -> Unit,
    onSelectPack: (packId: String) -> Unit,
    onCreateNewPack: () -> Unit
) {
    val packs = compatiblePacks
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Asignar a un Paquete", style = MaterialTheme.typography.titleLarge) },
        text = {
            if (packs.isEmpty()) {
                Text(
                    when (sourceType) {
                        PackType.ANIMATED -> "No hay paquetes de tipo Animado. Crea uno nuevo para estas capturas."
                        PackType.STATIC -> "No hay paquetes de tipo Estático. Crea uno nuevo para estas capturas."
                        null -> "No hay paquetes compatibles con la selección."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    items(packs) { packWithStickers ->
                        ListItem(
                            headlineContent = { Text(packWithStickers.pack.name) },
                            supportingContent = {
                                val typeLabel = if (packWithStickers.pack.isAnimated) "Animado" else "Estático"
                                Text("$typeLabel • ${packWithStickers.stickers.size} stickers • Por ${packWithStickers.pack.publisher}")
                            },
                            leadingContent = {
                                Icon(Icons.Default.Folder, contentDescription = null)
                            },
                            modifier = Modifier
                                .clickable {
                                    onSelectPack(packWithStickers.pack.id)
                                }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreateNewPack) {
                Text("+ Crear Nuevo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
