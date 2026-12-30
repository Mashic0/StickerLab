package com.whatsticker.app.domain.pack

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack

/** Pack/capture type. Not persisted: `StickerPack.isAnimated` remains the source of truth. */
enum class PackType(val isAnimated: Boolean) {
    ANIMATED(true),
    STATIC(false);

    companion object {
        fun fromAnimated(isAnimated: Boolean): PackType = if (isAnimated) ANIMATED else STATIC
    }
}

/** Mutually exclusive visibility of the capture screen actions. */
data class CaptureActions(val showAssign: Boolean, val showImport: Boolean)

private fun CapturedSticker.packType(): PackType = PackType.fromAnimated(isAnimated)

/** Common type of the captures, or null if empty or mixed. */
fun selectionType(captures: List<CapturedSticker>): PackType? =
    captures.map { it.packType() }.distinct().singleOrNull()

/** Allowed when the selection is empty or has the same type; opposite type is silently rejected. */
fun canAddToSelection(selected: List<CapturedSticker>, candidate: CapturedSticker): Boolean {
    val type = selectionType(selected) ?: return true
    return type == candidate.packType()
}

/** Only the opposite type is dimmed while a selection exists. */
fun isDimmedInSelection(selected: List<CapturedSticker>, candidate: CapturedSticker): Boolean =
    !canAddToSelection(selected, candidate)

/**
 * With source captures the type is deduced from them (null if mixed) and [chosenType] is ignored.
 * Without captures [chosenType] is required.
 */
fun resolveCreationType(sourceCaptures: List<CapturedSticker>, chosenType: PackType?): PackType? =
    if (sourceCaptures.isEmpty()) chosenType else selectionType(sourceCaptures)

fun canConfirmPackCreation(type: PackType?, name: String, publisher: String): Boolean =
    type != null && name.isNotBlank() && publisher.isNotBlank()

fun captureActions(selectionCount: Int): CaptureActions {
    val hasSelection = selectionCount > 0
    return CaptureActions(showAssign = hasSelection, showImport = !hasSelection)
}

/** Packs whose type matches [type]; original order is kept. */
fun compatiblePacks(packs: List<PackWithStickers>, type: PackType): List<PackWithStickers> =
    packs.filter { it.pack.isAnimated == type.isAnimated }

/** Captures matching the pack type; no regrouping or reordering. */
fun capturesCompatibleWithPack(captures: List<CapturedSticker>, isAnimatedPack: Boolean): List<CapturedSticker> =
    captures.filter { it.isAnimated == isAnimatedPack }

/** Gallery import is only offered for static packs. */
fun showGalleryAction(isAnimatedPack: Boolean): Boolean = !isAnimatedPack

/** True if every sticker matches the pack type. An empty pack is coherent (it already has a type). */
fun packContentMatchesType(pack: StickerPack, stickers: List<CapturedSticker>): Boolean =
    stickers.all { it.isAnimated == pack.isAnimated }

/** Full validation before assigning: non-empty and every capture matches the pack type. */
fun canAssignAllToPack(pack: StickerPack, captures: List<CapturedSticker>): Boolean =
    captures.isNotEmpty() && packContentMatchesType(pack, captures)

const val TRANSFER_TYPE_MISMATCH_MESSAGE =
    "El paquete contiene stickers de tipos distintos. Debe ser solo animado o solo estático."

/** Error message blocking the WhatsApp transfer, or null when the pack content is coherent. */
fun transferTypeError(pack: StickerPack, stickers: List<CapturedSticker>): String? =
    if (packContentMatchesType(pack, stickers)) null else TRANSFER_TYPE_MISMATCH_MESSAGE
