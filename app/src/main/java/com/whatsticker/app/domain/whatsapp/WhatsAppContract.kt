package com.whatsticker.app.domain.whatsapp

/**
 * The contract between WhatSticker and WhatsApp (spec 009): authority, action, target packages,
 * the values of the launch intent, and the provider paths, columns, rows and asset resolution.
 * Everything here is pure: the provider and the intent adapter turn these values into cursors,
 * intents and files, and nothing opens or reads a file in this file.
 */

/** Authority of the sticker content provider; WhatsApp receives it in `sticker_pack_authority`. */
const val STICKER_PROVIDER_AUTHORITY = "com.whatsticker.app.stickercontentprovider"

/** Official action that opens the "add sticker pack" screen of the target application. */
const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"

/** Package names of the two target applications. */
const val WHATSAPP_PACKAGE_NAME = "com.whatsapp"
const val WHATSAPP_BUSINESS_PACKAGE_NAME = "com.whatsapp.w4b"

/** Published in `android_play_store_link`; RF-2.6 requires the host `play.google.com`. */
const val ANDROID_PLAY_STORE_LINK = "https://play.google.com/store/apps/details?id=com.whatsticker.app"

/** Text extras of the official intent (RF-17). */
const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"

const val STICKER_PACK_IDENTIFIER_COLUMN = "sticker_pack_identifier"
const val STICKER_PACK_NAME_COLUMN = "sticker_pack_name"
const val STICKER_PACK_PUBLISHER_COLUMN = "sticker_pack_publisher"
const val STICKER_PACK_ICON_COLUMN = "sticker_pack_icon"
const val ANDROID_PLAY_STORE_LINK_COLUMN = "android_play_store_link"
const val IOS_APP_DOWNLOAD_LINK_COLUMN = "ios_app_download_link"
const val STICKER_PACK_PUBLISHER_EMAIL_COLUMN = "sticker_pack_publisher_email"
const val STICKER_PACK_PUBLISHER_WEBSITE_COLUMN = "sticker_pack_publisher_website"
const val STICKER_PACK_PRIVACY_POLICY_WEBSITE_COLUMN = "sticker_pack_privacy_policy_website"
const val STICKER_PACK_LICENSE_AGREEMENT_WEBSITE_COLUMN = "sticker_pack_license_agreement_website"
const val IMAGE_DATA_VERSION_COLUMN = "image_data_version"
const val WHATSAPP_WILL_NOT_CACHE_STICKERS_COLUMN = "whatsapp_will_not_cache_stickers"
const val ANIMATED_STICKER_PACK_COLUMN = "animated_sticker_pack"

const val STICKER_FILE_NAME_COLUMN = "sticker_file_name"
const val STICKER_EMOJI_COLUMN = "sticker_emoji"
const val STICKER_ACCESSIBILITY_TEXT_COLUMN = "sticker_accessibility_text"

/** RF-6: exactly the 13 official metadata columns, in this order and without `_id`. */
val METADATA_COLUMNS: List<String> = listOf(
    STICKER_PACK_IDENTIFIER_COLUMN,
    STICKER_PACK_NAME_COLUMN,
    STICKER_PACK_PUBLISHER_COLUMN,
    STICKER_PACK_ICON_COLUMN,
    ANDROID_PLAY_STORE_LINK_COLUMN,
    IOS_APP_DOWNLOAD_LINK_COLUMN,
    STICKER_PACK_PUBLISHER_EMAIL_COLUMN,
    STICKER_PACK_PUBLISHER_WEBSITE_COLUMN,
    STICKER_PACK_PRIVACY_POLICY_WEBSITE_COLUMN,
    STICKER_PACK_LICENSE_AGREEMENT_WEBSITE_COLUMN,
    IMAGE_DATA_VERSION_COLUMN,
    WHATSAPP_WILL_NOT_CACHE_STICKERS_COLUMN,
    ANIMATED_STICKER_PACK_COLUMN
)

/** RF-8: exactly the 3 official sticker columns, in this order and without `_id`. */
val STICKER_COLUMNS: List<String> = listOf(
    STICKER_FILE_NAME_COLUMN,
    STICKER_EMOJI_COLUMN,
    STICKER_ACCESSIBILITY_TEXT_COLUMN
)

private const val METADATA_SEGMENT = "metadata"
private const val STICKERS_SEGMENT = "stickers"
private const val ASSET_SEGMENT = "stickers_asset"
private const val CURSOR_DIR_TYPE = "vnd.android.cursor.dir/vnd."
private const val CURSOR_ITEM_TYPE = "vnd.android.cursor.item/vnd."
private const val ASSET_MIME_TYPE = "image/webp"

/**
 * RF-17: the text values the official intent carries for a validated pack: its identifier, the
 * authority of the content provider and its current name.
 */
fun enableStickerPackExtras(packId: String, packName: String): Map<String, String> = mapOf(
    EXTRA_STICKER_PACK_ID to packId,
    EXTRA_STICKER_PACK_AUTHORITY to STICKER_PROVIDER_AUTHORITY,
    EXTRA_STICKER_PACK_NAME to packName
)

/** Path below the provider authority that WhatsApp addresses. */
sealed interface StickerRoute {
    data object AllMetadata : StickerRoute
    data class PackMetadata(val packId: String) : StickerRoute
    data class PackStickers(val packId: String) : StickerRoute
    data class Asset(val packId: String, val fileName: String) : StickerRoute
}

/**
 * RF-7, RF-8 and RF-10: maps the decoded path segments of a URI to its route, or null when the
 * path is not one of the four official ones. The old `stickers/{packId}/{fileName}` shape is not
 * a route: sticker lists and files live under different segments.
 *
 * A pack address needs a non-empty identifier, so an unknown pack can still be answered with zero
 * rows of the right schema. An asset address is only a route when its identifier and its file name
 * have the syntax the export rules accept (RF-2.2, RF-2.4): an empty or manipulated identifier and
 * a path-like name never claim to be a WebP asset.
 */
fun matchStickerRoute(pathSegments: List<String>): StickerRoute? = when (pathSegments.size) {
    1 -> if (pathSegments[0] == METADATA_SEGMENT) StickerRoute.AllMetadata else null
    2 -> {
        val packId = pathSegments[1]
        if (packId.isEmpty()) {
            null
        } else {
            when (pathSegments[0]) {
                METADATA_SEGMENT -> StickerRoute.PackMetadata(packId)
                STICKERS_SEGMENT -> StickerRoute.PackStickers(packId)
                else -> null
            }
        }
    }
    3 -> {
        val packId = pathSegments[1]
        val fileName = pathSegments[2]
        if (pathSegments[0] == ASSET_SEGMENT && validPackIdentifier(packId) && validAssetFileName(fileName)) {
            StickerRoute.Asset(packId, fileName)
        } else {
            null
        }
    }
    else -> null
}

/** RF-12: the only content type of each route. */
fun contentType(route: StickerRoute): String = when (route) {
    StickerRoute.AllMetadata -> "$CURSOR_DIR_TYPE$STICKER_PROVIDER_AUTHORITY.$METADATA_SEGMENT"
    is StickerRoute.PackMetadata -> "$CURSOR_ITEM_TYPE$STICKER_PROVIDER_AUTHORITY.$METADATA_SEGMENT"
    is StickerRoute.PackStickers -> "$CURSOR_DIR_TYPE$STICKER_PROVIDER_AUTHORITY.$STICKERS_SEGMENT"
    is StickerRoute.Asset -> ASSET_MIME_TYPE
}

/**
 * RF-5: one row per [METADATA_COLUMNS] for each exportable assessment, in the given order. A pack
 * that is not exportable yields no row, so it is never offered to WhatsApp.
 */
fun metadataRows(assessments: List<PackExportAssessment>): List<List<Any?>> =
    assessments.mapNotNull(::metadataRow)

private fun metadataRow(assessment: PackExportAssessment): List<Any?>? {
    if (!assessment.isExportable) return null
    val pack = assessment.pack.pack
    val iconFileName = assetFileName(pack.trayImagePath) ?: return null
    return listOf(
        pack.id,
        pack.name,
        pack.publisher,
        iconFileName,
        ANDROID_PLAY_STORE_LINK,
        "", // ios_app_download_link: not offered
        pack.publisherEmail,
        pack.publisherWebsite,
        pack.privacyPolicyWebsite,
        pack.licenseAgreementWebsite,
        EXPORTED_IMAGE_DATA_VERSION,
        EXPORTED_CACHE_INDICATOR,
        animatedStickerPackIndicator(pack.isAnimated)
    )
}

/**
 * RF-8: one row per [STICKER_COLUMNS] for each sticker of an exportable pack, in persisted order,
 * with bare file names and normalized emojis. Any other assessment yields no rows. A sticker whose
 * file name or normalized emojis were not determined yields no row instead of an empty value.
 */
fun stickerRows(assessment: PackExportAssessment): List<List<Any?>> {
    if (!assessment.isExportable) return emptyList()
    return assessment.pack.stickers.mapNotNull { sticker ->
        val fileName = assetFileName(sticker.filePath)
        val emojis = assessment.normalizedEmojis[sticker.id]
        if (fileName == null || emojis == null) {
            null
        } else {
            listOf(fileName, emojis, sticker.publishedAccessibilityText())
        }
    }
}

/**
 * RF-10 and RF-11: stored path of the single asset named [requestedFileName] that belongs to the
 * pack identified by [requestedPackId], or null when the pack is not exportable, the identifier
 * is not the one of [assessment], the name is not one of its assets or two of its assets share the
 * name. Nothing is resolved by file name alone and no other asset is ever substituted.
 */
fun resolvePackAsset(
    assessment: PackExportAssessment,
    requestedPackId: String,
    requestedFileName: String
): String? {
    if (!assessment.isExportable) return null
    val pack = assessment.pack
    if (requestedPackId != pack.pack.id) return null
    val storedPaths = List(pack.stickers.size + 1) { index ->
        if (index == 0) pack.pack.trayImagePath else pack.stickers[index - 1].filePath
    }
    return storedPaths.singleOrNull { assetFileName(it) == requestedFileName }
}

/**
 * RF-11: true only when [storedPath] is the file called [fileName] directly inside
 * [stickersDirectory]. Compare canonical forms: the caller resolves symlinks and `..` in both
 * values first, so neither a subfolder, a sibling folder nor a path escaping the directory passes.
 */
fun isAssetPathContained(storedPath: String, stickersDirectory: String, fileName: String): Boolean {
    val directory = stickersDirectory.trimEnd('/')
    if (directory.isEmpty() || !directory.startsWith("/")) return false
    return assetFileName(storedPath) == fileName && storedPath.substringBeforeLast('/') == directory
}
