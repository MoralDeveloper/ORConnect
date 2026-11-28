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
        // The instructions are sent with the request only. They are not part of the conversation shown to the user.
        val conversation = listOf(ChatMessage(ChatRole.SYSTEM, MathFormattingInstructions)) + messages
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
 * Asks the model to write math as LaTeX, which the app draws with RaTeX. This is a request, not a guarantee: models
 * may still reply without delimiters, and then the math shows as plain text.
 */
const val MathFormattingInstructions =
    "When your reply contains mathematics, write it as LaTeX. Put inline formulas between single dollar signs " +
        "or between \\( and \\), like \$x^2\$ or \\(x^2\\), and display formulas between double dollar signs on " +
        "their own line, like \$\$\\frac{a}{b}\$\$. Use plain words, not dollar signs, for money."
