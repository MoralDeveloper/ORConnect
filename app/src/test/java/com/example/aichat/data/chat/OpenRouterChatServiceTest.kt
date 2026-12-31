package com.example.aichat.data.chat

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import com.example.aichat.data.OpenRouterAttribution
import com.example.aichat.data.settings.DefaultFileParserEngine
import com.example.aichat.data.settings.DefaultWebFetchEngine
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.DefaultWebSearchContextSize
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.DefaultWebSearchMaxSearches
import com.example.aichat.data.settings.DefaultWebSearchTotalResultsLimit
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.ui.reply.parseChartSpec
import java.io.File
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.TimeUnit

class OpenRouterChatServiceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val attachments by lazy { ChatAttachments(File(folder.root, "attachments")) }
    private lateinit var service: OpenRouterChatService

    @Before
    fun startServer() {
        server.start()
        service = OpenRouterChatService(
            client = OkHttpClient(),
            attachments = attachments,
            endpoint = server.url("/api/v1/responses").toString(),
            filesEndpoint = server.url("/api/v1/files").toString(),
        )
    }

    /** Stores the data URL [dataUrl] as an attachment file, as the app does when a message is sent, and returns its reference. */
    private fun stored(dataUrl: String): String = requireNotNull(attachments.saveDataUrl(dataUrl))

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun streamsTheTextFragmentsInOrderUntilDone() {
        enqueueStream(
            ": OPENROUTER PROCESSING\n\n",
            event(chunk("Hel")),
            event(chunk("lo")),
            event(chunk(" there")),
            event("[DONE]"),
        )

        assertEquals(listOf("Hel", "lo", " there"), streamAll())
    }

    @Test
    fun eventsWithoutTextAreSkipped() {
        enqueueStream(
            event("""{"type":"response.created","response":{"status":"in_progress"}}"""),
            event("""{"type":"response.output_item.added","item":{"type":"message","role":"assistant"}}"""),
            event(chunk("Hi")),
            event("""{"type":"response.output_text.done","text":"Hi"}"""),
            event("[DONE]"),
        )

        assertEquals(listOf("Hi"), streamAll())
    }

    @Test
    fun aCompletedResponseEndsTheStreamEvenWithoutDone() {
        enqueueStream(
            event(chunk("Hi")),
            event("""{"type":"response.completed","response":{"status":"completed"}}"""),
            event(chunk("ignored")),
        )

        assertEquals(listOf("Hi"), streamAll())
    }

    @Test
    fun fragmentsArrivingInSmallPiecesAreStillReadWholeLines() {
        // Each piece of the body arrives separately, so a line is split across reads.
        enqueueStream(event(chunk("Split reply")) + event("[DONE]"), throttled = true)

        assertEquals(listOf("Split reply"), streamAll())
    }

    @Test
    fun sendsAnAuthorizedStreamingRequestWithTheConversation() {
        enqueueStream(event("[DONE]"))

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Hi"),
                    ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o"),
                    ChatMessage(ChatRole.USER, "How are you?"),
                ),
            ).collect {}
        }

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/responses", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))

        val body = Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject
        assertEquals("openai/gpt-4o", body["model"]?.jsonPrimitive?.contentOrNull)
        assertEquals(true, body["stream"]?.jsonPrimitive?.booleanOrNull)
        val input = body["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("message", "message", "message"), input.map { it["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals(listOf("user", "assistant", "user"), input.map { it["role"]?.jsonPrimitive?.contentOrNull })
        assertEquals(listOf("Hi", "Hello", "How are you?"), input.map { textOf(it) })
        // An assistant message is replayed as output text, with the id and status the Responses API requires.
        assertEquals("output_text", input[1]["content"]!!.jsonArray.single().jsonObject["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals("completed", input[1]["status"]?.jsonPrimitive?.contentOrNull)
        assertFalse(input[1].containsKey("modelName"))
        assertTrue(input[1]["id"]?.jsonPrimitive?.contentOrNull.orEmpty().isNotEmpty())
    }

    @Test
    fun aUserMessageWithImagesSendsTheTextThenEachImageAsAnInputImage() {
        enqueueStream(event("[DONE]"))
        val first = "data:image/png;base64,AAAA"
        val second = "data:image/jpeg;base64,BBBB"

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(ChatMessage(ChatRole.USER, "What is this?", images = listOf(stored(first), stored(second)))),
            ).collect {}
        }

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject
        assertEquals("user", input["role"]?.jsonPrimitive?.contentOrNull)
        val parts = input["content"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("input_text", "input_image", "input_image"), parts.map { it["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals("What is this?", parts[0]["text"]?.jsonPrimitive?.contentOrNull)
        assertEquals(listOf(first, second), parts.drop(1).map { it["image_url"]?.jsonPrimitive?.contentOrNull })
        assertEquals(listOf("auto", "auto"), parts.drop(1).map { it["detail"]?.jsonPrimitive?.contentOrNull })
    }

    @Test
    fun aUserMessageWithVideosSendsEachVideoAsAnInputVideoAfterItsImages() {
        enqueueStream(event("[DONE]"))
        val picture = "data:image/png;base64,AAAA"
        val video = "data:video/mp4;base64,BBBB"

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What happens?", images = listOf(stored(picture)), videos = listOf(stored(video))),
                ),
            ).collect {}
        }

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject
        val parts = input["content"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("input_text", "input_image", "input_video"), parts.map { it["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals(video, parts.last()["video_url"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun aUserMessageWithAudioSendsEachAudioFileAsAnInputAudioAfterItsVideos() {
        enqueueStream(event("[DONE]"))
        val video = "data:video/mp4;base64,BBBB"
        val audio = "data:audio/wav;base64,CCCC"

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-2.5-flash",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Listen", videos = listOf(stored(video)), audios = listOf(stored(audio))),
                ),
            ).collect {}
        }

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject
        val parts = input["content"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("input_text", "input_video", "input_audio"), parts.map { it["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals(audio, parts.last()["audio_url"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun aUserMessageWithDocumentsSendsEachAsAnInputFileWithItsName() {
        enqueueStream(event("[DONE]"))
        val pdf = "data:application/pdf;base64,DDDD"
        val text = "data:text/plain;base64,EEEE"

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-2.5-pro",
                messages = listOf(
                    ChatMessage(
                        ChatRole.USER,
                        "Summarize",
                        files = listOf(stored(pdf), stored(text)),
                        fileNames = listOf("report.pdf", null),
                    ),
                ),
            ).collect {}
        }

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject
        val parts = input["content"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("input_text", "input_file", "input_file"), parts.map { it["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals("report.pdf", parts[1]["filename"]?.jsonPrimitive?.contentOrNull)
        assertEquals(pdf, parts[1]["file_data"]?.jsonPrimitive?.contentOrNull)
        assertNull(parts[2]["filename"])
        assertEquals(text, parts[2]["file_data"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun aUserMessageWithoutImagesKeepsItsTextOnlyContent() {
        enqueueStream(event("[DONE]"))

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(ChatMessage(ChatRole.USER, "Hi")),
            ).collect {}
        }

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject
        assertEquals(listOf("input_text"), input["content"]!!.jsonArray.map { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull })
    }

    @Test
    fun aLargeAttachmentIsSentAsItsWholeDataUrlInTheStreamedBody() {
        enqueueStream(event("[DONE]"))
        val bytes = ByteArray(300_001) { (it % 253).toByte() }
        val dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes)

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(ChatMessage(ChatRole.USER, "Big", images = listOf(stored(dataUrl)))),
            ).collect {}
        }

        val parts = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        assertEquals(dataUrl, parts.last().jsonObject["image_url"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun aMissingAttachmentFileIsLeftOutOfTheStreamedBodyWithoutBreakingIt() {
        enqueueStream(event("[DONE]"))
        val second = "data:image/jpeg;base64,BBBB"
        val missing = stored("data:image/png;base64,AAAA")
        File(File(folder.root, "attachments"), missing).delete()

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(ChatMessage(ChatRole.USER, "Two", images = listOf(missing, stored(second)))),
            ).collect {}
        }

        val parts = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        assertEquals(listOf("input_text", "input_image"), parts.map { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull })
        assertEquals(second, parts.last().jsonObject["image_url"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun uploadPictureSendsItAsMultipartWithTheKeyAndReturnsTheFileId() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .body("""{"id":"or_file_011CNha8","type":"file","mime_type":"image/png"}""")
                .build(),
        )
        val reference = attachments.save("image/png", "PIXELS".toByteArray())

        val id = runBlocking { service.uploadPicture("sk-test", reference) }

        assertEquals("or_file_011CNha8", id)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/files", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("multipart/form-data"))
        val body = requireNotNull(request.body).utf8()
        assertTrue(body.contains("name=\"file\"; filename=\"$reference\""))
        assertTrue(body.contains("Content-Type: image/png"))
        assertTrue(body.contains("PIXELS"))
    }

    @Test
    fun uploadPictureReturnsNullWhenTheFilesApiRejectsIt() {
        server.enqueue(
            MockResponse.Builder()
                .code(413)
                .body("""{"error":{"code":413,"message":"Too large"}}""")
                .build(),
        )
        val reference = attachments.save("image/png", byteArrayOf(1, 2, 3))

        assertNull(runBlocking { service.uploadPicture("sk-test", reference) })
    }

    @Test
    fun aSuccessfulPictureUploadIsLoggedWithItsSizeAndFileId() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .body("""{"id":"or_file_011CNha8","type":"file","mime_type":"image/png"}""")
                .build(),
        )
        val events = mutableListOf<String>()
        val logging = loggingService(events)
        val reference = attachments.save("image/png", "PIXELS".toByteArray())

        runBlocking { logging.uploadPicture("sk-test", reference) }

        assertEquals(
            listOf(
                "Sending picture $reference (6 bytes, image/png) to the Files API",
                "Upload of picture $reference succeeded: file id or_file_011CNha8",
            ),
            events,
        )
    }

    @Test
    fun aRejectedPictureUploadIsLoggedWithItsStatusAndBody() {
        server.enqueue(
            MockResponse.Builder()
                .code(413)
                .body("""{"error":{"code":413,"message":"Too large"}}""")
                .build(),
        )
        val events = mutableListOf<String>()
        val logging = loggingService(events)
        val reference = attachments.save("image/png", byteArrayOf(1, 2, 3))

        assertNull(runBlocking { logging.uploadPicture("sk-test", reference) })

        assertEquals(
            "Upload of picture $reference failed with HTTP 413: {\"error\":{\"code\":413,\"message\":\"Too large\"}}",
            events.last(),
        )
        assertFalse(events.any { it.contains("sk-test") })
    }

    @Test
    fun aPictureThatCannotBeReadIsLoggedAsNotSent() {
        val events = mutableListOf<String>()
        val logging = loggingService(events)
        val reference = attachments.save("image/png", byteArrayOf(1, 2, 3))
        File(File(folder.root, "attachments"), reference).delete()

        assertNull(runBlocking { logging.uploadPicture("sk-test", reference) })

        assertEquals(
            listOf("Picture $reference was not sent to the Files API: its file cannot be read"),
            events,
        )
    }

    private fun loggingService(events: MutableList<String>) = OpenRouterChatService(
        client = OkHttpClient(),
        attachments = attachments,
        endpoint = server.url("/api/v1/responses").toString(),
        filesEndpoint = server.url("/api/v1/files").toString(),
        onFileUploadEvent = events::add,
    )

    @Test
    fun aPictureWithAFileIdIsNamedByItsIdAndItsDataIsNotSent() {
        enqueueStream(event("[DONE]"))
        val reference = stored("data:image/png;base64,AAAA")
        File(File(folder.root, "attachments"), reference).delete()

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(
                    ChatMessage(
                        ChatRole.USER,
                        "What is this?",
                        images = listOf(reference),
                        imageFileIds = listOf("or_file_011CNha8"),
                    ),
                ),
            ).collect {}
        }

        val parts = bodyOf(server.takeRequest())["input"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        val image = parts.last().jsonObject
        assertEquals("input_image", image["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals("or_file_011CNha8", image["file_id"]?.jsonPrimitive?.contentOrNull)
        assertEquals("auto", image["detail"]?.jsonPrimitive?.contentOrNull)
        assertNull(image["image_url"])
    }

    @Test
    fun theRequestSummaryShowsEachPictureAsAFileIdInlineDataOrMissingWithoutTheData() {
        enqueueStream(event("[DONE]"))
        val summaries = mutableListOf<String>()
        val summarizing = OpenRouterChatService(
            client = OkHttpClient(),
            attachments = attachments,
            endpoint = server.url("/api/v1/responses").toString(),
            filesEndpoint = server.url("/api/v1/files").toString(),
            onRequestSummary = summaries::add,
        )
        val inline = stored("data:image/png;base64,AAAA")
        val missing = stored("data:image/png;base64,BBBB")
        File(File(folder.root, "attachments"), missing).delete()

        runBlocking {
            summarizing.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(
                    ChatMessage(
                        ChatRole.USER,
                        "What is this?",
                        images = listOf("pictures/uploaded.png", inline, missing),
                        imageFileIds = listOf("or_file_011CNha8", null, null),
                    ),
                ),
            ).collect {}
        }

        val summary = summaries.single()
        val imageType = "    {\"type\":\"input_image\",\"detail\":\"auto\""
        assertTrue(summary.contains("  model: \"google/gemini-3-flash-preview\"\n"))
        assertTrue(summary.contains("  [0] message role=user\n"))
        assertTrue(summary.contains("    {\"type\":\"input_text\",\"text\":\"What is this?\"}\n"))
        assertTrue(summary.contains("$imageType,\"file_id\":\"or_file_011CNha8\"}\n"))
        assertTrue(summary.contains("$imageType} image_url: inline data of 3 bytes from $inline\n"))
        assertTrue(summary.contains("$imageType} image_url: left out, file $missing is missing\n"))
        assertFalse(summary.contains("AAAA"))
    }

    @Test
    fun aLongValueInTheRequestSummaryIsCutShort() {
        enqueueStream(event("[DONE]"))
        val summaries = mutableListOf<String>()
        val summarizing = OpenRouterChatService(
            client = OkHttpClient(),
            attachments = attachments,
            endpoint = server.url("/api/v1/responses").toString(),
            filesEndpoint = server.url("/api/v1/files").toString(),
            onRequestSummary = summaries::add,
        )

        runBlocking {
            summarizing.streamReply(
                apiKey = "sk-test",
                model = "google/gemini-3-flash-preview",
                messages = listOf(ChatMessage(ChatRole.USER, "a".repeat(1000))),
            ).collect {}
        }

        val line = summaries.single().lines().single { it.startsWith("    {\"type\":\"input_text\"") }
        assertTrue(line.contains("...(1"))
        assertTrue(line.length < 400)
    }

    @Test
    fun sendsTheSystemPromptAsTheInstructions() {
        enqueueStream(event("[DONE]"))

        streamAll()

        val body = Json.parseToJsonElement(requireNotNull(server.takeRequest().body).utf8()).jsonObject
        assertEquals(SystemPrompt, body["instructions"]?.jsonPrimitive?.contentOrNull)
        assertFalse(body["input"]!!.jsonArray.any { it.jsonObject["role"]?.jsonPrimitive?.contentOrNull == "system" })
        val prompt = SystemPrompt
        // A lone "$" is one that is not part of a "$$" pair, so "$$" alone does not satisfy this check.
        assertTrue("inline \$ form", Regex("""(?<!\$)\$(?!\$)""").containsMatchIn(prompt))
        assertTrue("display \$\$ form", prompt.contains("\$\$"))
        assertTrue("forbids paren and bracket math", prompt.contains("Do not use (...) or [...] delimiters"))
        assertTrue("describes the chart block", prompt.contains("fenced block whose info string is chart"))
        assertTrue("describes the pie chart type", prompt.contains("\"pie\""))
        assertTrue("limits a pie chart to six slices", prompt.contains("at most 6 labels"))
        assertTrue("does not describe point-list function graphs", !prompt.contains("numeric x-axis"))
        assertTrue("does not describe a circle as points", !prompt.contains("circle"))
        assertTrue("describes the chart width and height", prompt.contains("\"width\" and \"height\" as fractions"))
    }

    @Test
    fun aRejectedRequestReportsTheErrorMessageFromTheJsonBody() {
        server.enqueue(
            MockResponse.Builder()
                .code(401)
                .body("""{"error":{"code":401,"message":"No auth credentials found"}}""")
                .build(),
        )

        val error = assertThrows(ChatStreamException::class.java) { streamAll() }

        assertEquals("No auth credentials found", error.message)
    }

    @Test
    fun aRejectedRequestWithoutAJsonBodyReportsTheStatusCode() {
        server.enqueue(MockResponse.Builder().code(503).body("Service Unavailable").build())

        val error = assertThrows(ChatStreamException::class.java) { streamAll() }

        assertEquals("HTTP 503", error.message)
    }

    @Test
    fun anErrorInTheStreamEndsItWithItsMessageAndKeepsTheTextBeforeIt() {
        enqueueStream(
            event(chunk("Partial")),
            "data: {\"error\":{\"message\":\"Provider disconnected\"}}\n\n",
        )
        val received = mutableListOf<String>()

        val error = assertThrows(ChatStreamException::class.java) { streamInto(received) }

        assertEquals("Provider disconnected", error.message)
        assertEquals(listOf("Partial"), received)
    }

    @Test
    fun aConnectionThatClosesBeforeDoneIsInterruptedAndKeepsTheTextReceived() {
        enqueueStream(event(chunk("Par")) + event(chunk("tial")), closeAfterBody = true)
        val received = mutableListOf<String>()

        assertThrows(ChatInterruptedException::class.java) { streamInto(received) }

        assertEquals(listOf("Par", "tial"), received)
    }

    @Test
    fun aLastLineWithoutItsNewlineIsNotProcessed() {
        // The final fragment was cut off before its newline, so it is not treated as a complete event.
        enqueueStream(
            event(chunk("Hel")) + "data: ${chunk("lo")}",
            closeAfterBody = true,
        )
        val received = mutableListOf<String>()

        assertThrows(ChatInterruptedException::class.java) { streamInto(received) }

        assertEquals(listOf("Hel"), received)
    }

    @Test
    fun aPlotCallDrawsTheGraphIntoTheReplyAndSendsItsResultBack() {
        val arguments = """{"title":"Line","functions":[{"expression":"y = 2*x"}],"x_min":0,"x_max":1}"""
        enqueueStream(
            event(chunk("Here it is.")),
            argumentsDelta(arguments.take(20)),
            toolCallChunk(arguments, id = "call_1", name = "plot_functions"),
            event("[DONE]"),
        )
        enqueueStream(event(chunk("Done.")), event("[DONE]"))

        val output = streamAll(supportsTools = true).joinToString("")

        assertTrue(output, output.startsWith("Here it is.\n\n```chart\n"))
        assertTrue(output, output.endsWith("\n```\n\nDone."))
        assertNotNull(parseChartSpec(output.substringAfter("```chart\n").substringBefore("\n```")))

        val first = bodyOf(server.takeRequest())
        val tool = first["tools"]!!.jsonArray.single().jsonObject
        assertEquals("function", tool["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals("plot_functions", tool["name"]?.jsonPrimitive?.contentOrNull)
        assertTrue(first["instructions"]!!.jsonPrimitive.content.contains("plot_functions tool is available"))

        // The second request replays the reply text, the function call, and the result of the call.
        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.map { it.jsonObject }
        val reply = input[input.size - 3]
        val call = input[input.size - 2]
        val result = input.last()
        assertEquals("Here it is.", textOf(reply))
        assertEquals("assistant", reply["role"]?.jsonPrimitive?.contentOrNull)
        assertEquals("function_call", call["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals("call_1", call["call_id"]?.jsonPrimitive?.contentOrNull)
        assertEquals("plot_functions", call["name"]?.jsonPrimitive?.contentOrNull)
        assertEquals(arguments, call["arguments"]?.jsonPrimitive?.contentOrNull)
        assertEquals("function_call_output", result["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals("call_1", result["call_id"]?.jsonPrimitive?.contentOrNull)
        assertTrue(result["output"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("Drew 1 function(s)"))
    }

    @Test
    fun aFailedPlotCallReturnsItsErrorToTheModelToCorrect() {
        val arguments = """{"functions":[{"expression":"sqrt(x"}],"x_min":0,"x_max":1}"""
        enqueueStream(toolCallChunk(arguments, id = "call_1", name = "plot_functions"), event("[DONE]"))
        enqueueStream(event(chunk("Sorry.")), event("[DONE]"))

        val output = streamAll(supportsTools = true).joinToString("")

        assertEquals("Sorry.", output)
        bodyOf(server.takeRequest())
        val result = bodyOf(server.takeRequest())["input"]!!.jsonArray.last().jsonObject
        assertEquals("function_call_output", result["type"]?.jsonPrimitive?.contentOrNull)
        assertTrue(result["output"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("Error: Cannot read"))
    }

    @Test
    fun withoutToolSupportNoToolsAreOfferedAndACallIsNotRun() {
        enqueueStream(toolCallChunk("{}", id = "call_1", name = "plot_functions"), event("[DONE]"))

        val output = streamAll(supportsTools = false).joinToString("")

        assertEquals("", output)
        val body = bodyOf(server.takeRequest())
        assertFalse(body.containsKey("tools"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aFirstReplyOffersTheChatTitleToolAndTheTitleItGivesIsPassedOn() {
        val titles = mutableListOf<String>()
        enqueueStream(
            toolCallChunk("""{"title":"Trip budget for Lisbon"}""", id = "call_1", name = "set_chat_title"),
            event("[DONE]"),
        )
        enqueueStream(event(chunk("About 900 euros.")), event("[DONE]"))

        val output = streamAll(supportsTools = true, nameChat = true, onChatTitle = { titles += it }).joinToString("")

        assertTrue(output.endsWith("About 900 euros."))
        // The call is kept in the reply as a chat title block, before the text of the second round.
        val block = output.substringBefore("About 900 euros.")
        assertTrue(block.startsWith("\n\n```chat-title\n"))
        val call = parseChatTitleCall(block.removePrefix("\n\n```chat-title\n").removeSuffix("\n```\n\n"))
        assertEquals("call_1", call?.id)
        assertEquals("""{"title":"Trip budget for Lisbon"}""", call?.arguments)
        assertEquals(listOf("Trip budget for Lisbon"), titles)
        val first = bodyOf(server.takeRequest())
        assertEquals(
            listOf("plot_functions", "set_chat_title"),
            first["tools"]!!.jsonArray.map { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull },
        )
        assertTrue(first["instructions"]!!.jsonPrimitive.content.contains(SetChatTitleInstruction))
        // The second request sends the result back. The title tool stays offered for the rest of the reply, so the
        // call above still has its tool, but the system prompt no longer asks for a title.
        val second = bodyOf(server.takeRequest())
        val result = second["input"]!!.jsonArray.last().jsonObject
        assertEquals("function_call_output", result["type"]?.jsonPrimitive?.contentOrNull)
        assertTrue(result["output"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("The chat is titled"))
        assertEquals(
            listOf("plot_functions", "set_chat_title"),
            second["tools"]!!.jsonArray.map { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull },
        )
        // Once the chat has a title, the system prompt is the same as for a chat that is not being named.
        assertEquals(SystemPrompt + "\n" + ToolSystemPrompt, second["instructions"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theChatTitleToolStaysOfferedInEveryRoundOfTheReplyAndTheFirstTitleWins() {
        val titles = mutableListOf<String>()
        enqueueStream(
            toolCallChunk("""{"title":"Trip budget for Lisbon"}""", id = "call_1", name = "set_chat_title"),
            event("[DONE]"),
        )
        enqueueStream(
            toolCallChunk("""{"title":"Another title"}""", id = "call_2", name = "set_chat_title"),
            event("[DONE]"),
        )
        enqueueStream(event(chunk("About 900 euros.")), event("[DONE]"))

        streamAll(supportsTools = true, nameChat = true, onChatTitle = { titles += it })

        assertEquals(listOf("Trip budget for Lisbon"), titles)
        repeat(3) {
            val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
            }
            assertTrue(tools.contains("set_chat_title"))
        }
    }

    @Test
    fun aTitleCallIsReplayedAsItsCallAndResultOnTheNextRequest() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))
        val output = "The chat is titled Trip. Continue the reply without repeating the title."
        val block = "\n\n```chat-title\n" +
            "{\"id\":\"call_1\",\"arguments\":\"{\\\"title\\\":\\\"Trip\\\"}\",\"output\":\"$output\"}" +
            "\n```\n\n"

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "Plan a trip"),
                ChatMessage(ChatRole.ASSISTANT, block + "About 900 euros."),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement(
                    """{"type":"message","role":"user","content":[{"type":"input_text","text":"Plan a trip"}]}""",
                ),
                Json.parseToJsonElement(
                    """{"type":"function_call","call_id":"call_1","name":"set_chat_title",""" +
                        """"arguments":"{\"title\":\"Trip\"}"}""",
                ),
                Json.parseToJsonElement("""{"type":"function_call_output","call_id":"call_1","output":"$output"}"""),
                Json.parseToJsonElement(
                    """{"type":"message","role":"assistant","id":"msg_1_2","status":"completed",""" +
                        """"content":[{"type":"output_text","text":"\n\nAbout 900 euros.","annotations":[]}]}""",
                ),
                Json.parseToJsonElement(
                    """{"type":"message","role":"user","content":[{"type":"input_text","text":"Again"}]}""",
                ),
            ),
            input.toList(),
        )
    }

    @Test
    fun aLongChatTitleIsShortenedToTheTitleLengthLimit() {
        val titles = mutableListOf<String>()
        enqueueStream(
            toolCallChunk("""{"title":"${"word ".repeat(30)}"}""", id = "call_1", name = "set_chat_title"),
            event("[DONE]"),
        )
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, nameChat = true, onChatTitle = { titles += it })

        assertEquals(60, titles.single().length)
        assertTrue(titles.single().endsWith("…"))
    }

    @Test
    fun aTitleCallWithoutATitleReturnsAnErrorAndTheToolIsOfferedAgain() {
        val titles = mutableListOf<String>()
        enqueueStream(toolCallChunk("{}", id = "call_1", name = "set_chat_title"), event("[DONE]"))
        enqueueStream(toolCallChunk("""{"title":"Trip"}""", id = "call_2", name = "set_chat_title"), event("[DONE]"))
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, nameChat = true, onChatTitle = { titles += it })

        assertEquals(listOf("Trip"), titles)
        bodyOf(server.takeRequest())
        val second = bodyOf(server.takeRequest())
        val offered = second["tools"]!!.jsonArray.map { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
        assertTrue(offered.contains("set_chat_title"))
        val error = second["input"]!!.jsonArray.last().jsonObject["output"]?.jsonPrimitive?.contentOrNull
        assertTrue(error.orEmpty().startsWith("Error: the title must be"))
    }

    @Test
    fun withoutNameChatTheChatTitleToolIsNotOffered() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("plot_functions"), tools.map { it["name"]?.jsonPrimitive?.contentOrNull })
    }

    @Test
    fun withoutToolSupportTheChatTitleToolIsNotOffered() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(nameChat = true)

        assertFalse(bodyOf(server.takeRequest()).containsKey("tools"))
    }

    @Test
    fun withWebSearchTheOpenRouterSearchToolIsOfferedWithExaAutoModeMediumContextAndTheDefaultLimits() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        val output = streamAll(webSearch = true).joinToString("")

        assertEquals("Found it.", output)
        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement(
                    """{"type":"openrouter:web_search","parameters":{"engine":"exa","mode":"auto","search_context_size":"medium","max_uses":5,"max_results":5,"max_total_results":50}}""",
                ),
            ),
            tools.toList(),
        )
    }

    @Test
    fun theWebSearchToolUsesTheChosenEngineModeContextSizeAndLimits() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(
            webSearch = true,
            engine = WebSearchEngine.Parallel,
            mode = WebSearchMode.Advanced,
            contextSize = WebSearchContextSize.High,
            maxSearches = 3,
            maxResults = 12,
            totalResultsLimit = 75,
        )

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement(
                    """{"type":"openrouter:web_search","parameters":{"engine":"parallel","mode":"advanced","search_context_size":"high","max_uses":3,"max_results":12,"max_total_results":75}}""",
                ),
            ),
            tools.toList(),
        )
    }

    @Test
    fun theWebSearchToolUsesParallelBasicModeByDefault() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(webSearch = true, engine = WebSearchEngine.Parallel)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals("basic", parameters["mode"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theWebSearchToolUsesAnArbitraryRuntimeMode() {
        val runtimeMode = WebSearchMode("ultra-deep")
        val catalog = WebSearchModeCatalog(
            mapOf(
                WebSearchEngine.Exa.apiValue to WebSearchModeCatalog.EngineModes(
                    modes = listOf(WebSearchMode.Auto, runtimeMode),
                    defaultMode = WebSearchMode.Auto,
                ),
            ),
        )
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(webSearch = true, mode = runtimeMode, modeCatalog = catalog)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals("ultra-deep", parameters["mode"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theWebSearchToolOmitsModeForAnEngineWithoutModes() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(
            webSearch = true,
            engine = WebSearchEngine.Firecrawl,
            mode = WebSearchMode.Auto,
        )

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertFalse(parameters.containsKey("mode"))
    }

    @Test
    fun theWebSearchToolOmitsContextSizeForNativeAndFirecrawl() {
        listOf(WebSearchEngine.Native, WebSearchEngine.Firecrawl).forEach { engine ->
            enqueueStream(event(chunk("Found it.")), event("[DONE]"))

            streamAll(
                webSearch = true,
                engine = engine,
                contextSize = WebSearchContextSize.High,
            )

            val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
            assertEquals(engine.apiValue, parameters["engine"]?.jsonPrimitive?.contentOrNull)
            assertFalse(parameters.containsKey("search_context_size"))
        }
    }

    @Test
    fun theWebSearchToolAcceptsZeroResultsPerSearchAndLargeLimits() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(
            webSearch = true,
            maxSearches = Int.MAX_VALUE,
            maxResults = 0,
            totalResultsLimit = Int.MAX_VALUE,
        )

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals(Int.MAX_VALUE, parameters["max_uses"]?.jsonPrimitive?.int)
        assertEquals(0, parameters["max_results"]?.jsonPrimitive?.int)
        assertEquals(Int.MAX_VALUE, parameters["max_total_results"]?.jsonPrimitive?.int)
    }

    @Test
    fun theWebSearchToolAcceptsZeroMaxSearches() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(webSearch = true, maxSearches = 0)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals(0, parameters["max_uses"]?.jsonPrimitive?.int)
    }

    @Test
    fun withShellTheOpenRouterShellToolIsOfferedWithTheOpenRouterEngineAndAnOpenNetworkPolicy() {
        enqueueStream(event(chunk("Listed.")), event("[DONE]"))

        val output = streamAll(shell = true).joinToString("")

        assertEquals("Listed.", output)
        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement(
                    """{"type":"openrouter:shell","parameters":{"engine":"openrouter",""" +
                        """"environment":{"type":"container_auto",""" +
                        """"network_policy":{"type":"allowlist","allowed_domains":["*"]}}}}""",
                ),
            ),
            tools.toList(),
        )
    }

    @Test
    fun withoutShellNoToolIsOfferedForIt() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll()

        assertNull(bodyOf(server.takeRequest())["tools"])
    }

    @Test
    fun withDateTimeTheToolReportsTheChosenTimeZone() {
        enqueueStream(event(chunk("It is Monday.")), event("[DONE]"))

        val output = streamAll(datetime = true, dateTimeZone = "America/New_York").joinToString("")

        assertEquals("It is Monday.", output)
        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(Json.parseToJsonElement("""{"type":"openrouter:datetime","parameters":{"timezone":"America/New_York"}}""")),
            tools.toList(),
        )
    }

    @Test
    fun withDateTimeAndNoChosenTimeZoneTheToolReportsTheDeviceTimeZone() {
        enqueueStream(event(chunk("It is Monday.")), event("[DONE]"))

        streamAll(datetime = true)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals(ZoneId.systemDefault().id, parameters["timezone"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theShellToolIsOfferedAlongsideTheSearchAndPlotTools() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true, shell = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("function", "openrouter:web_search", "openrouter:shell"),
            tools.map { it["type"]?.jsonPrimitive?.contentOrNull },
        )
    }

    @Test
    fun theDateTimeToolIsOfferedAfterTheOtherServerTools() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true, shell = true, datetime = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("function", "openrouter:web_search", "openrouter:shell", "openrouter:datetime"),
            tools.map { it["type"]?.jsonPrimitive?.contentOrNull },
        )
    }

    @Test
    fun perplexityIsAskedForAtMostTwentyResults() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(webSearch = true, engine = WebSearchEngine.Perplexity, maxResults = 25)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals("perplexity", parameters["engine"]?.jsonPrimitive?.contentOrNull)
        assertEquals(20, parameters["max_results"]?.jsonPrimitive?.int)
    }

    @Test
    fun withWebFetchTheOpenRouterFetchToolIsOfferedWithTheEngineAndTheLimits() {
        enqueueStream(event(chunk("Fetched it.")), event("[DONE]"))

        streamAll(webFetch = true, fetchEngine = WebFetchEngine.OpenRouter)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement(
                    """{"type":"openrouter:web_fetch","parameters":{"engine":"openrouter","max_uses":10,"max_content_tokens":100000}}""",
                ),
            ),
            tools.toList(),
        )
    }

    @Test
    fun theWebFetchToolUsesTheExaEngineByDefault() {
        enqueueStream(event(chunk("Fetched it.")), event("[DONE]"))

        streamAll(webFetch = true)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals("exa", parameters["engine"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theWebFetchToolUsesTheMaxFetchesAndContentTokensItIsGiven() {
        enqueueStream(event(chunk("Fetched it.")), event("[DONE]"))

        streamAll(webFetch = true, fetchMaxUses = 3, fetchMaxContentTokens = 20000)

        val parameters = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject
        assertEquals(3, parameters["max_uses"]?.jsonPrimitive?.int)
        assertEquals(20000, parameters["max_content_tokens"]?.jsonPrimitive?.int)
    }

    @Test
    fun noWebFetchToolIsSentWhenWebFetchIsOff() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(webFetch = false)

        assertFalse(bodyOf(server.takeRequest()).containsKey("tools"))
    }

    @Test
    fun theWebFetchToolIsOfferedAfterTheWebSearchToolAndBeforeTheShellTool() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true, webFetch = true, shell = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("function", "openrouter:web_search", "openrouter:web_fetch", "openrouter:shell"),
            tools.map { it["type"]?.jsonPrimitive?.contentOrNull },
        )
    }

    @Test
    fun theWebSearchToolIsOfferedAlongsideThePlotToolWhenBothAreOn() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("function", "openrouter:web_search"),
            tools.map { it["type"]?.jsonPrimitive?.contentOrNull },
        )
        assertEquals("plot_functions", tools[0]["name"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun theWebSearchToolIsOfferedOnEveryRoundOfAToolReply() {
        val arguments = """{"functions":[{"expression":"x"}],"x_min":0,"x_max":1}"""
        enqueueStream(toolCallChunk(arguments, id = "call_1", name = "plot_functions"), event("[DONE]"))
        enqueueStream(event(chunk("Done.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true)

        repeat(2) {
            val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
            assertEquals(2, tools.size)
            assertEquals("openrouter:web_search", tools[1]["type"]?.jsonPrimitive?.contentOrNull)
        }
    }

    @Test
    fun toolsAreNoLongerOfferedAfterTheRoundLimit() {
        val arguments = """{"functions":[{"expression":"x"}],"x_min":0,"x_max":1}"""
        repeat(MaxToolRounds) {
            enqueueStream(toolCallChunk(arguments, id = "call_$it", name = "plot_functions"), event("[DONE]"))
        }
        enqueueStream(event(chunk("Enough.")), event("[DONE]"))

        val output = streamAll(supportsTools = true).joinToString("")

        assertTrue(output.endsWith("\n```\n\nEnough."))
        repeat(MaxToolRounds) { assertTrue(bodyOf(server.takeRequest()).containsKey("tools")) }
        assertFalse(bodyOf(server.takeRequest()).containsKey("tools"))
    }

    @Test
    fun aStreamThatEndsInsideAToolCallIsInterruptedWithoutRunningIt() {
        enqueueStream(argumentsDelta("{\"functions\":["), closeAfterBody = true)
        val received = mutableListOf<String>()

        assertThrows(ChatInterruptedException::class.java) { streamInto(received, supportsTools = true) }

        assertEquals(emptyList<String>(), received)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aFinishedWebSearchIsShownAsASearchBlockBeforeTheReplyText() {
        val item = webSearchItem("latest news", sources = 2)
        enqueueStream(outputItemDone(item), event(chunk("Here are the news.")), event("[DONE]"))

        val output = streamAll(webSearch = true, engine = WebSearchEngine.Parallel).joinToString("")

        assertEquals(
            "\n\n```web-search\n{\"query\":\"latest news\",\"results\":2,\"sources\":[" +
                "\"https://a.example/1\",\"https://a.example/2\"],\"engine\":\"Parallel\"}\n```\n\n" +
                serverItemBlock(Json.parseToJsonElement(item) as JsonObject) + "Here are the news.",
            output,
        )
    }

    @Test
    fun aSearchWithoutCitedSourcesOrTextStillShowsItsRow() {
        val item = webSearchItem("latest news", sources = 0)
        enqueueStream(outputItemDone(item), event("[DONE]"))

        val output = streamAll(webSearch = true).joinToString("")

        assertEquals(
            "\n\n```web-search\n{\"query\":\"latest news\",\"results\":0,\"engine\":\"Exa\"}\n```\n\n" +
                serverItemBlock(Json.parseToJsonElement(item) as JsonObject),
            output,
        )
    }

    @Test
    fun eachFinishedWebSearchInARoundIsShownOnItsOwn() {
        enqueueStream(
            outputItemDone(webSearchItem("first", sources = 1)),
            outputItemDone(webSearchItem("second", sources = 3)),
            event(chunk("Done.")),
            event("[DONE]"),
        )

        val output = streamAll(webSearch = true).joinToString("")

        assertTrue(
            output.startsWith(
                "\n\n```web-search\n{\"query\":\"first\",\"results\":1,\"sources\":[\"https://a.example/1\"]," +
                    "\"engine\":\"Exa\"}\n```\n\n",
            ),
        )
        assertTrue(
            output.contains(
                "\n\n```web-search\n{\"query\":\"second\",\"results\":3," +
                    "\"sources\":[\"https://a.example/1\",\"https://a.example/2\",\"https://a.example/3\"]," +
                    "\"engine\":\"Exa\"}\n```\n\n",
            ),
        )
        assertTrue(output.endsWith("Done."))
    }

    @Test
    fun aReplyWithoutASearchHasNoSearchBlock() {
        enqueueStream(event(chunk("Plain.")), event("[DONE]"))

        assertEquals("Plain.", streamAll(webSearch = true).joinToString(""))
    }

    @Test
    fun aFetchedPageIsShownAsABlockBeforeTheReplyText() {
        enqueueStream(
            event("""{"type":"response.output_item.done","item":{"id":"wf_1","type":"openrouter:web_fetch","url":"https://a.example/page","status":"completed"}}"""),
            event(chunk("Read it.")),
            event("[DONE]"),
        )

        val output = streamAll(webFetch = true, fetchEngine = WebFetchEngine.Parallel).joinToString("")

        // The status block is shown, and the fetch item is kept in a hidden block for the model.
        val item = "{\"id\":\"wf_1\",\"type\":\"openrouter:web_fetch\",\"url\":\"https://a.example/page\",\"status\":\"completed\"}"
        assertEquals(
            "\n\n```web-fetch\n{\"url\":\"https://a.example/page\",\"engine\":\"Parallel\"}\n```\n\n" +
                "\n\n```server-item\n$item\n```\n\n" +
                "Read it.",
            output,
        )
    }

    @Test
    fun aShellCommandIsShownAsABlockBeforeTheReplyText() {
        val item = """{"type":"openrouter:shell","action":{"commands":["ls -la","cat /etc/os-release"]},"call_id":"c1"}"""
        enqueueStream(
            event("""{"type":"response.output_item.done","item":$item}"""),
            event(chunk("Listed.")),
            event("[DONE]"),
        )

        val output = streamAll(shell = true).joinToString("")

        assertEquals("\n\n```shell-command\n{\"commands\":[\"ls -la\",\"cat /etc/os-release\"],\"item\":$item}\n```\n\nListed.", output)
    }

    @Test
    fun aShellRunIsReplayedAsItsItemOnTheNextRequest() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "List"),
                ChatMessage(ChatRole.ASSISTANT, shellBlock(ShellItem) + "Listed."),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals(
            listOf(
                Json.parseToJsonElement("""{"type":"message","role":"user","content":[{"type":"input_text","text":"List"}]}"""),
                Json.parseToJsonElement(ShellItem),
                Json.parseToJsonElement(
                    """{"type":"message","role":"assistant","id":"msg_1_1","status":"completed",""" +
                        """"content":[{"type":"output_text","text":"\n\nListed.","annotations":[]}]}""",
                ),
                Json.parseToJsonElement("""{"type":"message","role":"user","content":[{"type":"input_text","text":"Again"}]}"""),
            ),
            input.toList(),
        )
    }

    @Test
    fun aLaterShellRunUsesTheContainerOfTheLatestRun() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "List"),
                ChatMessage(ChatRole.ASSISTANT, shellBlock(ShellItem) + "Listed."),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val tool = bodyOf(server.takeRequest())["tools"]!!.jsonArray.single().jsonObject
        assertEquals(
            Json.parseToJsonElement(
                """{"type":"container_reference","container_id":"gen_abc",""" +
                    """"network_policy":{"type":"allowlist","allowed_domains":["*"]}}""",
            ),
            tool["parameters"]!!.jsonObject["environment"],
        )
    }

    @Test
    fun aShellBlockWithoutItsItemIsReplayedAsText() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))
        val block = "\n\n```shell-command\n{\"commands\":[\"ls\"]}\n```\n\nListed."

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "List"),
                ChatMessage(ChatRole.ASSISTANT, block),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val request = bodyOf(server.takeRequest())
        val assistant = request["input"]!!.jsonArray[1].jsonObject
        assertEquals("msg_1", assistant["id"]!!.jsonPrimitive.content)
        assertEquals(block, textOf(assistant))
        val environment = request["tools"]!!.jsonArray.single().jsonObject["parameters"]!!.jsonObject["environment"]
        assertEquals("container_auto", environment!!.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun aShellRunIsReplayedWhenTheModelAlsoCallsATool() {
        val shellEvent = event("""{"type":"response.output_item.done","item":$ShellItem}""")
        enqueueStream(shellEvent, toolCallChunk("{}"), event("[DONE]"))
        enqueueStream(event(chunk("Done.")), event("[DONE]"))

        streamAll(supportsTools = true, shell = true)

        bodyOf(server.takeRequest())
        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertTrue(input.contains(Json.parseToJsonElement(ShellItem)))
    }

    @Test
    fun aFunctionCallIsReplayedWithTheIdOfItsItem() {
        enqueueStream(toolCallChunk("{}", itemId = "fc_1"), event("[DONE]"))
        enqueueStream(event(chunk("Done.")), event("[DONE]"))

        streamAll(supportsTools = true)

        bodyOf(server.takeRequest())
        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertTrue(
            input.contains(
                Json.parseToJsonElement(
                    """{"type":"function_call","id":"fc_1","call_id":"call_1",""" +
                        """"name":"plot_functions","arguments":"{}"}""",
                ),
            ),
        )
    }

    @Test
    fun aWebSearchIsReplayedAsItsItemAndItsStatusLineIsLeftOut() {
        val search = """{"id":"ws_1","type":"openrouter:web_search","status":"completed",""" +
            """"action":{"type":"search","query":"android news"}}"""
        enqueueStream(event(chunk("Here are results.")), event("[DONE]"))
        val content = "\n\n```server-item\n$search\n```\n\n" +
            "\n\n```web-search\n{\"query\":\"android news\",\"results\":3}\n```\n\n" +
            "Here are results."

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "Android news"),
                ChatMessage(ChatRole.ASSISTANT, content),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals(4, input.size)
        assertEquals(Json.parseToJsonElement(search), input[1])
        assertEquals("Here are results.", textOf(input[2].jsonObject).trim())
        assertFalse(input.toString().contains("```"))
    }

    @Test
    fun aDateTimeLookupIsReplayedAsItsItemAndItsStatusLineIsLeftOut() {
        val lookup = """{"id":"dt_1","type":"openrouter:datetime","status":"completed"}"""
        enqueueStream(event(chunk("It is noon.")), event("[DONE]"))
        val content = "\n\n```datetime-status\n```\n\n" +
            "\n\n```server-item\n$lookup\n```\n\n" +
            "It is noon."

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "What time is it?"),
                ChatMessage(ChatRole.ASSISTANT, content),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals(4, input.size)
        assertEquals(Json.parseToJsonElement(lookup), input[1])
        assertEquals("It is noon.", textOf(input[2].jsonObject).trim())
        assertFalse(input.toString().contains("```"))
    }

    @Test
    fun aStreamedReasoningIsWrittenAsAReasoningBlockBeforeTheReplyText() {
        enqueueStream(
            reasoningDelta("Think \"hard\"\n"),
            event("""{"type":"response.reasoning_text.done","text":"Think \"hard\"\n"}"""),
            event(chunk("Answer")),
            event("[DONE]"),
        )

        val output = streamAll().joinToString("")

        assertEquals("\n\n```reasoning\n{\"text\":\"Think \\\"hard\\\"\\n\"}\n```\n\nAnswer", output)
    }

    @Test
    fun aReasoningBlockIsNotReplayedToTheModel() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))
        val content = "\n\n```reasoning\n{\"text\":\"Secret plan\"}\n```\n\nIt is noon."

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "What time is it?"),
                ChatMessage(ChatRole.ASSISTANT, content),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals("It is noon.", textOf(input[1].jsonObject).trim())
        assertFalse(input.toString().contains("Secret plan"))
    }

    @Test
    fun aReasoningBlockLeftOpenByAnInterruptedReplyIsNotReplayedToTheModel() {
        enqueueStream(event(chunk("Again.")), event("[DONE]"))
        val content = "It is noon.\n\n```reasoning\n{\"text\":\"Secret plan"

        streamMessages(
            listOf(
                ChatMessage(ChatRole.USER, "What time is it?"),
                ChatMessage(ChatRole.ASSISTANT, content),
                ChatMessage(ChatRole.USER, "Again"),
            ),
        )

        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray
        assertEquals("It is noon.", textOf(input[1].jsonObject).trim())
        assertFalse(input.toString().contains("Secret plan"))
    }

    @Test
    fun aDateTimeLookupIsShownAsAStatusBlockBeforeTheReplyText() {
        enqueueStream(
            event(
                """{"type":"response.output_item.added","item":{"type":"openrouter:datetime","status":"in_progress"}}""",
            ),
            event(chunk("It is noon.")),
            event("[DONE]"),
        )

        val output = streamAll(datetime = true, dateTimeZone = "America/New_York").joinToString("")

        assertEquals("\n\n```datetime-status\n```\n\nIt is noon.", output)
    }

    @Test
    fun aGeneratedImageIsShownAsABlockBeforeTheReplyText() {
        val item = """{"type":"image_generation_call","status":"completed","result":"data:image/jpeg;base64,QUJD"}"""
        enqueueStream(
            event("""{"type":"response.output_item.done","item":$item}"""),
            event(chunk("Here it is.")),
            event("[DONE]"),
        )

        val output = streamAll().joinToString("")

        assertEquals(
            "\n\n```generated-image\n{\"url\":\"data:image/jpeg;base64,QUJD\"}\n```\n\nHere it is.",
            output,
        )
    }

    @Test
    fun aGeneratedImageIsNotSentBackToTheModel() {
        enqueueStream(event("[DONE]"))
        val reply = "Here it is.\n\n```generated-image\n{\"url\":\"data:image/png;base64,QUJD\"}\n```\n\nWhat else?"

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Draw a dog"),
                    ChatMessage(ChatRole.ASSISTANT, reply),
                    ChatMessage(ChatRole.USER, "Thanks"),
                ),
            ).collect {}
        }

        val request = server.takeRequest()
        assertFalse(requireNotNull(request.body).utf8().contains("QUJD"))
        val input = bodyOf(request)["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals("Here it is.\n\nWhat else?", textOf(input[1]))
    }

    @Test
    fun generatedVideosAreNotSentBackToTheModel() {
        enqueueStream(event("[DONE]"))

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Draw a dog"),
                    ChatMessage(
                        ChatRole.ASSISTANT,
                        "",
                        generatedVideos = listOf("generated-video.mp4"),
                    ),
                    ChatMessage(ChatRole.USER, "Thanks"),
                ),
            ).collect {}
        }

        val request = server.takeRequest()
        assertFalse(requireNotNull(request.body).utf8().contains("generated-video.mp4"))
        val input = bodyOf(request)["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals(false, input.any { it["type"]?.jsonPrimitive?.contentOrNull == "input_video" })
    }

    @Test
    fun generatedAudioIsNotSentBackToTheModel() {
        enqueueStream(event("[DONE]"))

        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Say hello"),
                    ChatMessage(
                        ChatRole.ASSISTANT,
                        "",
                        generatedAudios = listOf("generated-audio.wav"),
                    ),
                    ChatMessage(ChatRole.USER, "Thanks"),
                ),
            ).collect {}
        }

        val request = server.takeRequest()
        assertFalse(requireNotNull(request.body).utf8().contains("generated-audio.wav"))
        val input = bodyOf(request)["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals(false, input.any { it["type"]?.jsonPrimitive?.contentOrNull == "input_audio" })
    }

    @Test
    fun aStreamedRequestHasReasoningOffAndNoProviderPreferenceByDefault() {
        enqueueStream(event("[DONE]"))

        collectReply()

        val body = bodyOf(server.takeRequest())
        assertEquals(true, body["stream"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(false, body["reasoning"]!!.jsonObject["enabled"]?.jsonPrimitive?.booleanOrNull)
        assertFalse(body.containsKey("provider"))
    }

    @Test
    fun zeroDataRetentionAsksForProvidersThatDoNotRetainData() {
        enqueueStream(event("[DONE]"))

        collectReply(zeroDataRetention = true)

        val provider = bodyOf(server.takeRequest())["provider"]!!.jsonObject
        assertEquals(true, provider["zdr"]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun thePickedProviderIsTheOnlyProviderOfTheRequest() {
        enqueueStream(event("[DONE]"))

        collectReply(providerTag = "google-vertex/global")

        val provider = bodyOf(server.takeRequest())["provider"]!!.jsonObject
        assertEquals(listOf("google-vertex/global"), provider["only"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertFalse(provider.containsKey("zdr"))
    }

    @Test
    fun thePickedProviderIsSentWithZeroDataRetention() {
        enqueueStream(event("[DONE]"))

        collectReply(zeroDataRetention = true, providerTag = "anthropic")

        val provider = bodyOf(server.takeRequest())["provider"]!!.jsonObject
        assertEquals(true, provider["zdr"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(listOf("anthropic"), provider["only"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun reasoningIsAskedForWhenItIsOn() {
        enqueueStream(event("[DONE]"))

        collectReply(reasoning = true)

        assertEquals(true, bodyOf(server.takeRequest())["reasoning"]!!.jsonObject["enabled"]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun theReasoningEffortIsAskedForWhenReasoningIsOn() {
        enqueueStream(event("[DONE]"))

        collectReply(reasoning = true, reasoningEffort = "high")

        val reasoning = bodyOf(server.takeRequest())["reasoning"]!!.jsonObject
        assertEquals("high", reasoning["effort"]?.jsonPrimitive?.content)
    }

    @Test
    fun theReasoningEffortIsLeftOutWhenReasoningIsOff() {
        enqueueStream(event("[DONE]"))

        collectReply(reasoning = false, reasoningEffort = "high")

        assertFalse(bodyOf(server.takeRequest())["reasoning"]!!.jsonObject.containsKey("effort"))
    }

    @Test
    fun theSamplingParametersThatAreSetAreSentWithTheRequest() {
        enqueueStream(event("[DONE]"))

        collectReply(
            sampling = ModelSamplingSettings(
                temperature = 0.7f,
                topP = 0.9f,
                topK = 40,
                minP = 0.05f,
                topA = 0.2f,
                frequencyPenalty = 0.5f,
                presencePenalty = -0.5f,
                repetitionPenalty = 1.1f,
                seed = 42,
            ),
        )

        val body = bodyOf(server.takeRequest())
        assertEquals("0.7", body["temperature"]?.jsonPrimitive?.content)
        assertEquals("0.9", body["top_p"]?.jsonPrimitive?.content)
        assertEquals("40", body["top_k"]?.jsonPrimitive?.content)
        assertEquals("0.05", body["min_p"]?.jsonPrimitive?.content)
        assertEquals("0.2", body["top_a"]?.jsonPrimitive?.content)
        assertEquals("0.5", body["frequency_penalty"]?.jsonPrimitive?.content)
        assertEquals("-0.5", body["presence_penalty"]?.jsonPrimitive?.content)
        assertEquals("1.1", body["repetition_penalty"]?.jsonPrimitive?.content)
        assertEquals("42", body["seed"]?.jsonPrimitive?.content)
    }

    @Test
    fun theSamplingParametersThatAreNotSetAreLeftOutOfTheRequest() {
        enqueueStream(event("[DONE]"))

        collectReply(sampling = ModelSamplingSettings(temperature = 0.7f))

        val body = bodyOf(server.takeRequest())
        assertEquals("0.7", body["temperature"]?.jsonPrimitive?.content)
        listOf("top_p", "top_k", "min_p", "top_a", "frequency_penalty", "presence_penalty", "repetition_penalty", "seed")
            .forEach { assertFalse(it, body.containsKey(it)) }
    }

    @Test
    fun theFileParserEngineIsSentAsTheFileParserPluginOfTheRequest() {
        enqueueStream(event("[DONE]"))

        collectReply(fileParserEngine = FileParserEngine.MistralOcr)

        val plugins = bodyOf(server.takeRequest())["plugins"]!!.jsonArray
        assertEquals(
            listOf(Json.parseToJsonElement("""{"id":"file-parser","pdf":{"engine":"mistral-ocr"}}""")),
            plugins.toList(),
        )
    }

    @Test
    fun eachEngineIsSentWithItsOpenRouterName() {
        listOf(
            FileParserEngine.CloudflareAi to "cloudflare-ai",
            FileParserEngine.Native to "native",
        ).forEach { (engine, name) ->
            enqueueStream(event("[DONE]"))

            collectReply(fileParserEngine = engine)

            val pdf = bodyOf(server.takeRequest())["plugins"]!!.jsonArray.single().jsonObject["pdf"]!!.jsonObject
            assertEquals(name, pdf["engine"]?.jsonPrimitive?.content)
        }
    }

    @Test
    fun theAutomaticFileParserEngineLeavesThePluginOutOfTheRequest() {
        enqueueStream(event("[DONE]"))

        collectReply(fileParserEngine = FileParserEngine.Automatic)

        assertNull(bodyOf(server.takeRequest())["plugins"])
    }

    @Test
    fun aNonStreamedRequestAsksForOneResponseAndEmitsItsText() {
        enqueueResponse(messageResponse("Hello there"))

        assertEquals("Hello there", collectReply(streaming = false))

        assertEquals(false, bodyOf(server.takeRequest())["stream"]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun aNonStreamedReplyShowsItsSearchesAsAStreamedOneDoes() {
        val item = webSearchItem("latest news", sources = 2)
        enqueueStream(outputItemDone(item), event(chunk("Answer")), event("[DONE]"))
        val streamed = collectReply()
        enqueueResponse(
            """{"status":"completed","output":[$item,""" +
                """{"type":"message","role":"assistant","content":[{"type":"output_text","text":"Answer","annotations":[]}]}]}""",
        )

        val whole = collectReply(streaming = false)

        assertTrue(streamed.startsWith("\n\n```web-search"))
        assertEquals(streamed, whole)
    }

    @Test
    fun aNonStreamedToolCallIsRunAndItsResultIsSentBack() {
        enqueueResponse(
            """{"output":[{"type":"function_call","call_id":"c1","name":"plot_functions","arguments":"{}"}]}""",
        )
        enqueueResponse(messageResponse("Done."))

        assertEquals("Done.", collectReply(streaming = false, supportsTools = true))

        assertEquals(2, server.requestCount)
        bodyOf(server.takeRequest())
        val input = bodyOf(server.takeRequest())["input"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("function_call", "function_call_output"), input.takeLast(2).map { it["type"]?.jsonPrimitive?.contentOrNull })
    }

    @Test
    fun anErrorInANonStreamedResponseIsReported() {
        enqueueResponse("""{"error":{"message":"Model is overloaded"}}""")

        val error = assertThrows(ChatStreamException::class.java) { collectReply(streaming = false) }

        assertEquals("Model is overloaded", error.message)
    }

    /** Sends one question and returns the text of the reply, collected as the app would show it. */
    private fun collectReply(
        streaming: Boolean = true,
        zeroDataRetention: Boolean = false,
        reasoning: Boolean = false,
        reasoningEffort: String? = null,
        supportsTools: Boolean = false,
        sampling: ModelSamplingSettings = ModelSamplingSettings(),
        fileParserEngine: FileParserEngine = DefaultFileParserEngine,
        providerTag: String? = null,
    ): String {
        val received = mutableListOf<String>()
        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(ChatMessage(ChatRole.USER, "Hi")),
                supportsTools = supportsTools,
                zeroDataRetention = zeroDataRetention,
                streaming = streaming,
                reasoning = reasoning,
                reasoningEffort = reasoningEffort,
                sampling = sampling,
                fileParserEngine = fileParserEngine,
                providerTag = providerTag,
            ).collect { received += it }
        }
        return received.joinToString("")
    }

    private fun enqueueResponse(body: String) {
        server.enqueue(MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build())
    }

    /** A whole response with one message whose text is [text]. */
    private fun messageResponse(text: String): String =
        """{"status":"completed","output":[{"type":"message","role":"assistant","content":[""" +
            """{"type":"output_text","text":"$text","annotations":[]}]}]}"""

    /** A finished web search item for [query], with [sources] sources, as OpenRouter sends it when the search completes. */
    private fun webSearchItem(query: String, sources: Int = 2): String {
        val urls = (1..sources).joinToString(",") { """{"type":"url","url":"https://a.example/$it"}""" }
        return """{"id":"ws_1","type":"openrouter:web_search","status":"completed",""" +
            """"action":{"type":"search","query":${JsonPrimitive(query)},"sources":[$urls]}}"""
    }

    /** The event that finishes the output item [item]. */
    private fun outputItemDone(item: String): String =
        event("""{"type":"response.output_item.done","output_index":0,"item":$item}""")

    /** One complete event: a `data:` line followed by the blank line that ends it. */
    private fun event(payload: String) = "data: $payload\n\n"

    /** A finished `openrouter:shell` item, as OpenRouter returns it: its output and the container it ran in. */
    private val ShellItem = """{"type":"openrouter:shell","id":"st_1","status":"completed","action":{"commands":["ls"]},""" +
        """"call_id":"c1","container_id":"gen_abc","arguments":"{\"commands\":[\"ls\"]}",""" +
        """"output":[{"stdout":"a.txt\n","stderr":"","outcome":{"type":"exit","exit_code":0}}]}"""

    private fun chunk(content: String) = """{"type":"response.output_text.delta","delta":"$content"}"""

    /** A piece of the arguments of a function call that is still being streamed. */
    private fun argumentsDelta(arguments: String) =
        event("""{"type":"response.function_call_arguments.delta","delta":${JsonPrimitive(arguments)}}""")

    /** A piece of the model's reasoning, as the Responses API streams it. */
    private fun reasoningDelta(text: String) =
        event("""{"type":"response.reasoning_text.delta","delta":${JsonPrimitive(text)}}""")

    /** The item the Responses API sends once a function call is complete, with its call id, name and arguments. */
    private fun toolCallChunk(
        arguments: String,
        id: String = "call_1",
        name: String = "plot_functions",
        itemId: String? = null,
    ): String {
        val item = buildString {
            append("""{"type":"function_call",""")
            itemId?.let { append(""""id":${JsonPrimitive(it)},""") }
            append(""""call_id":${JsonPrimitive(id)},""")
            append(""""name":${JsonPrimitive(name)},"arguments":${JsonPrimitive(arguments)}}""")
        }
        return event("""{"type":"response.output_item.done","output_index":0,"item":$item}""")
    }

    /** The text of a message item, which holds it in its first content part. */
    private fun textOf(item: JsonObject): String =
        item["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

    private fun bodyOf(request: mockwebserver3.RecordedRequest) =
        Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject

    /** The shell run block the app writes for [item], as it is stored in the text of a reply. */
    private fun shellBlock(item: String): String = "\n\n```shell-command\n{\"commands\":[\"ls\"],\"item\":$item}\n```\n\n"

    private fun streamMessages(messages: List<ChatMessage>) {
        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = messages,
                shell = true,
            ).collect {}
        }
    }

    private fun enqueueStream(
        vararg parts: String,
        throttled: Boolean = false,
        closeAfterBody: Boolean = false,
    ) {
        val response = MockResponse.Builder()
            .addHeader("Content-Type", "text/event-stream")
            .body(parts.joinToString(""))
        if (throttled) response.throttleBody(8, 1, TimeUnit.MILLISECONDS)
        if (closeAfterBody) response.onResponseEnd(SocketEffect.ShutdownConnection)
        server.enqueue(response.build())
    }

    private fun streamAll(
        supportsTools: Boolean = false,
        webSearch: Boolean = false,
        engine: WebSearchEngine = DefaultWebSearchEngine,
        mode: WebSearchMode? = null,
        modeCatalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
        contextSize: WebSearchContextSize = DefaultWebSearchContextSize,
        maxSearches: Int = DefaultWebSearchMaxSearches,
        maxResults: Int = DefaultWebSearchMaxResults,
        totalResultsLimit: Int = DefaultWebSearchTotalResultsLimit,
        webFetch: Boolean = false,
        fetchEngine: WebFetchEngine = DefaultWebFetchEngine,
        fetchMaxUses: Int = DefaultWebFetchMaxUses,
        fetchMaxContentTokens: Int = DefaultWebFetchMaxContentTokens,
        shell: Boolean = false,
        datetime: Boolean = false,
        dateTimeZone: String? = null,
        nameChat: Boolean = false,
        onChatTitle: (String) -> Unit = {},
    ): List<String> {
        val received = mutableListOf<String>()
        streamInto(
            received,
            supportsTools,
            webSearch,
            engine,
            mode,
            modeCatalog,
            contextSize,
            maxSearches,
            maxResults,
            totalResultsLimit,
            webFetch,
            fetchEngine,
            fetchMaxUses,
            fetchMaxContentTokens,
            shell,
            datetime,
            dateTimeZone,
            nameChat,
            onChatTitle,
        )
        return received
    }

    private fun streamInto(
        received: MutableList<String>,
        supportsTools: Boolean = false,
        webSearch: Boolean = false,
        engine: WebSearchEngine = DefaultWebSearchEngine,
        mode: WebSearchMode? = null,
        modeCatalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
        contextSize: WebSearchContextSize = DefaultWebSearchContextSize,
        maxSearches: Int = DefaultWebSearchMaxSearches,
        maxResults: Int = DefaultWebSearchMaxResults,
        totalResultsLimit: Int = DefaultWebSearchTotalResultsLimit,
        webFetch: Boolean = false,
        fetchEngine: WebFetchEngine = DefaultWebFetchEngine,
        fetchMaxUses: Int = DefaultWebFetchMaxUses,
        fetchMaxContentTokens: Int = DefaultWebFetchMaxContentTokens,
        shell: Boolean = false,
        datetime: Boolean = false,
        dateTimeZone: String? = null,
        nameChat: Boolean = false,
        onChatTitle: (String) -> Unit = {},
    ) {
        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(ChatMessage(ChatRole.USER, "Hi")),
                supportsTools = supportsTools,
                webSearch = webSearch,
                webSearchEngine = engine,
                webSearchMode = mode,
                webSearchModeCatalog = modeCatalog,
                webSearchContextSize = contextSize,
                webSearchMaxSearches = maxSearches,
                webSearchMaxResults = maxResults,
                webSearchTotalResultsLimit = totalResultsLimit,
                webFetch = webFetch,
                webFetchEngine = fetchEngine,
                webFetchMaxUses = fetchMaxUses,
                webFetchMaxContentTokens = fetchMaxContentTokens,
                shell = shell,
                datetime = datetime,
                dateTimeZone = dateTimeZone,
                nameChat = nameChat,
                onChatTitle = onChatTitle,
            ).collect { received += it }
        }
    }

}
