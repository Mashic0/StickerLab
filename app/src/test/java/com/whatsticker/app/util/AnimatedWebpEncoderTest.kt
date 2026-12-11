package com.whatsticker.app.util

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the compressed encoding ladder: every quality attempt must go through the
 * writer's compressed path (which decodes one frame at a time) instead of holding every frame
 * decoded for the whole ladder, and any [Throwable] must end in the controlled failure result.
 */
class AnimatedWebpEncoderTest {

    private class FakeWriter(
        private val sizeAtQuality: (Int) -> Int? = { 1_000 }
    ) : AnimatedWebpWriter {
        val encodedQualities = mutableListOf<Int>()
        var bitmapEncodeCalls = 0

        override fun encode(
            frames: List<Bitmap>,
            width: Int,
            height: Int,
            frameDurationMs: Long,
            quality: Int
        ): ByteArray? {
            bitmapEncodeCalls++
            return null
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
            encodedQualities += quality
            val size = sizeAtQuality(quality) ?: return null
            return ByteArray(size)
        }
    }

    private fun encoder(
        writer: AnimatedWebpWriter,
        dimensions: (ByteArray) -> Pair<Int, Int>? = { 512 to 512 }
    ): AnimatedWebpEncoder = AnimatedWebpEncoder(writer = writer, frameDimensions = dimensions)

    private fun AnimatedWebpEncoder.encodeTestFrames(
        qualityBudgetMs: Long = 60_000L
    ): OptimizedWebpEncodingResult = encodeCompressedOptimized(
        frames = List(3) { ByteArray(16) { it.toByte() } },
        frameDurationsMs = List(3) { 77L },
        timeBudgetMs = qualityBudgetMs,
        currentTimeMs = { 0L },
        isCancelled = { false }
    )

    @Test
    fun compressedLadder_encodesThroughWriterPerAttemptWithoutDecodingAllFrames() {
        val writer = FakeWriter { quality -> if (quality == 60) 300 * 1024 else 450 * 1024 }

        val result = encoder(writer).encodeTestFrames()

        assertTrue(result is OptimizedWebpEncodingResult.Success)
        assertEquals(90, (result as OptimizedWebpEncodingResult.Success).quality)
        assertEquals(450 * 1024, result.bytes.size)
        assertEquals(listOf(60, 90), writer.encodedQualities)
        assertEquals(0, writer.bitmapEncodeCalls)
    }

    @Test
    fun oversizedFrames_descendWithoutUsingSkippedQualities() {
        val writer = FakeWriter { quality ->
            when (quality) {
                60 -> 600 * 1024
                50 -> 550 * 1024
                40 -> 520 * 1024
                30 -> 510 * 1024
                else -> 1_000
            }
        }

        val result = encoder(writer).encodeTestFrames()

        assertEquals(OptimizedWebpEncodingResult.ExceedsLimit, result)
        assertEquals(listOf(60, 50, 40, 30), writer.encodedQualities)
        assertEquals(0, writer.bitmapEncodeCalls)
    }

    @Test
    fun outOfMemoryDuringEncoding_isReportedAsFailure() {
        val writer = FakeWriter { throw OutOfMemoryError("decode failed") }

        val result = encoder(writer).encodeTestFrames()

        assertEquals(OptimizedWebpEncodingResult.Failure, result)
    }

    @Test
    fun outOfMemoryWhileProbingDimensions_isReportedAsFailure() {
        val writer = FakeWriter()

        val result = encoder(writer) { throw OutOfMemoryError("probe failed") }.encodeTestFrames()

        assertEquals(OptimizedWebpEncodingResult.Failure, result)
        assertTrue(writer.encodedQualities.isEmpty())
    }

    @Test
    fun unknownDimensions_areReportedAsFailureWithoutEncoding() {
        val writer = FakeWriter()

        val result = encoder(writer) { null }.encodeTestFrames()

        assertEquals(OptimizedWebpEncodingResult.Failure, result)
        assertTrue(writer.encodedQualities.isEmpty())
    }
}
