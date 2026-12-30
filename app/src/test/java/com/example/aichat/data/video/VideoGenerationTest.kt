package com.example.aichat.data.video

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGenerationTest {

    @Test
    fun contentUrlAppendsContentAndTheFirstIndex() {
        assertEquals(
            "https://openrouter.ai/api/v1/videos/job_1/content?index=0",
            videoContentUrl("https://openrouter.ai/api/v1/videos/job_1"),
        )
        assertEquals(
            "https://openrouter.ai/api/v1/videos/job_1/content?index=0",
            videoContentUrl("https://openrouter.ai/api/v1/videos/job_1/"),
        )
    }

    @Test
    fun statusSerialValuesMatchTheWireValues() {
        VideoJobStatus.entries.forEach { status ->
            assertEquals("\"${status.name}\"", Json.encodeToString(VideoJobStatus.serializer(), status))
        }
    }

    @Test
    fun defaultTrustAllowsOnlyHttpsOpenRouterHosts() {
        assertTrue(VideoUrlTrust.OpenRouter.allows("https://openrouter.ai/api/v1/videos".toHttpUrl()))
        assertTrue(VideoUrlTrust.OpenRouter.allows("https://eu.openrouter.ai/api/v1/videos".toHttpUrl()))
        assertFalse(VideoUrlTrust.OpenRouter.allows("http://openrouter.ai/api/v1/videos".toHttpUrl()))
        assertFalse(VideoUrlTrust.OpenRouter.allows("https://openrouter.ai.example/api/v1/videos".toHttpUrl()))
        assertFalse(VideoUrlTrust.OpenRouter.allows("https://example.com/openrouter.ai".toHttpUrl()))
        assertFalse(VideoUrlTrust.OpenRouter.allows("https://openrouter.ai@example.com/video".toHttpUrl()))
        assertFalse(VideoUrlTrust.OpenRouter.allows("https://user@openrouter.ai/video".toHttpUrl()))
    }

    @Test
    fun loopbackTrustIsLimitedToLocalHosts() {
        assertTrue(VideoUrlTrust.Localhost.allows("http://localhost:1234/videos".toHttpUrl()))
        assertTrue(VideoUrlTrust.Localhost.allows("http://127.0.0.1:1234/videos".toHttpUrl()))
        assertFalse(VideoUrlTrust.Localhost.allows("http://example.com/videos".toHttpUrl()))
        assertThrows(IllegalArgumentException::class.java) {
            "ftp://localhost/videos".toHttpUrl()
        }
    }
}
