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
    fun theSizesOfSentPicturesAreReadBackInTheirOrder() {
        val message = ChatMessage(
            ChatRole.USER,
            "Look",
            images = listOf("data:image/png;base64,QUJD", "data:image/png;base64,REVG"),
            imageSizes = listOf(PictureSize(5, 7), null),
        )
        ChatHistoryRepository(file).saveChat(SavedChat("chat-1", "Look", listOf(message)))

        val saved = ChatHistoryRepository(file).loadChats().single().messages.single()

        assertEquals(listOf(PictureSize(5, 7), null), saved.imageSizes)
    }

    @Test
    fun theSizesOfSentVideoPreviewsAreReadBackInTheirOrder() {
        val message = ChatMessage(
            ChatRole.USER,
            "Look",
            videos = listOf("data:video/mp4;base64,QUJD", "data:video/webm;base64,REVG"),
            videoPreviews = listOf("data:image/jpeg;base64,SlBH", null),
            videoSizes = listOf(PictureSize(16, 9), null),
        )
        ChatHistoryRepository(file).saveChat(SavedChat("chat-1", "Look", listOf(message)))

        val saved = ChatHistoryRepository(file).loadChats().single().messages.single()

        assertEquals(listOf("data:image/jpeg;base64,SlBH", null), saved.videoPreviews)
        assertEquals(listOf(PictureSize(16, 9), null), saved.videoSizes)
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

    @Test
    fun aPinnedChatIsListedBeforeTheOthers() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val pinned = repository.setChatPinned("first", true)
        repository.saveChat(chat("third"))

        assertEquals(listOf("first", "second"), pinned.map { it.id })
        assertEquals(listOf("first", "third", "second"), repository.loadChats().map { it.id })
        assertTrue(repository.loadChats().first().pinned)
    }

    @Test
    fun unpinningAChatMovesItToTheTopOfTheUnpinnedChats() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        repository.setChatPinned("first", true)

        val unpinned = repository.setChatPinned("first", false)

        assertEquals(listOf("first", "second"), unpinned.map { it.id })
        assertEquals(false, repository.loadChats().first().pinned)
    }

    @Test
    fun savingAPinnedChatAgainKeepsItPinned() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        repository.setChatPinned("first", true)

        repository.saveChat(chat("second"))

        assertEquals(listOf("first", "second"), repository.loadChats().map { it.id })
        assertTrue(repository.loadChats().first().pinned)
    }

    @Test
    fun renamingAChatKeepsItsPlaceInTheList() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val renamed = repository.renameChat("first", "Renamed")

        assertEquals(listOf("second", "first"), renamed.map { it.id })
        assertEquals("Renamed", repository.loadChats().last().title)
    }

    @Test
    fun deletingAChatRemovesOnlyThatChat() {
        val repository = ChatHistoryRepository(file)
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val remaining = repository.deleteChat("first")

        assertEquals(listOf("second"), remaining.map { it.id })
        assertEquals(remaining, repository.loadChats())
    }

    private fun chat(id: String) = SavedChat(id, "Title $id", listOf(ChatMessage(ChatRole.USER, id)))
}
