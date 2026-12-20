package com.example.aichat.data.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink

/**
 * The JSON body of a Responses request, written to the connection as the request is sent. The fields of the request
 * come first, then its [input]. The files of the user messages are read and base64-encoded in chunks as they are
 * written, so the body is never held in memory as one String.
 *
 * When [onSummary] is set, it receives a summary of the body before the body is written. The summary shows the fields
 * and each input item, and a file of a user message as its reference and size, not as its data.
 */
internal class ResponsesRequestBody(
    /** The fields of the request other than its input. */
    private val fields: JsonObject,
    private val input: List<InputItem>,
    private val attachments: ChatAttachments,
    private val onSummary: ((String) -> Unit)? = null,
) : RequestBody() {

    override fun contentType(): MediaType = JsonMediaType

    override fun writeTo(sink: BufferedSink) {
        onSummary?.invoke(summary())
        sink.writeUtf8(openObject(fields))
        sink.writeUtf8(""","input":[""")
        input.forEachIndexed { index, item ->
            if (index > 0) sink.writeUtf8(",")
            writeItem(item, sink)
        }
        sink.writeUtf8("]}")
    }

    /** The fields and input of the request, one line each, with long values cut short and files shown by reference. */
    private fun summary(): String = buildString {
        appendLine("fields:")
        fields.forEach { (key, value) -> appendLine("  $key: ${describe(value)}") }
        appendLine("input:")
        input.forEachIndexed { index, item ->
            when (item) {
                is JsonItem -> appendLine("  [$index] ${describe(item.json)}")
                is UserItem -> {
                    appendLine("  [$index] message role=user")
                    item.parts.forEach { part ->
                        when (part) {
                            is JsonPart -> appendLine("    ${describe(part.json)}")
                            is FilePart -> appendLine("    ${describeFile(part)}")
                        }
                    }
                }
            }
        }
    }

    private fun describeFile(part: FilePart): String {
        val size = attachments.sizeOf(part.reference)
        return if (size == null) {
            "${describe(part.fields)} ${part.dataKey}: left out, file ${part.reference} is missing"
        } else {
            "${describe(part.fields)} ${part.dataKey}: inline data of $size bytes from ${part.reference}"
        }
    }

    private fun writeItem(item: InputItem, sink: BufferedSink) {
        when (item) {
            is JsonItem -> sink.writeUtf8(RequestJson.encodeToString(JsonElement.serializer(), item.json))
            is UserItem -> writeUserMessage(item, sink)
        }
    }

    /**
     * A user message as its content parts. A file that is missing is left out, with no separator before it, so the
     * JSON stays valid.
     */
    private fun writeUserMessage(message: UserItem, sink: BufferedSink) {
        sink.writeUtf8("""{"type":"message","role":"user","content":[""")
        var first = true
        fun separate() {
            if (!first) sink.writeUtf8(",")
            first = false
        }
        message.parts.forEach { part ->
            when (part) {
                is JsonPart -> {
                    separate()
                    sink.writeUtf8(RequestJson.encodeToString(JsonElement.serializer(), part.json))
                }
                is FilePart -> attachments.openDataUrl(part.reference)?.use { file ->
                    separate()
                    sink.writeUtf8(openObject(part.fields))
                    sink.writeUtf8(",\"${part.dataKey}\":\"")
                    file.writeTo(sink)
                    sink.writeUtf8("\"}")
                }
            }
        }
        sink.writeUtf8("]}")
    }

    /** The JSON object [fields] without its closing brace, so that more fields can be written after it. */
    private fun openObject(fields: JsonObject): String =
        RequestJson.encodeToString(JsonElement.serializer(), fields).removeSuffix("}")
}

/** One item of the input of a request: a JSON value, or a user message whose files are written with the body. */
internal sealed interface InputItem

internal class JsonItem(val json: JsonElement) : InputItem

internal class UserItem(val parts: List<ContentPart>) : InputItem

/** One part of a user message: a JSON object, or a file that is written as a data URL under [dataKey]. */
internal sealed interface ContentPart

internal class JsonPart(val json: JsonObject) : ContentPart

/**
 * A file of an attachment, referenced by [reference]. [fields] are the fields of the part written before its data, and
 * need at least one field. The data URL is written as the value of [dataKey].
 */
internal class FilePart(val fields: JsonObject, val dataKey: String, val reference: String) : ContentPart

/** Null properties are left out of the request, so an unset `tools` or `provider` is not sent as null. */
internal val RequestJson = Json { explicitNulls = false }

/** The most characters of one value in a request summary. A longer value is cut short and says how long it was. */
private const val MaxSummaryValue = 300

private fun describe(value: JsonElement): String {
    val json = RequestJson.encodeToString(JsonElement.serializer(), value)
    return if (json.length <= MaxSummaryValue) json else "${json.take(MaxSummaryValue)}...(${json.length} chars)"
}

private val JsonMediaType = "application/json".toMediaType()

