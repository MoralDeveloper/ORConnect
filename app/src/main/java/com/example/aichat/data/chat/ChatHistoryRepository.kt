package com.example.aichat.data.chat

import com.example.aichat.data.models.OpenRouterModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeToSequence
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * A conversation kept between launches, with its messages. [title] is shown in the chat history. A [pinned] chat is
 * listed before the chats that are not pinned. [model] is the model the chat was last sent to, or null when none was
 * recorded.
 */
data class SavedChat(
    val id: String,
    val title: String,
    val messages: List<ChatMessage>,
    val pinned: Boolean = false,
    val model: OpenRouterModel? = null,
)

/**
 * A saved chat without its messages, which is what the chat history lists. [createdAt] and [updatedAt] are epoch
 * milliseconds. [updatedAt] moves forward when a message is saved. A chat saved before the times were kept has both at 0.
 * [model] is the model the chat was last sent to. A chat saved before it was recorded has none.
 */
@Serializable
data class ChatSummary(
    val id: String,
    val title: String,
    val pinned: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val model: OpenRouterModel? = null,
)

/**
 * Saved chats. The list of [ChatSummary] is kept in an index file, and the messages of each chat in a file of its own,
 * so saving a chat writes only that chat and the index. The attachments of the messages are kept in [attachments], and
 * the files hold only their references. [now] gives the time, in epoch milliseconds, that a save is stamped with.
 *
 * The index lists the chats with pinned chats first, then the most recently updated first. A [legacyFile] from before
 * the chats were split is moved into the directory on first use and then deleted. The functions block, so call them
 * off the main thread.
 */
class ChatHistoryRepository(
    private val directory: File,
    private val attachments: ChatAttachments,
    private val legacyFile: File? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val index = File(directory, IndexFileName)
    private val lock = Any()

    /** Returns the saved chats, or an empty list when none are saved or the index cannot be read. */
    fun loadChats(): List<ChatSummary> = try {
        synchronized(lock) { readIndex() }
    } catch (error: IOException) {
        emptyList()
    }

    /**
     * Returns the saved chat [id] with its messages, or null when it is not saved or cannot be read.
     */
    fun loadChat(id: String): SavedChat? = try {
        synchronized(lock) {
            val summary = readIndex().firstOrNull { it.id == id } ?: return@synchronized null
            val messages = readMessages(id) ?: return@synchronized null
            SavedChat(summary.id, summary.title, messages, summary.pinned, summary.model)
        }
    } catch (error: IOException) {
        null
    }

    /**
     * Saves [chat] as the most recently updated one, replacing the saved copy with the same id. The saved copy keeps
     * its pinned state and its creation time, so a new message does not unpin the chat. The update time is set to now,
     * and the model is the one of [chat]. Returns the updated list. Throws [IOException] when the files cannot be
     * written, so the saved chats are never replaced by a partial list.
     */
    fun saveChat(chat: SavedChat): List<ChatSummary> = synchronized(lock) {
        val chats = readIndex()
        val saved = chats.firstOrNull { it.id == chat.id }
        val time = now()
        writeMessages(chat.id, chat.messages)
        val summary = ChatSummary(
            id = chat.id,
            title = chat.title,
            pinned = saved?.pinned ?: chat.pinned,
            createdAt = saved?.createdAt ?: time,
            updatedAt = time,
            model = chat.model,
        )
        val updated = placeFirst(summary, chats)
        writeIndex(updated)
        updated
    }

    /** Renames the chat [id] to [title]. The chat keeps its place in the list. Returns the updated list. */
    fun renameChat(id: String, title: String): List<ChatSummary> = synchronized(lock) {
        val chats = readIndex().map { if (it.id == id) it.copy(title = title) else it }
        writeIndex(chats)
        chats
    }

    /**
     * Records [model] as the model of the saved chat [id], so the chat opens with it. The chat keeps its place in the
     * list and its update time. Returns the updated list.
     */
    fun setChatModel(id: String, model: OpenRouterModel): List<ChatSummary> = synchronized(lock) {
        val chats = readIndex().map { if (it.id == id) it.copy(model = model) else it }
        writeIndex(chats)
        chats
    }

    /**
     * Pins or unpins the chat [id]. The chat moves to the top of its group, pinned or not. Returns the updated list.
     */
    fun setChatPinned(id: String, pinned: Boolean): List<ChatSummary> = synchronized(lock) {
        val chats = readIndex()
        val chat = chats.firstOrNull { it.id == id } ?: return@synchronized chats
        val updated = placeFirst(chat.copy(pinned = pinned), chats)
        writeIndex(updated)
        updated
    }

    /**
     * Deletes the chat [id], its messages, and the files of its attachments. Returns the remaining chats. The index is
     * written first, so the chat leaves the list even when a file cannot be removed.
     */
    fun deleteChat(id: String): List<ChatSummary> = synchronized(lock) {
        val chats = readIndex()
        val remaining = chats.filterNot { it.id == id }
        val messages = readMessages(id).orEmpty()
        writeIndex(remaining)
        messageFileOf(id).delete()
        attachments.delete(messages.flatMap { it.attachmentValues() })
        remaining
    }

    /** Puts [chat] first, then moves the pinned chats ahead of the rest. Each group keeps its order otherwise. */
    private fun placeFirst(chat: ChatSummary, chats: List<ChatSummary>): List<ChatSummary> =
        (listOf(chat) + chats.filterNot { it.id == chat.id }).sortedByDescending { it.pinned }

    /**
     * Returns the summaries in the index. An index that is not valid JSON counts as empty. Before that, a legacy file
     * is moved into the directory, once.
     */
    private fun readIndex(): List<ChatSummary> {
        migrateLegacyFile()
        if (!index.exists()) return emptyList()
        return try {
            index.inputStream().buffered().use { Json.decodeFromStream(SummaryListSerializer, it) }
        } catch (error: SerializationException) {
            emptyList()
        }
    }

    /** The messages of chat [id], or null when its file is missing or is not valid JSON. */
    private fun readMessages(id: String): List<ChatMessage>? {
        val file = messageFileOf(id)
        if (!file.exists()) return null
        return try {
            file.inputStream().buffered().use { Json.decodeFromStream(MessageListSerializer, it) }
        } catch (error: SerializationException) {
            null
        }
    }

    /** Writes the messages of chat [id] to its file. */
    private fun writeMessages(id: String, messages: List<ChatMessage>) {
        writeAtomically(messageFileOf(id)) { Json.encodeToStream(MessageListSerializer, messages, it) }
    }

    /** Writes the summaries to the index. */
    private fun writeIndex(chats: List<ChatSummary>) {
        writeAtomically(index) { Json.encodeToStream(SummaryListSerializer, chats, it) }
    }

    /**
     * Moves a legacy file, which holds every chat with its messages, into the directory. Each chat gets a file of its
     * own, and its data URLs become attachment files. Then the index is written and the legacy file deleted. The index is
     * written last, so an interrupted move runs again. A legacy file that is found after the index was written is
     * deleted, since the chats in it are already in the directory.
     */
    private fun migrateLegacyFile() {
        val legacy = legacyFile ?: return
        if (!legacy.exists()) return
        if (index.exists()) {
            legacy.delete()
            return
        }
        val summaries = mutableListOf<ChatSummary>()
        try {
            legacy.inputStream().buffered().use { stream ->
                Json.decodeToSequence(stream, LegacyChat.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
                    .forEach { chat ->
                        writeMessages(chat.id, chat.messages.map { it.withAttachmentFiles() })
                        summaries += ChatSummary(chat.id, chat.title, chat.pinned)
                    }
            }
        } catch (error: SerializationException) {
            // A legacy file that is not valid JSON is left as it is, and no index is written from its partial contents.
            return
        }
        writeIndex(summaries)
        legacy.delete()
    }

    /** The message with each data URL in it written to a file, and replaced by the reference of that file. */
    private fun ChatMessage.withAttachmentFiles(): ChatMessage = copy(
        images = images.map(::fileReference),
        videos = videos.map(::fileReference),
        generatedVideos = generatedVideos.map(::fileReference),
        generatedAudios = generatedAudios.map(::fileReference),
        videoPreviews = videoPreviews.map { it?.let(::fileReference) },
        audios = audios.map(::fileReference),
        files = files.map(::fileReference),
    )

    /** [value] when it is a reference, else the reference of a new file holding the data URL [value]. */
    private fun fileReference(value: String): String =
        if (value.startsWith(DataUrlPrefix)) attachments.saveDataUrl(value) ?: "" else value

    /** The file of the messages of chat [id]. Its name is a hash of the id, so any id makes a valid file name. */
    private fun messageFileOf(id: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        return File(directory, digest.joinToString("") { "%02x".format(it) } + ".json")
    }

    /** Writes to a temporary file first, then moves it into place, so an interrupted write keeps the old file. */
    private fun writeAtomically(file: File, write: (java.io.OutputStream) -> Unit) {
        directory.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.outputStream().buffered().use(write)
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    private companion object {
        const val IndexFileName = "index.json"
        const val DataUrlPrefix = "data:"

        val SummaryListSerializer = ListSerializer(ChatSummary.serializer())
        val MessageListSerializer = ListSerializer(ChatMessage.serializer())
    }
}

/** A chat as the single legacy file kept it, with its messages. */
@Serializable
private class LegacyChat(
    val id: String,
    val title: String,
    val messages: List<ChatMessage>,
    @SerialName("pinned") val pinned: Boolean = false,
)

/**
 * The values that name the attachments of this message: the references of its files, and the data URLs of files that
 * were not moved yet. A value that is not a reference names no file.
 */
private fun ChatMessage.attachmentValues(): List<String> =
    images + videos + generatedVideos + generatedAudios + videoPreviews.filterNotNull() + audios + files
