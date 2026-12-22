package com.example.aichat.data.chat

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Longest chat title in characters, before it is cut short with an ellipsis. */
internal const val MaxTitleLength = 60

internal const val SetChatTitleName = "set_chat_title"

/**
 * The system prompt sentence that asks for the title. It is added only to the requests that offer the title tool, so the
 * system prompt is the same as before once the chat has a title.
 */
internal const val SetChatTitleInstruction = "In this reply, first call the set_chat_title tool to give the chat a " +
    "short title of 3 to 6 words, then answer."

/**
 * The function tool that names the chat. It is offered in the first reply of a chat, to a model that can call
 * tools, for the whole reply, so calls made in earlier rounds of that reply still have their tool.
 */
internal val SetChatTitleTool = ToolDefinition(
    type = "function",
    name = SetChatTitleName,
    description = "Gives this chat its title. Call it once, in your first reply, before you answer. The title is a " +
        "short phrase of 3 to 6 words that says what the user asked about, such as \"Trip budget for Lisbon\". " +
        "Do not repeat the title in your reply.",
    parameters = Json.parseToJsonElement(SetChatTitleParameters),
)

private const val SetChatTitleParameters = """
{
  "type": "object",
  "properties": {
    "title": {"type": "string", "description": "The title, 3 to 6 words, with no quotes and no final period."}
  },
  "required": ["title"]
}
"""

/**
 * Runs one call of set_chat_title. The title is the one the model gave, cut to [MaxTitleLength]. A call without a title
 * returns its error as its content, so that the model can call again.
 */
internal fun runSetChatTitle(arguments: String): ToolResult {
    val given = runCatching { TitleArgumentsJson.decodeFromString<SetChatTitleArguments>(arguments).title }.getOrNull()
    val title = shortTitle(given.orEmpty().trim().removeSurrounding("\""))
    if (title.isEmpty()) {
        return ToolResult("Error: the title must be a non-empty string. Call $SetChatTitleName again.")
    }
    return ToolResult("The chat is titled \"$title\". Continue the reply without repeating the title.", title = title)
}

/** The text on one line, cut to [MaxTitleLength] characters with an ellipsis when it is longer. */
internal fun shortTitle(text: String): String {
    val oneLine = text.trim().replace(Regex("\\s+"), " ")
    return if (oneLine.length <= MaxTitleLength) {
        oneLine
    } else {
        oneLine.take(MaxTitleLength - 1).trimEnd() + "…"
    }
}

private val TitleArgumentsJson = Json { ignoreUnknownKeys = true }

/** The info string of a fence that starts a chat title block. The reply does not show the block. */
internal const val ChatTitleInfo = "chat-title"

/**
 * A set_chat_title call the model made in a reply, written by the app as a fenced `chat-title` block, as JSON such as
 * `{"id":"call_1","arguments":"{\"title\":\"Trip\"}","output":"The chat is titled ..."}`. The app replays the call and
 * its result to the model on later requests, so the model keeps the record of it, as it does for shell runs. [itemId]
 * is the id of the function call item, when the API gave one, and is replayed with the call.
 */
@Serializable
internal data class ChatTitleCall(val id: String, val arguments: String, val output: String, val itemId: String? = null)

/** Reads the JSON of a chat title block, or returns null when it is malformed. */
internal fun parseChatTitleCall(json: String): ChatTitleCall? =
    runCatching { Json.decodeFromString<ChatTitleCall>(json) }.getOrNull()

/** The JSON of the block, on one line so that no line of it can close the fence. */
internal fun ChatTitleCall.toJson(): String = Json.encodeToString(this)

@Serializable
private class SetChatTitleArguments(val title: String? = null)
