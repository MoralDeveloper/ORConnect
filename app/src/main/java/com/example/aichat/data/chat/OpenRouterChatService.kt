package com.example.aichat.data.chat

import com.example.aichat.data.OpenRouterAttribution
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.ui.reply.ChartSpec
import com.example.aichat.ui.reply.WebSearchStatus
import com.example.aichat.ui.reply.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.EOFException
import java.io.IOException

@Serializable
enum class ChatRole {
    @SerialName("system") SYSTEM,
    @SerialName("user") USER,
    @SerialName("assistant") ASSISTANT,
    @SerialName("tool") TOOL,
}

/**
 * One message of a conversation, as sent to and received from the chat API. An assistant message that called tools
 * carries their [toolCalls]; a tool message carries the [toolCallId] of the call it answers. Both are null otherwise.
 */
@Serializable
data class ChatMessage(
    val role: ChatRole,
    val content: String,
    @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

/** A call the model made to a tool, such as plot_functions, with its arguments as JSON text. */
@Serializable
data class ToolCall(val id: String, val type: String, val function: ToolFunction)

@Serializable
data class ToolFunction(val name: String, val arguments: String)

/** Sends a conversation to a model and streams back the reply. */
interface ChatService {
    /**
     * Streams the reply to [messages] from [model] as text fragments. Fragments already emitted are kept when the
     * stream later fails. When [supportsTools] is true, the model may call the app's tools, and each graph it draws is
     * emitted as a fenced `chart` block in the text. When [webSearch] is true, OpenRouter's web search is offered to
     * the model. Throws [ChatStreamException] when the request is rejected or OpenRouter reports an error, and
     * [ChatInterruptedException] when the connection ends before the stream is complete.
     */
    fun streamReply(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        supportsTools: Boolean = false,
        webSearch: Boolean = false,
        webSearchEngine: WebSearchEngine = DefaultWebSearchEngine,
        webSearchMaxResults: Int = DefaultWebSearchMaxResults,
    ): Flow<String>
}

/** The request was rejected, or the stream reported an error. [message] comes from OpenRouter when it gave one. */
class ChatStreamException(message: String) : IOException(message)

/** The connection ended before the stream sent `[DONE]`, so the reply may be incomplete. */
class ChatInterruptedException : IOException("The stream ended before it was complete")

/**
 * [ChatService] over OkHttp. The request is streamed: the body is read line by line as it arrives, so each text
 * fragment is emitted as soon as its line is complete. Cancelling the collector cancels the HTTP call.
 *
 * With tools, a round whose reply calls tools runs those calls, sends their results back, and streams the model's
 * next round. Each round's tool calls are collected by index as their fragments arrive, and are read once the round ends.
 */
class OpenRouterChatService(
    private val client: OkHttpClient,
    private val endpoint: String = DefaultEndpoint,
) : ChatService {

    override fun streamReply(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        supportsTools: Boolean,
        webSearch: Boolean,
        webSearchEngine: WebSearchEngine,
        webSearchMaxResults: Int,
    ): Flow<String> = flow {
        // The system prompt is sent with the request only. It is not part of the conversation shown to the user.
        val system = if (supportsTools) SystemPrompt + "\n" + ToolSystemPrompt else SystemPrompt
        val conversation = (listOf(ChatMessage(ChatRole.SYSTEM, system)) + messages).toMutableList()
        val searchTool = if (webSearch) webSearchTool(webSearchEngine, webSearchMaxResults) else null
        var toolRounds = 0
        while (true) {
            // Tools are offered until the round limit. After it, the model has to answer in text.
            val offerTools = supportsTools && toolRounds < MaxToolRounds
            val round = streamRound(apiKey, model, conversation, requestTools(offerTools, searchTool))
            if (!offerTools || round.toolCalls.isEmpty()) return@flow

            toolRounds++
            conversation += ChatMessage(ChatRole.ASSISTANT, round.text, toolCalls = round.toolCalls)
            round.toolCalls.forEach { call ->
                val result = runToolCall(call)
                result.chart?.let { emit(it.toChartBlock()) }
                conversation += ChatMessage(ChatRole.TOOL, result.content, toolCallId = call.id)
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Streams one request and emits its text as it arrives. Returns the text of the whole round and the calls it made.
     * Throws [ChatInterruptedException] when the stream ends before `[DONE]`, so a call cut off in its arguments is never run.
     */
    private suspend fun FlowCollector<String>.streamRound(
        apiKey: String,
        model: String,
        conversation: List<ChatMessage>,
        tools: List<JsonElement>?,
    ): StreamedRound {
        val body = Json.encodeToString(
            ChatRequest.serializer(),
            ChatRequest(model, conversation, stream = true, tools = tools),
        )
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .apply { OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) } }
            .post(body.toRequestBody(JsonMediaType))
            .build()
        val call = client.newCall(request)
        // Reading the body blocks, so it cannot notice cancellation on its own. The call is cancelled instead.
        currentCoroutineContext().job.invokeOnCompletion { cause -> if (cause != null) call.cancel() }

        val text = StringBuilder()
        val pendingCalls = sortedMapOf<Int, PendingToolCall>()
        // The sources cited in this round. Their status block is emitted once, before the first text that follows them.
        val sources = LinkedHashSet<String>()
        var sourcesShown = false
        val query = conversation.lastOrNull { it.role == ChatRole.USER }?.content.orEmpty()
        suspend fun emitSourcesOnce() {
            if (sourcesShown || sources.isEmpty()) return
            sourcesShown = true
            emit(WebSearchStatus(query = query.replace(Whitespace, " ").trim(), results = sources.size).toBlock())
        }
        suspend fun emitReplyText(fragment: String) {
            emitSourcesOnce()
            text.append(fragment)
            emit(fragment)
        }
        call.execute().use { response ->
            if (!response.isSuccessful) throw ChatStreamException(rejectionMessage(response))
            val source = response.body.source()
            while (true) {
                // A line without its newline is not processed. The stream ended in the middle of it.
                val line = try {
                    source.readUtf8LineStrict()
                } catch (error: EOFException) {
                    throw ChatInterruptedException()
                }
                val payload = dataPayloadOf(line) ?: continue
                when (val event = parseStreamEvent(payload)) {
                    is StreamEvent.Text -> emitReplyText(event.text)
                    StreamEvent.Empty -> Unit
                    is StreamEvent.ToolCalls -> {
                        event.text?.let { emitReplyText(it) }
                        event.calls.forEach { delta ->
                            pendingCalls.getOrPut(delta.index) { PendingToolCall(delta.index) }.add(delta)
                        }
                    }
                    is StreamEvent.Sources -> {
                        sources += event.urls
                        event.text?.let { emitReplyText(it) }
                    }
                    StreamEvent.Done -> return@use
                    is StreamEvent.Failed -> throw ChatStreamException(event.message)
                }
            }
        }
        emitSourcesOnce()
        return StreamedRound(text.toString(), pendingCalls.values.map { it.toToolCall() })
    }

    /** A rejected request answers with one JSON object. Its error message is used, or the status code if it has none. */
    private fun rejectionMessage(response: Response): String =
        errorMessageInJson(response.body.string()) ?: "HTTP ${response.code}"

    /** The `tools` of one round: the plot tool while it is offered, and the web search tool when it is enabled. */
    private fun requestTools(offerPlot: Boolean, webSearchTool: JsonObject?): List<JsonElement>? = buildList {
        if (offerPlot) add(Json.encodeToJsonElement(ToolDefinition.serializer(), PlotFunctionsTool))
        if (webSearchTool != null) add(webSearchTool)
    }.ifEmpty { null }

    @Serializable
    private class ChatRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val stream: Boolean,
        val tools: List<JsonElement>? = null,
    )

    private companion object {
        const val DefaultEndpoint = "https://openrouter.ai/api/v1/chat/completions"
        val JsonMediaType = "application/json".toMediaType()
    }
}

/** The text and the tool calls of one streamed request. */
private class StreamedRound(val text: String, val toolCalls: List<ToolCall>)

/**
 * OpenRouter's web search server tool, run with the chosen [engine] and at most [maxResults] results per search. The
 * count is limited to what the engine allows. OpenRouter runs the search itself and the model answers from its results,
 * so the app runs no call for it and the tool is never returned as a tool call.
 */
private fun webSearchTool(engine: WebSearchEngine, maxResults: Int): JsonObject = buildJsonObject {
    put("type", "openrouter:web_search")
    putJsonObject("parameters") {
        put("engine", engine.apiValue)
        put("max_results", maxResults.coerceIn(MinWebSearchResults, engine.maxResults))
    }
}

/** A tool call while its fragments are still arriving. Its arguments are the fragments joined in order. */
private class PendingToolCall(private val index: Int) {
    private var id = ""
    private var name = ""
    private val arguments = StringBuilder()

    fun add(delta: ToolCallDelta) {
        if (id.isEmpty()) id = delta.id.orEmpty()
        if (name.isEmpty()) name = delta.name.orEmpty()
        arguments.append(delta.arguments.orEmpty())
    }

    fun toToolCall(): ToolCall = ToolCall(
        id = id.ifEmpty { "call_$index" },
        type = "function",
        function = ToolFunction(name, arguments.toString()),
    )
}

/**
 * The chart as a fenced `chart` block, set apart by blank lines from the text around it. The JSON is written on one line,
 * so no line of it can close the fence.
 */
private fun ChartSpec.toChartBlock(): String = "\n\n```chart\n${toJson()}\n```\n\n"

/** The search status as a fenced `web-search` block, set apart by blank lines. Its JSON is written on one line, as for charts. */
private fun WebSearchStatus.toBlock(): String = "\n\n```web-search\n${toJson()}\n```\n\n"

private val Whitespace = Regex("\\s+")

/**
 * The system prompt sent first in every request. It tells the model how to format replies for this app: Markdown,
 * code fences, alerts, task lists, and LaTeX math between dollar signs, which the app draws with RaTeX. This is a
 * request, not a guarantee: a model may ignore it, and then its math may show as plain text.
 */
val SystemPrompt: String = """
    You are a concise assistant. Answer in plain English.

    Formatting Rules:
    - Use Markdown for lists, tables, and styling.
    - Use ```code fences``` for all code blocks, and name the language after the opening fence when you know it.
    - Format file names, paths, and function names with `inline code` backticks.
    - For all mathematical expressions, you must use dollar-sign delimiters. Use $...$ for inline math and $$...$$ for block math. Do not use (...) or [...] delimiters.
    - Write money with words or a currency code, like 5 dollars or USD 5, not with a dollar sign.
    - For notes and warnings, use a GitHub alert: a blockquote whose first line is [!NOTE], [!TIP], [!IMPORTANT], [!WARNING], or [!CAUTION], like "> [!WARNING]", followed by the text in the rest of the blockquote.
    - For checklists and task lists, use "- [ ]" for an open item and "- [x]" for a done item.
    - To draw a chart, write a fenced block whose info string is chart, containing only JSON such as {"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"name": "2025", "values": [4, 7]}]}. Use "type" "column", "line" or "pie". "labels" are text. Each series has "values", which are numbers, one per label, in the same order. Use up to 3 series to compare several quantities over the same labels; when there is more than one series, every series needs a "name". For "pie", use exactly one series of non-negative values, with at most 6 labels, to show the parts of a whole; the chart shows each part as a share of the total. To size a chart, you may give "width" and "height" as fractions from 0 to 1 of the screen's width and height, for example "width": 0.6, "height": 0.4; a width is also kept within the width of the reply. Leave them out for the default size. Use a chart only when a picture of the numbers helps the reader. The chart cannot compute anything, so give every value yourself.
    - For responses with many sections where some are more important than others, use collapsible sections (HTML details/summary tags) to highlight key information while allowing users to expand less critical details.
    """.trimIndent()
