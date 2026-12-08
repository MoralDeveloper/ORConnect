package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageDataUrlTest {

    @Test
    fun aSupportedImageIsEncodedWithItsRealMimeType() {
        val url = imageDataUrl("image/webp", byteArrayOf(1, 2, 3))

        assertEquals("data:image/webp;base64,AQID", url)
    }

    @Test
    fun eachSupportedImageTypeKeepsItsOwnLabel() {
        listOf("image/png", "image/jpeg", "image/gif").forEach { type ->
            assertEquals("data:$type;base64,AQID", imageDataUrl(type, byteArrayOf(1, 2, 3)))
        }
    }

    @Test
    fun anUnsupportedOrMissingTypeIsNotEncoded() {
        assertNull(imageDataUrl("video/mp4", byteArrayOf(1)))
        assertNull(imageDataUrl("image/heic", byteArrayOf(1)))
        assertNull(imageDataUrl(null, byteArrayOf(1)))
    }
}
