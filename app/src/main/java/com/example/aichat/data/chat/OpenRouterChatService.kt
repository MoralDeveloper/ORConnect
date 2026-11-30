package com.example.aichat.data.chat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
}

/** One message of a conversation, as sent to and received from the chat API. */
@Serializable
data class ChatMessage(
    val role: ChatRole,
    val content: String,
)

/** Sends a conversation to a model and streams back the reply. */
interface ChatService {
    /**
     * Streams the reply to [messages] from [model] as text fragments. Fragments already emitted are kept when the
     * stream later fails. Throws [ChatStreamException] when the request is rejected or OpenRouter reports an error,
     * and [ChatInterruptedException] when the connection ends before the stream is complete.
     */
    fun streamReply(apiKey: String, model: String, messages: List<ChatMessage>): Flow<String>
}

/** The request was rejected, or the stream reported an error. [message] comes from OpenRouter when it gave one. */
class ChatStreamException(message: String) : IOException(message)

/** The connection ended before the stream sent `[DONE]`, so the reply may be incomplete. */
class ChatInterruptedException : IOException("The stream ended before it was complete")

/**
 * [ChatService] over OkHttp. The request is streamed: the body is read line by line as it arrives, so each text
 * fragment is emitted as soon as its line is complete. Cancelling the collector cancels the HTTP call.
 */
class OpenRouterChatService(
    private val client: OkHttpClient,
    private val endpoint: String = DefaultEndpoint,
) : ChatService {

    override fun streamReply(apiKey: String, model: String, messages: List<ChatMessage>): Flow<String> = flow {
        // The system prompt is sent with the request only. It is not part of the conversation shown to the user.
        val conversation = listOf(ChatMessage(ChatRole.SYSTEM, SystemPrompt)) + messages
        val body = Json.encodeToString(ChatRequest.serializer(), ChatRequest(model, conversation, stream = true))
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody(JsonMediaType))
            .build()
        val call = client.newCall(request)
        // Reading the body blocks, so it cannot notice cancellation on its own. The call is cancelled instead.
        currentCoroutineContext().job.invokeOnCompletion { cause -> if (cause != null) call.cancel() }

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
                    is StreamEvent.Text -> emit(event.text)
                    StreamEvent.Empty -> Unit
                    StreamEvent.Done -> return@use
                    is StreamEvent.Failed -> throw ChatStreamException(event.message)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /** A rejected request answers with one JSON object. Its error message is used, or the status code if it has none. */
    private fun rejectionMessage(response: Response): String =
        errorMessageInJson(response.body.string()) ?: "HTTP ${response.code}"

    @Serializable
    private class ChatRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val stream: Boolean,
    )

    private companion object {
        const val DefaultEndpoint = "https://openrouter.ai/api/v1/chat/completions"
        val JsonMediaType = "application/json".toMediaType()
    }
}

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
    - To draw a chart, write a fenced block whose info string is chart, containing only JSON such as {"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"name": "2025", "values": [4, 7]}]}. Use "type" "column", "line" or "pie". "labels" are text. Each series has "values", which are numbers, one per label, in the same order. Use up to 3 series to compare several quantities over the same labels; when there is more than one series, every series needs a "name". For a "line" graph of a function, with a numeric x-axis, leave out "labels" and give each series an "x" list with one number per value instead, with at most four decimal places and between -1000 and 1000. An x may repeat with several values, up to 3 at one x, for a curve that doubles back, such as a circle written as y = ±√(r² − x²). For "pie", use exactly one series of non-negative values, with at most 6 labels, to show the parts of a whole; the chart shows each part as a share of the total. To size a chart, you may give "width" and "height" as fractions from 0 to 1 of the screen's width and height, for example "width": 0.6, "height": 0.4; a width is also kept within the width of the reply. Leave them out for the default size; on a line graph with a numeric x-axis, leave out "height" too, so the x and y scales stay equal and a circle is round. Use a chart only when a picture of the numbers helps the reader. The chart cannot compute anything, so give every value yourself.
    - For responses with many sections where some are more important than others, use collapsible sections (HTML details/summary tags) to highlight key information while allowing users to expand less critical details.
    """.trimIndent()
