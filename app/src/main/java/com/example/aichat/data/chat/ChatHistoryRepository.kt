package com.example.aichat.data.chat

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A conversation kept between launches. [title] is shown in the chat history. */
@Serializable
data class SavedChat(
    val id: String,
    val title: String,
    val messages: List<ChatMessage>,
)

/**
 * Saved chats, kept in one JSON file. The list is ordered most recently updated first. The functions block, so
 * call them off the main thread.
 */
class ChatHistoryRepository(private val file: File) {
    private val lock = Any()

    /** Returns the saved chats, or an empty list when none are saved or the file cannot be read. */
    fun loadChats(): List<SavedChat> = try {
        synchronized(lock) { readChats() }
    } catch (error: IOException) {
        emptyList()
    }

    /**
     * Saves [chat] as the most recently updated one, replacing the saved copy with the same id. Returns the
     * updated list. Throws [IOException] when the file cannot be read or written, so the saved chats are never
     * replaced by a partial list.
     */
    fun saveChat(chat: SavedChat): List<SavedChat> = synchronized(lock) {
        val chats = listOf(chat) + readChats().filterNot { it.id == chat.id }
        writeChats(chats)
        chats
    }

    /** Returns the chats in the file. A file that is not valid JSON counts as empty. */
    private fun readChats(): List<SavedChat> {
        if (!file.exists()) return emptyList()
        return try {
            Json.decodeFromString(ChatListSerializer, file.readText())
        } catch (error: SerializationException) {
            emptyList()
        }
    }

    /** Writes to a temporary file first, then moves it into place, so an interrupted write keeps the old file. */
    private fun writeChats(chats: List<SavedChat>) {
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(Json.encodeToString(ChatListSerializer, chats))
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    private companion object {
        val ChatListSerializer: KSerializer<List<SavedChat>> = ListSerializer(SavedChat.serializer())
    }
}
