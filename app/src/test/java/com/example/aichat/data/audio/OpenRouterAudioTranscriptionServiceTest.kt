package com.example.aichat.data.audio

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OpenRouterAudioTranscriptionServiceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private lateinit var service: OpenRouterAudioTranscriptionService

    @Before
    fun startServer() {
        server.start()
        service = OpenRouterAudioTranscriptionService(
            client = OkHttpClient(),
            endpoint = server.url("/api/v1/audio/transcriptions").toString(),
        )
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun transcribeSendsTheExactMultipartRequestWithAuthentication() {
        server.enqueue(jsonResponse(200, """{"text":"done"}"""))
        val audioBytes = byteArrayOf(0, 1, 2, 3, 0x7f, 0x80.toByte(), 0xff.toByte(), 13, 10, 45, 45)
        val file = audioFile(audioBytes)

        runBlocking { service.transcribe("sk-test", "vendor/transcription", file) }

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/audio/transcriptions", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        val contentType = request.headers["Content-Type"].orEmpty()
        assertTrue(contentType.startsWith("multipart/form-data; boundary="))
        val parts = multipartParts(contentType, requireNotNull(request.body).toByteArray())
        assertEquals(2, parts.size)
        assertEquals("form-data; name=\"model\"", parts[0].headers["Content-Disposition"])
        assertEquals("vendor/transcription", String(parts[0].body, Charsets.UTF_8))
        assertEquals(
            "form-data; name=\"file\"; filename=\"original clip.m4a\"",
            parts[1].headers["Content-Disposition"],
        )
        assertEquals("audio/mp4", parts[1].headers["Content-Type"])
        assertArrayEquals(audioBytes, parts[1].body)
    }

    @Test
    fun transcribeDecodesTextAndIgnoresUnknownFields() {
        server.enqueue(
            jsonResponse(
                200,
                """{"text":"Hello from audio","duration":1.25,"unknown":{"ignored":true}}""",
            ),
        )

        val text = runBlocking {
            service.transcribe("sk-test", "vendor/transcription", audioFile(byteArrayOf(1, 2, 3)))
        }

        assertEquals("Hello from audio", text)
        server.takeRequest()
    }

    @Test
    fun transcribeReportsNonSuccessfulErrorDetail() {
        server.enqueue(jsonResponse(422, """{"error":{"message":"Audio\nformat rejected"}}"""))

        val failure = assertThrows(IOException::class.java) {
            runBlocking {
                service.transcribe("sk-test", "vendor/transcription", audioFile(byteArrayOf(1, 2, 3)))
            }
        }

        assertEquals("HTTP 422: Audio format rejected", failure.message)
        server.takeRequest()
    }

    @Test
    fun transcribeRejectsMalformedSuccessJson() {
        server.enqueue(jsonResponse(200, "{\"text\":"))

        val failure = assertThrows(IOException::class.java) {
            runBlocking {
                service.transcribe("sk-test", "vendor/transcription", audioFile(byteArrayOf(1, 2, 3)))
            }
        }

        assertEquals("Invalid transcription response", failure.message)
        server.takeRequest()
    }

    @Test
    fun cancellationInterruptsAnInFlightCall() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .headersDelay(10, TimeUnit.SECONDS)
                .body("""{"text":"late"}""")
                .build(),
        )
        val job = launch {
            service.transcribe("sk-test", "vendor/transcription", audioFile(byteArrayOf(1, 2, 3)))
        }
        checkNotNull(withContext(Dispatchers.IO) { server.takeRequest(5, TimeUnit.SECONDS) })

        withTimeout(2_000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
    }

    private fun audioFile(bytes: ByteArray) = folder.newFile("original clip.m4a").apply {
        writeBytes(bytes)
    }

    private fun jsonResponse(code: Int, body: String): MockResponse = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private fun multipartParts(contentType: String, body: ByteArray): List<MultipartPart> {
        val boundary = contentType.substringAfter("boundary=", "")
        require(boundary.isNotEmpty())
        return String(body, Charsets.ISO_8859_1)
            .split("--$boundary")
            .drop(1)
            .filterNot { it.startsWith("--") }
            .map { segment ->
                val part = segment.removePrefix("\r\n").removeSuffix("\r\n")
                val headerEnd = part.indexOf("\r\n\r\n")
                require(headerEnd >= 0)
                val headers = part.substring(0, headerEnd).split("\r\n").associate { line ->
                    line.substringBefore(':') to line.substringAfter(':').trim()
                }
                val content = part.substring(headerEnd + 4)
                MultipartPart(headers, content.toByteArray(Charsets.ISO_8859_1))
            }
    }

    private data class MultipartPart(
        val headers: Map<String, String>,
        val body: ByteArray,
    )
}
