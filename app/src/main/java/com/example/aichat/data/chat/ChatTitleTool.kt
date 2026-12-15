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

@Serializable
private class SetChatTitleArguments(val title: String? = null)
