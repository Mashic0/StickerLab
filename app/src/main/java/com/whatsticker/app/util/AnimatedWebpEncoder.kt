package com.whatsticker.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import java.io.File

interface AnimatedWebpWriter {
    fun encode(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        frameDurationMs: Long,
        quality: Int
    ): ByteArray?

    fun encode(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        frameDurationsMs: List<Long>,
        quality: Int
    ): ByteArray? = frameDurationsMs.firstOrNull()?.let { firstDuration ->
        if (frameDurationsMs.all { it == firstDuration }) {
            encode(frames, width, height, firstDuration, quality)
        } else {
            null
        }
    }

    fun encodeCompressed(
        frames: List<ByteArray>,
        width: Int,
        height: Int,
        frameDurationMs: Long,
        quality: Int
    ): ByteArray?

    fun encodeCompressed(
        frames: List<ByteArray>,
        width: Int,
        height: Int,
        frameDurationsMs: List<Long>,
        quality: Int
    ): ByteArray? = frameDurationsMs.firstOrNull()?.let { firstDuration ->
        if (frameDurationsMs.all { it == firstDuration }) {
            encodeCompressed(frames, width, height, firstDuration, quality)
        } else {
            null
        }
    }
}

sealed interface OptimizedWebpEncodingResult {
    data class Success(val bytes: ByteArray, val quality: Int) : OptimizedWebpEncodingResult
    data object ExceedsLimit : OptimizedWebpEncodingResult
    data object TimedOut : OptimizedWebpEncodingResult
    data object Failure : OptimizedWebpEncodingResult
}

/** Text shown when the quality ladder did not produce bytes; null when it did. */
fun optimizedEncodingFailureMessage(result: OptimizedWebpEncodingResult): String? = when (result) {
    is OptimizedWebpEncodingResult.Success -> null
    OptimizedWebpEncodingResult.ExceedsLimit,
    OptimizedWebpEncodingResult.Failure -> "No se pudo generar el GIF (máximo 500 KB)"
    OptimizedWebpEncodingResult.TimedOut -> "Tiempo de procesamiento excedido"
}

/** Reads the frame size from the headers only, so no Bitmap is allocated for the probe. */
private fun decodeFrameDimensions(frame: ByteArray): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(frame, 0, frame.size, options)
    return if (options.outWidth > 0 && options.outHeight > 0) {
        options.outWidth to options.outHeight
    } else {
        null
    }
}

class AnimatedWebpEncoder(
    private val maxSizeBytes: Int = MAX_ANIMATED_STICKER_SIZE_BYTES,
    private val writer: AnimatedWebpWriter,
    private val frameDimensions: (ByteArray) -> Pair<Int, Int>? = ::decodeFrameDimensions
) {
    fun encode(frames: List<Bitmap>, frameDurationMs: Long): ByteArray? =
        encode(frames, List(frames.size) { frameDurationMs })

    fun encode(frames: List<Bitmap>, frameDurationsMs: List<Long>): ByteArray? {
        if (!areFrameDurationsValid(frames.size, frameDurationsMs)) return null

        return encodeDecodedOptimized(
            frames = frames,
            frameDurationsMs = frameDurationsMs,
            recycleFrames = false
        ).let { result -> (result as? OptimizedWebpEncodingResult.Success)?.bytes }
    }

    fun encodeCompressed(frames: List<ByteArray>, frameDurationMs: Long): ByteArray? =
        encodeCompressed(frames, List(frames.size) { frameDurationMs })

    fun encodeCompressed(frames: List<ByteArray>, frameDurationsMs: List<Long>): ByteArray? =
        encodeCompressedOptimized(frames, frameDurationsMs).let { result ->
            (result as? OptimizedWebpEncodingResult.Success)?.bytes
        }

    fun encodeCompressedOptimized(
        frames: List<ByteArray>,
        frameDurationMs: Long,
        timeBudgetMs: Long = ANIMATED_WEBP_TIME_BUDGET_MS,
        currentTimeMs: () -> Long = android.os.SystemClock::elapsedRealtime,
        isCancelled: () -> Boolean = { false }
    ): OptimizedWebpEncodingResult = encodeCompressedOptimized(
        frames = frames,
        frameDurationsMs = List(frames.size) { frameDurationMs },
        timeBudgetMs = timeBudgetMs,
        currentTimeMs = currentTimeMs,
        isCancelled = isCancelled
    )

    fun encodeCompressedOptimized(
        frames: List<ByteArray>,
        frameDurationsMs: List<Long>,
        timeBudgetMs: Long = ANIMATED_WEBP_TIME_BUDGET_MS,
        currentTimeMs: () -> Long = android.os.SystemClock::elapsedRealtime,
        isCancelled: () -> Boolean = { false }
    ): OptimizedWebpEncodingResult {
        if (!areFrameDurationsValid(frames.size, frameDurationsMs)) {
            return OptimizedWebpEncodingResult.Failure
        }

        return try {
            // The writer decodes one frame at a time, so the ladder keeps a single Bitmap alive.
            val dimensions = frameDimensions(frames.first())
                ?: return OptimizedWebpEncodingResult.Failure
            val (width, height) = dimensions
            if (width <= 0 || height <= 0) return OptimizedWebpEncodingResult.Failure

            val encodedByQuality = linkedMapOf<Int, ByteArray?>()
            val selection = evaluateOptimizedQualityWithBudget(
                maxSizeBytes = maxSizeBytes,
                timeBudgetMs = timeBudgetMs,
                currentTimeMs = currentTimeMs
            ) { quality ->
                if (isCancelled()) return@evaluateOptimizedQualityWithBudget null
                val encoded = writer.encodeCompressed(
                    frames,
                    width,
                    height,
                    frameDurationsMs,
                    quality
                )
                encodedByQuality[quality] = encoded
                encoded?.size
            }

            when (selection) {
                is QualitySelectionResult.Success -> {
                    val bytes = encodedByQuality[selection.quality]
                    if (bytes == null) {
                        OptimizedWebpEncodingResult.Failure
                    } else {
                        OptimizedWebpEncodingResult.Success(bytes, selection.quality)
                    }
                }
                is QualitySelectionResult.ExceedsLimit -> OptimizedWebpEncodingResult.ExceedsLimit
                QualitySelectionResult.TimedOut -> OptimizedWebpEncodingResult.TimedOut
                QualitySelectionResult.Failure -> OptimizedWebpEncodingResult.Failure
            }
        } catch (_: Throwable) {
            // An OutOfMemoryError or a codec crash must end in the controlled failure path.
            OptimizedWebpEncodingResult.Failure
        }
    }

    private fun encodeDecodedOptimized(
        frames: List<Bitmap>,
        frameDurationsMs: List<Long>,
        recycleFrames: Boolean,
        timeBudgetMs: Long = ANIMATED_WEBP_TIME_BUDGET_MS,
        currentTimeMs: () -> Long = android.os.SystemClock::elapsedRealtime,
        isCancelled: () -> Boolean = { false }
    ): OptimizedWebpEncodingResult {
        if (!areFrameDurationsValid(frames.size, frameDurationsMs)) {
            return OptimizedWebpEncodingResult.Failure
        }
        return try {
            val width = frames.first().width
            val height = frames.first().height
            if (width <= 0 || height <= 0 ||
                frames.any { it.width != width || it.height != height }
            ) {
                return OptimizedWebpEncodingResult.Failure
            }

            val encodedByQuality = linkedMapOf<Int, ByteArray?>()
            val selection = evaluateOptimizedQualityWithBudget(
                maxSizeBytes = maxSizeBytes,
                timeBudgetMs = timeBudgetMs,
                currentTimeMs = currentTimeMs
            ) { quality ->
                if (isCancelled()) return@evaluateOptimizedQualityWithBudget null
                val encoded = writer.encode(frames, width, height, frameDurationsMs, quality)
                encodedByQuality[quality] = encoded
                encoded?.size
            }

            when (selection) {
                is QualitySelectionResult.Success -> {
                    val bytes = encodedByQuality[selection.quality]
                    if (bytes == null) {
                        OptimizedWebpEncodingResult.Failure
                    } else {
                        OptimizedWebpEncodingResult.Success(bytes, selection.quality)
                    }
                }
                is QualitySelectionResult.ExceedsLimit -> OptimizedWebpEncodingResult.ExceedsLimit
                QualitySelectionResult.TimedOut -> OptimizedWebpEncodingResult.TimedOut
                QualitySelectionResult.Failure -> OptimizedWebpEncodingResult.Failure
            }.also {
                if (recycleFrames) {
                    frames.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
                }
            }
        } catch (_: Throwable) {
            // An OutOfMemoryError or a codec crash must end in the controlled failure path.
            OptimizedWebpEncodingResult.Failure
        }
    }

    private fun areFrameDurationsValid(frameCount: Int, frameDurationsMs: List<Long>): Boolean =
        frameCount > 0 && frameDurationsMs.size == frameCount && frameDurationsMs.all { it > 0L }

    companion object {
        const val MAX_ANIMATED_STICKER_SIZE_BYTES = 500 * 1024
    }
}

class AureusAppsAnimatedWebpWriter(
    private val context: Context
) : AnimatedWebpWriter {
    override fun encode(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        frameDurationMs: Long,
        quality: Int
    ): ByteArray? = encode(frames, width, height, List(frames.size) { frameDurationMs }, quality)

    override fun encode(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        frameDurationsMs: List<Long>,
        quality: Int
    ): ByteArray? {
        val outputFile = File.createTempFile("animated_sticker_", ".webp", context.cacheDir)
        return try {
            val outputUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )

            val encoder = WebPAnimEncoder(
                context,
                width,
                height,
                WebPAnimEncoderOptions(
                    minimizeSize = true,
                    animParams = WebPMuxAnimParams(loopCount = 0)
                )
            )

            try {
                encoder.configure(
                    WebPConfig(
                        lossless = WebPConfig.COMPRESSION_LOSSY,
                        quality = quality.toFloat()
                    ),
                    WebPPreset.WEBP_PRESET_PICTURE
                )

                var timestampMs = 0L
                frames.forEachIndexed { index, frame ->
                    encoder.addFrame(timestampMs, frame)
                    timestampMs += frameDurationsMs[index]
                }

                encoder.assemble(timestampMs, outputUri)
            } finally {
                encoder.release()
            }

            if (outputFile.exists() && outputFile.length() > 0L) outputFile.readBytes() else null
        } catch (_: Throwable) {
            null
        } finally {
            outputFile.delete()
        }
    }

    override fun encodeCompressed(
        frames: List<ByteArray>,
        width: Int,
        height: Int,
        frameDurationMs: Long,
        quality: Int
    ): ByteArray? = encodeCompressed(
        frames,
        width,
        height,
        List(frames.size) { frameDurationMs },
        quality
    )

    override fun encodeCompressed(
        frames: List<ByteArray>,
        width: Int,
        height: Int,
        frameDurationsMs: List<Long>,
        quality: Int
    ): ByteArray? {
        val outputFile = File.createTempFile("animated_sticker_", ".webp", context.cacheDir)
        return try {
            val outputUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )

            val encoder = WebPAnimEncoder(
                context,
                width,
                height,
                WebPAnimEncoderOptions(
                    minimizeSize = true,
                    animParams = WebPMuxAnimParams(loopCount = 0)
                )
            )

            try {
                encoder.configure(
                    WebPConfig(
                        lossless = WebPConfig.COMPRESSION_LOSSY,
                        quality = quality.toFloat()
                    ),
                    WebPPreset.WEBP_PRESET_PICTURE
                )

                var timestampMs = 0L
                frames.forEachIndexed { index, frame ->
                    // One bitmap at a time: the ladder never keeps every decoded frame alive.
                    val bitmap = BitmapFactory.decodeByteArray(frame, 0, frame.size) ?: return null
                    try {
                        if (bitmap.width != width || bitmap.height != height) return null
                        encoder.addFrame(timestampMs, bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                    timestampMs += frameDurationsMs[index]
                }

                encoder.assemble(timestampMs, outputUri)
            } finally {
                encoder.release()
            }

            if (outputFile.exists() && outputFile.length() > 0L) outputFile.readBytes() else null
        } catch (_: Throwable) {
            null
        } finally {
            outputFile.delete()
        }
    }
}
