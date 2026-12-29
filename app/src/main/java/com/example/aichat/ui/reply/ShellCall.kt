package com.example.aichat.ui.reply

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The info string of a fence that starts a shell command block. */
internal const val ShellCommandInfo = "shell-command"

/**
 * The shell commands the model ran, written by the app as a fenced block whose info string is `shell-command`, as JSON
 * such as `{"commands": ["ls -la", "cat /etc/os-release"]}`. The commands run in this order.
 *
 * [item] is the `openrouter:shell` output item OpenRouter returned for the run, with the output of each command and the
 * container it ran in. The app replays it to the model on later requests, so the model keeps the record of what it ran.
 * The reply shows the commands and, when expanded, their output.
 */
@Serializable
internal data class ShellCall(val commands: List<String>, val item: JsonElement? = null)

internal data class ShellCommandOutput(val stdout: String, val stderr: String) {
    fun displayText(): String = when {
        stdout.isEmpty() -> stderr
        stderr.isEmpty() -> stdout
        stdout.endsWith('\n') -> stdout + stderr
        else -> "$stdout\n$stderr"
    }
}

/** Reads the JSON of a shell command block, or returns null when it has no commands, so the block is shown as code. */
internal fun parseShellCall(json: String): ShellCall? {
    val call = runCatching { Json.decodeFromString<ShellCall>(json) }.getOrNull() ?: return null
    return call.takeIf { it.commands.isNotEmpty() }
}

/** The JSON of the block. An absent [ShellCall.item] is left out, so a block without one is written as before. */
internal fun ShellCall.toJson(): String = Json { encodeDefaults = false }.encodeToString(this)

private val Whitespace = Regex("\\s+")

/**
 * The commands on one line, separated by "; ", as the shell runs them. Line breaks inside a command become spaces, so a
 * multi-line command still fits on the one line the reply shows.
 */
internal fun ShellCall.commandLine(): String =
    commands.joinToString("; ") { it.replace(Whitespace, " ").trim() }

internal fun ShellCall.outputsByCommand(): List<ShellCommandOutput> {
    val output = (item as? JsonObject)?.get("output") as? JsonArray
    return commands.indices.map { index ->
        val result = output?.getOrNull(index) as? JsonObject
        ShellCommandOutput(
            stdout = result.stringField("stdout"),
            stderr = result.stringField("stderr"),
        )
    }
}

private fun JsonObject?.stringField(name: String): String =
    (this?.get(name) as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.content
        .orEmpty()
