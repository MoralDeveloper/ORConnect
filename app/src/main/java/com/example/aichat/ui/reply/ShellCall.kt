package com.example.aichat.ui.reply

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The info string of a fence that starts a shell command block. */
internal const val ShellCommandInfo = "shell-command"

/**
 * The shell commands the model ran, written by the app as a fenced block whose info string is `shell-command`, as JSON
 * such as `{"commands": ["ls -la", "cat /etc/os-release"]}`. The commands run in this order.
 */
@Serializable
internal data class ShellCall(val commands: List<String>)

/** Reads the JSON of a shell command block, or returns null when it has no commands, so the block is shown as code. */
internal fun parseShellCall(json: String): ShellCall? {
    val call = runCatching { Json.decodeFromString<ShellCall>(json) }.getOrNull() ?: return null
    return call.takeIf { it.commands.isNotEmpty() }
}

internal fun ShellCall.toJson(): String = Json.encodeToString(this)

private val Whitespace = Regex("\\s+")

/**
 * The commands on one line, separated by "; ", as the shell runs them. Line breaks inside a command become spaces, so a
 * multi-line command still fits on the one line the reply shows.
 */
internal fun ShellCall.commandLine(): String =
    commands.joinToString("; ") { it.replace(Whitespace, " ").trim() }
