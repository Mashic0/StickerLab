package com.whatsticker.app.util

import com.whatsticker.app.domain.whatsapp.AssetProbe
import com.whatsticker.app.domain.whatsapp.MAX_ANIMATED_STICKER_BYTES
import com.whatsticker.app.domain.whatsapp.WebpStructureType
import com.whatsticker.app.domain.whatsapp.structureTypeOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * File handling of the inspector with synthetic bytes. The header dimensions arrive through the
 * injected reader: no image is decoded and no real frame is read here.
 */
class AndroidStickerAssetInspectorTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

    /** RIFF/WebP holding a single chunk of [payloadSize] zero bytes. */
    private fun webp(fourCc: String, payloadSize: Int): ByteArray {
        val payload = ByteArray(payloadSize)
        return "RIFF".toByteArray(Charsets.US_ASCII) + le32(4 + 8 + payloadSize) +
            "WEBP".toByteArray(Charsets.US_ASCII) + fourCc.toByteArray(Charsets.US_ASCII) + le32(payloadSize) + payload
    }

    private fun write(name: String, bytes: ByteArray): String =
        temporaryFolder.newFile(name).apply { writeBytes(bytes) }.absolutePath

    private fun inspector(readHeaderDimensions: (ByteArray) -> ImageDimensions?) =
        AndroidStickerAssetInspector(readHeaderDimensions)

    @Test
    fun missingFileIsReportedAsAbsent() {
        val path = temporaryFolder.root.resolve("missing.webp").path

        val probe = inspector { ImageDimensions(512, 512) }.inspect(path)

        assertEquals(AssetProbe(exists = false, readable = false, sizeBytes = 0, structure = null, width = null, height = null), probe)
    }

    @Test
    fun emptyFileIsReadableButHoldsNoBytes() {
        val path = write("empty.webp", ByteArray(0))

        val probe = inspector { ImageDimensions(512, 512) }.inspect(path)

        assertEquals(AssetProbe(exists = true, readable = true, sizeBytes = 0, structure = null, width = null, height = null), probe)
    }

    @Test
    fun directoryInsteadOfFileIsUnreadable() {
        val path = temporaryFolder.newFolder("folder.webp").absolutePath

        val probe = inspector { ImageDimensions(512, 512) }.inspect(path)

        assertTrue(probe.exists)
        assertFalse(probe.readable)
        assertNull(probe.structure)
        assertNull(probe.width)
    }

    @Test
    fun fileHeavierThanAnyAdmittedAssetIsRejectedBySizeWithoutBeingRead() {
        val size = MAX_ANIMATED_STICKER_BYTES + 1
        val path = write("huge.webp", ByteArray(size.toInt()))
        var dimensionReads = 0

        val probe = inspector { dimensionReads++; ImageDimensions(512, 512) }.inspect(path)

        assertEquals(AssetProbe(exists = true, readable = true, sizeBytes = size, structure = null, width = null, height = null), probe)
        assertEquals(0, dimensionReads)
    }

    @Test
    fun fileAtTheLargestAdmittedSizeIsRead() {
        // RIFF header (12) + chunk header (8) + payload = 512.000 bytes.
        val path = write("limit.webp", webp("VP8 ", (MAX_ANIMATED_STICKER_BYTES - 20).toInt()))

        val probe = inspector { ImageDimensions(512, 512) }.inspect(path)

        assertEquals(MAX_ANIMATED_STICKER_BYTES, probe.sizeBytes)
        assertTrue(probe.structure?.containerValid == true)
        assertEquals(WebpStructureType.STATIC, structureTypeOf(probe.structure))
        assertEquals(ImageDimensions(512, 512), ImageDimensions(probe.width!!, probe.height!!))
    }

    @Test
    fun intactFileReportsItsStructureAndTheDimensionsOfItsHeader() {
        val bytes = webp("VP8 ", 100)
        var inspectedBytes: ByteArray? = null

        val probe = inspector { header -> inspectedBytes = header; ImageDimensions(512, 512) }.inspect(write("sticker.webp", bytes))

        assertEquals(bytes.size.toLong(), probe.sizeBytes)
        assertTrue(probe.readable)
        assertTrue(probe.structure?.containerValid == true)
        assertEquals(WebpStructureType.STATIC, structureTypeOf(probe.structure))
        assertEquals(512, probe.width)
        assertEquals(512, probe.height)
        assertTrue(inspectedBytes!!.contentEquals(bytes))
    }

    @Test
    fun dimensionsThatCannotBeReadStayNullWithoutInvalidatingTheStructure() {
        val path = write("no-dimensions.webp", webp("VP8 ", 100))

        val probe = inspector { null }.inspect(path)

        assertNull(probe.width)
        assertNull(probe.height)
        assertTrue(probe.structure?.containerValid == true)
    }

    @Test
    fun aFailingDimensionReaderDoesNotBreakTheProbe() {
        val path = write("failing.webp", webp("VP8 ", 100))

        val probe = inspector { error("header not readable") }.inspect(path)

        assertNull(probe.width)
        assertNull(probe.height)
        assertTrue(probe.readable)
    }

    @Test
    fun truncatedFileIsReportedWithAnInvalidContainer() {
        val truncated = "RIFF".toByteArray(Charsets.US_ASCII) + le32(4 + 8 + 20) +
            "WEBP".toByteArray(Charsets.US_ASCII) + "VP8 ".toByteArray(Charsets.US_ASCII) + le32(20) + ByteArray(5)
        val path = write("truncated.webp", truncated)

        val probe = inspector { ImageDimensions(512, 512) }.inspect(path)

        assertEquals(truncated.size.toLong(), probe.sizeBytes)
        assertFalse(probe.structure?.containerValid ?: true)
    }
}
