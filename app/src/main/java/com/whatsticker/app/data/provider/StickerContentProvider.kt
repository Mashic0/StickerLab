package com.whatsticker.app.data.provider

import android.content.Context
import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.whatsticker.app.data.repository.StickerPackRepository
import com.whatsticker.app.domain.whatsapp.METADATA_COLUMNS
import com.whatsticker.app.domain.whatsapp.STICKER_COLUMNS
import com.whatsticker.app.domain.whatsapp.STICKER_PROVIDER_AUTHORITY
import com.whatsticker.app.domain.whatsapp.StickerRoute
import com.whatsticker.app.domain.whatsapp.contentType
import com.whatsticker.app.domain.whatsapp.isAssetPathContained
import com.whatsticker.app.domain.whatsapp.matchStickerRoute
import com.whatsticker.app.domain.whatsapp.metadataRows
import com.whatsticker.app.domain.whatsapp.resolvePackAsset
import com.whatsticker.app.domain.whatsapp.stickerRows
import com.whatsticker.app.util.ImageUtils
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

/**
 * ContentProvider que expone los paquetes y stickers a WhatsApp siguiendo
 * las especificaciones oficiales de WhatsApp Sticker Integration.
 */
class StickerContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val route = matchStickerRoute(uri.pathSegments) ?: return null
        return when (route) {
            StickerRoute.AllMetadata -> metadataCursor()
            is StickerRoute.PackMetadata -> metadataCursor(route.packId)
            is StickerRoute.PackStickers -> stickersCursor(route.packId)
            is StickerRoute.Asset -> null
        }
    }

    override fun getType(uri: Uri): String? {
        val route = matchStickerRoute(uri.pathSegments) ?: return null
        return contentType(route)
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        requireReadOnlyMode(mode)
        return openAssetFileDescriptor(uri)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        requireReadOnlyMode(mode)
        return openAssetFileDescriptor(uri).parcelFileDescriptor
    }

    // --- Queries over the contract rows ---

    private fun metadataCursor(packId: String? = null): Cursor {
        val repository = repository()
        val assessments = runBlocking {
            if (packId == null) {
                repository.assessAllPacks()
            } else {
                val assessment = repository.assessPack(packId)
                listOfNotNull(assessment)
            }
        }
        val cursor = MatrixCursor(METADATA_COLUMNS.toTypedArray())
        for (row in metadataRows(assessments)) {
            cursor.addRow(row.toTypedArray())
        }
        return cursor
    }

    private fun stickersCursor(packId: String): Cursor {
        val repository = repository()
        val assessment = runBlocking { repository.assessPack(packId) }
        val rows = assessment?.let { stickerRows(it) } ?: emptyList()
        val cursor = MatrixCursor(STICKER_COLUMNS.toTypedArray())
        for (row in rows) {
            cursor.addRow(row.toTypedArray())
        }
        return cursor
    }

    // --- Asset opening: revalidate, resolve by pack and file name, then contain ---

    private fun openAssetFileDescriptor(uri: Uri): AssetFileDescriptor {
        val route = matchStickerRoute(uri.pathSegments)
        if (route !is StickerRoute.Asset) {
            throw FileNotFoundException("La URI no corresponde a un archivo de sticker: $uri")
        }
        val packId = route.packId
        val fileName = route.fileName
        val repository = repository()
        val assessment = runBlocking { repository.assessPack(packId) }
        if (assessment == null || !assessment.isExportable) {
            throw FileNotFoundException("El paquete no es exportable o no existe: $packId")
        }
        val storedPath = resolvePackAsset(assessment, packId, fileName)
            ?: throw FileNotFoundException(
                "El archivo del sticker no se encontró para el paquete $packId: $fileName"
            )
        val file = File(storedPath).canonicalFile
        val stickersDirectory = ImageUtils.getStickersDir(applicationContext()).canonicalFile
        if (!isAssetPathContained(file.absolutePath, stickersDirectory.absolutePath, fileName)) {
            throw FileNotFoundException(
                "El archivo no pertenece al directorio de stickers del paquete $packId"
            )
        }
        if (!file.exists()) {
            throw FileNotFoundException("El archivo del sticker no existe: $fileName")
        }
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun requireReadOnlyMode(mode: String) {
        if (mode != "r") {
            throw FileNotFoundException(
                "El modo de acceso debe ser de solo lectura (r), no de escritura: $mode"
            )
        }
    }

    private fun repository(): StickerPackRepository {
        return StickerPackRepository.getInstance(applicationContext())
    }

    private fun applicationContext(): Context {
        val context = this.context
        if (context == null) {
            throw IllegalStateException("El contexto del proveedor no está disponible")
        }
        return context.applicationContext
    }

    companion object {
        // Kept as an alias: other code (for example the intent adapter) reads the authority here.
        const val AUTHORITY = STICKER_PROVIDER_AUTHORITY
    }
}
