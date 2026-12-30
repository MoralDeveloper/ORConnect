package com.example.aichat.data.chat

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever

@RunWith(RobolectricTestRunner::class)
class MediaPreviewTest {

    private val resolver = RuntimeEnvironment.getApplication().contentResolver

    @Before
    fun setUp() {
        ShadowMediaMetadataRetriever.reset()
    }

    @After
    fun tearDown() {
        ShadowMediaMetadataRetriever.reset()
    }

    @Test
    fun videoFramePositionIsConvertedToMicroseconds() {
        val path = "/video.mp4"
        ShadowMediaMetadataRetriever.addFrame(path, 1_234_000L, solidBitmap(Color.BLUE))

        val frame = resolver.loadVideoFrame(Uri.parse("file://$path"), 1234L)

        assertNotNull(frame)
        assertEquals(Color.BLUE, frame!!.getPixel(0, 0))
    }

    @Test
    fun videoFramePositionIsClampedBeforeConversion() {
        val path = "/video.mp4"
        val maximumMicros = Long.MAX_VALUE / 1000L * 1000L
        ShadowMediaMetadataRetriever.addFrame(path, 0L, solidBitmap(Color.RED))
        ShadowMediaMetadataRetriever.addFrame(path, maximumMicros, solidBitmap(Color.BLUE))
        val uri = Uri.parse("file://$path")

        val first = resolver.loadVideoFrame(uri, -1L)
        val last = resolver.loadVideoFrame(uri, Long.MAX_VALUE)

        assertNotNull(first)
        assertNotNull(last)
        assertEquals(Color.RED, first!!.getPixel(0, 0))
        assertEquals(Color.BLUE, last!!.getPixel(0, 0))
    }

    @Test
    fun videoFrameSupportsNonFileUriDataSources() {
        val uri = Uri.parse("https://example.com/video.mp4")
        ShadowMediaMetadataRetriever.addFrame(uri.toString(), 5000L, solidBitmap(Color.GREEN))

        val frame = resolver.loadVideoFrame(uri, 5L)

        assertNotNull(frame)
        assertEquals(Color.GREEN, frame!!.getPixel(0, 0))
    }

    @Test
    @Config(sdk = [26])
    fun boundedVideoFrameIsNotDecodedBeforeScaledExtractionApi() {
        val path = "/video.mp4"
        ShadowMediaMetadataRetriever.addFrame(path, 0L, solidBitmap(Color.BLUE))

        val frame = resolver.loadVideoFrame(
            Uri.parse("file://$path"),
            0L,
            96,
            54,
        )

        assertNull(frame)
    }

    @Test
    fun missingVideoFrameReturnsNull() {
        assertNull(resolver.loadVideoFrame(Uri.parse("file:///missing.mp4"), 0L))
    }

    @Test
    fun videoPreviewFallsBackToFrameZero() {
        val path = "/preview.mp4"
        ShadowMediaMetadataRetriever.addFrame(path, 0L, solidBitmap(Color.MAGENTA))

        val frame = resolver.loadVideoPreview(Uri.parse("file://$path"))

        assertNotNull(frame)
        assertEquals(Color.MAGENTA, frame!!.getPixel(0, 0))
    }

    private fun solidBitmap(color: Int) =
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }
}
