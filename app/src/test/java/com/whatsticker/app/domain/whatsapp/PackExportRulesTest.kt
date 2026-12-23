package com.whatsticker.app.domain.whatsapp

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import com.whatsticker.app.domain.pack.TRANSFER_TYPE_MISMATCH_MESSAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** RF-2 to RF-4: pure rules that decide whether a pack can be exported. */
class PackExportRulesTest {

    private val stickersDir = "/data/user/0/com.whatsticker.app/files/stickers"

    // Emoji sequences made of several code points: ZWJ family, skin tone, regional indicators.
    private val zwjFamily = "\uD83D\uDC69\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"
    private val thumbsUpWithSkinTone = "\uD83D\uDC4D\uD83C\uDFFD"
    private val spanishFlag = "\uD83C\uDDEA\uD83C\uDDF8"
    private val grinningFace = "\uD83D\uDE00"

    private val trayPath = "$stickersDir/tray_pack_1.webp"

    private fun stickerPath(id: Long) = "$stickersDir/sticker_$id.webp"

    private fun sticker(
        id: Long,
        fileName: String = "sticker_$id.webp",
        animated: Boolean = false,
        emojis: String = "\u2728",
        packId: String? = "pack_1"
    ) = CapturedSticker(
        id = id,
        filePath = "$stickersDir/$fileName",
        isAnimated = animated,
        emojis = emojis,
        packId = packId
    )

    /** Default stickers belong to the pack with the given [id]; explicit lists keep their own packId. */
    private fun pack(
        stickers: List<CapturedSticker>? = null,
        id: String = "pack_1",
        name: String = "Mis stickers",
        publisher: String = "María López",
        animated: Boolean = false,
        trayFileName: String = "tray_pack_1.webp",
        email: String = "",
        website: String = "",
        privacy: String = "",
        licenseAgreement: String = ""
    ) = PackWithStickers(
        pack = StickerPack(
            id = id,
            name = name,
            publisher = publisher,
            trayImagePath = "$stickersDir/$trayFileName",
            isAnimated = animated,
            publisherEmail = email,
            publisherWebsite = website,
            privacyPolicyWebsite = privacy,
            licenseAgreementWebsite = licenseAgreement
        ),
        stickers = stickers ?: (1L..3L).map { sticker(it, packId = id) }
    )

    private fun stickers(count: Int, animated: Boolean = false) =
        (1L..count.toLong()).map { sticker(it, animated = animated) }

    /** Error of [input] when all its files are valid assets of the pack type, unless overridden. */
    private fun errorOf(input: PackWithStickers, inspector: FakeInspector = FakeInspector(input.pack.isAnimated)) =
        assessPackForExport(input, inspector).error

    // ---- Asset probes (RF-3) ----

    private fun blocks(
        containerValid: Boolean = true,
        hasVp8x: Boolean = false,
        hasAnimationFlag: Boolean = false,
        hasAnim: Boolean = false,
        frameCount: Int = 0
    ) = WebpStructureProbe(containerValid, hasVp8x, hasAnimationFlag, hasAnim, frameCount)

    private fun animatedBlocks(frameCount: Int = 2) =
        blocks(hasVp8x = true, hasAnimationFlag = true, hasAnim = true, frameCount = frameCount)

    private fun probe(
        exists: Boolean = true,
        readable: Boolean = true,
        sizeBytes: Long = 2048,
        structure: WebpStructureProbe? = blocks(),
        width: Int? = 512,
        height: Int? = 512
    ) = AssetProbe(exists, readable, sizeBytes, structure, width, height)

    private fun absent() = probe(exists = false, readable = false, sizeBytes = 0, structure = null, width = null, height = null)

    private fun iconProbe(
        sizeBytes: Long = 4096,
        structure: WebpStructureProbe? = blocks(),
        width: Int? = 96,
        height: Int? = 96
    ) = probe(sizeBytes = sizeBytes, structure = structure, width = width, height = height)

    /** Valid assets of a static or [animated] pack unless a path is overridden; records inspected paths. */
    private inner class FakeInspector(
        private val animated: Boolean = false,
        private val overrides: Map<String, AssetProbe> = emptyMap()
    ) : (String) -> AssetProbe {
        val inspected = mutableListOf<String>()

        override fun invoke(path: String): AssetProbe {
            inspected += path
            return overrides[path] ?: if (path == trayPath) {
                iconProbe()
            } else {
                probe(
                    sizeBytes = if (animated) 200_000 else 2048,
                    structure = if (animated) animatedBlocks() else blocks()
                )
            }
        }
    }

    // ---- normalizeEmojis (RF-2.10) ----

    @Test
    fun normalizeEmojis_keepsASingleEmoji() {
        assertEquals("\u2728", normalizeEmojis("✨"))
        assertEquals(grinningFace, normalizeEmojis(grinningFace))
    }

    @Test
    fun normalizeEmojis_removesSpacesAroundEachElement() {
        assertEquals("$grinningFace,\uD83D\uDE02", normalizeEmojis("$grinningFace , \uD83D\uDE02"))
        assertEquals("$grinningFace,\uD83D\uDE02", normalizeEmojis("  $grinningFace,\t\uD83D\uDE02  "))
    }

    @Test
    fun normalizeEmojis_acceptsBetweenOneAndThreeElements() {
        assertEquals("a", normalizeEmojis("a"))
        assertEquals("a,b", normalizeEmojis("a,b"))
        assertEquals("a,b,c", normalizeEmojis("a,b,c"))
    }

    @Test
    fun normalizeEmojis_rejectsFourOrMoreElements() {
        assertNull(normalizeEmojis("a,b,c,d"))
        assertNull(normalizeEmojis("a,b,c,d,e"))
    }

    @Test
    fun normalizeEmojis_rejectsEmptyRawOrEmptyElements() {
        assertNull(normalizeEmojis(""))
        assertNull(normalizeEmojis("   "))
        assertNull(normalizeEmojis(","))
        assertNull(normalizeEmojis("a,,b"))
        assertNull(normalizeEmojis("a, ,b"))
        assertNull(normalizeEmojis("a,"))
        assertNull(normalizeEmojis(",a"))
    }

    @Test
    fun normalizeEmojis_rejectsLineBreaks() {
        assertNull(normalizeEmojis("a\nb"))
        assertNull(normalizeEmojis("a,\r\nb"))
        assertNull(normalizeEmojis("a,\nb,c"))
        assertNull(normalizeEmojis("\n"))
        assertNull(normalizeEmojis("a,\u2028b"))
    }

    @Test
    fun normalizeEmojis_rejectsMalformedUnicode() {
        assertNull(normalizeEmojis("\uD83D"))
        assertNull(normalizeEmojis("\uDE00"))
        assertNull(normalizeEmojis("$grinningFace,\uDE00"))
        assertNull(normalizeEmojis("\uD83D,$grinningFace"))
    }

    @Test
    fun normalizeEmojis_countsAMultiCodePointSequenceAsOneElement() {
        assertEquals(zwjFamily, normalizeEmojis(zwjFamily))
        assertEquals(thumbsUpWithSkinTone, normalizeEmojis(thumbsUpWithSkinTone))
        assertEquals(spanishFlag, normalizeEmojis(spanishFlag))
        assertEquals("$zwjFamily,$spanishFlag", normalizeEmojis("$zwjFamily, $spanishFlag"))
        assertEquals("$zwjFamily,$thumbsUpWithSkinTone,$spanishFlag", normalizeEmojis("$zwjFamily,$thumbsUpWithSkinTone,$spanishFlag"))
        assertNull(normalizeEmojis("$zwjFamily,$thumbsUpWithSkinTone,$spanishFlag,$grinningFace"))
    }

    @Test
    fun normalizeEmojis_doesNotJudgeWhetherAnElementIsAPictograph() {
        assertEquals("abc", normalizeEmojis("abc"))
        assertEquals("a,b", normalizeEmojis("a, b"))
    }

    // ---- Asset file names (RF-2.4) ----

    @Test
    fun validAssetFileName_acceptsSafeWebpNames() {
        listOf(
            "a.webp",
            "sticker_17287382910.webp",
            "tray_pack_17287382910.webp",
            "A-b_c.1.webp",
            "a".repeat(500) + ".webp"
        ).forEach { assertTrue(it, validAssetFileName(it)) }
    }

    @Test
    fun validAssetFileName_rejectsMissingStemOrWrongExtension() {
        listOf(
            "",
            ".webp",
            "webp",
            "sticker.png",
            "sticker.web",
            "sticker.webp.png",
            "sticker.WEBP",
            "sticker.webp "
        ).forEach { assertFalse(it, validAssetFileName(it)) }
    }

    @Test
    fun validAssetFileName_rejectsSeparatorsAndPaths() {
        listOf(
            "dir/sticker.webp",
            "/sticker.webp",
            "\\sticker.webp",
            "C:\\dir\\sticker.webp",
            "dir\\sticker.webp",
            "./sticker.webp",
            "..\\sticker.webp"
        ).forEach { assertFalse(it, validAssetFileName(it)) }
    }

    @Test
    fun validAssetFileName_rejectsDoubleDotAndOtherCharacters() {
        listOf(
            "sticker..webp",
            "..webp",
            "sticker 1.webp",
            "sticker(1).webp",
            "sticker+1.webp",
            "sticker'1.webp",
            "sticker,1.webp",
            "stickerñ.webp"
        ).forEach { assertFalse(it, validAssetFileName(it)) }
    }

    @Test
    fun assetFileName_takesTheBareNameAfterTheLastSlash() {
        assertEquals("c.webp", assetFileName("/a/b/c.webp"))
        assertEquals("c.webp", assetFileName("c.webp"))
        assertNull(assetFileName("/a/b/"))
        assertNull(assetFileName(""))
        // A backslash is never a separator: the whole Windows-style value stays and is then rejected.
        assertEquals("C:\\x\\y.webp", assetFileName("C:\\x\\y.webp"))
    }

    // ---- Identifier and texts (RF-2.2, RF-2.3) ----

    @Test
    fun validPackIdentifier_acceptsGeneratedAndAllowedCharacters() {
        listOf(
            "pack_17287382910",
            "a",
            "A-b_c.d,e'f g",
            "a".repeat(128)
        ).forEach { assertTrue(it, validPackIdentifier(it)) }
    }

    @Test
    fun validPackIdentifier_rejectsEmptyTooLongOrForbiddenCharacters() {
        listOf(
            "",
            "a".repeat(129),
            "a..b",
            "..",
            "a/b",
            "a\\b",
            "a\tb",
            "a\nb",
            "paquéte",
            "a\u00A0b",
            "a:b",
            "a;b",
            "a\"b"
        ).forEach { assertFalse(it, validPackIdentifier(it)) }
    }

    @Test
    fun validPackText_acceptsSpanishTextUpTo128Characters() {
        val ascii = "a".repeat(128)
        listOf("Mis stickers", "Diseños y señales: ñ á é í ó ú ¿¡ «»", ascii, "ñ".repeat(128)).forEach {
            assertTrue(it, validPackText(it))
        }
    }

    @Test
    fun validPackText_rejectsEmptyBlankOrTooLongText() {
        listOf("", "   ", "\t\n", "\u00A0", "a".repeat(129)).forEach {
            assertFalse(it, validPackText(it))
        }
    }

    // ---- Links (RF-2.6, RF-2.7) ----

    @Test
    fun validOptionalUrl_emptyMeansAbsent() {
        assertTrue(validOptionalUrl(""))
        assertTrue(validOptionalUrl("", requiredHost = "play.google.com"))
    }

    @Test
    fun validOptionalUrl_acceptsAbsoluteHttpAndHttpsUrls() {
        listOf(
            "https://example.com",
            "http://example.com/pagina?q=1#seccion",
            "HTTPS://EXAMPLE.COM/x",
            "https://example.com:8443/x",
            "https://ejemplo.es/política"
        ).forEach { assertTrue(it, validOptionalUrl(it)) }
    }

    @Test
    fun validOptionalUrl_rejectsOtherSchemesRelativeOrMalformedValues() {
        listOf(
            "ftp://example.com",
            "example.com",
            "www.example.com",
            "//example.com",
            "/pagina",
            "javascript:alert(1)",
            "https:example.com",
            "https://",
            "correo@example.com",
            " https://example.com",
            "https://example.com/ruta con espacio",
            "   "
        ).forEach { assertFalse(it, validOptionalUrl(it)) }
    }

    @Test
    fun validOptionalUrl_storeLinksRequireTheExactHost() {
        val playStore = "https://play.google.com/store/apps/details?id=com.whatsticker.app"
        assertTrue(validOptionalUrl(playStore, requiredHost = "play.google.com"))
        assertTrue(validOptionalUrl("https://itunes.apple.com/app/id123", requiredHost = "itunes.apple.com"))

        val wrongHost = listOf(
            "https://play.google.com.evil.com/x",
            "https://evil.com/play.google.com",
            "https://play.google.com@evil.com/",
            "http://play.google.com.xxx",
            "https://PLAY.GOOGLE.COM/x"
        )
        wrongHost.forEach {
            assertFalse(it, validOptionalUrl(it, requiredHost = "play.google.com"))
        }
        assertFalse(validOptionalUrl("https://apps.apple.com/app/id123", requiredHost = "itunes.apple.com"))
    }

    @Test
    fun validOptionalUrl_withoutRequiredHostOnlyChecksSchemeAndHost() {
        assertTrue(validOptionalUrl("https://apps.apple.com/app/id123"))
        assertTrue(validOptionalUrl("https://play.google.com.evil.com/x"))
        assertTrue(validOptionalUrl("http://localhost/inicio"))
    }

    // ---- Email (RF-2.8) ----

    @Test
    fun validOptionalEmail_emptyMeansAbsentAndAcceptsValidAddresses() {
        listOf(
            "",
            "maria@example.com",
            "maria.lopez+whatsticker@sub.example.com",
            "a@b.c"
        ).forEach { assertTrue(it, validOptionalEmail(it)) }
    }

    @Test
    fun validOptionalEmail_rejectsInvalidAddresses() {
        listOf(
            " ",
            "maria lopez@example.com",
            "maria@\texample.com",
            "maria@example",
            "maria@com",
            "@example.com",
            "maria@",
            "maria@@example.com",
            "maria@exa@mple.com",
            ".maria@example.com",
            "maria.@example.com",
            "ma..ria@example.com",
            "maria@.example.com",
            "maria@example..com",
            "maria@example.com."
        ).forEach { assertFalse(it, validOptionalEmail(it)) }
    }

    // ---- Integer fields (RF-2.9) ----

    @Test
    fun imageDataVersion_mustBePositive() {
        assertTrue(validImageDataVersion(1))
        assertTrue(validImageDataVersion(2))
        assertFalse(validImageDataVersion(0))
        assertFalse(validImageDataVersion(-1))
    }

    @Test
    fun indicators_acceptOnlyZeroOrOne() {
        assertTrue(validIndicator(0))
        assertTrue(validIndicator(1))
        assertFalse(validIndicator(-1))
        assertFalse(validIndicator(2))
        assertEquals(1, animatedStickerPackIndicator(true))
        assertEquals(0, animatedStickerPackIndicator(false))
    }

    @Test
    fun exportedIntegerValuesSatisfyTheirOwnRules() {
        assertEquals(1, EXPORTED_IMAGE_DATA_VERSION)
        assertEquals(0, EXPORTED_CACHE_INDICATOR)
        assertTrue(validImageDataVersion(EXPORTED_IMAGE_DATA_VERSION))
        assertTrue(validIndicator(EXPORTED_CACHE_INDICATOR))
    }

    // ---- Accessibility text (RF-2.11) ----

    @Test
    fun accessibilityText_isOptional() {
        assertTrue(validAccessibilityText(null, isAnimated = false))
        assertTrue(validAccessibilityText(null, isAnimated = true))
        assertTrue(validAccessibilityText("", isAnimated = false))
        assertTrue(validAccessibilityText("", isAnimated = true))
    }

    @Test
    fun accessibilityText_staticStickersAcceptUpTo125Characters() {
        assertTrue(validAccessibilityText("a".repeat(125), isAnimated = false))
        assertFalse(validAccessibilityText("a".repeat(126), isAnimated = false))
    }

    @Test
    fun accessibilityText_animatedStickersAcceptUpTo255Characters() {
        assertTrue(validAccessibilityText("a".repeat(126), isAnimated = true))
        assertTrue(validAccessibilityText("a".repeat(255), isAnimated = true))
        assertFalse(validAccessibilityText("a".repeat(256), isAnimated = true))
        assertFalse(validAccessibilityText("a".repeat(200), isAnimated = false))
    }

    // ---- assessPackForExport ----

    @Test
    fun assess_validPackIsExportableWithNormalizedEmojis() {
        val input = pack(
            stickers = listOf(
                sticker(1, emojis = "$grinningFace, \uD83D\uDE02"),
                sticker(2),
                sticker(3, emojis = "a, b ,c")
            )
        )

        val result = assessPackForExport(input, FakeInspector())

        assertNull(result.error)
        assertTrue(result.isExportable)
        assertSame(input, result.pack)
        assertEquals(
            mapOf(1L to "$grinningFace,\uD83D\uDE02", 2L to "\u2728", 3L to "a,b,c"),
            result.normalizedEmojis
        )
    }

    @Test
    fun assess_acceptsBothPackTypesWhenDeclaredTypesAreCoherent() {
        assertNull(errorOf(pack(stickers(3, animated = true), animated = true)))
        assertNull(errorOf(pack(stickers(3, animated = false), animated = false)))
    }

    @Test
    fun assess_isDeterministic() {
        val input = pack(id = "a b,c", name = "Diseños", website = "https://ejemplo.es", email = "maria@example.com")
        assertEquals(assessPackForExport(input, FakeInspector()), assessPackForExport(input, FakeInspector()))
    }

    @Test
    fun assess_acceptsTheBoundaryCountsOfThreeAndThirty() {
        assertNull(errorOf(pack(stickers(3))))
        assertNull(errorOf(pack(stickers(30))))
    }

    @Test
    fun assess_rejectsCountsOutsideThreeToThirty() {
        assertEquals(PackExportError.StickerCount(0), errorOf(pack(emptyList())))
        assertEquals(PackExportError.StickerCount(1), errorOf(pack(stickers(1))))
        assertEquals(PackExportError.StickerCount(2), errorOf(pack(stickers(2))))
        assertEquals(PackExportError.StickerCount(31), errorOf(pack(stickers(31))))
    }

    @Test
    fun assess_rejectsStickersThatBelongToAnotherPack() {
        val foreign = listOf(sticker(1, packId = "pack_2"), sticker(2), sticker(3))
        val unassigned = listOf(sticker(1, packId = null), sticker(2), sticker(3))
        assertEquals(PackExportError.StickerOutsidePack, errorOf(pack(foreign)))
        assertEquals(PackExportError.StickerOutsidePack, errorOf(pack(unassigned)))
    }

    @Test
    fun assess_rejectsInvalidIdentifiers() {
        listOf("a/b", "a..b", "a\tb", "paquéte", "a".repeat(129)).forEach {
            assertEquals(it, PackExportError.Metadata(PackMetadataField.IDENTIFIER), errorOf(pack(id = it)))
        }
    }

    @Test
    fun assess_rejectsInvalidNameOrPublisher() {
        assertEquals(PackExportError.Metadata(PackMetadataField.NAME), errorOf(pack(name = "")))
        assertEquals(PackExportError.Metadata(PackMetadataField.NAME), errorOf(pack(name = "a".repeat(129))))
        assertEquals(PackExportError.Metadata(PackMetadataField.PUBLISHER), errorOf(pack(publisher = "  ")))
        assertEquals(PackExportError.Metadata(PackMetadataField.PUBLISHER), errorOf(pack(publisher = "b".repeat(129))))
        assertNull(errorOf(pack(name = "ñ".repeat(128), publisher = "María")))
    }

    @Test
    fun assess_rejectsUnsafeAssetFileNames() {
        val iconErrors = listOf("icon.png", "tray 1.webp", ".webp", "")
        iconErrors.forEach {
            assertEquals(it, PackExportError.UnsafeAssetName(PackAssetKind.ICON), errorOf(pack(trayFileName = it)))
        }

        val stickerErrors = listOf("sticker 2.png", "C:\\tmp\\sticker_2.webp", "", "sticker..2.webp")
        stickerErrors.forEach { fileName ->
            val stickers = listOf(sticker(1), sticker(2, fileName = fileName), sticker(3))
            assertEquals(fileName, PackExportError.UnsafeAssetName(PackAssetKind.STICKER), errorOf(pack(stickers)))
        }
    }

    @Test
    fun assess_rejectsDuplicateAssetFileNames() {
        val repeatedStickers = listOf(sticker(1), sticker(2, fileName = "sticker_1.webp"), sticker(3))
        assertEquals(PackExportError.DuplicateAssetName, errorOf(pack(repeatedStickers)))

        val iconEqualsSticker = listOf(sticker(1, fileName = "tray_pack_1.webp"), sticker(2), sticker(3))
        assertEquals(PackExportError.DuplicateAssetName, errorOf(pack(iconEqualsSticker)))
    }

    @Test
    fun assess_rejectsInvalidLinksOrEmail() {
        val links = mapOf(
            "website" to Triple("example.com", "", ""),
            "privacy" to Triple("", "ftp://ejemplo.es", ""),
            "license" to Triple("", "", "https://")
        )
        links.values.forEach { (website, privacy, license) ->
            assertEquals(
                PackExportError.Metadata(PackMetadataField.LINK),
                errorOf(pack(website = website, privacy = privacy, licenseAgreement = license))
            )
        }
        assertEquals(
            PackExportError.Metadata(PackMetadataField.EMAIL),
            errorOf(pack(email = "maria lopez@example.com"))
        )
        assertNull(
            errorOf(
                pack(
                    website = "https://ejemplo.es",
                    privacy = "http://ejemplo.es/privacidad",
                    licenseAgreement = "",
                    email = "maria.lopez@ejemplo.es"
                )
            )
        )
    }

    @Test
    fun assess_rejectsInvalidEmojis() {
        listOf("", ",", "a,,b", "a,b,c,d", "a\nb", "\uD83D").forEach { emojis ->
            val stickers = listOf(sticker(1), sticker(2, emojis = emojis), sticker(3))
            assertEquals(emojis, PackExportError.Metadata(PackMetadataField.EMOJIS), errorOf(pack(stickers)))
        }
    }

    @Test
    fun assess_rejectsIncoherentDeclaredTypes() {
        val animatedInStaticPack = listOf(sticker(1), sticker(2, animated = true), sticker(3))
        val staticInAnimatedPack = listOf(sticker(1, animated = true), sticker(2), sticker(3, animated = true))
        assertEquals(PackExportError.DeclaredTypeMismatch, errorOf(pack(animatedInStaticPack, animated = false)))
        assertEquals(PackExportError.DeclaredTypeMismatch, errorOf(pack(staticInAnimatedPack, animated = true)))
    }

    @Test
    fun assess_reportsTheFirstErrorInDeterministicOrder() {
        // count → ownership → identifier → name → publisher → icon name → sticker names → duplicates
        // → links → email → emojis → declared type
        val twoStickers = stickers(2)
        assertEquals(PackExportError.StickerCount(2), errorOf(pack(twoStickers, id = "a/b", name = "")))

        val foreign = listOf(sticker(1, packId = "pack_2"), sticker(2), sticker(3))
        assertEquals(PackExportError.StickerOutsidePack, errorOf(pack(foreign, id = "a/b")))

        assertEquals(
            PackExportError.Metadata(PackMetadataField.IDENTIFIER),
            errorOf(pack(id = "a..b", name = ""))
        )
        assertEquals(
            PackExportError.Metadata(PackMetadataField.NAME),
            errorOf(pack(name = "", publisher = ""))
        )
        assertEquals(
            PackExportError.Metadata(PackMetadataField.PUBLISHER),
            errorOf(pack(publisher = " ", trayFileName = "icon.png"))
        )
        assertEquals(
            PackExportError.UnsafeAssetName(PackAssetKind.ICON),
            errorOf(pack(trayFileName = "icon.png", website = "sin-esquema"))
        )

        val unsafeAndRepeated = listOf(sticker(1, fileName = "sin extension"), sticker(2, fileName = "sin extension"), sticker(3))
        assertEquals(
            PackExportError.UnsafeAssetName(PackAssetKind.STICKER),
            errorOf(pack(unsafeAndRepeated))
        )

        val repeated = listOf(sticker(1), sticker(2, fileName = "sticker_1.webp"), sticker(3))
        assertEquals(PackExportError.DuplicateAssetName, errorOf(pack(repeated, email = "a b@c.com")))
        assertEquals(
            PackExportError.Metadata(PackMetadataField.LINK),
            errorOf(pack(website = "example.com", email = "a b@c.com"))
        )
        val emptyEmojis = listOf(sticker(1, emojis = "", animated = true), sticker(2), sticker(3))
        assertEquals(
            PackExportError.Metadata(PackMetadataField.EMAIL),
            errorOf(pack(emptyEmojis, email = "a b@c.com"))
        )
        assertEquals(
            PackExportError.Metadata(PackMetadataField.EMOJIS),
            errorOf(pack(emptyEmojis, animated = false))
        )
    }

    @Test
    fun assess_invalidMetadataIsReportedWithoutInspectingFiles() {
        val inspected = mutableListOf<String>()
        val input = pack(id = "a/b")

        val result = assessPackForExport(input) { path ->
            inspected += path
            AssetProbe(exists = true, readable = true, sizeBytes = 1, structure = null, width = 512, height = 512)
        }

        assertTrue(inspected.isEmpty())
        assertFalse(result.isExportable)
        assertEquals(PackExportError.Metadata(PackMetadataField.IDENTIFIER), result.error)
        assertTrue(result.normalizedEmojis.isEmpty())
        assertEquals(input, result.pack)
    }

    // ---- Structural type read from the container (RF-3.2 to RF-3.4) ----

    @Test
    fun structureType_isStaticOnlyWithoutAnyAnimationElement() {
        assertEquals(WebpStructureType.STATIC, structureTypeOf(blocks()))
        assertEquals(WebpStructureType.STATIC, structureTypeOf(blocks(hasVp8x = true)))
    }

    @Test
    fun structureType_isAnimatedOnlyWithFlagAnimationBlockAndTwoFrames() {
        assertEquals(WebpStructureType.ANIMATED, structureTypeOf(animatedBlocks(2)))
        assertEquals(WebpStructureType.ANIMATED, structureTypeOf(animatedBlocks(85)))
    }

    @Test
    fun structureType_isUnknownWhenItIsNeitherStaticNorAnimated() {
        listOf(
            blocks(hasVp8x = true, hasAnimationFlag = true),
            blocks(hasVp8x = true, hasAnimationFlag = true, hasAnim = true, frameCount = 1),
            blocks(hasAnim = true, frameCount = 2),
            blocks(frameCount = 2),
            blocks(hasVp8x = true, hasAnim = true, frameCount = 2),
            animatedBlocks().copy(containerValid = false)
        ).forEach { assertEquals(it.toString(), WebpStructureType.UNKNOWN, structureTypeOf(it)) }
        assertEquals(WebpStructureType.UNKNOWN, structureTypeOf(null))
    }

    // ---- Icon (RF-3.1, RF-3.5, RF-3.6) ----

    private fun iconError(vararg overrides: Pair<String, AssetProbe>): PackExportError? =
        errorOf(pack(), FakeInspector(overrides = mapOf(*overrides)))

    @Test
    fun assess_missingIconIsRejected() {
        val inspector = FakeInspector(overrides = mapOf(trayPath to absent(), stickerPath(1) to absent()))

        val result = assessPackForExport(pack(), inspector)

        assertEquals(PackExportError.AssetMissing(PackAssetKind.ICON), result.error)
        assertFalse(result.isExportable)
        assertTrue(result.normalizedEmojis.isEmpty())
        assertEquals(listOf(trayPath), inspector.inspected)
    }

    @Test
    fun assess_unreadableOrEmptyIconIsRejected() {
        val unreadable = probe(readable = false, structure = null, width = null, height = null)
        val empty = probe(sizeBytes = 0, structure = null, width = null, height = null)
        assertEquals(PackExportError.AssetUnreadable(PackAssetKind.ICON), iconError(trayPath to unreadable))
        assertEquals(PackExportError.AssetUnreadable(PackAssetKind.ICON), iconError(trayPath to empty))
    }

    @Test
    fun assess_iconWeighsAtMost50KB() {
        assertNull(iconError(trayPath to iconProbe(sizeBytes = 51_200)))
        assertEquals(PackExportError.AssetTooLarge(PackAssetKind.ICON), iconError(trayPath to iconProbe(sizeBytes = 51_201)))
    }

    @Test
    fun assess_iconMustBeAnIntactStaticContainer() {
        val icon = PackAssetKind.ICON
        assertEquals(PackExportError.InvalidContainer(icon), iconError(trayPath to iconProbe(structure = null)))
        assertEquals(
            PackExportError.InvalidContainer(icon),
            iconError(trayPath to iconProbe(structure = blocks(containerValid = false)))
        )
        assertEquals(PackExportError.UnknownAssetType(icon), iconError(trayPath to iconProbe(structure = blocks(hasAnim = true, frameCount = 2))))
        assertEquals(PackExportError.AssetTypeMismatch(icon), iconError(trayPath to iconProbe(structure = animatedBlocks())))
    }

    @Test
    fun assess_iconMustMeasure96x96() {
        val icon = PackAssetKind.ICON
        assertNull(iconError(trayPath to iconProbe()))
        val wrongSizes = listOf(95 to 96, 96 to 97, 512 to 512, null to null)
        wrongSizes.forEach { (width, height) ->
            assertEquals(
                "$width x $height",
                PackExportError.WrongDimensions(icon),
                iconError(trayPath to iconProbe(width = width, height = height))
            )
        }
    }

    @Test
    fun assess_iconIsInspectedFirstAndAFailureStopsTheInspection() {
        val inspector = FakeInspector(
            overrides = mapOf(trayPath to iconProbe(width = 64), stickerPath(1) to absent())
        )

        val result = assessPackForExport(pack(), inspector)

        assertEquals(PackExportError.WrongDimensions(PackAssetKind.ICON), result.error)
        assertEquals(listOf(trayPath), inspector.inspected)
    }

    // ---- Stickers (RF-3.1 to RF-3.5) ----

    private fun stickerError(vararg overrides: Pair<String, AssetProbe>, animated: Boolean = false): PackExportError? =
        errorOf(pack(stickers(3, animated = animated), animated = animated), FakeInspector(animated, mapOf(*overrides)))

    @Test
    fun assess_missingStickerIsRejected() {
        assertEquals(
            PackExportError.AssetMissing(PackAssetKind.STICKER),
            stickerError(stickerPath(2) to absent())
        )
    }

    @Test
    fun assess_unreadableOrEmptyStickerIsRejected() {
        val unreadable = probe(readable = false, structure = null, width = null, height = null)
        val empty = probe(sizeBytes = 0, structure = null, width = null, height = null)
        assertEquals(PackExportError.AssetUnreadable(PackAssetKind.STICKER), stickerError(stickerPath(1) to unreadable))
        assertEquals(PackExportError.AssetUnreadable(PackAssetKind.STICKER), stickerError(stickerPath(1) to empty))
    }

    @Test
    fun assess_staticStickersWeighAtMost100KB() {
        val tooLarge = PackExportError.AssetTooLarge(PackAssetKind.STICKER)
        assertNull(stickerError(stickerPath(3) to probe(sizeBytes = 102_400)))
        assertEquals(tooLarge, stickerError(stickerPath(3) to probe(sizeBytes = 102_401)))
    }

    @Test
    fun assess_animatedStickersWeighAtMost500KB() {
        val tooLarge = PackExportError.AssetTooLarge(PackAssetKind.STICKER)
        assertNull(stickerError(stickerPath(3) to probe(sizeBytes = 512_000, structure = animatedBlocks()), animated = true))
        assertEquals(
            tooLarge,
            stickerError(stickerPath(3) to probe(sizeBytes = 512_001, structure = animatedBlocks()), animated = true)
        )
        // Over the static limit but valid for an animated sticker.
        assertNull(stickerError(stickerPath(3) to probe(sizeBytes = 150_000, structure = animatedBlocks()), animated = true))
    }

    @Test
    fun assess_stickerHeavierThanAnyAdmittedSizeIsRejectedWithoutReadingItsContent() {
        val tooLarge = PackExportError.AssetTooLarge(PackAssetKind.STICKER)
        val neverRead = probe(sizeBytes = 600_000, structure = null, width = null, height = null)
        assertEquals(tooLarge, stickerError(stickerPath(1) to neverRead))
        assertEquals(tooLarge, stickerError(stickerPath(1) to neverRead, animated = true))
    }

    @Test
    fun assess_stickerMustBeAnIntactContainer() {
        val brokenContainer = PackExportError.InvalidContainer(PackAssetKind.STICKER)
        assertEquals(brokenContainer, stickerError(stickerPath(2) to probe(structure = null)))
        assertEquals(
            brokenContainer,
            stickerError(stickerPath(2) to probe(structure = blocks(containerValid = false)))
        )
    }

    @Test
    fun assess_unknownStickerStructureIsNeverAcceptedAsStatic() {
        val unknownStructures = listOf(
            blocks(hasVp8x = true, hasAnimationFlag = true),
            blocks(hasVp8x = true, hasAnimationFlag = true, hasAnim = true, frameCount = 1),
            blocks(hasAnim = true, frameCount = 2)
        )
        unknownStructures.forEach { structure ->
            val unknown = PackExportError.UnknownAssetType(PackAssetKind.STICKER)
            assertEquals(structure.toString(), unknown, stickerError(stickerPath(2) to probe(structure = structure)))
            assertEquals(structure.toString(), unknown, stickerError(stickerPath(2) to probe(structure = structure), animated = true))
        }
    }

    @Test
    fun assess_stickerStructureMustMatchItsRegistrationAndThePackType() {
        val mismatch = PackExportError.AssetTypeMismatch(PackAssetKind.STICKER)
        val animatedFile = probe(sizeBytes = 200_000, structure = animatedBlocks())
        assertEquals(mismatch, stickerError(stickerPath(2) to animatedFile))
        assertEquals(mismatch, stickerError(stickerPath(2) to probe(), animated = true))
    }

    @Test
    fun assess_stickerMustMeasure512x512() {
        val sticker = PackAssetKind.STICKER
        assertNull(stickerError(stickerPath(1) to probe(width = 512, height = 512)))
        val wrongSizes = listOf(511 to 512, 512 to 511, 96 to 96, null to null)
        wrongSizes.forEach { (width, height) ->
            assertEquals(
                "$width x $height",
                PackExportError.WrongDimensions(sticker),
                stickerError(stickerPath(1) to probe(width = width, height = height))
            )
        }
    }

    @Test
    fun assess_firstFailingStickerIsReportedInPersistedOrderAndTheRestIsNotInspected() {
        val inspector = FakeInspector(
            overrides = mapOf(stickerPath(2) to probe(readable = false), stickerPath(3) to absent())
        )

        val result = assessPackForExport(pack(), inspector)

        assertEquals(PackExportError.AssetUnreadable(PackAssetKind.STICKER), result.error)
        assertEquals(listOf(trayPath, stickerPath(1), stickerPath(2)), inspector.inspected)
    }

    @Test
    fun assess_exportablePackInspectsTheIconAndEveryStickerOnceInOrder() {
        val inspector = FakeInspector()

        val result = assessPackForExport(pack(stickers(3)), inspector)

        assertNull(result.error)
        assertEquals(listOf(trayPath, stickerPath(1), stickerPath(2), stickerPath(3)), inspector.inspected)
        assertEquals(mapOf(1L to "\u2728", 2L to "\u2728", 3L to "\u2728"), result.normalizedEmojis)
    }

    @Test
    fun assess_animatedPackWithIntactAnimatedStickersIsExportable() {
        val input = pack(stickers(3, animated = true), animated = true)
        val inspector = FakeInspector(
            animated = true,
            overrides = mapOf(stickerPath(2) to probe(sizeBytes = 400_000, structure = animatedBlocks(frameCount = 49)))
        )

        val result = assessPackForExport(input, inspector)

        assertNull(result.error)
        assertTrue(result.isExportable)
    }

    // ---- Messages (RF-4, RNF-2) ----

    private val everyError: List<PackExportError> = buildList {
        add(PackExportError.StickerCount(2))
        add(PackExportError.StickerCount(31))
        add(PackExportError.StickerOutsidePack)
        PackMetadataField.values().forEach { add(PackExportError.Metadata(it)) }
        PackAssetKind.values().forEach { add(PackExportError.UnsafeAssetName(it)) }
        add(PackExportError.DuplicateAssetName)
        add(PackExportError.DeclaredTypeMismatch)
        add(PackExportError.PackMissing)
        PackAssetKind.values().forEach { kind ->
            add(PackExportError.AssetMissing(kind))
            add(PackExportError.AssetUnreadable(kind))
            add(PackExportError.AssetTooLarge(kind))
            add(PackExportError.InvalidContainer(kind))
            add(PackExportError.UnknownAssetType(kind))
            add(PackExportError.AssetTypeMismatch(kind))
            add(PackExportError.WrongDimensions(kind))
        }
    }

    @Test
    fun packExportMessage_everyErrorHasComprehensibleSpanishText() {
        everyError.forEach { error ->
            val message = packExportMessage(error)
            assertTrue("Empty message for $error", message.isNotBlank())
            listOf("Exception", "null", "RF-", "java.", "validation_error", "PackExport", "Result").forEach {
                assertFalse("«$it» leaked into «$message»", message.contains(it, ignoreCase = true))
            }
        }
    }

    @Test
    fun packExportMessage_countExplainsTheBrokenLimit() {
        val minimum = packExportMessage(PackExportError.StickerCount(2))
        assertTrue(minimum, minimum.contains("3") && minimum.contains("2"))
        val maximum = packExportMessage(PackExportError.StickerCount(31))
        assertTrue(maximum, maximum.contains("30") && maximum.contains("31"))
    }

    @Test
    fun packExportMessage_namesEachCause() {
        fun message(error: PackExportError) = packExportMessage(error)

        assertTrue(message(PackExportError.StickerOutsidePack).contains("pertenecen"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.IDENTIFIER)).contains("identificador"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.NAME)).contains("nombre"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.PUBLISHER)).contains("editor"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.LINK)).contains("enlaces"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.EMAIL)).contains("correo"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.NUMBER_FIELDS)).contains("WhatsApp"))
        assertTrue(message(PackExportError.Metadata(PackMetadataField.EMOJIS)).contains("3 emojis"))
        val accessibility = message(PackExportError.Metadata(PackMetadataField.ACCESSIBILITY_TEXT))
        assertTrue(accessibility.contains("125") && accessibility.contains("255"))
        assertTrue(message(PackExportError.UnsafeAssetName(PackAssetKind.ICON)).contains("icono"))
        assertTrue(message(PackExportError.UnsafeAssetName(PackAssetKind.STICKER)).contains("sticker"))
        assertTrue(message(PackExportError.DuplicateAssetName).contains("mismo nombre"))
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, message(PackExportError.DeclaredTypeMismatch))
        assertTrue(message(PackExportError.PackMissing).contains("paquete"))
    }

    @Test
    fun packExportMessage_namesEachAssetCause() {
        fun message(error: PackExportError) = packExportMessage(error)
        val icon = PackAssetKind.ICON
        val sticker = PackAssetKind.STICKER

        assertTrue(message(PackExportError.AssetMissing(icon)).let { it.contains("Falta") && it.contains("icono") })
        assertTrue(message(PackExportError.AssetMissing(sticker)).let { it.contains("Falta") && it.contains("sticker") })
        assertTrue(message(PackExportError.AssetUnreadable(icon)).let { it.contains("leer") && it.contains("icono") })
        assertTrue(message(PackExportError.AssetUnreadable(sticker)).let { it.contains("leer") && it.contains("sticker") })
        assertTrue(message(PackExportError.AssetTooLarge(icon)).let { it.contains("50 KB") && it.contains("icono") })
        assertTrue(message(PackExportError.AssetTooLarge(sticker)).let { it.contains("100 KB") && it.contains("500 KB") })
        assertTrue(message(PackExportError.InvalidContainer(icon)).let { it.contains("dañado") && it.contains("icono") })
        assertTrue(message(PackExportError.InvalidContainer(sticker)).let { it.contains("dañado") && it.contains("sticker") })
        assertTrue(message(PackExportError.UnknownAssetType(icon)).contains("icono"))
        assertTrue(message(PackExportError.UnknownAssetType(sticker)).contains("sticker"))
        assertTrue(message(PackExportError.AssetTypeMismatch(icon)).let { it.contains("icono") && it.contains("animada") })
        assertEquals(TRANSFER_TYPE_MISMATCH_MESSAGE, message(PackExportError.AssetTypeMismatch(sticker)))
        assertTrue(message(PackExportError.WrongDimensions(icon)).contains("96"))
        assertTrue(message(PackExportError.WrongDimensions(sticker)).contains("512"))
    }
}
