package com.whatsticker.app.domain.pack

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.repository.StickerPackRepository

/** Typed outcome of the unified pack creation. */
sealed class CreatePackResult {
    data class Success(val packId: String) : CreatePackResult()
    /** Mixed source captures, missing type for an empty source, or blank name/publisher. */
    object InvalidInput : CreatePackResult()
    data class Failure(val error: Throwable) : CreatePackResult()
}

/** Single business path for creating a pack (FAB and "+ Crear Nuevo"). */
class CreatePackUseCase(private val repository: StickerPackRepository) {

    suspend operator fun invoke(
        name: String,
        publisher: String,
        sourceCaptures: List<CapturedSticker>,
        chosenType: PackType?
    ): CreatePackResult {
        val type = resolveCreationType(sourceCaptures, chosenType)
        if (!canConfirmPackCreation(type, name, publisher) || type == null) {
            return CreatePackResult.InvalidInput
        }
        return repository.createPack(name, publisher, sourceCaptures.map { it.id }, type)
            .fold(
                onSuccess = { CreatePackResult.Success(it) },
                onFailure = { CreatePackResult.Failure(it) }
            )
    }
}
