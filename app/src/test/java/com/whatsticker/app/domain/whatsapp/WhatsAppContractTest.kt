package com.whatsticker.app.domain.whatsapp

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RF-5 to RF-12: the contract WhatSticker offers to WhatsApp through its content provider. */
class WhatsAppContractTest {

    private val stickersDir = "/data/user/0/com.whatsticker.app/files/stickers"

    private fun sticker(id: Long, packId: String, fileName: String = "sticker_$id.webp", emojis: String = "\u2728") =
        CapturedSticker(
            id = id,
            filePath = "$stickersDir/$fileName",
            isAnimated = false,
            emojis = emojis,
            packId = packId
        )

    private fun pack(
        id: String,
        stickerCount: Int = 3,
        animated: Boolean = false,
        email: String = "",
        website: String = "",
        privacy: String = "",
        license: String = ""
    ) = PackWithStickers(
        pack = StickerPack(
            id = id,
            name = "Mis stickers $id",
            publisher = "María López",
            trayImagePath = "$stickersDir/tray_$id.webp",
            isAnimated = animated,
            publisherEmail = email,
            publisherWebsite = website,
            privacyPolicyWebsite = privacy,
            licenseAgreementWebsite = license
        ),
        stickers = (1L..stickerCount.toLong()).map { sticker(it, id).copy(isAnimated = animated) }
    )

    private fun staticBlocks() = WebpStructureProbe(
        containerValid = true, hasVp8x = false, hasAnimationFlag = false, hasAnim = false, frameCount = 0
    )

    private fun animatedBlocks() = WebpStructureProbe(
        containerValid = true, hasVp8x = true, hasAnimationFlag = true, hasAnim = true, frameCount = 2
    )

    private fun absent() = AssetProbe(
        exists = false, readable = false, sizeBytes = 0, structure = null, width = null, height = null
    )

    /** Valid assets of a static or animated pack: a 96x96 icon and as many 512x512 stickers. */
    private fun validAssets(animated: Boolean): (String) -> AssetProbe = { path ->
        if (assetFileName(path).orEmpty().startsWith("tray_")) {
            AssetProbe(exists = true, readable = true, sizeBytes = 4096, structure = staticBlocks(), width = 96, height = 96)
        } else {
            AssetProbe(
                exists = true,
                readable = true,
                sizeBytes = if (animated) 200_000 else 2048,
                structure = if (animated) animatedBlocks() else staticBlocks(),
                width = 512,
                height = 512
            )
        }
    }

    private fun exportable(input: PackWithStickers) = assessPackForExport(input, validAssets(input.pack.isAnimated))

    private fun List<Any?>.valueOf(column: String): Any? = this[METADATA_COLUMNS.indexOf(column)]

    // ---- Authority, action and target packages ----

    @Test
    fun authorityAndAction_areTheOfficialOnes() {
        assertEquals("com.whatsticker.app.stickercontentprovider", STICKER_PROVIDER_AUTHORITY)
        assertEquals("com.whatsapp.intent.action.ENABLE_STICKER_PACK", ACTION_ENABLE_STICKER_PACK)
    }

    @Test
    fun targetPackages_areTheOfficialOnes() {
        assertEquals("com.whatsapp", WHATSAPP_PACKAGE_NAME)
        assertEquals("com.whatsapp.w4b", WHATSAPP_BUSINESS_PACKAGE_NAME)
    }

    @Test
    fun enableStickerPackExtras_carryTheOfficialNamesAndTheCurrentPackValues() {
        assertEquals(
            mapOf(
                "sticker_pack_id" to "pack_1",
                "sticker_pack_authority" to "com.whatsticker.app.stickercontentprovider",
                "sticker_pack_name" to "Mis stickers"
            ),
            enableStickerPackExtras(packId = "pack_1", packName = "Mis stickers")
        )
    }

    // ---- Columns (RF-6, RF-8) ----

    @Test
    fun metadataColumns_areExactlyTheThirteenOfficialColumnsInOrder() {
        assertEquals(
            listOf(
                "sticker_pack_identifier",
                "sticker_pack_name",
                "sticker_pack_publisher",
                "sticker_pack_icon",
                "android_play_store_link",
                "ios_app_download_link",
                "sticker_pack_publisher_email",
                "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website",
                "sticker_pack_license_agreement_website",
                "image_data_version",
                "whatsapp_will_not_cache_stickers",
                "animated_sticker_pack"
            ),
            METADATA_COLUMNS
        )
    }

    @Test
    fun stickerColumns_areExactlyTheThreeOfficialColumnsInOrder() {
        assertEquals(
            listOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"),
            STICKER_COLUMNS
        )
    }

    @Test
    fun neitherSchemaExposesAnIdColumn() {
        assertFalse(METADATA_COLUMNS.any { it.equals("_id", ignoreCase = true) })
        assertFalse(STICKER_COLUMNS.any { it.equals("_id", ignoreCase = true) })
    }

    // ---- Metadata rows (RF-5, RF-6, RF-9) ----

    @Test
    fun metadataRows_publishOneRowPerExportablePackInTheGivenOrder() {
        val first = exportable(pack("pack_1"))
        val second = exportable(pack("pack_2"))
        val notExportable = assessPackForExport(pack("pack_3", stickerCount = 2), validAssets(animated = false))

        val rows = metadataRows(listOf(first, notExportable, second))

        assertEquals(listOf("pack_1", "pack_2"), rows.map { it.valueOf("sticker_pack_identifier") })
        assertEquals("Mis stickers pack_1", rows[0].valueOf("sticker_pack_name"))
        assertEquals("María López", rows[0].valueOf("sticker_pack_publisher"))
        assertEquals("tray_pack_1.webp", rows[0].valueOf("sticker_pack_icon"))
    }

    @Test
    fun metadataRow_hasOneValuePerColumnAndNoneIsNull() {
        val row = metadataRows(listOf(exportable(pack("pack_1")))).single()

        assertEquals(METADATA_COLUMNS.size, row.size)
        row.forEachIndexed { index, value -> assertTrue("$METADATA_COLUMNS[$index]", value != null) }
    }

    @Test
    fun metadataRow_publishesAbsentOptionalValuesAsEmptyStrings() {
        val row = metadataRows(listOf(exportable(pack("pack_1")))).single()

        assertEquals(
            ANDROID_PLAY_STORE_LINK,
            row.valueOf("android_play_store_link")
        )
        assertEquals("", row.valueOf("ios_app_download_link"))
        assertEquals("", row.valueOf("sticker_pack_publisher_email"))
        assertEquals("", row.valueOf("sticker_pack_publisher_website"))
        assertEquals("", row.valueOf("sticker_pack_privacy_policy_website"))
        assertEquals("", row.valueOf("sticker_pack_license_agreement_website"))
    }

    @Test
    fun metadataRow_keepsThePublisherDataOfThePack() {
        val row = metadataRows(
            listOf(
                exportable(
                    pack(
                        "pack_1",
                        email = "maria@ejemplo.es",
                        website = "https://ejemplo.es",
                        privacy = "https://ejemplo.es/privacidad",
                        license = "https://ejemplo.es/licencia"
                    )
                )
            )
        ).single()

        assertEquals("maria@ejemplo.es", row.valueOf("sticker_pack_publisher_email"))
        assertEquals("https://ejemplo.es", row.valueOf("sticker_pack_publisher_website"))
        assertEquals("https://ejemplo.es/privacidad", row.valueOf("sticker_pack_privacy_policy_website"))
        assertEquals("https://ejemplo.es/licencia", row.valueOf("sticker_pack_license_agreement_website"))
    }

    @Test
    fun metadataRow_integersAreIntsWithVersionOneCacheZeroAndAnimationZeroOrOne() {
        listOf(false, true).forEach { animated ->
            val row = metadataRows(listOf(exportable(pack("pack_1", animated = animated)))).single()
            val version = row.valueOf("image_data_version")
            val cache = row.valueOf("whatsapp_will_not_cache_stickers")
            val animation = row.valueOf("animated_sticker_pack")

            assertTrue(version is Int)
            assertTrue(cache is Int)
            assertTrue(animation is Int)
            assertEquals(1, version)
            assertEquals(0, cache)
            assertEquals(if (animated) 1 else 0, animation)
        }
    }

    @Test
    fun metadataRow_playStoreLinkSatisfiesTheStoreHostRule() {
        assertTrue(validOptionalUrl(ANDROID_PLAY_STORE_LINK, requiredHost = "play.google.com"))
    }

    @Test
    fun metadataRows_ofASinglePackMatchItsRowAmongAllPacks() {
        val pack = exportable(pack("pack_1"))
        val other = exportable(pack("pack_2"))

        assertEquals(metadataRows(listOf(pack, other)).first(), metadataRows(listOf(pack)).single())
    }

    @Test
    fun metadataRows_areEmptyWhenNoPackIsExportable() {
        val notExportable = assessPackForExport(pack("pack_1", stickerCount = 31), validAssets(animated = false))

        assertTrue(metadataRows(listOf(notExportable)).isEmpty())
        assertTrue(metadataRows(emptyList()).isEmpty())
    }

    // ---- Sticker rows (RF-7, RF-8) ----

    @Test
    fun stickerRows_publishOneRowPerStickerInPersistedOrder() {
        val rows = stickerRows(exportable(pack("pack_1")))

        assertEquals(listOf("sticker_1.webp", "sticker_2.webp", "sticker_3.webp"), rows.map { it[0] })
        rows.forEach { assertEquals(STICKER_COLUMNS.size, it.size) }
    }

    @Test
    fun stickerRows_publishNormalizedEmojisAndNoAccessibilityText() {
        val input = pack("pack_1").let {
            it.copy(stickers = it.stickers.mapIndexed { index, sticker ->
                if (index == 1) sticker.copy(emojis = "\uD83D\uDE00, \uD83D\uDE02") else sticker
            })
        }

        val rows = stickerRows(exportable(input))

        assertEquals(listOf("\u2728", "\uD83D\uDE00,\uD83D\uDE02", "\u2728"), rows.map { it[1] })
        rows.forEach {
            assertTrue(it[0] is String)
            assertTrue(it[1] is String)
            assertNull(it[2])
        }
    }

    @Test
    fun stickerRows_onlyContainTheStickersOfThatPack() {
        val rowsOfPackOne = stickerRows(exportable(pack("pack_1")))
        val otherPack = pack("pack_2").let {
            it.copy(stickers = it.stickers.map { sticker -> sticker.copy(filePath = "$stickersDir/other_${sticker.id}.webp") })
        }

        val rowsOfPackTwo = stickerRows(exportable(otherPack))

        assertEquals(listOf("sticker_1.webp", "sticker_2.webp", "sticker_3.webp"), rowsOfPackOne.map { it[0] })
        assertEquals(listOf("other_1.webp", "other_2.webp", "other_3.webp"), rowsOfPackTwo.map { it[0] })
    }

    @Test
    fun stickerRows_areEmptyForAPackThatIsNotExportable() {
        val tooFew = assessPackForExport(pack("pack_1", stickerCount = 2), validAssets(animated = false))
        val missingSticker = assessPackForExport(pack("pack_1")) { path ->
            if (path.endsWith("sticker_2.webp")) absent() else validAssets(animated = false)(path)
        }

        assertTrue(stickerRows(tooFew).isEmpty())
        assertTrue(stickerRows(missingSticker).isEmpty())
    }

    @Test
    fun packMetadataAndStickerListsAreDifferentRows() {
        val assessment = exportable(pack("pack_1"))

        assertEquals(1, metadataRows(listOf(assessment)).size)
        assertEquals(assessment.pack.stickers.size, stickerRows(assessment).size)
        assertEquals(METADATA_COLUMNS, METADATA_COLUMNS.distinct())
        assertEquals(STICKER_COLUMNS, STICKER_COLUMNS.distinct())
    }

    // ---- Routes (RF-7, RF-8, RF-10) ----

    @Test
    fun matchStickerRoute_recognizesTheFourOfficialPaths() {
        assertEquals(StickerRoute.AllMetadata, matchStickerRoute(listOf("metadata")))
        assertEquals(StickerRoute.PackMetadata("pack_1"), matchStickerRoute(listOf("metadata", "pack_1")))
        assertEquals(StickerRoute.PackStickers("pack_1"), matchStickerRoute(listOf("stickers", "pack_1")))
        assertEquals(
            StickerRoute.Asset("pack_1", "sticker_1.webp"),
            matchStickerRoute(listOf("stickers_asset", "pack_1", "sticker_1.webp"))
        )
    }

    @Test
    fun matchStickerRoute_recognizesIdentifiersWithTheCharactersTheRulesAllow() {
        val identifier = "a b,c'd"

        assertEquals(StickerRoute.PackMetadata(identifier), matchStickerRoute(listOf("metadata", identifier)))
        assertEquals(StickerRoute.PackStickers(identifier), matchStickerRoute(listOf("stickers", identifier)))
        assertEquals(
            StickerRoute.Asset(identifier, "sticker_1.webp"),
            matchStickerRoute(listOf("stickers_asset", identifier, "sticker_1.webp"))
        )
    }

    @Test
    fun matchStickerRoute_rejectsEveryOtherPath() {
        val rejected = listOf(
            emptyList(),
            listOf(""),
            listOf("other"),
            listOf("METADATA"),
            listOf("metadata", "pack_1", "extra"),
            listOf("metadata", "pack_1", "extra", "more"),
            listOf("metadata", ""),
            listOf("stickers"),
            listOf("stickers", ""),
            listOf("stickers", "pack_1", "sticker_1.webp"),
            listOf("stickers_asset"),
            listOf("stickers_asset", "pack_1"),
            listOf("stickers_asset", "", "sticker_1.webp"),
            listOf("stickers_asset", "pack_1", ""),
            listOf("stickers_asset", "pack_1", "sticker_1.webp", "extra"),
            listOf("stickers_asset", "pack_1", "../sticker_1.webp"),
            listOf("stickers_asset", "pack_1", "sub/sticker_1.webp"),
            listOf("stickers_asset", "a/b", "sticker_1.webp"),
            listOf("stickers_asset", "a..b", "sticker_1.webp"),
            listOf("stickers_asset", "pack_1", "sticker_1.png")
        )
        rejected.forEach { assertEquals(it.toString(), null, matchStickerRoute(it)) }
    }

    // ---- Content types (RF-12) ----

    @Test
    fun contentType_returnsTheOfficialTypeOfEachPath() {
        assertEquals(
            "vnd.android.cursor.dir/vnd.com.whatsticker.app.stickercontentprovider.metadata",
            contentType(StickerRoute.AllMetadata)
        )
        assertEquals(
            "vnd.android.cursor.item/vnd.com.whatsticker.app.stickercontentprovider.metadata",
            contentType(StickerRoute.PackMetadata("pack_1"))
        )
        assertEquals(
            "vnd.android.cursor.dir/vnd.com.whatsticker.app.stickercontentprovider.stickers",
            contentType(StickerRoute.PackStickers("pack_1"))
        )
        assertEquals("image/webp", contentType(StickerRoute.Asset("pack_1", "sticker_1.webp")))
    }

    @Test
    fun contentType_neverTreatsTheStickerListAsAFile() {
        val stickersListType = contentType(StickerRoute.PackStickers("pack_1"))

        assertFalse(stickersListType == "image/webp")
        assertTrue(stickersListType.startsWith("vnd.android.cursor.dir/vnd.$STICKER_PROVIDER_AUTHORITY."))
    }

    // ---- Asset resolution (RF-10, RF-11) ----

    @Test
    fun resolvePackAsset_returnsTheStoredPathOfTheIconOrStickerOfThatPack() {
        val assessment = exportable(pack("pack_1"))

        assertEquals("$stickersDir/sticker_2.webp", resolvePackAsset(assessment, "pack_1", "sticker_2.webp"))
        assertEquals("$stickersDir/tray_pack_1.webp", resolvePackAsset(assessment, "pack_1", "tray_pack_1.webp"))
    }

    @Test
    fun resolvePackAsset_rejectsAnotherPackIdEvenForTheSameFileName() {
        val packOne = exportable(pack("pack_1"))
        val packTwo = exportable(pack("pack_2"))

        assertNull(resolvePackAsset(packOne, "pack_2", "sticker_1.webp"))
        assertNull(resolvePackAsset(packTwo, "pack_1", "sticker_1.webp"))
        assertNull(resolvePackAsset(packOne, "", "sticker_1.webp"))
    }

    @Test
    fun resolvePackAsset_rejectsNamesThatAreNotAssetsOfThePack() {
        val assessment = exportable(pack("pack_1"))
        val foreignNames = listOf(
            "",
            "sticker_4.webp",
            "tray_pack_2.webp",
            "../sticker_1.webp",
            "sub/sticker_1.webp",
            "$stickersDir/sticker_1.webp",
            "STICKER_1.webp",
            "sticker_1",
            "sticker_1.webp "
        )
        foreignNames.forEach {
            assertNull(it, resolvePackAsset(assessment, "pack_1", it))
        }
    }

    @Test
    fun resolvePackAsset_rejectsPacksThatAreNotExportable() {
        val tooFew = assessPackForExport(pack("pack_1", stickerCount = 2), validAssets(animated = false))
        val missingIcon = assessPackForExport(pack("pack_1")) { path ->
            if (path.endsWith("tray_pack_1.webp")) absent() else validAssets(animated = false)(path)
        }

        assertNull(resolvePackAsset(tooFew, "pack_1", "sticker_1.webp"))
        assertNull(resolvePackAsset(missingIcon, "pack_1", "sticker_1.webp"))
    }

    @Test
    fun resolvePackAsset_rejectsAnAssetThatIsNoLongerThere() {
        val disappeared = assessPackForExport(pack("pack_1")) { path ->
            if (path.endsWith("sticker_2.webp")) absent() else validAssets(animated = false)(path)
        }

        assertEquals(PackExportError.AssetMissing(PackAssetKind.STICKER), disappeared.error)
        assertNull(resolvePackAsset(disappeared, "pack_1", "sticker_2.webp"))
    }

    @Test
    fun resolvePackAsset_neverChoosesBetweenCollidingAssets() {
        val input = pack("pack_1")
        val repeatedSticker = input.copy(
            stickers = input.stickers.map { it.copy(filePath = "$stickersDir/sticker_1.webp") }
        )
        val collidingIcon = input.copy(
            stickers = listOf(input.stickers[0].copy(filePath = input.pack.trayImagePath), input.stickers[1], input.stickers[2])
        )
        // Even an assessment wrongly marked as exportable cannot point at one of the colliding files.
        listOf(repeatedSticker, collidingIcon).forEach { colliding ->
            val assessment = PackExportAssessment(colliding, normalizedEmojis = emptyMap(), error = null)
            assertNull(resolvePackAsset(assessment, "pack_1", "sticker_1.webp"))
        }
        assertNull(
            resolvePackAsset(
                PackExportAssessment(collidingIcon, normalizedEmojis = emptyMap(), error = null),
                "pack_1",
                "tray_pack_1.webp"
            )
        )
    }

    // ---- Containment in the stickers directory (RF-10, RF-11) ----

    @Test
    fun isAssetPathContained_acceptsOnlyThatFileDirectlyInsideTheStickersDirectory() {
        assertTrue(isAssetPathContained("$stickersDir/tray_pack_1.webp", stickersDir, "tray_pack_1.webp"))
        assertTrue(isAssetPathContained("$stickersDir/sticker_1.webp", "$stickersDir/", "sticker_1.webp"))

        val rejected = listOf(
            Triple("$stickersDir/../databases/sticker_1.webp", stickersDir, "sticker_1.webp"),
            Triple("$stickersDir/sub/sticker_1.webp", stickersDir, "sticker_1.webp"),
            Triple("/data/user/0/com.whatsticker.app/files/sticker_1.webp", stickersDir, "sticker_1.webp"),
            Triple("$stickersDir/sticker_2.webp", stickersDir, "sticker_1.webp"),
            Triple("$stickersDir\\sticker_1.webp", stickersDir, "sticker_1.webp"),
            Triple("$stickersDir/sticker_1.webp", "", "sticker_1.webp"),
            Triple("sticker_1.webp", "stickers", "sticker_1.webp")
        )
        rejected.forEach { (path, directory, fileName) ->
            assertFalse("$path in $directory", isAssetPathContained(path, directory, fileName))
        }
    }
}
