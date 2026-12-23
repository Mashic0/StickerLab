package com.whatsticker.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.whatsticker.app.data.local.WhatStickerDatabase
import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.PackWithStickers
import com.whatsticker.app.data.model.StickerPack
import com.whatsticker.app.domain.pack.PackType
import com.whatsticker.app.domain.pack.canAssignAllToPack
import com.whatsticker.app.domain.whatsapp.PackExportAssessment
import com.whatsticker.app.domain.whatsapp.PackExportGateway
import com.whatsticker.app.domain.whatsapp.StickerAssetInspector
import com.whatsticker.app.domain.whatsapp.assessPackForExport
import com.whatsticker.app.util.AndroidStickerAssetInspector
import com.whatsticker.app.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

/** Thrown when the requested captures/pack are missing or incompatible; nothing is modified. */
class PackOperationRejectedException(message: String) : IllegalStateException(message)

/**
 * Packs, captures and their files. [assetInspector] reads the files when a pack is evaluated for
 * WhatsApp and can be replaced, for example in tests.
 */
class StickerPackRepository(
    private val context: Context,
    private val db: WhatStickerDatabase,
    private val assetInspector: StickerAssetInspector = AndroidStickerAssetInspector()
) : PackExportGateway {
    private val dao get() = db.stickerDao()

    fun observeUnassignedStickers(): Flow<List<CapturedSticker>> = dao.getUnassignedStickers()

    fun observePacksWithStickers(): Flow<List<PackWithStickers>> = dao.getAllPacksWithStickers()

    fun observePackWithStickers(packId: String): Flow<PackWithStickers?> = dao.getPackWithStickers(packId)

    /**
     * Creates a pack of [type] and assigns ALL [sourceStickerIds] in a single transaction.
     * On any failure no pack or partial assignment remains and the new tray icon is deleted.
     * Existing sticker files are never touched.
     */
    suspend fun createPack(
        name: String,
        publisher: String,
        sourceStickerIds: List<Long>,
        type: PackType
    ): Result<String> = withContext(Dispatchers.IO) {
        val packId = "pack_${System.currentTimeMillis()}"
        var trayFile: File? = null
        try {
            val ids = sourceStickerIds.distinct()
            trayFile = createTrayFile(packId, ids)
            val pack = StickerPack(
                id = packId,
                name = name,
                publisher = publisher,
                trayImagePath = trayFile.absolutePath,
                isAnimated = type.isAnimated
            )
            db.withTransaction {
                val sources = dao.getUnassignedStickersSync().filter { it.id in ids }
                if (sources.size != ids.size || sources.any { it.isAnimated != type.isAnimated }) {
                    throw PackOperationRejectedException("Source captures are missing or do not match the pack type")
                }
                dao.insertPack(pack)
                ids.forEach { dao.assignStickerToPack(it, packId) }
            }
            Result.success(packId)
        } catch (e: Exception) {
            trayFile?.delete()
            Result.failure(e)
        }
    }

    /** Validates the pack and ALL captures, then assigns them in one transaction. */
    suspend fun assignCaptures(packId: String, stickerIds: List<Long>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val ids = stickerIds.distinct()
                db.withTransaction {
                    val pack = dao.getPackById(packId)
                        ?: throw PackOperationRejectedException("Pack not found")
                    val captures = dao.getUnassignedStickersSync().filter { it.id in ids }
                    if (captures.size != ids.size || !canAssignAllToPack(pack, captures)) {
                        throw PackOperationRejectedException("Captures are missing or incompatible with the pack")
                    }
                    ids.forEach { dao.assignStickerToPack(it, packId) }
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** Imports a gallery image as a STATIC sticker into a static pack. Animated packs reject it. */
    suspend fun importGalleryImage(packId: String, uri: android.net.Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            var savedFile: File? = null
            try {
                val pack = dao.getPackById(packId)
                    ?: throw PackOperationRejectedException("Pack not found")
                if (pack.isAnimated) throw PackOperationRejectedException("Gallery import is not allowed in animated packs")
                val bitmap = context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                } ?: throw IllegalArgumentException("Could not read the image")
                val processedBytes = ImageUtils.processStickerBitmap(bitmap)
                savedFile = ImageUtils.saveStickerToFile(context, processedBytes, "pack_$packId")
                dao.insertSticker(
                    CapturedSticker(
                        filePath = savedFile.absolutePath,
                        originalWidth = bitmap.width,
                        originalHeight = bitmap.height,
                        packId = packId,
                        isAnimated = false
                    )
                )
                Result.success(Unit)
            } catch (e: Exception) {
                savedFile?.delete()
                Result.failure(e)
            }
        }

    private suspend fun createTrayFile(packId: String, sourceIds: List<Long>): File {
        val firstPath = if (sourceIds.isEmpty()) null else {
            val byId = dao.getUnassignedStickersSync().associateBy { it.id }
            byId[sourceIds.first()]?.filePath
        }
        val bitmap = firstPath?.let { ImageUtils.loadBitmapFromFile(it) }
        return if (bitmap != null) {
            ImageUtils.createTrayIcon(context, bitmap, packId)
        } else {
            createDefaultTrayIcon(packId)
        }
    }

    private fun createDefaultTrayIcon(packId: String): File {
        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint().apply {
            color = 0xFF25D366.toInt()
            isAntiAlias = true
        }
        canvas.drawCircle(48f, 48f, 44f, paint)
        return ImageUtils.createTrayIcon(context, bitmap, packId)
    }

    // --- Export to WhatsApp (spec 009) ---

    /** RF-1: reloads the pack and evaluates its current data and files; null when it no longer exists. */
    override suspend fun assessPack(packId: String): PackExportAssessment? = withContext(Dispatchers.IO) {
        dao.getPackWithStickersSync(packId)?.let { assessPackForExport(it, assetInspector::inspect) }
    }

    /** Current evaluation of every pack, each one read again from storage. */
    override suspend fun assessAllPacks(): List<PackExportAssessment> = withContext(Dispatchers.IO) {
        dao.getAllPacksWithStickersSync().map { assessPackForExport(it, assetInspector::inspect) }
    }

    companion object {
        @Volatile
        private var INSTANCE: StickerPackRepository? = null

        fun getInstance(context: Context): StickerPackRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: StickerPackRepository(
                    context.applicationContext,
                    WhatStickerDatabase.getInstance(context)
                ).also { INSTANCE = it }
            }
    }
}
