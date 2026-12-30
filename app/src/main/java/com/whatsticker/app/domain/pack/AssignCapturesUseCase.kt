package com.whatsticker.app.domain.pack

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.StickerPack
import com.whatsticker.app.data.repository.StickerPackRepository

/** Validates the destination and all captures before one atomic assignment. */
class AssignCapturesUseCase(private val repository: StickerPackRepository) {

    suspend operator fun invoke(pack: StickerPack, captures: List<CapturedSticker>): Result<Unit> {
        if (!canAssignAllToPack(pack, captures)) {
            return Result.failure(IllegalArgumentException("Captures are incompatible with the pack"))
        }
        return repository.assignCaptures(pack.id, captures.map { it.id })
    }
}
