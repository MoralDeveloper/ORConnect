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

/**
 * A conversation kept between launches. [title] is shown in the chat history. A [pinned] chat is listed before the
 * chats that are not pinned.
 */
@Serializable
data class SavedChat(
    val id: String,
    val title: String,
    val messages: List<ChatMessage>,
    val pinned: Boolean = false,
)

/**
 * Saved chats, kept in one JSON file. The list is ordered with pinned chats first, then most recently updated first.
 * The functions block, so call them off the main thread.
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
     * Saves [chat] as the most recently updated one, replacing the saved copy with the same id. The saved copy keeps
     * its pinned state, so a new message does not unpin the chat. Returns the updated list. Throws [IOException] when
     * the file cannot be read or written, so the saved chats are never replaced by a partial list.
     */
    fun saveChat(chat: SavedChat): List<SavedChat> = synchronized(lock) {
        val chats = readChats()
        val pinned = chats.firstOrNull { it.id == chat.id }?.pinned ?: chat.pinned
        val updated = placeFirst(chat.copy(pinned = pinned), chats)
        writeChats(updated)
        updated
    }

    /** Renames the chat [id] to [title]. The chat keeps its place in the list. Returns the updated list. */
    fun renameChat(id: String, title: String): List<SavedChat> = synchronized(lock) {
        val chats = readChats().map { if (it.id == id) it.copy(title = title) else it }
        writeChats(chats)
        chats
    }

    /**
     * Pins or unpins the chat [id]. The chat moves to the top of its group, pinned or not. Returns the updated list.
     */
    fun setChatPinned(id: String, pinned: Boolean): List<SavedChat> = synchronized(lock) {
        val chats = readChats()
        val chat = chats.firstOrNull { it.id == id } ?: return@synchronized chats
        val updated = placeFirst(chat.copy(pinned = pinned), chats)
        writeChats(updated)
        updated
    }

    /** Deletes the chat [id]. Returns the remaining chats. */
    fun deleteChat(id: String): List<SavedChat> = synchronized(lock) {
        val chats = readChats().filterNot { it.id == id }
        writeChats(chats)
        chats
    }

    /** Puts [chat] first, then moves the pinned chats ahead of the rest. Each group keeps its order otherwise. */
    private fun placeFirst(chat: SavedChat, chats: List<SavedChat>): List<SavedChat> =
        (listOf(chat) + chats.filterNot { it.id == chat.id }).sortedByDescending { it.pinned }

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
