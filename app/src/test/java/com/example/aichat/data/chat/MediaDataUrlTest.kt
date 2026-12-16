package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class MediaDataUrlTest {

    @Test
    fun aSupportedImageIsEncodedWithItsRealMimeType() {
        val url = mediaDataUrl("image/webp", byteArrayOf(1, 2, 3))

        assertEquals("data:image/webp;base64,AQID", url)
    }

    @Test
    fun eachSupportedImageTypeKeepsItsOwnLabel() {
        listOf("image/png", "image/jpeg", "image/gif").forEach { type ->
            assertEquals("data:$type;base64,AQID", mediaDataUrl(type, byteArrayOf(1, 2, 3)))
        }
    }

    @Test
    fun eachSupportedVideoTypeKeepsItsOwnLabel() {
        listOf("video/mp4", "video/mpeg", "video/mov", "video/webm").forEach { type ->
            assertEquals("data:$type;base64,AQID", mediaDataUrl(type, byteArrayOf(1, 2, 3)))
        }
    }

    @Test
    fun quickTimeMovieIsSentAsVideoMov() {
        assertEquals("data:video/mov;base64,AQID", mediaDataUrl("video/quicktime", byteArrayOf(1, 2, 3)))
    }

    @Test
    fun eachSupportedAudioTypeIsSentWithItsLabel() {
        assertEquals("data:audio/wav;base64,AQID", mediaDataUrl("audio/wav", byteArrayOf(1, 2, 3)))
        assertEquals("data:audio/mpeg;base64,AQID", mediaDataUrl("audio/mpeg", byteArrayOf(1, 2, 3)))
    }

    @Test
    fun aWaveFileReportedAsXWavIsSentAsAudioWav() {
        assertEquals("data:audio/wav;base64,AQID", mediaDataUrl("audio/x-wav", byteArrayOf(1, 2, 3)))
    }

    @Test
    fun eachSupportedDocumentTypeKeepsItsOwnLabel() {
        listOf(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "text/plain",
            "text/markdown",
            "text/csv",
            "text/html",
            "application/json",
            "application/x-ndjson",
        ).forEach { type ->
            assertEquals("data:$type;base64,AQID", mediaDataUrl(type, byteArrayOf(1, 2, 3)))
        }
    }

    @Test
    fun anUnsupportedOrMissingTypeIsNotEncoded() {
        assertNull(mediaDataUrl("image/heic", byteArrayOf(1)))
        assertNull(mediaDataUrl("video/3gpp", byteArrayOf(1)))
        assertNull(mediaDataUrl("audio/ogg", byteArrayOf(1)))
        assertNull(mediaDataUrl("application/zip", byteArrayOf(1)))
        assertNull(mediaDataUrl(null, byteArrayOf(1)))
    }

    @Test
    fun aVideoDataUrlIsToldApartFromAPicture() {
        assertTrue(isVideoDataUrl("data:video/mp4;base64,AQID"))
        assertFalse(isVideoDataUrl("data:image/png;base64,AQID"))
    }

    @Test
    fun anAudioDataUrlIsToldApartFromAPictureAndAVideo() {
        assertTrue(isAudioDataUrl("data:audio/wav;base64,AQID"))
        assertFalse(isAudioDataUrl("data:video/mp4;base64,AQID"))
        assertFalse(isAudioDataUrl("data:image/png;base64,AQID"))
    }

    @Test
    fun aDocumentDataUrlIsToldApartFromAPictureVideoAndAudio() {
        assertTrue(isFileDataUrl("data:application/pdf;base64,AQID"))
        assertTrue(isFileDataUrl("data:text/csv;base64,AQID"))
        assertFalse(isFileDataUrl("data:image/png;base64,AQID"))
        assertFalse(isFileDataUrl("data:video/mp4;base64,AQID"))
        assertFalse(isFileDataUrl("data:audio/wav;base64,AQID"))
    }

    @Test
    fun aStreamNoLongerThanTheLimitIsReadWhole() {
        val bytes = ByteArray(10) { it.toByte() }

        assertEquals(bytes.toList(), ByteArrayInputStream(bytes).readUpTo(limit = 10).toList())
        assertEquals(bytes.toList(), ByteArrayInputStream(bytes).readUpTo(limit = 64).toList())
    }

    @Test
    fun aStreamLongerThanTheLimitIsFoundToBeOverIt() {
        val bytes = ByteArray(100_000)

        assertTrue(ByteArrayInputStream(bytes).readUpTo(limit = 10).size > 10)
    }
}
