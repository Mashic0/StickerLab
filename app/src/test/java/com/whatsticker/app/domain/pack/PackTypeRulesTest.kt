package com.whatsticker.app.domain.pack

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackTypeRulesTest {

    private fun capture(id: Long, animated: Boolean) =
        CapturedSticker(id = id, filePath = "f$id", isAnimated = animated)

    private val animated1 = capture(1, true)
    private val animated2 = capture(2, true)
    private val static1 = capture(3, false)
    private val static2 = capture(4, false)

    @Test
    fun packType_convertsFromAndToBoolean() {
        assertEquals(PackType.ANIMATED, PackType.fromAnimated(true))
        assertEquals(PackType.STATIC, PackType.fromAnimated(false))
        assertTrue(PackType.ANIMATED.isAnimated)
        assertFalse(PackType.STATIC.isAnimated)
    }

    @Test
    fun selectionType_emptyIsNull() {
        assertNull(selectionType(emptyList()))
    }

    @Test
    fun selectionType_homogeneousReturnsCommonType() {
        assertEquals(PackType.ANIMATED, selectionType(listOf(animated1, animated2)))
        assertEquals(PackType.STATIC, selectionType(listOf(static1)))
    }

    @Test
    fun selectionType_mixedIsNull() {
        assertNull(selectionType(listOf(animated1, static1)))
    }

    @Test
    fun canAddToSelection_emptyAllowsAnyType() {
        assertTrue(canAddToSelection(emptyList(), animated1))
        assertTrue(canAddToSelection(emptyList(), static1))
    }

    @Test
    fun canAddToSelection_sameTypeAllowed() {
        assertTrue(canAddToSelection(listOf(animated1), animated2))
        assertTrue(canAddToSelection(listOf(static1), static2))
    }

    @Test
    fun canAddToSelection_oppositeTypeRejected() {
        assertFalse(canAddToSelection(listOf(animated1), static1))
        assertFalse(canAddToSelection(listOf(static1), animated1))
    }

    @Test
    fun isDimmed_noSelectionNeverDims() {
        assertFalse(isDimmedInSelection(emptyList(), animated1))
        assertFalse(isDimmedInSelection(emptyList(), static1))
    }

    @Test
    fun isDimmed_onlyOppositeTypeDims() {
        assertTrue(isDimmedInSelection(listOf(animated1), static1))
        assertFalse(isDimmedInSelection(listOf(animated1), animated2))
        assertTrue(isDimmedInSelection(listOf(static1), animated1))
        assertFalse(isDimmedInSelection(listOf(static1), static2))
    }

    @Test
    fun resolveCreationType_deducesFromCapturesIgnoringChosenType() {
        assertEquals(PackType.ANIMATED, resolveCreationType(listOf(animated1, animated2), null))
        assertEquals(PackType.ANIMATED, resolveCreationType(listOf(animated1), PackType.STATIC))
        assertEquals(PackType.STATIC, resolveCreationType(listOf(static1), PackType.ANIMATED))
    }

    @Test
    fun resolveCreationType_mixedCapturesIsNull() {
        assertNull(resolveCreationType(listOf(animated1, static1), PackType.STATIC))
    }

    @Test
    fun resolveCreationType_withoutCapturesRequiresChosenType() {
        assertNull(resolveCreationType(emptyList(), null))
        assertEquals(PackType.STATIC, resolveCreationType(emptyList(), PackType.STATIC))
        assertEquals(PackType.ANIMATED, resolveCreationType(emptyList(), PackType.ANIMATED))
    }

    @Test
    fun canConfirmPackCreation_requiresTypeAndNonBlankFields() {
        assertTrue(canConfirmPackCreation(PackType.STATIC, "Pack", "Me"))
        assertFalse(canConfirmPackCreation(null, "Pack", "Me"))
        assertFalse(canConfirmPackCreation(PackType.STATIC, "", "Me"))
        assertFalse(canConfirmPackCreation(PackType.STATIC, "Pack", ""))
        assertFalse(canConfirmPackCreation(PackType.ANIMATED, "  ", "Me"))
        assertFalse(canConfirmPackCreation(PackType.ANIMATED, "Pack", "  "))
    }

    private fun pack(id: String, animated: Boolean) =
        StickerPack(id = id, name = id, publisher = "Me", trayImagePath = "t", isAnimated = animated)

    @Test
    fun compatiblePacks_keepsOnlyMatchingTypeInOriginalOrder() {
        val a1 = PackWithStickers(pack("a1", true), emptyList())
        val s1 = PackWithStickers(pack("s1", false), emptyList())
        val a2 = PackWithStickers(pack("a2", true), listOf(animated1))
        val s2 = PackWithStickers(pack("s2", false), listOf(static1))
        val all = listOf(a1, s1, a2, s2)
        assertEquals(listOf(a1, a2), compatiblePacks(all, PackType.ANIMATED))
        assertEquals(listOf(s1, s2), compatiblePacks(all, PackType.STATIC))
        assertTrue(compatiblePacks(emptyList(), PackType.STATIC).isEmpty())
    }

    @Test
    fun capturesCompatibleWithPack_filtersWithoutReordering() {
        val all = listOf(static2, animated2, static1, animated1)
        assertEquals(listOf(static2, static1), capturesCompatibleWithPack(all, false))
        assertEquals(listOf(animated2, animated1), capturesCompatibleWithPack(all, true))
        assertTrue(capturesCompatibleWithPack(emptyList(), true).isEmpty())
    }

    @Test
    fun showGalleryAction_onlyForStaticPacks() {
        assertTrue(showGalleryAction(false))
        assertFalse(showGalleryAction(true))
    }

    @Test
    fun packContentMatchesType_coherentAndIncoherent() {
        assertTrue(packContentMatchesType(pack("a", true), listOf(animated1, animated2)))
        assertTrue(packContentMatchesType(pack("s", false), listOf(static1, static2)))
        assertFalse(packContentMatchesType(pack("a", true), listOf(animated1, static1)))
        assertFalse(packContentMatchesType(pack("s", false), listOf(animated1)))
    }

    @Test
    fun packContentMatchesType_emptyPackIsCoherent() {
        assertTrue(packContentMatchesType(pack("a", true), emptyList()))
        assertTrue(packContentMatchesType(pack("s", false), emptyList()))
    }

    @Test
    fun canAssignAllToPack_validatesEverythingBeforeAssigning() {
        assertTrue(canAssignAllToPack(pack("a", true), listOf(animated1, animated2)))
        assertTrue(canAssignAllToPack(pack("s", false), listOf(static1)))
        assertFalse(canAssignAllToPack(pack("s", false), emptyList()))
        assertFalse(canAssignAllToPack(pack("s", false), listOf(static1, animated1)))
        assertFalse(canAssignAllToPack(pack("a", true), listOf(animated1, static1)))
        assertFalse(canAssignAllToPack(pack("a", true), listOf(static1)))
        assertFalse(canAssignAllToPack(pack("s", false), listOf(animated1, animated2)))
    }

    @Test
    fun captureActions_areMutuallyExclusive() {
        val none = captureActions(0)
        assertTrue(none.showImport)
        assertFalse(none.showAssign)

        listOf(1, 2, 10).forEach { count ->
            val actions = captureActions(count)
            assertFalse(actions.showImport)
            assertTrue(actions.showAssign)
        }
    }

    @Test
    fun transferTypeError_blocksMixedOrDiscordantAndAllowsCoherent() {
        assertNull(transferTypeError(pack("a", true), listOf(animated1, animated2)))
        assertNull(transferTypeError(pack("s", false), listOf(static1, static2)))
        assertNull(transferTypeError(pack("s", false), emptyList()))
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, transferTypeError(pack("a", true), listOf(animated1, static1)))
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, transferTypeError(pack("s", false), listOf(static1, animated1)))
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, transferTypeError(pack("s", false), listOf(animated1)))
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, transferTypeError(pack("a", true), listOf(static1)))
    }}
