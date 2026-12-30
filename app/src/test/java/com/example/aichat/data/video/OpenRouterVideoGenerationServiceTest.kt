package com.example.aichat.data.video

import com.example.aichat.data.OpenRouterAttribution
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenRouterVideoGenerationServiceTest {

    private val server = MockWebServer()
    private lateinit var service: OpenRouterVideoGenerationService

    @Before
    fun startServer() {
        server.start()
        service = localService(server)
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun submitSendsTheExactJsonAndHeaders() {
        val pollingUrl = server.url("/poll/job_1").toString()
        server.enqueue(
            jsonResponse(
                202,
                """{"id":"job_1","polling_url":"$pollingUrl","status":"pending","unknown":"ignored"}""",
            ),
        )
        val parameters = linkedMapOf(
            "duration" to JsonPrimitive(8),
            "resolution" to JsonPrimitive("1080p"),
            "omitted" to JsonNull,
        )

        val job = runBlocking {
            service.submit(
                apiKey = "sk-test",
                request = VideoGenerationRequest("vendor/model", "A circle", parameters),
                idempotencyKey = "generation-1",
            )
        }

        assertEquals("job_1", job.id)
        assertEquals(pollingUrl, job.pollingUrl)
        assertEquals(VideoJobStatus.pending, job.status)
        assertNull(job.statusDetail)
        assertNull(job.progress)
        assertNull(job.error)
        assertTrue(job.unsignedUrls.isEmpty())
        assertTrue(job.urls.isEmpty())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/videos", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals("generation-1", request.headers["Idempotency-Key"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
        assertEquals(
            """{"model":"vendor/model","prompt":"A circle","duration":8,"resolution":"1080p"}""",
            requireNotNull(request.body).utf8(),
        )
    }

    @Test
    fun submitRejectsEveryStatusOtherThan202() {
        val pollingUrl = server.url("/poll/job_1").toString()
        server.enqueue(
            jsonResponse(
                200,
                """{"id":"job_1","polling_url":"$pollingUrl","status":"pending"}""",
            ),
        )

        val failure = assertThrows(IOException::class.java) {
            runBlocking {
                service.submit("sk-test", VideoGenerationRequest("vendor/model", "Prompt"), "generation-1")
            }
        }

        assertEquals("HTTP 200", failure.message)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun statusUsesTheAbsoluteServerProvidedPollingUrl() {
        val pollingServer = MockWebServer()
        pollingServer.start()
        try {
            val pollingUrl = pollingServer.url("/regional/poll?job=42").toString()
            pollingServer.enqueue(
                jsonResponse(
                    200,
                    """{"id":"job_42","polling_url":"$pollingUrl","status":"in_progress"}""",
                ),
            )

            val job = runBlocking { service.status("sk-test", pollingUrl) }

            assertEquals("job_42", job.id)
            val request = pollingServer.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/regional/poll", request.url.encodedPath)
            assertEquals("42", request.url.queryParameter("job"))
            assertEquals("Bearer sk-test", request.headers["Authorization"])
            assertEquals(0, server.requestCount)
        } finally {
            pollingServer.close()
        }
    }

    @Test
    fun statusParsesEveryJobStatusAndFractionalProgress() {
        VideoJobStatus.entries.forEachIndexed { index, status ->
            val pollingUrl = server.url("/poll/$index").toString()
            val progress = index + 0.25
            server.enqueue(
                jsonResponse(
                    200,
                    """{"id":"job_$index","polling_url":"$pollingUrl","status":"${status.name}","progress":$progress}""",
                ),
            )

            val job = runBlocking { service.status("sk-test", pollingUrl) }

            assertEquals(status, job.status)
            assertEquals(progress, job.progress)
            assertEquals("/poll/$index", server.takeRequest().url.encodedPath)
        }
    }

    @Test
    fun statusParsesDetailsErrorsAndBothUrlLists() {
        val pollingUrl = server.url("/poll/failed").toString()
        server.enqueue(
            jsonResponse(
                200,
                """{
                    "id":"job_failed",
                    "polling_url":"$pollingUrl",
                    "status":"failed",
                    "status_detail":"Encoder stopped",
                    "progress":87.5,
                    "error":"Invalid frames",
                    "unsigned_urls":["https://cdn.example/unsigned.mp4"],
                    "urls":["https://signed.example/video.mp4"],
                    "future_field":{"ignored":true}
                }""",
            ),
        )

        val job = runBlocking { service.status("sk-test", pollingUrl) }

        assertEquals("Encoder stopped", job.statusDetail)
        assertEquals(87.5, job.progress)
        assertEquals("Invalid frames", job.error)
        assertEquals(listOf("https://cdn.example/unsigned.mp4"), job.unsignedUrls)
        assertEquals(listOf("https://signed.example/video.mp4"), job.urls)
    }

    @Test
    fun downloadStreamsTheDerivedContentPathWithAuthentication() {
        val payload = "0123456789abcdef".repeat(8192)
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "video/mp4")
                .body(payload)
                .build(),
        )
        val pollingUrl = server.url("/videos/job_1").toString()
        val output = ByteArrayOutputStream()

        runBlocking { service.download("sk-test", videoContentUrl(pollingUrl), output) }

        assertArrayEquals(payload.encodeToByteArray(), output.toByteArray())
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/videos/job_1/content", request.url.encodedPath)
        assertEquals("0", request.url.queryParameter("index"))
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
    }

    @Test
    fun downloadRejectsPartialEmptyAndNonVideoResponses() {
        val responses = listOf(
            MockResponse.Builder().code(206).addHeader("Content-Type", "video/mp4").body("partial").build(),
            MockResponse.Builder().code(204).addHeader("Content-Type", "video/mp4").build(),
            MockResponse.Builder().code(200).addHeader("Content-Type", "video/mp4").body("").build(),
            jsonResponse(200, """{"error":"not a video"}"""),
        )
        responses.forEach { response ->
            server.enqueue(response)
            val output = ByteArrayOutputStream()

            assertThrows(IOException::class.java) {
                runBlocking {
                    service.download("sk-test", server.url("/videos/job/content?index=0").toString(), output)
                }
            }

            assertEquals(0, output.size())
            server.takeRequest()
        }
    }

    @Test
    fun cancellingStatusInterruptsAStalledResponse() = runBlocking {
        val pollingUrl = server.url("/poll/stalled").toString()
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .headersDelay(5, TimeUnit.SECONDS)
                .body("""{"id":"job","polling_url":"$pollingUrl","status":"pending"}""")
                .build(),
        )
        val pending = async(Dispatchers.IO) { service.status("sk-test", pollingUrl) }
        server.takeRequest()

        pending.cancel()

        withTimeout(2_000) { pending.join() }
        assertTrue(pending.isCancelled)
    }

    @Test
    fun cancellingDownloadInterruptsAStalledBody() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "video/mp4")
                .body(Buffer().write(ByteArray(256 * 1024)))
                .throttleBody(1024, 1, TimeUnit.SECONDS)
                .build(),
        )
        val output = ByteArrayOutputStream()
        val pending = async(Dispatchers.IO) {
            service.download("sk-test", server.url("/videos/job/content?index=0").toString(), output)
        }
        server.takeRequest()
        delay(100)

        pending.cancel()

        withTimeout(2_000) { pending.join() }
        assertTrue(pending.isCancelled)
    }

    @Test
    fun malformedJobResponsesThrowIOException() {
        val pollingUrl = server.url("/poll/bad").toString()
        server.enqueue(jsonResponse(200, "not-json"))

        assertThrows(IOException::class.java) {
            runBlocking { service.status("sk-test", pollingUrl) }
        }
        server.takeRequest()
        server.enqueue(jsonResponse(200, """{"id":"missing_fields"}"""))

        assertThrows(IOException::class.java) {
            runBlocking { service.status("sk-test", pollingUrl) }
        }
        server.takeRequest()
    }

    @Test
    fun downloadErrorsHaveSafeDetailAndDoNotWriteOutput() {
        server.enqueue(
            jsonResponse(429, """{"error":{"message":"Generation\nfailed"}}"""),
        )
        val output = ByteArrayOutputStream()

        val failure = assertThrows(IOException::class.java) {
            runBlocking {
                service.download("sk-test", server.url("/videos/job/content?index=0").toString(), output)
            }
        }

        assertEquals("HTTP 429: Generation failed", failure.message)
        assertFalse(failure.message.orEmpty().contains("sk-test"))
        assertEquals(0, output.size())
        assertEquals("Bearer sk-test", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun defaultTrustRejectsLoopbackBeforeSendingCredentials() {
        val defaultService = OpenRouterVideoGenerationService(
            client = OkHttpClient(),
            baseUrl = server.url("/api/v1").toString(),
        )

        assertThrows(IOException::class.java) {
            runBlocking { defaultService.status("sk-test", server.url("/poll").toString()) }
        }
        assertThrows(IOException::class.java) {
            runBlocking {
                defaultService.download("sk-test", server.url("/content").toString(), ByteArrayOutputStream())
            }
        }

        assertEquals(0, server.requestCount)
    }

    @Test
    fun authenticatedRedirectsAreNotFollowed() {
        val redirectTarget = MockWebServer()
        redirectTarget.start()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", redirectTarget.url("/stolen").toString())
                    .build(),
            )
            val output = ByteArrayOutputStream()

            val failure = assertThrows(IOException::class.java) {
                runBlocking { service.download("sk-test", server.url("/content").toString(), output) }
            }

            assertEquals("HTTP 302", failure.message)
            assertEquals("Bearer sk-test", server.takeRequest().headers["Authorization"])
            assertEquals(0, redirectTarget.requestCount)
            assertEquals(0, output.size())
        } finally {
            redirectTarget.close()
        }
    }

    private fun localService(server: MockWebServer) = OpenRouterVideoGenerationService(
        client = OkHttpClient(),
        baseUrl = server.url("/api/v1").toString(),
        urlTrust = VideoUrlTrust.Localhost,
    )

    private fun jsonResponse(code: Int, body: String): MockResponse = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()
}
