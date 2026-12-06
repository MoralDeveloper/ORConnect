package com.example.aichat.data.chat

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.example.aichat.data.OpenRouterAttribution
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.ui.reply.parseChartSpec
import java.util.concurrent.TimeUnit

class OpenRouterChatServiceTest {

    private val server = MockWebServer()
    private lateinit var service: OpenRouterChatService

    @Before
    fun startServer() {
        server.start()
        service = OpenRouterChatService(OkHttpClient(), server.url("/api/v1/chat/completions").toString())
    }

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
    fun chunksWithoutTextAreSkipped() {
        enqueueStream(
            event("""{"choices":[{"delta":{"role":"assistant","content":null}}]}"""),
            event(chunk("Hi")),
            event("""{"choices":[],"usage":{"prompt_tokens":10,"completion_tokens":1}}"""),
            event("[DONE]"),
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
                    ChatMessage(ChatRole.ASSISTANT, "Hello"),
                    ChatMessage(ChatRole.USER, "How are you?"),
                ),
            ).collect {}
        }

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/chat/completions", request.url.encodedPath)
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertTrue(request.headers["Content-Type"].orEmpty().startsWith("application/json"))

        val body = Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject
        assertEquals("openai/gpt-4o", body["model"]?.jsonPrimitive?.contentOrNull)
        assertEquals(true, body["stream"]?.jsonPrimitive?.booleanOrNull)
        val messages = body["messages"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("system", "user", "assistant", "user"),
            messages.map { it["role"]?.jsonPrimitive?.contentOrNull },
        )
        assertEquals(
            listOf("Hi", "Hello", "How are you?"),
            messages.drop(1).map { it["content"]?.jsonPrimitive?.contentOrNull },
        )
    }

    @Test
    fun sendsTheSystemPromptAsTheFirstMessage() {
        enqueueStream(event("[DONE]"))

        streamAll()

        val body = Json.parseToJsonElement(requireNotNull(server.takeRequest().body).utf8()).jsonObject
        val system = body["messages"]!!.jsonArray.first().jsonObject
        assertEquals("system", system["role"]?.jsonPrimitive?.contentOrNull)
        assertEquals(SystemPrompt, system["content"]?.jsonPrimitive?.contentOrNull)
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
            toolCallChunk(arguments.take(20), id = "call_1", name = "plot_functions"),
            toolCallChunk(arguments.drop(20)),
            event("[DONE]"),
        )
        enqueueStream(event(chunk("Done.")), event("[DONE]"))

        val output = streamAll(supportsTools = true).joinToString("")

        assertTrue(output, output.startsWith("Here it is.\n\n```chart\n"))
        assertTrue(output, output.endsWith("\n```\n\nDone."))
        assertNotNull(parseChartSpec(output.substringAfter("```chart\n").substringBefore("\n```")))

        val first = bodyOf(server.takeRequest())
        val tool = first["tools"]!!.jsonArray.single().jsonObject
        assertEquals("plot_functions", tool["function"]!!.jsonObject["name"]?.jsonPrimitive?.contentOrNull)
        assertTrue(first["messages"]!!.jsonArray.first().jsonObject["content"]!!.jsonPrimitive.content.contains("plot_functions tool is available"))

        val messages = bodyOf(server.takeRequest())["messages"]!!.jsonArray.map { it.jsonObject }
        val calls = messages[messages.size - 2]
        val result = messages.last()
        assertEquals("assistant", calls["role"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Here it is.", calls["content"]?.jsonPrimitive?.contentOrNull)
        val sentCall = calls["tool_calls"]!!.jsonArray.single().jsonObject
        assertEquals("call_1", sentCall["id"]?.jsonPrimitive?.contentOrNull)
        assertEquals("function", sentCall["type"]?.jsonPrimitive?.contentOrNull)
        assertEquals(arguments, sentCall["function"]!!.jsonObject["arguments"]?.jsonPrimitive?.contentOrNull)
        assertEquals("tool", result["role"]?.jsonPrimitive?.contentOrNull)
        assertEquals("call_1", result["tool_call_id"]?.jsonPrimitive?.contentOrNull)
        assertTrue(result["content"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("Drew 1 function(s)"))
    }

    @Test
    fun aFailedPlotCallReturnsItsErrorToTheModelToCorrect() {
        val arguments = """{"functions":[{"expression":"sqrt(x"}],"x_min":0,"x_max":1}"""
        enqueueStream(toolCallChunk(arguments, id = "call_1", name = "plot_functions"), event("[DONE]"))
        enqueueStream(event(chunk("Sorry.")), event("[DONE]"))

        val output = streamAll(supportsTools = true).joinToString("")

        assertEquals("Sorry.", output)
        bodyOf(server.takeRequest())
        val result = bodyOf(server.takeRequest())["messages"]!!.jsonArray.last().jsonObject
        assertEquals("tool", result["role"]?.jsonPrimitive?.contentOrNull)
        assertTrue(result["content"]?.jsonPrimitive?.contentOrNull.orEmpty().startsWith("Error: Cannot read"))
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
    fun withWebSearchTheOpenRouterSearchToolIsOfferedWithExaAndFiveResults() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        val output = streamAll(webSearch = true).joinToString("")

        assertEquals("Found it.", output)
        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(Json.parseToJsonElement("""{"type":"openrouter:web_search","parameters":{"engine":"exa","max_results":5}}""")),
            tools.toList(),
        )
    }

    @Test
    fun theWebSearchToolUsesTheChosenEngineAndMaxResults() {
        enqueueStream(event(chunk("Found it.")), event("[DONE]"))

        streamAll(webSearch = true, engine = WebSearchEngine.Parallel, maxResults = 12)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray
        assertEquals(
            listOf(Json.parseToJsonElement("""{"type":"openrouter:web_search","parameters":{"engine":"parallel","max_results":12}}""")),
            tools.toList(),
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
    fun theWebSearchToolIsOfferedAlongsideThePlotToolWhenBothAreOn() {
        enqueueStream(event(chunk("Hi.")), event("[DONE]"))

        streamAll(supportsTools = true, webSearch = true)

        val tools = bodyOf(server.takeRequest())["tools"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("function", "openrouter:web_search"),
            tools.map { it["type"]?.jsonPrimitive?.contentOrNull },
        )
        assertEquals("plot_functions", tools[0]["function"]!!.jsonObject["name"]?.jsonPrimitive?.contentOrNull)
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
        enqueueStream(toolCallChunk("{\"functions\":[", id = "call_1", name = "plot_functions"), closeAfterBody = true)
        val received = mutableListOf<String>()

        assertThrows(ChatInterruptedException::class.java) { streamInto(received, supportsTools = true) }

        assertEquals(emptyList<String>(), received)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun citedSourcesAreShownAsASearchBlockBeforeTheReplyText() {
        enqueueStream(
            citationChunk("https://a.example/", "https://b.example/"),
            citationChunk("https://a.example/"),
            event(chunk("Here are the news.")),
            event("[DONE]"),
        )

        val output = streamAll(webSearch = true).joinToString("")

        assertEquals("\n\n```web-search\n{\"query\":\"Hi\",\"results\":2}\n```\n\nHere are the news.", output)
    }

    @Test
    fun aSearchWithoutTextIsShownAtTheEndOfTheRound() {
        enqueueStream(citationChunk("https://a.example/"), event("[DONE]"))

        val output = streamAll(webSearch = true).joinToString("")

        assertEquals("\n\n```web-search\n{\"query\":\"Hi\",\"results\":1}\n```\n\n", output)
    }

    @Test
    fun aReplyWithoutCitationsHasNoSearchBlock() {
        enqueueStream(event(chunk("Plain.")), event("[DONE]"))

        assertEquals("Plain.", streamAll(webSearch = true).joinToString(""))
    }

    /** A chunk that cites the given URLs, as OpenRouter's web search sends them before the reply text. */
    private fun citationChunk(vararg urls: String): String {
        val annotations = urls.joinToString(",") {
            """{"type":"url_citation","url_citation":{"url":"$it"}}"""
        }
        return event("""{"choices":[{"delta":{"content":"","role":"assistant","annotations":[$annotations]}}]}""")
    }

    /** One complete event: a `data:` line followed by the blank line that ends it. */
    private fun event(payload: String) = "data: $payload\n\n"

    private fun chunk(content: String) = """{"choices":[{"delta":{"content":"$content"}}]}"""

    /** A chunk with a fragment of the one tool call, whose [id] and [name] come with its first fragment. */
    private fun toolCallChunk(arguments: String, id: String? = null, name: String? = null): String {
        val function = listOfNotNull(
            name?.let { "\"name\":${JsonPrimitive(it)}" },
            "\"arguments\":${JsonPrimitive(arguments)}",
        ).joinToString(",")
        val call = listOfNotNull(
            id?.let { "\"id\":${JsonPrimitive(it)}" },
            "\"index\":0",
            "\"function\":{$function}",
        ).joinToString(",")
        return event("""{"choices":[{"delta":{"tool_calls":[{$call}]}}]}""")
    }

    private fun bodyOf(request: mockwebserver3.RecordedRequest) =
        Json.parseToJsonElement(requireNotNull(request.body).utf8()).jsonObject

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
        maxResults: Int = DefaultWebSearchMaxResults,
    ): List<String> {
        val received = mutableListOf<String>()
        streamInto(received, supportsTools, webSearch, engine, maxResults)
        return received
    }

    private fun streamInto(
        received: MutableList<String>,
        supportsTools: Boolean = false,
        webSearch: Boolean = false,
        engine: WebSearchEngine = DefaultWebSearchEngine,
        maxResults: Int = DefaultWebSearchMaxResults,
    ) {
        runBlocking {
            service.streamReply(
                apiKey = "sk-test",
                model = "openai/gpt-4o",
                messages = listOf(ChatMessage(ChatRole.USER, "Hi")),
                supportsTools = supportsTools,
                webSearch = webSearch,
                webSearchEngine = engine,
                webSearchMaxResults = maxResults,
            ).collect { received += it }
        }
    }
}
