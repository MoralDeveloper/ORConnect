package com.example.aichat.data.image

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenRouterImageGenerationServiceTest {

    private val server = MockWebServer()
    private lateinit var service: OpenRouterImageGenerationService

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
    fun generateSendsTheExactJsonPathAndHeaders() {
        server.enqueue(jsonResponse(200, successfulResponse("aGVsbG8=")))

        val results = runBlocking {
            service.generate(
                "sk-test",
                ImageGenerationRequest(
                    "vendor/model",
                    "A circle",
                    linkedMapOf(
                        "size" to JsonPrimitive("1024x1024"),
                        "omitted" to JsonNull,
                    ),
                ),
            )
        }

        assertEquals(listOf(ImageGenerationResult("data:image/png;base64,aGVsbG8=")), results)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/images", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
        assertEquals(
            """{"model":"vendor/model","prompt":"A circle","size":"1024x1024","response_format":"b64_json","stream":false}""",
            requireNotNull(request.body).utf8(),
        )
    }

    @Test
    fun generateForcesClientManagedParameters() {
        server.enqueue(jsonResponse(200, successfulResponse("aGVsbG8=")))

        runBlocking {
            service.generate(
                "sk-test",
                ImageGenerationRequest(
                    "vendor/model",
                    "Original prompt",
                    linkedMapOf(
                        "response_format" to JsonPrimitive("url"),
                        "quality" to JsonPrimitive("high"),
                        "stream" to JsonPrimitive(true),
                        "model" to JsonPrimitive("other/model"),
                        "prompt" to JsonPrimitive("Other prompt"),
                    ),
                ),
            )
        }

        assertEquals(
            """{"model":"vendor/model","prompt":"Original prompt","quality":"high","response_format":"b64_json","stream":false}""",
            requireNotNull(server.takeRequest().body).utf8(),
        )
    }

    @Test
    fun generatePreservesMultipleImagesAndMediaTypes() {
        server.enqueue(
            jsonResponse(
                200,
                """{
                    "created":123,
                    "data":[
                        {"b64_json":"first","media_type":"IMAGE/JPEG","unknown":"ignored"},
                        {"b64_json":"second"},
                        {"b64_json":"third","media_type":"image/webp","url":"https://example.com/ignored"}
                    ],
                    "unknown":{"ignored":true}
                }""",
            ),
        )

        val results = runBlocking {
            service.generate("sk-test", ImageGenerationRequest("vendor/model", "Three images"))
        }

        assertEquals(
            listOf(
                ImageGenerationResult("data:image/jpeg;base64,first"),
                ImageGenerationResult("data:image/png;base64,second"),
                ImageGenerationResult("data:image/webp;base64,third"),
            ),
            results,
        )
    }

    @Test
    fun generateSanitizesAndBoundsErrorDetails() {
        val detail = "Generation\nfailed " + "x".repeat(400)
        server.enqueue(jsonResponse(429, """{"error":{"message":${JsonPrimitive(detail)}}}"""))

        val failure = assertThrows(IOException::class.java) {
            runBlocking {
                service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
            }
        }

        val sanitized = detail.replace(Regex("\\p{Cntrl}+"), " ").trim().take(300)
        assertEquals("HTTP 429: $sanitized", failure.message)
        assertFalse(failure.message.orEmpty().contains('\n'))
        assertTrue(failure.message.orEmpty().length <= 310)
        server.takeRequest()
    }

    @Test
    fun generateRejectsNon200SuccessAndUnstructuredErrors() {
        server.enqueue(jsonResponse(201, successfulResponse("aGVsbG8=")))

        val successFailure = assertThrows(IOException::class.java) {
            runBlocking {
                service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
            }
        }

        assertEquals("HTTP 201", successFailure.message)
        server.takeRequest()
        server.enqueue(jsonResponse(500, "not-json"))

        val errorFailure = assertThrows(IOException::class.java) {
            runBlocking {
                service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
            }
        }

        assertEquals("HTTP 500", errorFailure.message)
        server.takeRequest()
    }

    @Test
    fun generateRejectsMalformedAndInvalidSuccessResponses() {
        val responses = listOf(
            "not-json",
            """{"created":123,"data":{}}""",
            """{"data":[{"b64_json":"aGVsbG8="}]}""",
            """{"created":123}""",
        )

        responses.forEach { body ->
            server.enqueue(jsonResponse(200, body))

            assertThrows(IOException::class.java) {
                runBlocking {
                    service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
                }
            }

            server.takeRequest()
        }
    }

    @Test
    fun generateRejectsEmptyBlankAndUrlOnlyImages() {
        val responses = listOf(
            """{"created":123,"data":[]}""",
            """{"created":123,"data":[{}]}""",
            """{"created":123,"data":[{"b64_json":"  "}]}""",
            """{"created":123,"data":[{"url":"https://example.com/image.png"}]}""",
            """{"created":123,"data":[{"b64_json":"first"},{"url":"https://example.com/image.png"}]}""",
        )

        responses.forEach { body ->
            server.enqueue(jsonResponse(200, body))

            assertThrows(IOException::class.java) {
                runBlocking {
                    service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
                }
            }

            server.takeRequest()
        }
    }

    @Test
    fun generateRejectsUnsafeMediaTypes() {
        val mediaTypes = listOf("text/plain", "", "image/png; charset=binary", "image/png\r\nX-Test: value")

        mediaTypes.forEach { mediaType ->
            val encodedMediaType = mediaType.replace("\r", "\\r").replace("\n", "\\n")
            server.enqueue(
                jsonResponse(
                    200,
                    """{"created":123,"data":[{"b64_json":"aGVsbG8=","media_type":"$encodedMediaType"}]}""",
                ),
            )

            assertThrows(IOException::class.java) {
                runBlocking {
                    service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
                }
            }

            server.takeRequest()
        }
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

            val failure = assertThrows(IOException::class.java) {
                runBlocking {
                    service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
                }
            }

            assertEquals("HTTP 302", failure.message)
            assertEquals("Bearer sk-test", server.takeRequest().headers["Authorization"])
            assertEquals(0, redirectTarget.requestCount)
        } finally {
            redirectTarget.close()
        }
    }

    @Test
    fun defaultTrustRejectsLoopbackBeforeSendingCredentials() {
        val defaultService = OpenRouterImageGenerationService(
            client = OkHttpClient(),
            baseUrl = server.url("/api/v1").toString(),
        )

        assertThrows(IOException::class.java) {
            runBlocking {
                defaultService.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
            }
        }

        assertEquals(0, server.requestCount)
    }

    @Test
    fun defaultServiceUsesTheProductionImageEndpoint() {
        lateinit var captured: Request
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                captured = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(successfulResponse("aGVsbG8=").toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        runBlocking {
            OpenRouterImageGenerationService(client).generate(
                "sk-test",
                ImageGenerationRequest("vendor/model", "Prompt"),
            )
        }

        assertEquals("https://openrouter.ai/api/v1/images", captured.url.toString())
    }

    @Test
    fun cancellingGenerateInterruptsAStalledResponse() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .headersDelay(5, TimeUnit.SECONDS)
                .body(successfulResponse("aGVsbG8="))
                .build(),
        )
        val pending = async(Dispatchers.IO) {
            service.generate("sk-test", ImageGenerationRequest("vendor/model", "Prompt"))
        }
        server.takeRequest()

        pending.cancel()

        withTimeout(2_000) { pending.join() }
        assertTrue(pending.isCancelled)
    }

    private fun localService(server: MockWebServer) = OpenRouterImageGenerationService(
        client = OkHttpClient(),
        baseUrl = server.url("/api/v1").toString(),
        urlTrust = ImageUrlTrust.Localhost,
    )

    private fun successfulResponse(content: String): String =
        """{"created":123,"data":[{"b64_json":"$content","media_type":"image/png"}]}"""

    private fun jsonResponse(code: Int, body: String): MockResponse = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()
}
