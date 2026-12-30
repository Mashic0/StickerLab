package com.whatsticker.app.ui.screens.captures

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.repository.StickerPackRepository
import com.whatsticker.app.domain.pack.CreatePackResult
import com.whatsticker.app.domain.pack.CreatePackUseCase
import com.whatsticker.app.domain.pack.PackType
import com.whatsticker.app.domain.pack.canAddToSelection
import com.whatsticker.app.domain.pack.isDimmedInSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Selection state of the captures screen; the selection type is derived from the selected captures. */
class CapturesViewModel(repository: StickerPackRepository) : ViewModel() {

    private val createPackUseCase = CreatePackUseCase(repository)

    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())

    val unassignedStickers: StateFlow<List<CapturedSticker>> = repository.observeUnassignedStickers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val packs: StateFlow<List<PackWithStickers>> = repository.observePacksWithStickers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Selected captures; ids no longer unassigned (deleted or assigned elsewhere) are ignored. */
    val selectedStickers: StateFlow<List<CapturedSticker>> =
        combine(unassignedStickers, selectedIds) { all, ids -> all.filter { it.id in ids } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun isSelected(sticker: CapturedSticker): Boolean = sticker.id in selectedIds.value

    /** True if the capture must be dimmed (opposite type of the current selection). */
    fun isDimmed(sticker: CapturedSticker): Boolean =
        isDimmedInSelection(currentSelection(), sticker)

    /** Long press: starts the selection or toggles; opposite type is a silent no-op. */
    fun onLongPress(sticker: CapturedSticker) = toggle(sticker)

    /**
     * Simple click. With a selection it toggles (opposite type: silent no-op) and returns false;
     * without selection it returns true, meaning the caller should open the preview.
     */
    fun onClick(sticker: CapturedSticker): Boolean {
        if (currentSelection().isEmpty()) return true
        toggle(sticker)
        return false
    }

    /** Creates a pack through the single creation path; clears the selection only on success. */
    suspend fun createPack(
        name: String,
        publisher: String,
        sourceCaptures: List<CapturedSticker>,
        chosenType: PackType?
    ): CreatePackResult {
        val result = createPackUseCase(name, publisher, sourceCaptures, chosenType)
        if (result is CreatePackResult.Success) clearSelection()
        return result
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    private fun currentSelection(): List<CapturedSticker> =
        unassignedStickers.value.filter { it.id in selectedIds.value }

    private fun toggle(sticker: CapturedSticker) {
        val selection = currentSelection()
        if (sticker.id in selectedIds.value) {
            selectedIds.value = selectedIds.value - sticker.id
        } else if (canAddToSelection(selection, sticker)) {
            selectedIds.value = selectedIds.value + sticker.id
        }
    }

    class Factory(private val repository: StickerPackRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CapturesViewModel(repository) as T
    }
}
