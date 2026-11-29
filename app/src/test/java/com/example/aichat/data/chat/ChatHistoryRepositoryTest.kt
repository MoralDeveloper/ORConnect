package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ChatHistoryRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "chats.json")

    @Test
    fun noChatsAreLoadedBeforeAnyIsSaved() {
        assertEquals(emptyList<SavedChat>(), ChatHistoryRepository(file).loadChats())
    }

    @Test
    fun aSavedChatIsReadBackWithItsMessagesInOrder() {
        val chat = SavedChat(
            id = "chat-1",
            title = "Hi",
            messages = listOf(
                ChatMessage(ChatRole.USER, "Hi"),
                ChatMessage(ChatRole.ASSISTANT, "Hello \"there\"\nnew line"),
            ),
        )
        ChatHistoryRepository(file).saveChat(chat)

        assertEquals(listOf(chat), ChatHistoryRepository(file).loadChats())
    }

    @Test
    fun theMostRecentlySavedChatComesFirst() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        assertEquals(listOf("second", "first"), repository.loadChats().map { it.id })
    }

    @Test
    fun savingAChatAgainReplacesItsEarlierCopy() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val updated = repository.saveChat(SavedChat("first", "Edited", listOf(ChatMessage(ChatRole.USER, "more"))))

        assertEquals(listOf("first", "second"), updated.map { it.id })
        assertEquals("Edited", repository.loadChats().first().title)
        assertEquals(2, repository.loadChats().size)
    }

    @Test
    fun saveChatReturnsTheListItWrote() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))

        val returned = repository.saveChat(chat("second"))

        assertEquals(listOf("second", "first"), returned.map { it.id })
        assertEquals(returned, repository.loadChats())
    }

    @Test
    fun aFileThatIsNotValidJsonLoadsAsNoChats() {
        file.writeText("not json")

        assertEquals(emptyList<SavedChat>(), ChatHistoryRepository(file).loadChats())
    }

    @Test
    fun aFileThatCannotBeReadMakesSavingFailInsteadOfOverwritingIt() {
        // A directory where the file should be cannot be read, so saving must not replace it.
        file.mkdirs()
        val repository = ChatHistoryRepository(file)

        assertEquals(emptyList<SavedChat>(), repository.loadChats())
        assertThrows(IOException::class.java) { repository.saveChat(chat("first")) }
        assertTrue(file.isDirectory)
    }

    private fun chat(id: String) = SavedChat(id, "Title $id", listOf(ChatMessage(ChatRole.USER, id)))
}
