package com.whatsticker.app.util

import com.whatsticker.app.domain.whatsapp.AssetProbe
import com.whatsticker.app.domain.whatsapp.MAX_ANIMATED_STICKER_BYTES
import com.whatsticker.app.domain.whatsapp.StickerAssetInspector
import com.whatsticker.app.domain.whatsapp.WebpStructureProbe
import java.io.File

/**
 * Reads one stored asset file and describes it for the export rules: existence, size, RIFF/WebP
 * structure and the dimensions of its header. It only reports facts; it never repairs a file,
 * decodes full frames or decides whether a pack can be exported.
 *
 * [readHeaderDimensions] is the Android capability that reads the header and can be replaced in
 * JVM tests. It receives the same bytes that were inspected structurally.
 */
class AndroidStickerAssetInspector(
    private val readHeaderDimensions: (ByteArray) -> ImageDimensions? = ImageUtils::readHeaderDimensions
) : StickerAssetInspector {

    override fun inspect(path: String): AssetProbe {
        val file = File(path)
        if (!file.exists()) return absent()
        if (!file.isFile) return unreadable(file.length())
        val length = file.length()
        if (length <= 0L) return AssetProbe(exists = true, readable = true, sizeBytes = 0, structure = null, width = null, height = null)

        // Heavier than any asset WhatsApp admits: the size alone rejects it, so its bytes are not read.
        if (length > MAX_ANIMATED_STICKER_BYTES) {
            return AssetProbe(exists = true, readable = true, sizeBytes = length, structure = null, width = null, height = null)
        }

        val bytes = try {
            file.readBytes()
        } catch (_: Exception) {
            return unreadable(length)
        }
        val dimensions = try {
            readHeaderDimensions(bytes)
        } catch (_: Exception) {
            null
        }
        return AssetProbe(
            exists = true,
            readable = true,
            sizeBytes = bytes.size.toLong(),
            structure = inspectAnimatedWebp(bytes).toStructureProbe(),
            width = dimensions?.width,
            height = dimensions?.height
        )
    }

    private fun absent() = AssetProbe(exists = false, readable = false, sizeBytes = 0, structure = null, width = null, height = null)

    private fun unreadable(length: Long) = AssetProbe(exists = true, readable = false, sizeBytes = length, structure = null, width = null, height = null)
}

/** Pure translation of the structural walk into the model the export rules evaluate. */
internal fun AnimatedWebpInspection.toStructureProbe(): WebpStructureProbe = WebpStructureProbe(
    containerValid = isContainerValid,
    hasVp8x = hasVp8x,
    hasAnimationFlag = hasAnimationFlag,
    hasAnim = hasAnim,
    frameCount = frameCount
)
