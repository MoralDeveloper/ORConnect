package com.example.aichat.data.chat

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
import com.example.aichat.data.settings.MinWebSearchMaxSearches
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.MinWebSearchTotalResultsLimit
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.ui.reply.ChartSpec
import com.example.aichat.ui.reply.DateTimeStatusInfo
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.ReasoningBlockClose
import com.example.aichat.ui.reply.ReasoningBlockOpen
import com.example.aichat.ui.reply.ReasoningInfo
import com.example.aichat.ui.reply.ShellCall
import com.example.aichat.ui.reply.ShellCommandInfo
import com.example.aichat.ui.reply.WebFetchInfo
import com.example.aichat.ui.reply.WebFetchStatus
import com.example.aichat.ui.reply.WebSearchInfo
import com.example.aichat.ui.reply.WebSearchStatus
import com.example.aichat.ui.reply.asBlock
import com.example.aichat.ui.reply.jsonStringContent
import com.example.aichat.ui.reply.toJson
import com.example.aichat.ui.reply.withoutGeneratedImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import java.io.EOFException
import java.io.IOException
import java.time.ZoneId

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
    /**
     * Pictures sent with a user message, as references to their files in [ChatAttachments]. They are kept so later
     * requests show them to the model again.
     */
    val images: List<String> = emptyList(),
    /**
     * The size in pixels of each picture in [images], in the same order, so a saved chat can reserve the height of its
     * pictures before they are decoded. It is empty in chats saved before it was recorded, and null for a picture whose
     * size was not read.
     */
    val imageSizes: List<PictureSize?> = emptyList(),
    /**
     * The Files API id of each picture in [images], in the same order, such as `or_file_...`, or null for a picture
     * that was not uploaded. A request names an uploaded picture by its id instead of sending its bytes. It is empty
     * in chats saved before pictures were uploaded.
     */
    val imageFileIds: List<String?> = emptyList(),
    /** Videos sent with a user message, as references to their files in [ChatAttachments]. */
    val videos: List<String> = emptyList(),
    val generatedVideos: List<String> = emptyList(),
    val generatedAudios: List<String> = emptyList(),
    /**
     * The preview of each video in [videos], in the same order, as a reference to a JPEG file. It is the thumbnail the
     * input showed for the video, and a saved chat shows it in place of the video. Null for a video without a preview.
     * It is not sent to the model.
     */
    val videoPreviews: List<String?> = emptyList(),
    /**
     * The size in pixels of each preview in [videoPreviews], in the same order, so a saved chat can reserve the height
     * of its videos before their previews are decoded. Null for a video without a preview.
     */
    val videoSizes: List<PictureSize?> = emptyList(),
    /** Audio files sent with a user message, as references to their files in [ChatAttachments]. */
    val audios: List<String> = emptyList(),
    /**
     * The file name of each audio file in [audios], in the same order, shown in place of the file in the chat. Null for
     * a file without a name.
     */
    val audioNames: List<String?> = emptyList(),
    /**
     * Documents sent with a user message, such as PDFs or text files, as references to their files in [ChatAttachments].
     */
    val files: List<String> = emptyList(),
    /**
     * The file name of each document in [files], in the same order, sent with it and shown in place of the file in the
     * chat. Null for a file without a name.
     */
    val fileNames: List<String?> = emptyList(),
    val modelName: String? = null,
)


/** The size of a picture in pixels, as recorded with a chat message. */
@Serializable
data class PictureSize(val width: Int, val height: Int)


/**
 * A call the model made to a tool, such as plot_functions, with its arguments as JSON text. [id] is the call id that
 * pairs the call with its result. [itemId] is the id of the function call item the API returned, which is replayed
 * with the call, or null when the item had none.
 */
@Serializable
data class ToolCall(val id: String, val type: String, val function: ToolFunction, val itemId: String? = null)

@Serializable
data class ToolFunction(val name: String, val arguments: String)

/** Sends a conversation to a model and streams back the reply. */
interface ChatService {
    /**
     * Uploads the picture [reference] to the Files API of the account of [apiKey], and returns the id of the uploaded
     * file. Returns null when the picture cannot be uploaded, so it is sent as its data instead. The default uploads
     * nothing.
     */
    suspend fun uploadPicture(apiKey: String, reference: String): String? = null

    /**
     * Streams the reply to [messages] from [model] as text fragments. Fragments already emitted are kept when the
     * stream later fails. When [supportsTools] is true, the model may call the app's tools, and each graph it draws is
     * emitted as a fenced `chart` block in the text. When [webSearch] is true, OpenRouter's web search is offered to
     * the model, running with [webSearchEngine], at most [webSearchMaxSearches] searches, at most
     * [webSearchMaxResults] results per search, and at most [webSearchTotalResultsLimit] results across all searches.
     * When [webFetch] is true, OpenRouter's web fetch is
     * offered to the model, running with [webFetchEngine], at most [webFetchMaxUses] fetches per request, and at most
     * [webFetchMaxContentTokens] tokens of content per fetch. When [shell] is true,
     * OpenRouter's shell server tool is offered to the model. When [datetime] is true,
     * OpenRouter's date and time server tool is offered to the model, reporting the time in [dateTimeZone], or in the
     * device's zone when it is null. When [nameChat] and [supportsTools] are both true, the model is offered the
     * set_chat_title tool for the whole reply, and the first title it gives is passed to [onChatTitle]. When
     * [zeroDataRetention] is true, requests are sent only to providers that do not retain data. When [streaming] is
     * false, the reply is requested as one response and emitted at once, in the same order as a stream. When
     * [reasoning] is true, the model is asked to reason; otherwise it is asked not to. When [reasoning] is true and
     * [reasoningEffort] is not null, the model is asked to reason with that effort. Each value of [sampling] that is
     * not null is sent as its parameter, and a null value is left out, so the provider applies its own default. Throws
     * [ChatStreamException] when the request is rejected or OpenRouter reports an error, and [ChatInterruptedException]
     * when the connection ends before the stream is complete.
     */
    fun streamReply(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        supportsTools: Boolean = false,
        webSearch: Boolean = false,
        webSearchEngine: WebSearchEngine = DefaultWebSearchEngine,
        webSearchMode: WebSearchMode? = null,
        webSearchModeCatalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
        webSearchContextSize: WebSearchContextSize = DefaultWebSearchContextSize,
        webSearchMaxSearches: Int = DefaultWebSearchMaxSearches,
        webSearchMaxResults: Int = DefaultWebSearchMaxResults,
        webSearchTotalResultsLimit: Int = DefaultWebSearchTotalResultsLimit,
        webFetch: Boolean = false,
        webFetchEngine: WebFetchEngine = DefaultWebFetchEngine,
        webFetchMaxUses: Int = DefaultWebFetchMaxUses,
        webFetchMaxContentTokens: Int = DefaultWebFetchMaxContentTokens,
        shell: Boolean = false,
        datetime: Boolean = false,
        dateTimeZone: String? = null,
        nameChat: Boolean = false,
        onChatTitle: (String) -> Unit = {},
        zeroDataRetention: Boolean = false,
        streaming: Boolean = true,
        reasoning: Boolean = false,
        reasoningEffort: String? = null,
        sampling: ModelSamplingSettings = ModelSamplingSettings(),
        /** The engine that reads the PDFs of the request. [FileParserEngine.Automatic] leaves the file-parser plugin out. */
        fileParserEngine: FileParserEngine = DefaultFileParserEngine,
        /**
         * The tag of the one provider the request is sent to, such as `google-vertex/global`, or null to let OpenRouter
         * choose the provider. The request fails when that provider cannot serve it.
         */
        providerTag: String? = null,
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
 * The files of the attachments in [attachments] are read while the request body is sent, in chunks, so a conversation
 * holds only their references and no request holds a whole file as one String. An attachment whose file is missing is
 * left out of the request.
 *
 * With tools, a round whose reply calls tools runs those calls, sends their results back, and streams the model's
 * next round. Each round's tool calls are collected by index as their fragments arrive, and are read once the round ends.
 */
class OpenRouterChatService(
    private val client: OkHttpClient,
    private val attachments: ChatAttachments,
    private val endpoint: String = DefaultEndpoint,
    private val filesEndpoint: String = DefaultFilesEndpoint,
    /**
     * Receives a message as each picture is sent to the Files API, and when that upload succeeds or fails. It is not
     * called by default.
     */
    private val onFileUploadEvent: (String) -> Unit = {},
    /**
     * Receives a summary of each request body before it is sent: its fields, and each input item with its files shown
     * by reference and size, not as data. It is null by default, so no summary is made.
     */
    private val onRequestSummary: ((String) -> Unit)? = null,
    /** Receives the raw JSON payload of each streamed `data:` event as it arrives, or the whole body of a response that was not streamed. It is not called by default. */
    private val onStreamPayload: (String) -> Unit = {},
) : ChatService {

    override suspend fun uploadPicture(apiKey: String, reference: String): String? = withContext(Dispatchers.IO) {
        val label = attachments.labelOf(reference)
        val bytes = attachments.read(reference)
        if (label == null || bytes == null) {
            onFileUploadEvent("Picture $reference was not sent to the Files API: its file cannot be read")
            return@withContext null
        }
        onFileUploadEvent("Sending picture $reference (${bytes.size} bytes, $label) to the Files API")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", reference, bytes.toRequestBody(label.toMediaType()))
            .build()
        val request = Request.Builder()
            .url(filesEndpoint)
            .header("Authorization", "Bearer $apiKey")
            .apply { OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) } }
            .post(body)
            .build()
        val call = client.newCall(request)
        // The upload blocks, so it cannot notice cancellation on its own. The call is cancelled instead.
        currentCoroutineContext().job.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    onFileUploadEvent(
                        "Upload of picture $reference failed with HTTP ${response.code}: " +
                            text.take(MaxLoggedBodyLength),
                    )
                    return@withContext null
                }
                val id = fileIdOf(text)
                if (id == null) {
                    onFileUploadEvent("Upload of picture $reference succeeded but returned no file id")
                } else {
                    onFileUploadEvent("Upload of picture $reference succeeded: file id $id")
                }
                id
            }
        } catch (error: IOException) {
            onFileUploadEvent("Upload of picture $reference failed: ${error.message ?: error.javaClass.simpleName}")
            null
        }
    }

    override fun streamReply(
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        supportsTools: Boolean,
        webSearch: Boolean,
        webSearchEngine: WebSearchEngine,
        webSearchMode: WebSearchMode?,
        webSearchModeCatalog: WebSearchModeCatalog,
        webSearchContextSize: WebSearchContextSize,
        webSearchMaxSearches: Int,
        webSearchMaxResults: Int,
        webSearchTotalResultsLimit: Int,
        webFetch: Boolean,
        webFetchEngine: WebFetchEngine,
        webFetchMaxUses: Int,
        webFetchMaxContentTokens: Int,
        shell: Boolean,
        datetime: Boolean,
        dateTimeZone: String?,
        nameChat: Boolean,
        onChatTitle: (String) -> Unit,
        zeroDataRetention: Boolean,
        streaming: Boolean,
        reasoning: Boolean,
        reasoningEffort: String?,
        sampling: ModelSamplingSettings,
        fileParserEngine: FileParserEngine,
        providerTag: String?,
    ): Flow<String> = flow {
        // The system prompt is sent as the instructions of each request only. It is not part of the conversation shown to the user.
        val baseInstructions = if (supportsTools) SystemPrompt + "\n" + ToolSystemPrompt else SystemPrompt
        val conversation = messages.toMutableList()
        val searchTool = if (webSearch) {
            webSearchTool(
                webSearchEngine,
                webSearchMode,
                webSearchModeCatalog,
                webSearchContextSize,
                webSearchMaxSearches,
                webSearchMaxResults,
                webSearchTotalResultsLimit,
            )
        } else {
            null
        }
        val fetchTool =
            if (webFetch) webFetchTool(webFetchEngine, webFetchMaxUses, webFetchMaxContentTokens) else null
        val datetimeTool = if (datetime) datetimeTool(dateTimeZone ?: ZoneId.systemDefault().id) else null
        var toolRounds = 0
        var named = false
        while (true) {
            // Tools are offered until the round limit. After it, the model has to answer in text.
            val offerTools = supportsTools && toolRounds < MaxToolRounds
            // The title tool is offered with the other function tools for the whole reply, so a call made in an earlier
            // round is never left without the tool it was made with.
            val offerName = offerTools && nameChat
            // The system prompt asks for the title only until the chat has one, so later rounds do not ask again.
            val instructions = if (offerName && !named) {
                baseInstructions + "\n" + SetChatTitleInstruction
            } else {
                baseInstructions
            }
            // Shell runs reuse the container of the latest run in the conversation, so the files they saved are kept.
            val shellTool = if (shell) shellTool(containerReferenceOf(conversation)) else null
            val round = streamRound(
                apiKey,
                model,
                instructions,
                conversation,
                requestTools(offerTools, offerName, searchTool, fetchTool, shellTool, datetimeTool),
                RequestOptions(
                    zeroDataRetention,
                    streaming,
                    reasoning,
                    reasoningEffort,
                    sampling,
                    webSearchEngine,
                    webFetchEngine,
                    fileParserEngine,
                    providerTag,
                ),
            )
            if (!offerTools || round.toolCalls.isEmpty()) return@flow

            toolRounds++
            conversation += ChatMessage(ChatRole.ASSISTANT, round.text, toolCalls = round.toolCalls)
            round.toolCalls.forEach { call ->
                val result = runToolCall(call)
                result.chart?.let { emit(it.toChartBlock()) }
                // A title call is kept in the reply as its own block, so that later requests can replay it.
                if (call.function.name == SetChatTitleName) {
                    emit(ChatTitleCall(call.id, call.function.arguments, result.content, call.itemId).toBlock())
                }
                if (offerName && !named) {
                    result.title?.let { title ->
                        named = true
                        onChatTitle(title)
                    }
                }
                conversation += ChatMessage(ChatRole.TOOL, result.content, toolCallId = call.id)
            }
        }
    }.flowOn(Dispatchers.IO)


    /**
     * Sends one request and emits its text as it arrives. Returns the text of the whole round and the calls it made.
     * Throws [ChatInterruptedException] when the stream ends before it is complete, so a call that was cut off is never run.
     */
    private suspend fun FlowCollector<String>.streamRound(
        apiKey: String,
        model: String,
        instructions: String,
        conversation: List<ChatMessage>,
        tools: List<JsonElement>?,
        options: RequestOptions,
    ): StreamedRound {
        val fields = RequestJson.encodeToJsonElement(
            ResponsesRequest.serializer(),
            ResponsesRequest(
                model = model,
                instructions = instructions,
                stream = options.streaming,
                tools = tools,
                provider = providerPreferences(options.zeroDataRetention, options.providerTag),
                plugins = fileParserPlugins(options.fileParserEngine),
                reasoning = ReasoningOptions(
                    enabled = options.reasoning,
                    effort = options.reasoningEffort.takeIf { options.reasoning },
                ),
                temperature = options.sampling.temperature,
                topP = options.sampling.topP,
                topK = options.sampling.topK,
                minP = options.sampling.minP,
                topA = options.sampling.topA,
                frequencyPenalty = options.sampling.frequencyPenalty,
                presencePenalty = options.sampling.presencePenalty,
                repetitionPenalty = options.sampling.repetitionPenalty,
                seed = options.sampling.seed,
            ),
        ).jsonObject
        val body = ResponsesRequestBody(fields, inputOf(conversation), attachments, onRequestSummary)
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .apply { OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) } }
            .post(body)
            .build()
        val call = client.newCall(request)
        // Reading the body blocks, so it cannot notice cancellation on its own. The call is cancelled instead.
        currentCoroutineContext().job.invokeOnCompletion { cause -> if (cause != null) call.cancel() }

        val text = StringBuilder()
        val toolCalls = mutableListOf<ToolCall>()
        // Whether a reasoning block is open. It is written as its reasoning arrives, and closed by the next other event.
        var reasoningOpen = false
        suspend fun emitReplyText(fragment: String) {
            text.append(fragment)
            emit(fragment)
        }
        call.execute().use { response ->
            if (!response.isSuccessful) throw ChatStreamException(rejectionMessage(response))
            val events = if (options.streaming) {
                streamedEvents(response.body.source())
            } else {
                val responseBody = response.body.string()
                onStreamPayload(responseBody)
                responseEvents(responseBody).asSequence()
            }
            for (event in events) {
                if (reasoningOpen && event !is StreamEvent.ReasoningText && event != StreamEvent.Empty) {
                    emitReplyText(ReasoningBlockClose)
                    reasoningOpen = false
                }
                when (event) {
                    is StreamEvent.Text -> emitReplyText(event.text)
                    is StreamEvent.ReasoningText -> {
                        if (!reasoningOpen) {
                            emitReplyText(ReasoningBlockOpen)
                            reasoningOpen = true
                        }
                        emitReplyText(jsonStringContent(event.text))
                    }
                    StreamEvent.ReasoningEnd -> Unit
                    StreamEvent.Empty -> Unit
                    is StreamEvent.ToolCalls -> toolCalls += event.calls
                    is StreamEvent.Search -> {
                        val query = event.query.replace(Whitespace, " ").trim()
                        val status = WebSearchStatus(
                            query,
                            results = event.sources.size,
                            sources = event.sources,
                            engine = options.webSearchEngine,
                        )
                        emitReplyText(status.toBlock() + serverItemBlock(event.item))
                    }
                    is StreamEvent.Shell -> emitReplyText(ShellCall(event.commands, event.item).toBlock())
                    is StreamEvent.Fetch -> {
                        val status = WebFetchStatus(event.url, engine = options.webFetchEngine)
                        emitReplyText(status.toBlock() + serverItemBlock(event.item))
                    }
                    is StreamEvent.ServerItem -> emitReplyText(serverItemBlock(event.item))
                    StreamEvent.DateTime -> emit(DateTimeStatusBlock)
                    is StreamEvent.Image -> emit(GeneratedImage(event.dataUrl).asBlock())
                    StreamEvent.Done -> break
                    is StreamEvent.Failed -> throw ChatStreamException(event.message)
                }
            }
        }
        return StreamedRound(text.toString(), toolCalls.toList())
    }

    /**
     * The `data:` payloads of a streamed response, read line by line as they arrive, each parsed into an event. A line
     * without its newline is not read. The stream ended in the middle of it, so [ChatInterruptedException] is thrown.
     */
    private fun streamedEvents(source: BufferedSource): Sequence<StreamEvent> = sequence {
        while (true) {
            val line = try {
                source.readUtf8LineStrict()
            } catch (error: EOFException) {
                throw ChatInterruptedException()
            }
            val payload = dataPayloadOf(line) ?: continue
            onStreamPayload(payload)
            yield(parseStreamEvent(payload))
        }
    }

    /** A rejected request answers with one JSON object. Its error message is used, or the status code if it has none. */
    private fun rejectionMessage(response: Response): String =
        errorMessageInJson(response.body.string()) ?: "HTTP ${response.code}"

    /**
     * The `tools` of one round: the plot and chat title tools while they are offered, and the web search, web fetch,
     * shell, and date and time tools when they are enabled.
     */
    private fun requestTools(
        offerPlot: Boolean,
        offerName: Boolean,
        webSearchTool: JsonObject?,
        webFetchTool: JsonObject?,
        shellTool: JsonObject?,
        datetimeTool: JsonObject?,
    ): List<JsonElement>? = buildList {
        if (offerPlot) add(Json.encodeToJsonElement(ToolDefinition.serializer(), PlotFunctionsTool))
        if (offerName) add(Json.encodeToJsonElement(ToolDefinition.serializer(), SetChatTitleTool))
        if (webSearchTool != null) add(webSearchTool)
        if (webFetchTool != null) add(webFetchTool)
        if (shellTool != null) add(shellTool)
        if (datetimeTool != null) add(datetimeTool)
    }.ifEmpty { null }

    /**
     * The file-parser plugin of a request, which sets the [engine] that reads its PDFs. It is null for
     * [FileParserEngine.Automatic], so the plugin is left out and OpenRouter chooses the engine.
     */
    private fun fileParserPlugins(engine: FileParserEngine): List<FileParserPlugin>? =
        engine.apiValue?.let { listOf(FileParserPlugin(id = "file-parser", pdf = PdfOptions(engine = it))) }

    /**
     * The `provider` object of a request: zero data retention when it is on, and the one provider the request may use
     * when [providerTag] is set. It is null when neither is set, so OpenRouter routes the request as it chooses.
     */
    private fun providerPreferences(zeroDataRetention: Boolean, providerTag: String?): ProviderPreferences? {
        if (!zeroDataRetention && providerTag == null) return null
        return ProviderPreferences(
            zdr = if (zeroDataRetention) true else null,
            only = providerTag?.let { listOf(it) },
        )
    }

    @Serializable
    private class ResponsesRequest(
        val model: String,
        val instructions: String,
        val stream: Boolean,
        val tools: List<JsonElement>? = null,
        val provider: ProviderPreferences? = null,
        val plugins: List<FileParserPlugin>? = null,
        val reasoning: ReasoningOptions,
        // The sampling parameters. A null one is left out of the request, so the provider's default applies.
        val temperature: Float? = null,
        @SerialName("top_p") val topP: Float? = null,
        @SerialName("top_k") val topK: Int? = null,
        @SerialName("min_p") val minP: Float? = null,
        @SerialName("top_a") val topA: Float? = null,
        @SerialName("frequency_penalty") val frequencyPenalty: Float? = null,
        @SerialName("presence_penalty") val presencePenalty: Float? = null,
        @SerialName("repetition_penalty") val repetitionPenalty: Float? = null,
        val seed: Int? = null,
    )

    /**
     * The `provider` object of a request. [only] lists the one provider the request may use, and null values are left
     * out of the request.
     */
    @Serializable
    private class ProviderPreferences(val zdr: Boolean? = null, val only: List<String>? = null)

    /** The file-parser plugin, which sets how the PDFs of a request are read. */
    @Serializable
    private class FileParserPlugin(val id: String, val pdf: PdfOptions)

    @Serializable
    private class PdfOptions(val engine: String)

    @Serializable
    private class ReasoningOptions(val enabled: Boolean, val effort: String? = null)

    private companion object {
        const val DefaultEndpoint = "https://openrouter.ai/api/v1/responses"
        const val DefaultFilesEndpoint = "https://openrouter.ai/api/v1/files"
    }
}

/** The text and the tool calls of one request. */
private class StreamedRound(val text: String, val toolCalls: List<ToolCall>)

/** The prefix of the ids the Files API gives uploaded files. */
private const val FileIdPrefix = "or_file_"

/** The most characters of an error body from the Files API that are logged. */
private const val MaxLoggedBodyLength = 300

/** The id of the file in the JSON of a Files API response, or null when there is none or it is not a file id. */
private fun fileIdOf(responseBody: String): String? =
    (runCatching { Json.parseToJsonElement(responseBody) }.getOrNull() as? JsonObject)
        ?.get("id")
        ?.let { (it as? JsonPrimitive)?.contentOrNull }
        ?.takeIf { it.startsWith(FileIdPrefix) }

/** The settings of one request that are not part of the conversation. */
private class RequestOptions(
    val zeroDataRetention: Boolean,
    val streaming: Boolean,
    val reasoning: Boolean,
    val reasoningEffort: String?,
    val sampling: ModelSamplingSettings,
    val webSearchEngine: WebSearchEngine,
    val webFetchEngine: WebFetchEngine,
    val fileParserEngine: FileParserEngine,
    val providerTag: String?,
)

/**
 * The conversation as input items of the Responses API. The request is stateless, so every item is sent each time. A
 * user message is input text, and an assistant message is output text, with its shell runs and function calls. The
 * result of a call is a function call output.
 */
private fun inputOf(conversation: List<ChatMessage>): List<InputItem> =
    conversation.flatMapIndexed { index, message ->
        when (message.role) {
            ChatRole.SYSTEM -> listOf(JsonItem(inputMessage("system", message.content)))
            ChatRole.USER -> listOf(userMessage(message))
            ChatRole.ASSISTANT -> assistantInputs(index, message).map(::JsonItem)
            ChatRole.TOOL -> listOf(JsonItem(functionCallOutput(message.toolCallId.orEmpty(), message.content)))
        }
    }

/**
 * The input items of an assistant message. Each shell run is replayed as the `openrouter:shell` item OpenRouter returned
 * for it, each title call as the function call and its result, and each web search or date and time lookup as the item
 * OpenRouter returned, at their places in the text, so the model sees what it did and the results. The blocks are left
 * out of the text, as the items stand for them. The status blocks of searches, fetches and lookups are left out too, so
 * the model does not read them as its own writing. Image data is not replayed, and a reply that only calls tools has no
 * text.
 */
private fun assistantInputs(index: Int, message: ChatMessage): List<JsonElement> {
    val text = withoutGeneratedImages(message.content).replace(StatusBlock, "").replace(ReasoningBlock, "")
    val inputs = mutableListOf<JsonElement>()
    var textStart = 0
    for (block in ReplayBlock.findAll(text)) {
        val items = replayItemsOf(block) ?: continue
        val before = text.substring(textStart, block.range.first)
        if (before.isNotBlank()) inputs += assistantMessage(assistantMessageId(index, inputs), before)
        inputs += items
        textStart = block.range.last + 1
    }
    val rest = text.substring(textStart)
    if (rest.isNotBlank() || (message.toolCalls.isNullOrEmpty() && inputs.isEmpty())) {
        inputs += assistantMessage(assistantMessageId(index, inputs), rest)
    }
    message.toolCalls.orEmpty().forEach { call -> inputs += functionCall(call) }
    return inputs
}

/** The id of an assistant message in the input. Each part of a message has its own id, so the ids are unique. */
private fun assistantMessageId(index: Int, inputsSoFar: List<JsonElement>): String =
    if (inputsSoFar.isEmpty()) "msg_$index" else "msg_${index}_${inputsSoFar.size}"

/** The `openrouter:shell` items of the shell run blocks in [text], in the order they ran. */
private fun shellRunsIn(text: String): List<JsonObject> =
    ShellRunBlock.findAll(text).mapNotNull { shellItemOf(it.groupValues[1]) }.toList()

/** The item in the JSON of a shell run block, or null when the block has none, as for a block written before items were kept. */
private fun shellItemOf(json: String): JsonObject? =
    (runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject)?.get("item") as? JsonObject

/**
 * The container of the latest shell run in [conversation], as a `container_reference` id, or null when there is none or
 * its id is not one the API accepts.
 */
private fun containerReferenceOf(conversation: List<ChatMessage>): String? =
    conversation.asReversed().asSequence()
        .filter { it.role == ChatRole.ASSISTANT }
        .flatMap { shellRunsIn(it.content).asReversed() }
        .mapNotNull { (it["container_id"] as? JsonPrimitive)?.contentOrNull }
        .firstOrNull { ContainerIdPattern.matches(it) }

/**
 * A user message as input content: its text first, then each picture as an input image with automatic detail, as the
 * docs advise for images, then each video as an input video, each audio file as an input audio, and each document as
 * an input file, named when it has a name. A picture that was uploaded is named by its file id, and the other files
 * are read when the body is written (see [ResponsesRequestBody]), and a file that is missing is left out.
 */
private fun userMessage(message: ChatMessage): UserItem = UserItem(
    buildList {
        add(JsonPart(buildJsonObject {
            put("type", "input_text")
            put("text", message.content)
        }))
        message.images.forEachIndexed { index, reference ->
            val fileId = message.imageFileIds.getOrNull(index)
            if (fileId != null) {
                add(JsonPart(buildJsonObject {
                    put("type", "input_image")
                    put("detail", "auto")
                    put("file_id", fileId)
                }))
            } else {
                add(FilePart(buildJsonObject {
                    put("type", "input_image")
                    put("detail", "auto")
                }, dataKey = "image_url", reference = reference))
            }
        }
        message.videos.forEach { reference ->
            add(FilePart(buildJsonObject { put("type", "input_video") }, dataKey = "video_url", reference = reference))
        }
        // The Responses API takes audio as a data URL, such as data:audio/wav;base64,...
        message.audios.forEach { reference ->
            add(FilePart(buildJsonObject { put("type", "input_audio") }, dataKey = "audio_url", reference = reference))
        }
        // The Responses API takes a document as a data URL in file_data, with its name in filename when it has one.
        message.files.forEachIndexed { index, reference ->
            add(FilePart(
                buildJsonObject {
                    put("type", "input_file")
                    message.fileNames.getOrNull(index)?.let { put("filename", it) }
                },
                dataKey = "file_data",
                reference = reference,
            ))
        }
    }
)

private fun inputMessage(role: String, text: String): JsonObject = buildJsonObject {
    put("type", "message")
    put("role", role)
    putJsonArray("content") {
        addJsonObject {
            put("type", "input_text")
            put("text", text)
        }
    }
}

/** An assistant message as the Responses API replays it. It needs an id and a status, which the stateless API does not assign. */
private fun assistantMessage(id: String, text: String): JsonObject = buildJsonObject {
    put("type", "message")
    put("role", "assistant")
    put("id", id)
    put("status", "completed")
    putJsonArray("content") {
        addJsonObject {
            put("type", "output_text")
            put("text", text)
            putJsonArray("annotations") {}
        }
    }
}

private fun functionCall(call: ToolCall): JsonObject = buildJsonObject {
    put("type", "function_call")
    // The id of the item is sent when the API gave one. The docs list it as a field of a function call.
    call.itemId?.let { put("id", it) }
    put("call_id", call.id)
    put("name", call.function.name)
    put("arguments", call.function.arguments)
}

private fun functionCallOutput(callId: String, output: String): JsonObject = buildJsonObject {
    put("type", "function_call_output")
    put("call_id", callId)
    put("output", output)
}

/**
 * The input items that stand for a replay block, or null when the block has none, so it stays in the text: a shell run
 * without its item, a chat title block that does not parse, or a server item block that does not parse.
 */
private fun replayItemsOf(block: MatchResult): List<JsonElement>? = when (block.groupValues[1]) {
    ShellCommandInfo -> shellItemOf(block.groupValues[2])?.let { listOf(it) }
    ChatTitleInfo -> parseChatTitleCall(block.groupValues[2])?.let { call ->
        listOf(
            functionCall(ToolCall(call.id, "function", ToolFunction(SetChatTitleName, call.arguments), call.itemId)),
            functionCallOutput(call.id, call.output),
        )
    }
    ServerItemInfo -> parseServerItem(block.groupValues[2])?.let { listOf(it) }
    else -> null
}

/**
 * OpenRouter's web search server tool, run with the chosen [engine], at most [maxSearches] searches, at most
 * [maxResults] results per search, and at most [totalResultsLimit] results across all searches. The per-search count
 * is limited to what the engine allows. OpenRouter runs the search itself and the model answers from its results, so
 * the app runs no call for it and the tool is never returned as a tool call.
 */
private fun webSearchTool(
    engine: WebSearchEngine,
    mode: WebSearchMode?,
    modeCatalog: WebSearchModeCatalog,
    contextSize: WebSearchContextSize,
    maxSearches: Int,
    maxResults: Int,
    totalResultsLimit: Int,
): JsonObject = buildJsonObject {
    put("type", "openrouter:web_search")
    putJsonObject("parameters") {
        put("engine", engine.apiValue)
        modeCatalog.resolveMode(engine, mode)?.let { put("mode", it.apiValue) }
        if (engine.supportsContextSize) {
            put("search_context_size", contextSize.apiValue)
        }
        put("max_uses", maxSearches.coerceAtLeast(MinWebSearchMaxSearches))
        put("max_results", maxResults.coerceIn(MinWebSearchResults, engine.maxResults))
        put("max_total_results", totalResultsLimit.coerceAtLeast(MinWebSearchTotalResultsLimit))
    }
}

/**
 * OpenRouter's web fetch server tool, run with the chosen [engine], with at most [maxUses] fetches per request and
 * [maxContentTokens] tokens of content per fetch. OpenRouter fetches the pages itself and the model reads them, so
 * the app runs no call for it and the tool is never returned as a tool call.
 */
private fun webFetchTool(engine: WebFetchEngine, maxUses: Int, maxContentTokens: Int): JsonObject = buildJsonObject {
    put("type", "openrouter:web_fetch")
    putJsonObject("parameters") {
        put("engine", engine.apiValue)
        put("max_uses", maxUses)
        put("max_content_tokens", maxContentTokens)
    }
}

/**
 * OpenRouter's shell server tool. OpenRouter runs the commands itself, so the app runs no call for it, as for web
 * search. The commands run in the container [containerId] when there is one, and in a new container otherwise. The
 * network policy is the same on every request, because a container keeps the policy it started with.
 */
private fun shellTool(containerId: String?): JsonObject = buildJsonObject {
    put("type", "openrouter:shell")
    putJsonObject("parameters") {
        put("engine", "openrouter")
        putJsonObject("environment") {
            if (containerId == null) {
                put("type", "container_auto")
            } else {
                put("type", "container_reference")
                put("container_id", containerId)
            }
            putJsonObject("network_policy") {
                put("type", "allowlist")
                putJsonArray("allowed_domains") {
                    add(JsonPrimitive("*"))
                }
            }
        }
    }
}

/**
 * OpenRouter's date and time server tool, reporting the time in [timeZone], an IANA zone id such as America/New_York.
 * OpenRouter runs it itself, so the app runs no call for it, as for the other server tools.
 */
private fun datetimeTool(timeZone: String): JsonObject = buildJsonObject {
    put("type", "openrouter:datetime")
    putJsonObject("parameters") {
        put("timezone", timeZone)
    }
}

/**
 * The chart as a fenced `chart` block, set apart by blank lines from the text around it. The JSON is written on one line,
 * so no line of it can close the fence.
 */
private fun ChartSpec.toChartBlock(): String = "\n\n```chart\n${toJson()}\n```\n\n"

/** The search status as a fenced `web-search` block, set apart by blank lines. Its JSON is written on one line, as for charts. */
private fun WebSearchStatus.toBlock(): String = "\n\n```web-search\n${toJson()}\n```\n\n"

/** The fetch status as a fenced `web-fetch` block, set apart by blank lines. Its JSON is written on one line, as for charts. */
private fun WebFetchStatus.toBlock(): String = "\n\n```web-fetch\n${toJson()}\n```\n\n"

/**
 * The commands the model ran as a fenced `shell-command` block, set apart by blank lines. The block is shown in the reply,
 * and its item is sent back to the model on later requests (see [assistantInputs]).
 */
private fun ShellCall.toBlock(): String = "\n\n```$ShellCommandInfo\n${toJson()}\n```\n\n"

/**
 * The set_chat_title call as a fenced `chat-title` block, set apart by blank lines. The reply does not show it, and its
 * call and result are sent back to the model on later requests (see [assistantInputs]).
 */
private fun ChatTitleCall.toBlock(): String = "\n\n```$ChatTitleInfo\n${toJson()}\n```\n\n"

/** The date and time lookup as a fenced `datetime-status` block with no content. It is shown as a status line. */
private const val DateTimeStatusBlock = "\n\n```$DateTimeStatusInfo\n```\n\n"

private val Whitespace = Regex("\\s+")

/** A shell run block as the app writes it: its info string, then its JSON on one line. Group 1 is the JSON. */
private val ShellRunBlock = Regex("```$ShellCommandInfo\n(.*)\n```")

/**
 * A block whose record is replayed to the model: a shell run, a chat title call, or a server item. Group 1 is its info
 * string, and group 2 its JSON.
 */
private val ReplayBlock = Regex("```($ShellCommandInfo|$ChatTitleInfo|$ServerItemInfo)\n(.*)\n```")

/**
 * A status block the reply shows for a web search, a web fetch or a date and time lookup. The item that stands for the
 * lookup is replayed instead, so the status line is left out of the text that is replayed.
 */
private val StatusBlock = Regex("```($WebSearchInfo|$WebFetchInfo|$DateTimeStatusInfo)\n(?:.*\n)?```")

/**
 * A reasoning block. It is left out of the text that is replayed, so the model does not read its own reasoning as
 * writing it showed. A block still open at the end of the text, such as one of an interrupted reply, is left out too.
 */
private val ReasoningBlock = Regex("```$ReasoningInfo\n[^\n]*(?:\n```)?")

/** The characters and length of a container id that the API accepts for `container_reference`. */
private val ContainerIdPattern = Regex("[A-Za-z0-9_-]{1,40}")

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
