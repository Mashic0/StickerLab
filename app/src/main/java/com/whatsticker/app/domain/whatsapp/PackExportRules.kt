package com.whatsticker.app.domain.whatsapp

import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.domain.pack.TRANSFER_TYPE_MISMATCH_MESSAGE
import com.whatsticker.app.domain.pack.packContentMatchesType
import java.net.URI
import java.net.URISyntaxException

/**
 * Pure rules that decide whether a pack can be offered to WhatsApp (spec 009, RF-2 to RF-4).
 * Nothing here reads or writes files: every fact about an asset arrives as an [AssetProbe], and an
 * invalid pack is reported, never repaired or modified.
 */

/** Structural facts of a RIFF/WebP container, read from its bytes by the asset inspector. */
data class WebpStructureProbe(
    val containerValid: Boolean,
    val hasVp8x: Boolean,
    val hasAnimationFlag: Boolean,
    val hasAnim: Boolean,
    val frameCount: Int
)

/** What the inspector could determine about one stored asset file. Pure data, no I/O in this layer. */
data class AssetProbe(
    val exists: Boolean,
    val readable: Boolean,
    val sizeBytes: Long,
    /** Null when the bytes were not read or are not a long enough RIFF header. */
    val structure: WebpStructureProbe?,
    /** Real dimensions read from the content; null when they could not be read. */
    val width: Int?,
    val height: Int?
)

/** Reads one stored asset file. Implemented outside the domain so that the rules stay pure. */
fun interface StickerAssetInspector {
    fun inspect(path: String): AssetProbe
}

/** Type of a WebP container decided only from its blocks (RF-3.4). */
enum class WebpStructureType { STATIC, ANIMATED, UNKNOWN }

/**
 * RF-3.2 and RF-3.3: ANIMATED needs the extended header with the animation flag, the ANIM block and
 * at least two frames; STATIC needs none of them. Anything else, including a container that is not
 * intact, is UNKNOWN and is never taken for a static image.
 */
fun structureTypeOf(structure: WebpStructureProbe?): WebpStructureType {
    if (structure == null || !structure.containerValid) return WebpStructureType.UNKNOWN
    val animated = structure.hasVp8x &&
        structure.hasAnimationFlag &&
        structure.hasAnim &&
        structure.frameCount >= MIN_ANIMATED_FRAME_COUNT
    val staticImage = !structure.hasAnimationFlag && !structure.hasAnim && structure.frameCount == 0
    return when {
        animated -> WebpStructureType.ANIMATED
        staticImage -> WebpStructureType.STATIC
        else -> WebpStructureType.UNKNOWN
    }
}

/** Metadata field of the pack or its stickers that breaks a rule of RF-2. */
enum class PackMetadataField {
    IDENTIFIER,
    NAME,
    PUBLISHER,
    LINK,
    EMAIL,
    NUMBER_FIELDS,
    EMOJIS,
    ACCESSIBILITY_TEXT
}

/** Kind of pack asset a rule is reporting about. */
enum class PackAssetKind { ICON, STICKER }

/** Why a pack is not exportable. Only the first failing rule is reported, in a fixed order. */
sealed interface PackExportError {
    /** The pack has fewer than 3 or more than 30 stickers. */
    data class StickerCount(val actual: Int) : PackExportError

    /** A sticker of the list is not associated with this pack. */
    data object StickerOutsidePack : PackExportError

    data class Metadata(val field: PackMetadataField) : PackExportError

    /** The icon or a sticker has a file name that is not a safe `.webp` name. */
    data class UnsafeAssetName(val asset: PackAssetKind) : PackExportError

    /** Two assets of the pack (stickers or icon and sticker) share the same file name. */
    data object DuplicateAssetName : PackExportError

    /** A sticker is registered with a type different from the pack type. */
    data object DeclaredTypeMismatch : PackExportError

    /** The icon or a sticker file does not exist. */
    data class AssetMissing(val asset: PackAssetKind) : PackExportError

    /** The file exists but cannot be read or holds no bytes. */
    data class AssetUnreadable(val asset: PackAssetKind) : PackExportError

    /** The file is heavier than the size WhatsApp admits for that kind of asset. */
    data class AssetTooLarge(val asset: PackAssetKind) : PackExportError

    /** Wrong RIFF/WebP header, declared size different from the real one or a truncated block. */
    data class InvalidContainer(val asset: PackAssetKind) : PackExportError

    /** Intact container whose blocks are neither a static image nor a complete animation. */
    data class UnknownAssetType(val asset: PackAssetKind) : PackExportError

    /** The type read from the file differs from the registered sticker type or from the pack type. */
    data class AssetTypeMismatch(val asset: PackAssetKind) : PackExportError

    /** The real dimensions are not the required ones or could not be read from the content. */
    data class WrongDimensions(val asset: PackAssetKind) : PackExportError

    /** The requested pack no longer exists, so there is nothing to export. */
    data object PackMissing : PackExportError
}

/** Result of evaluating one pack. [normalizedEmojis] is empty unless the pack is exportable. */
data class PackExportAssessment(
    val pack: PackWithStickers,
    /** Normalized `sticker_emoji` value per sticker id. */
    val normalizedEmojis: Map<Long, String>,
    val error: PackExportError?
) {
    val isExportable: Boolean get() = error == null
}

const val MIN_STICKERS_PER_PACK = 3
const val MAX_STICKERS_PER_PACK = 30

/** Values published in the integer columns; the local model stores neither of them. */
const val EXPORTED_IMAGE_DATA_VERSION = 1
const val EXPORTED_CACHE_INDICATOR = 0

/** RF-3 sizes in bytes: 50 KB for the icon, 100 KB for a static sticker and 500 KB for an animated one. */
const val MAX_ICON_BYTES = 51_200L
const val MAX_STATIC_STICKER_BYTES = 102_400L
const val MAX_ANIMATED_STICKER_BYTES = 512_000L

/** RF-3.5 dimensions in pixels required from the content of each asset. */
const val REQUIRED_ICON_SIZE = 96
const val REQUIRED_STICKER_SIZE = 512

private const val MIN_ANIMATED_FRAME_COUNT = 2
private const val MAX_IDENTIFIER_LENGTH = 128
private const val MAX_TEXT_LENGTH = 128
private const val MAX_EMOJIS_PER_STICKER = 3
private const val WEBP_EXTENSION = ".webp"
private const val MAX_STATIC_ACCESSIBILITY_TEXT_LENGTH = 125
private const val MAX_ANIMATED_ACCESSIBILITY_TEXT_LENGTH = 255

/**
 * Evaluates [pack] for export without modifying any of its data.
 *
 * The metadata stage (RF-2) runs first and never touches a file: when it fails, the pack is
 * returned as not exportable and [inspect] is not called. The asset stage (RF-3) then inspects the
 * icon and every sticker in persisted order through [inspect] and reports the first failing asset.
 */
fun assessPackForExport(
    pack: PackWithStickers,
    inspect: (String) -> AssetProbe
): PackExportAssessment {
    val normalizedEmojis = linkedMapOf<Long, String>()
    val error = metadataError(pack, normalizedEmojis) ?: assetError(pack, inspect)
    return PackExportAssessment(pack, if (error == null) normalizedEmojis else emptyMap(), error)
}

/**
 * Asset stage (RF-3): the icon first and then every sticker in persisted order. The inspection
 * stops at the first asset that fails. Frame durations are not inspected: the structural walk does
 * not extract them (RF-3.7).
 */
private fun assetError(pack: PackWithStickers, inspect: (String) -> AssetProbe): PackExportError? {
    iconError(inspect(pack.pack.trayImagePath))?.let { return it }
    val packIsAnimated = pack.pack.isAnimated
    for (sticker in pack.stickers) {
        stickerError(inspect(sticker.filePath), sticker.isAnimated, packIsAnimated)?.let { return it }
    }
    return null
}

/** RF-3.1, RF-3.5 and RF-3.6 for the tray icon. */
private fun iconError(probe: AssetProbe): PackExportError? {
    val icon = PackAssetKind.ICON
    if (!probe.exists) return PackExportError.AssetMissing(icon)
    if (!probe.readable || probe.sizeBytes <= 0) return PackExportError.AssetUnreadable(icon)
    if (probe.sizeBytes > MAX_ICON_BYTES) return PackExportError.AssetTooLarge(icon)
    if (probe.structure?.containerValid != true) return PackExportError.InvalidContainer(icon)
    when (structureTypeOf(probe.structure)) {
        WebpStructureType.UNKNOWN -> return PackExportError.UnknownAssetType(icon)
        WebpStructureType.ANIMATED -> return PackExportError.AssetTypeMismatch(icon)
        WebpStructureType.STATIC -> Unit
    }
    if (probe.width != REQUIRED_ICON_SIZE || probe.height != REQUIRED_ICON_SIZE) {
        return PackExportError.WrongDimensions(icon)
    }
    return null
}

/**
 * RF-3.1 to RF-3.5 for one sticker. The type read from the file must equal both the registered
 * type of the sticker and the type of the pack.
 */
private fun stickerError(
    probe: AssetProbe,
    registeredAnimated: Boolean,
    packIsAnimated: Boolean
): PackExportError? {
    val sticker = PackAssetKind.STICKER
    if (!probe.exists) return PackExportError.AssetMissing(sticker)
    if (!probe.readable || probe.sizeBytes <= 0) return PackExportError.AssetUnreadable(sticker)
    // Heavier than any sticker WhatsApp admits: rejected by size alone, without reading its content.
    if (probe.sizeBytes > MAX_ANIMATED_STICKER_BYTES) return PackExportError.AssetTooLarge(sticker)
    if (probe.structure?.containerValid != true) return PackExportError.InvalidContainer(sticker)
    val type = structureTypeOf(probe.structure)
    if (type == WebpStructureType.UNKNOWN) return PackExportError.UnknownAssetType(sticker)
    val fileIsAnimated = type == WebpStructureType.ANIMATED
    if (fileIsAnimated != registeredAnimated || fileIsAnimated != packIsAnimated) {
        return PackExportError.AssetTypeMismatch(sticker)
    }
    if (probe.width != REQUIRED_STICKER_SIZE || probe.height != REQUIRED_STICKER_SIZE) {
        return PackExportError.WrongDimensions(sticker)
    }
    val sizeLimit = if (fileIsAnimated) MAX_ANIMATED_STICKER_BYTES else MAX_STATIC_STICKER_BYTES
    if (probe.sizeBytes > sizeLimit) return PackExportError.AssetTooLarge(sticker)
    return null
}

/** First broken metadata rule in a fixed order, or null when the metadata of [pack] is valid. */
private fun metadataError(
    pack: PackWithStickers,
    normalizedEmojis: MutableMap<Long, String>
): PackExportError? {
    val header = pack.pack
    val stickers = pack.stickers

    if (stickers.size !in MIN_STICKERS_PER_PACK..MAX_STICKERS_PER_PACK) {
        return PackExportError.StickerCount(stickers.size)
    }
    if (stickers.any { it.packId != header.id }) return PackExportError.StickerOutsidePack

    if (!validPackIdentifier(header.id)) return invalidMetadata(PackMetadataField.IDENTIFIER)
    if (!validPackText(header.name)) return invalidMetadata(PackMetadataField.NAME)
    if (!validPackText(header.publisher)) return invalidMetadata(PackMetadataField.PUBLISHER)

    val fileNames = ArrayList<String>(stickers.size + 1)
    val iconFileName = assetFileName(header.trayImagePath)
    if (iconFileName == null || !validAssetFileName(iconFileName)) {
        return PackExportError.UnsafeAssetName(PackAssetKind.ICON)
    }
    fileNames += iconFileName
    for (sticker in stickers) {
        val stickerFileName = assetFileName(sticker.filePath)
        if (stickerFileName == null || !validAssetFileName(stickerFileName)) {
            return PackExportError.UnsafeAssetName(PackAssetKind.STICKER)
        }
        fileNames += stickerFileName
    }
    if (fileNames.toSet().size != fileNames.size) return PackExportError.DuplicateAssetName

    val linksAreValid = validOptionalUrl(header.publisherWebsite) &&
        validOptionalUrl(header.privacyPolicyWebsite) &&
        validOptionalUrl(header.licenseAgreementWebsite)
    if (!linksAreValid) return invalidMetadata(PackMetadataField.LINK)
    if (!validOptionalEmail(header.publisherEmail)) return invalidMetadata(PackMetadataField.EMAIL)

    // The model stores neither value, but the published integers must still satisfy RF-2.9.
    val numbersAreValid = validImageDataVersion(EXPORTED_IMAGE_DATA_VERSION) &&
        validIndicator(EXPORTED_CACHE_INDICATOR) &&
        validIndicator(animatedStickerPackIndicator(header.isAnimated))
    if (!numbersAreValid) return invalidMetadata(PackMetadataField.NUMBER_FIELDS)

    for (sticker in stickers) {
        val emojis = normalizeEmojis(sticker.emojis) ?: return invalidMetadata(PackMetadataField.EMOJIS)
        if (!validAccessibilityText(sticker.publishedAccessibilityText(), sticker.isAnimated)) {
            return invalidMetadata(PackMetadataField.ACCESSIBILITY_TEXT)
        }
        normalizedEmojis[sticker.id] = emojis
    }

    return if (packContentMatchesType(header, stickers)) null else PackExportError.DeclaredTypeMismatch
}

private fun invalidMetadata(field: PackMetadataField) = PackExportError.Metadata(field)

/** The local model does not store accessibility text yet, so it is always published as absent. */
fun CapturedSticker.publishedAccessibilityText(): String? = null

/**
 * Bare file name that a stored path publishes to WhatsApp: the text after the last `/`, or null
 * when the path is empty or ends with a separator. `\` is never treated as a separator, so a
 * Windows-style path stays whole and then fails [validAssetFileName].
 */
fun assetFileName(path: String): String? = path.substringAfterLast('/').ifEmpty { null }

/**
 * RF-2.4: non-empty `.webp` name with at least one character before the extension, built only from
 * ASCII letters, digits, `.`, `-` and `_`, and without `..`. The allowed characters already exclude
 * `/`, `\` and therefore any path segment. No length limit applies.
 */
fun validAssetFileName(name: String): Boolean {
    if (!name.endsWith(WEBP_EXTENSION) || name.length == WEBP_EXTENSION.length) return false
    if (".." in name) return false
    return name.all { it.isAssetNameChar() }
}

/** RF-2.2: 1 to 128 ASCII letters, digits, `_`, `-`, `.`, `,`, `'` or U+0020, and never `..`. */
fun validPackIdentifier(identifier: String): Boolean =
    identifier.length in 1..MAX_IDENTIFIER_LENGTH &&
        ".." !in identifier &&
        identifier.all { it.isIdentifierChar() }

/** RF-2.3: pack name or publisher. Any text (Spanish included), not blank and at most 128 chars. */
fun validPackText(text: String): Boolean = text.isNotBlank() && text.length <= MAX_TEXT_LENGTH

/**
 * RF-2.6 and RF-2.7: an empty value means "absent". Any other value must be an absolute `http` or
 * `https` URL with a non-empty host and, when [requiredHost] is given, that exact host.
 */
fun validOptionalUrl(value: String, requiredHost: String? = null): Boolean {
    if (value.isEmpty()) return true
    val uri = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return false
    }
    val scheme = uri.scheme?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false
    val host = uri.host ?: return false
    if (host.isEmpty()) return false
    return requiredHost == null || host == requiredHost
}

/**
 * RF-2.8: an empty value means "absent". Otherwise no whitespace, exactly one `@`, non-empty local
 * part and domain, a domain with at least one dot and no empty component, and a local part that
 * neither starts nor ends with a dot nor contains `..`.
 */
fun validOptionalEmail(value: String): Boolean {
    if (value.isEmpty()) return true
    if (value.any { it.isWhitespace() }) return false
    val parts = value.split('@')
    if (parts.size != 2) return false
    val local = parts[0]
    val domain = parts[1]
    if (local.isEmpty() || domain.isEmpty()) return false
    if (local.startsWith('.') || local.endsWith('.') || ".." in local) return false
    val domainLabels = domain.split('.')
    return domainLabels.size >= 2 && domainLabels.none { it.isEmpty() }
}

/** RF-2.9: `image_data_version` is a positive integer. */
fun validImageDataVersion(version: Int): Boolean = version > 0

/** RF-2.9: the cache and animated indicators are exactly 0 or 1. */
fun validIndicator(value: Int): Boolean = value == 0 || value == 1

/** `animated_sticker_pack` value published for a pack. */
fun animatedStickerPackIndicator(isAnimated: Boolean): Int = if (isAnimated) 1 else 0

/**
 * RF-2.10: 1 to 3 elements separated by commas. Spaces around each element are removed and the
 * result is joined with commas only. Null when an element is empty, a line break or an unpaired
 * surrogate is present, or when there are more than three elements. Whether an element is really a
 * pictograph is not judged.
 */
fun normalizeEmojis(raw: String): String? {
    if (raw.any { it.isLineBreak() } || !isWellFormedUnicode(raw)) return null
    val elements = raw.split(',').map { it.trim() }
    if (elements.size !in 1..MAX_EMOJIS_PER_STICKER) return null
    if (elements.any { it.isEmpty() }) return null
    return elements.joinToString(",")
}

/** RF-2.11: optional; at most 125 characters for a static sticker and 255 for an animated one. */
fun validAccessibilityText(text: String?, isAnimated: Boolean): Boolean {
    if (text == null) return true
    val maxLength = if (isAnimated) MAX_ANIMATED_ACCESSIBILITY_TEXT_LENGTH else MAX_STATIC_ACCESSIBILITY_TEXT_LENGTH
    return text.length <= maxLength
}

/** Spanish explanation of [error] for the person using the app; never a code or an exception. */
fun packExportMessage(error: PackExportError): String = when (error) {
    is PackExportError.StickerCount ->
        if (error.actual < MIN_STICKERS_PER_PACK) {
            "WhatsApp requiere al menos $MIN_STICKERS_PER_PACK stickers por paquete (actualmente tiene ${error.actual})."
        } else {
            "WhatsApp permite un máximo de $MAX_STICKERS_PER_PACK stickers por paquete (actualmente tiene ${error.actual})."
        }

    PackExportError.StickerOutsidePack ->
        "El paquete contiene stickers que no le pertenecen, así que no se puede enviar a WhatsApp."

    is PackExportError.Metadata -> when (error.field) {
        PackMetadataField.IDENTIFIER ->
            "El identificador del paquete tiene caracteres o una longitud que WhatsApp no admite."
        PackMetadataField.NAME ->
            "El nombre del paquete no puede estar vacío ni superar los 128 caracteres."
        PackMetadataField.PUBLISHER ->
            "El nombre del editor no puede estar vacío ni superar los 128 caracteres."
        PackMetadataField.LINK ->
            "Revisa los enlaces del paquete: el sitio web, la política de privacidad y el acuerdo de " +
                "licencia deben ser direcciones web completas que empiecen por «http://» o «https://»."
        PackMetadataField.EMAIL ->
            "Revisa el correo del editor: debe ser una dirección de correo válida y sin espacios."
        PackMetadataField.NUMBER_FIELDS ->
            "Un dato numérico del paquete no es válido para WhatsApp."
        PackMetadataField.EMOJIS ->
            "Cada sticker necesita entre 1 y 3 emojis separados por comas, sin elementos vacíos."
        PackMetadataField.ACCESSIBILITY_TEXT ->
            "El texto accesible de un sticker es demasiado largo: admite como máximo 125 caracteres " +
                "en stickers estáticos y 255 en animados."
    }

    is PackExportError.UnsafeAssetName -> when (error.asset) {
        PackAssetKind.ICON -> "El archivo del icono del paquete tiene un nombre que WhatsApp no admite."
        PackAssetKind.STICKER -> "Un sticker del paquete tiene un nombre de archivo que WhatsApp no admite."
    }

    PackExportError.DuplicateAssetName ->
        "Dos stickers, o un sticker y el icono, tienen el mismo nombre de archivo. " +
            "WhatsApp no admite nombres repetidos dentro de un paquete."

    PackExportError.DeclaredTypeMismatch -> TRANSFER_TYPE_MISMATCH_MESSAGE

    is PackExportError.AssetMissing -> "Falta el archivo ${error.asset.location()}."

    is PackExportError.AssetUnreadable ->
        "El archivo ${error.asset.location()} está vacío o no se puede leer."

    is PackExportError.AssetTooLarge -> when (error.asset) {
        PackAssetKind.ICON ->
            "El icono del paquete pesa más de ${MAX_ICON_BYTES / 1024} KB, el máximo que admite WhatsApp."
        PackAssetKind.STICKER ->
            "Uno de los stickers del paquete pesa más de lo que admite WhatsApp: " +
                "${MAX_STATIC_STICKER_BYTES / 1024} KB si es estático o ${MAX_ANIMATED_STICKER_BYTES / 1024} KB si es animado."
    }

    is PackExportError.InvalidContainer ->
        "El archivo ${error.asset.location()} está dañado o no tiene el formato de imagen que exige WhatsApp."

    is PackExportError.UnknownAssetType ->
        "El archivo ${error.asset.location()} no se puede reconocer como una imagen válida para WhatsApp."

    is PackExportError.AssetTypeMismatch -> when (error.asset) {
        PackAssetKind.ICON -> "El icono del paquete debe ser una imagen estática, no animada."
        PackAssetKind.STICKER -> TRANSFER_TYPE_MISMATCH_MESSAGE
    }

    is PackExportError.WrongDimensions -> when (error.asset) {
        PackAssetKind.ICON ->
            "No se pudo confirmar que el icono del paquete mida " +
                "$REQUIRED_ICON_SIZE × $REQUIRED_ICON_SIZE píxeles, como exige WhatsApp."
        PackAssetKind.STICKER ->
            "No se pudo confirmar que todos los stickers del paquete midan " +
                "$REQUIRED_STICKER_SIZE × $REQUIRED_STICKER_SIZE píxeles, como exige WhatsApp."
    }

    PackExportError.PackMissing -> "El paquete ya no existe, así que no se puede enviar a WhatsApp."
}

/** Where the file of an asset sits from the person's point of view. */
private fun PackAssetKind.location(): String = when (this) {
    PackAssetKind.ICON -> "del icono del paquete"
    PackAssetKind.STICKER -> "de uno de los stickers del paquete"
}

private fun Char.isIdentifierChar(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' ||
        this == '_' || this == '-' || this == '.' || this == ',' || this == '\'' || this == ' '

private fun Char.isAssetNameChar(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this == '.' || this == '-' || this == '_'

/** LF, CR, NEL and the Unicode line and paragraph separators. */
private fun Char.isLineBreak(): Boolean =
    this == '\n' || this == '\r' || this == '\u0085' || this == '\u2028' || this == '\u2029'

/** False when [text] holds an unpaired surrogate, the only malformed form a String can carry. */
private fun isWellFormedUnicode(text: String): Boolean {
    var index = 0
    while (index < text.length) {
        val current = text[index]
        if (current.isHighSurrogate()) {
            if (index + 1 >= text.length || !text[index + 1].isLowSurrogate()) return false
            index += 2
        } else {
            if (current.isLowSurrogate()) return false
            index++
        }
    }
    return true
}
