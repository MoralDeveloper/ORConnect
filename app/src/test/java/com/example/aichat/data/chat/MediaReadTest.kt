package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class MediaReadTest {

    @Test
    fun eachSupportedImageTypeKeepsItsOwnLabel() {
        listOf("image/png", "image/jpeg", "image/webp", "image/gif").forEach { type ->
            assertEquals(type, mediaLabel(type))
        }
    }

    @Test
    fun eachSupportedVideoTypeKeepsItsOwnLabel() {
        listOf("video/mp4", "video/mpeg", "video/mov", "video/webm").forEach { type ->
            assertEquals(type, mediaLabel(type))
        }
    }

    @Test
    fun quickTimeMovieIsSentAsVideoMov() {
        assertEquals("video/mov", mediaLabel("video/quicktime"))
    }

    @Test
    fun eachSupportedAudioTypeIsSentWithItsLabel() {
        assertEquals("audio/wav", mediaLabel("audio/wav"))
        assertEquals("audio/mpeg", mediaLabel("audio/mpeg"))
    }

    @Test
    fun aWaveFileReportedAsXWavIsSentAsAudioWav() {
        assertEquals("audio/wav", mediaLabel("audio/x-wav"))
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
            assertEquals(type, mediaLabel(type))
        }
    }

    @Test
    fun anUnsupportedOrMissingTypeHasNoLabel() {
        assertNull(mediaLabel("image/heic"))
        assertNull(mediaLabel("video/3gpp"))
        assertNull(mediaLabel("audio/ogg"))
        assertNull(mediaLabel("application/zip"))
        assertNull(mediaLabel(null))
    }

    @Test
    fun eachLabelIsOfTheKindOfItsItem() {
        assertEquals(MediaKind.Picture, mediaKindOf("image/png"))
        assertEquals(MediaKind.Video, mediaKindOf("video/mp4"))
        assertEquals(MediaKind.Audio, mediaKindOf("audio/wav"))
        assertEquals(MediaKind.File, mediaKindOf("application/pdf"))
        assertEquals(MediaKind.File, mediaKindOf("text/csv"))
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
