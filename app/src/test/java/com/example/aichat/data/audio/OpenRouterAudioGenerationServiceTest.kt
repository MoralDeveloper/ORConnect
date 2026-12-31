package com.example.aichat.data.audio

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenRouterAudioGenerationServiceTest {

    private val server = MockWebServer()
    private lateinit var service: OpenRouterAudioGenerationService

    @Before
    fun startServer() {
        server.start()
        service = OpenRouterAudioGenerationService(
            client = OkHttpClient(),
            baseUrl = server.url("/api/v1/").toString(),
        )
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun generateSpeechSendsTheExactJsonPathAndHeaders() {
        val audio = byteArrayOf(0, 1, 2, 0x7f, 0x80.toByte(), 0xff.toByte())
        server.enqueue(audioResponse(200, "audio/mpeg", audio))
        val parameters = linkedMapOf<String, JsonElement>(
            "voice" to JsonPrimitive("alloy"),
            "speed" to JsonPrimitive(1.25),
            "omitted" to JsonNull,
        )

        val result = runBlocking {
            service.generateSpeech(
                "sk-test",
                AudioSpeechRequest(
                    model = "vendor/speech",
                    input = "Hello",
                    parameters = parameters,
                    provider = buildJsonObject {
                        put("zdr", true)
                        put("only", JsonArray(listOf(JsonPrimitive("vendor"))))
                    },
                ),
            )
        }

        assertArrayEquals(audio, result.bytes)
        assertEquals("audio/mpeg", result.mediaType)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/audio/speech", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
        assertEquals(
            """{"model":"vendor/speech","input":"Hello","voice":"alloy","speed":1.25,"provider":{"zdr":true,"only":["vendor"]},"output_delivery":"stream","stream_format":"audio"}""",
            requireNotNull(request.body).utf8(),
        )
    }

    @Test
    fun generateSpeechForcesEveryManagedField() {
        server.enqueue(audioResponse(200, "audio/mpeg", byteArrayOf(1, 2, 3)))
        val parameters = linkedMapOf<String, JsonElement>(
            "model" to JsonPrimitive("other/model"),
            "input" to JsonPrimitive("Other input"),
            "output_delivery" to JsonPrimitive("url"),
            "stream_format" to JsonPrimitive("pcm"),
            "timestamp_granularities" to JsonPrimitive("word"),
            "input_references" to JsonPrimitive("reference"),
            "separate_tracks" to JsonPrimitive(true),
            "provider" to JsonPrimitive("other"),
            "quality" to JsonPrimitive("high"),
        )

        runBlocking {
            service.generateSpeech(
                "sk-test",
                AudioSpeechRequest("vendor/speech", "Original input", parameters),
            )
        }

        assertEquals(
            """{"model":"vendor/speech","input":"Original input","quality":"high","output_delivery":"stream","stream_format":"audio"}""",
            requireNotNull(server.takeRequest().body).utf8(),
        )
    }

    @Test
    fun generateSpeechReturnsEverySupportedRawAudioType() {
        val mediaTypes = listOf(
            "audio/mpeg" to "audio/mpeg",
            "AUDIO/WAV; charset=binary" to "audio/wav",
            "audio/ogg" to "audio/ogg",
            "audio/opus" to "audio/opus",
            "audio/flac" to "audio/flac",
        )

        mediaTypes.forEachIndexed { index, (header, expected) ->
            val audio = byteArrayOf(index.toByte(), 1, 2, 3)
            server.enqueue(audioResponse(200, header, audio))

            val result = runBlocking { service.generateSpeech("sk-test", speechRequest()) }

            assertArrayEquals(audio, result.bytes)
            assertEquals(expected, result.mediaType)
            server.takeRequest()
        }
    }

    @Test
    fun generateSpeechConvertsPcmToWavWithModelSpecificRates() {
        val pcm = byteArrayOf(0, 0, 1, 0, 0xff.toByte(), 0x7f)
        val models = listOf(
            "heygen/speech" to 44_100,
            "vendor/speech" to 24_000,
        )

        models.forEach { (model, sampleRate) ->
            server.enqueue(audioResponse(200, "audio/pcm", pcm))

            val result = runBlocking {
                service.generateSpeech("sk-test", speechRequest(model))
            }

            assertEquals("audio/wav", result.mediaType)
            assertWav(result.bytes, pcm, sampleRate)
            server.takeRequest()
        }
    }

    @Test
    fun generateSpeechRejectsEmptyJsonUnsupportedAndMalformedSuccessBodies() {
        val responses = listOf(
            audioResponse(200, "audio/mpeg", ByteArray(0)),
            audioResponse(200, "application/json", """{"error":"failed"}""".encodeToByteArray()),
            audioResponse(200, "text/plain", "not audio".encodeToByteArray()),
            audioResponse(200, "audio/mpeg", """{"error":"failed"}""".encodeToByteArray()),
            audioResponse(200, "audio/pcm", byteArrayOf(1)),
            MockResponse.Builder()
                .code(200)
                .body(Buffer().write(byteArrayOf(1, 2, 3)))
                .build(),
        )

        responses.forEach { response ->
            server.enqueue(response)

            assertThrows(IOException::class.java) {
                runBlocking { service.generateSpeech("sk-test", speechRequest()) }
            }

            server.takeRequest()
        }
    }

    @Test
    fun generateSpeechSanitizesAndBoundsErrorDetails() {
        val detail = "Generation\nfailed " + "x".repeat(400)
        server.enqueue(jsonResponse(429, """{"error":{"message":${JsonPrimitive(detail)}}}"""))

        val failure = assertThrows(IOException::class.java) {
            runBlocking { service.generateSpeech("sk-test", speechRequest()) }
        }

        val sanitized = detail.replace(Regex("\\p{Cntrl}+"), " ").trim().take(300)
        assertEquals("HTTP 429: $sanitized", failure.message)
        assertFalse(failure.message.orEmpty().contains('\n'))
        assertTrue(failure.message.orEmpty().length <= 310)
        assertFalse(failure.message.orEmpty().contains("sk-test"))
        server.takeRequest()
    }

    @Test
    fun transcribeSendsTheExactJsonRequestAndDecodesUnknownFields() {
        server.enqueue(
            jsonResponse(
                200,
                """{"text":"Hello from audio","duration":1.25,"unknown":{"ignored":true}}""",
            ),
        )
        val audio = byteArrayOf(0, 1, 2, 3, 0x7f, 0x80.toByte(), 0xff.toByte(), 13, 10, 45, 45)
        val provider = buildJsonObject {
            put("zdr", true)
            put("only", JsonArray(listOf(JsonPrimitive("vendor"))))
        }
        val parameters = linkedMapOf<String, JsonElement>(
            "language" to JsonPrimitive("en"),
            "keyterms" to JsonArray(listOf(JsonPrimitive("OpenRouter"), JsonPrimitive("AI"))),
            "timestamp_granularities" to JsonArray(
                listOf(JsonPrimitive("word"), JsonPrimitive("segment")),
            ),
            "temperature" to JsonPrimitive(0.0),
            "omitted" to JsonNull,
            "model" to JsonPrimitive("other/model"),
            "file" to JsonPrimitive("other"),
            "prompt" to JsonPrimitive("Other prompt"),
            "provider" to JsonPrimitive("other"),
            "metadata" to buildJsonObject { put("ignored", true) },
        )

        val text = runBlocking {
            service.transcribe(
                "sk-test",
                AudioTranscriptionRequest(
                    model = "vendor/transcription",
                    audio = AudioInput(audio, "audio/mpeg", "mp3", "original clip.mp3"),
                    prompt = " Transcribe exactly ",
                    parameters = parameters,
                    provider = provider,
                ),
            )
        }

        assertEquals("Hello from audio", text)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/audio/transcriptions", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))
        val body = Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject
        assertEquals(
            setOf(
                "model",
                "input_audio",
                "prompt",
                "language",
                "keyterms",
                "timestamp_granularities",
                "temperature",
                "metadata",
                "provider",
            ),
            body.keys,
        )
        assertEquals(JsonPrimitive("vendor/transcription"), body["model"])
        assertEquals(JsonPrimitive(" Transcribe exactly "), body["prompt"])
        assertEquals(JsonPrimitive("en"), body["language"])
        assertEquals(parameters["keyterms"], body["keyterms"])
        assertEquals(parameters["timestamp_granularities"], body["timestamp_granularities"])
        assertEquals(JsonPrimitive(0.0), body["temperature"])
        assertEquals(parameters["metadata"], body["metadata"])
        assertEquals(provider, body["provider"])
        val input = body["input_audio"]!!.jsonObject
        assertEquals("mp3", input["format"]!!.jsonPrimitive.contentOrNull)
        assertEquals(
            Base64.getEncoder().encodeToString(audio),
            input["data"]!!.jsonPrimitive.contentOrNull,
        )
    }

    @Test
    fun transcribeOmitsBlankPromptAndNullParameters() {
        server.enqueue(jsonResponse(200, """{"text":"done"}"""))
        val keyterms = JsonArray(
            listOf(
                JsonNull,
                JsonPrimitive("word"),
                buildJsonObject { put("ignored", true) },
            ),
        )
        val parameters = linkedMapOf<String, JsonElement>(
            "omitted" to JsonNull,
            "keyterms" to keyterms,
        )

        runBlocking {
            service.transcribe(
                "sk-test",
                AudioTranscriptionRequest(
                    model = "vendor/transcription",
                    audio = AudioInput(byteArrayOf(1, 2, 3), "audio/wav", "wav", "clip.wav"),
                    prompt = " \n\t ",
                    parameters = parameters,
                ),
            )
        }

        val request = server.takeRequest()
        val body = Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject
        assertEquals(setOf("model", "input_audio", "keyterms"), body.keys)
        assertEquals(keyterms, body["keyterms"])
    }

    @Test
    fun transcribeRejectsMalformedSuccessJson() {
        val responses = listOf(
            "not-json",
            "{\"text\":",
            "{}",
            """{"text":42}""",
            """{"text":null}""",
            "[]",
        )

        responses.forEach { body ->
            server.enqueue(jsonResponse(200, body))

            val failure = assertThrows(IOException::class.java) {
                runBlocking { service.transcribe("sk-test", transcriptionRequest()) }
            }

            assertEquals("Invalid transcription response", failure.message)
            server.takeRequest()
        }
    }

    @Test
    fun transcribeReportsSanitizedErrorsAndUnstructuredFailures() {
        server.enqueue(jsonResponse(422, """{"error":{"message":"Audio\nformat rejected"}}"""))

        val detailed = assertThrows(IOException::class.java) {
            runBlocking { service.transcribe("sk-test", transcriptionRequest()) }
        }

        assertEquals("HTTP 422: Audio format rejected", detailed.message)
        server.takeRequest()
        server.enqueue(jsonResponse(500, "not-json"))

        val unstructured = assertThrows(IOException::class.java) {
            runBlocking { service.transcribe("sk-test", transcriptionRequest()) }
        }

        assertEquals("HTTP 500", unstructured.message)
        server.takeRequest()
    }

    @Test
    fun authenticatedRedirectsAreNotFollowed() {
        val redirectTarget = MockWebServer()
        redirectTarget.start()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", redirectTarget.url("/stolen-speech").toString())
                    .build(),
            )

            val speechFailure = assertThrows(IOException::class.java) {
                runBlocking { service.generateSpeech("sk-test", speechRequest()) }
            }

            assertEquals("HTTP 302", speechFailure.message)
            assertEquals("Bearer sk-test", server.takeRequest().headers["Authorization"])
            server.enqueue(
                MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", redirectTarget.url("/stolen-transcription").toString())
                    .build(),
            )

            val transcriptionFailure = assertThrows(IOException::class.java) {
                runBlocking { service.transcribe("sk-test", transcriptionRequest()) }
            }

            assertEquals("HTTP 302", transcriptionFailure.message)
            assertEquals("Bearer sk-test", server.takeRequest().headers["Authorization"])
            assertEquals(0, redirectTarget.requestCount)
        } finally {
            redirectTarget.close()
        }
    }

    @Test
    fun defaultServiceUsesTheProductionAudioEndpoints() {
        val captured = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                captured += request
                val contentType = when (request.url.encodedPath) {
                    "/api/v1/audio/speech" -> "audio/mpeg"
                    "/api/v1/audio/transcriptions" -> "application/json"
                    else -> error("Unexpected path")
                }
                val body = when (request.url.encodedPath) {
                    "/api/v1/audio/speech" -> byteArrayOf(4, 5, 6)
                        .toResponseBody(contentType.toMediaType())
                    "/api/v1/audio/transcriptions" -> """{"text":"done","unknown":true}"""
                        .toResponseBody(contentType.toMediaType())
                    else -> error("Unexpected path")
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", contentType)
                    .body(body)
                    .build()
            }
            .build()
        val production = OpenRouterAudioGenerationService(client)

        runBlocking {
            production.generateSpeech("sk-test", speechRequest())
            production.transcribe("sk-test", transcriptionRequest())
        }

        assertEquals(
            listOf(
                "https://openrouter.ai/api/v1/audio/speech",
                "https://openrouter.ai/api/v1/audio/transcriptions",
            ),
            captured.map { it.url.toString() },
        )
    }

    @Test
    fun cancellingSpeechInterruptsAStalledResponse() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "audio/mpeg")
                .headersDelay(5, TimeUnit.SECONDS)
                .body(Buffer().write(byteArrayOf(1, 2, 3)))
                .build(),
        )
        val pending = async(Dispatchers.IO) { service.generateSpeech("sk-test", speechRequest()) }
        server.takeRequest()

        pending.cancel()

        withTimeout(2_000) { pending.join() }
        assertTrue(pending.isCancelled)
    }

    @Test
    fun cancellingTranscriptionInterruptsAStalledResponse() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .headersDelay(5, TimeUnit.SECONDS)
                .body("""{"text":"late"}""")
                .build(),
        )
        val pending = async(Dispatchers.IO) { service.transcribe("sk-test", transcriptionRequest()) }
        server.takeRequest()

        pending.cancel()

        withTimeout(2_000) { pending.join() }
        assertTrue(pending.isCancelled)
    }

    private fun speechRequest(model: String = "vendor/speech") = AudioSpeechRequest(model, "Hello")

    private fun transcriptionRequest() = AudioTranscriptionRequest(
        model = "vendor/transcription",
        audio = AudioInput(byteArrayOf(1, 2, 3), "audio/wav", "wav", "clip.wav"),
    )

    private fun assertWav(wav: ByteArray, pcm: ByteArray, sampleRate: Int) {
        assertEquals(WavHeaderBytes + pcm.size, wav.size)
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46464952, buffer.getInt(0))
        assertEquals(36 + pcm.size, buffer.getInt(4))
        assertEquals(0x45564157, buffer.getInt(8))
        assertEquals(0x20746d66, buffer.getInt(12))
        assertEquals(16, buffer.getInt(16))
        assertEquals(1, buffer.getShort(20).toInt())
        assertEquals(1, buffer.getShort(22).toInt())
        assertEquals(sampleRate, buffer.getInt(24))
        assertEquals(sampleRate * 2, buffer.getInt(28))
        assertEquals(2, buffer.getShort(32).toInt())
        assertEquals(16, buffer.getShort(34).toInt())
        assertEquals(0x61746164, buffer.getInt(36))
        assertEquals(pcm.size, buffer.getInt(40))
        assertArrayEquals(pcm, wav.copyOfRange(WavHeaderBytes, wav.size))
    }

    private fun audioResponse(code: Int, mediaType: String, body: ByteArray): MockResponse =
        MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", mediaType)
            .body(Buffer().write(body))
            .build()

    private fun jsonResponse(code: Int, body: String): MockResponse = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private companion object {
        const val WavHeaderBytes = 44
    }
}
