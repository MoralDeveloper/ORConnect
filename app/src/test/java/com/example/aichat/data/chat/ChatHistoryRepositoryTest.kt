package com.example.aichat.data.chat

import com.example.aichat.data.models.OpenRouterModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    private val directory: File get() = File(folder.root, "chats")
    private val legacyFile: File get() = File(folder.root, "chats.json")
    private val attachments: ChatAttachments get() = ChatAttachments(File(folder.root, "attachments"))

    // The time a save is stamped with. Tests set it before each save.
    private var time = 1_000L

    private fun repository() = ChatHistoryRepository(directory, attachments, legacyFile) { time }

    @Test
    fun noChatsAreLoadedBeforeAnyIsSaved() {
        assertEquals(emptyList<ChatSummary>(), repository().loadChats())
    }

    @Test
    fun aSavedChatIsReadBackWithItsMessagesInOrder() {
        val chat = SavedChat(
            id = "chat-1",
            title = "Hi",
            messages = listOf(
                ChatMessage(ChatRole.USER, "Hi"),
                ChatMessage(ChatRole.ASSISTANT, "Hello \"there\"\nnew line", modelName = "GPT-4o"),
            ),
        )
        repository().saveChat(chat)

        assertEquals(listOf(ChatSummary("chat-1", "Hi", createdAt = 1_000L, updatedAt = 1_000L)), repository().loadChats())
        assertEquals(chat, repository().loadChat("chat-1"))
    }

    @Test
    fun aMessageSavedBeforeModelNamesWereKeptHasNoModelName() {
        legacyFile.writeText(
            """[{"id":"chat-1","title":"Old","messages":[{"role":"assistant","content":"Hello"}]}]""",
        )

        assertNull(repository().loadChat("chat-1")?.messages?.single()?.modelName)
    }

    @Test
    fun aChatKeepsItsCreationTimeWhenItIsSavedAgain() {
        val repository = repository()
        repository.saveChat(chat("first"))

        time = 5_000L
        val updated = repository.saveChat(chat("first"))

        assertEquals(listOf(ChatSummary("first", "Title first", createdAt = 1_000L, updatedAt = 5_000L)), updated)
    }

    @Test
    fun renamingAndPinningAChatDoNotChangeItsUpdateTime() {
        val repository = repository()
        repository.saveChat(chat("first"))

        time = 5_000L
        repository.renameChat("first", "Renamed")
        val pinned = repository.setChatPinned("first", true)

        assertEquals(1_000L, pinned.single().updatedAt)
    }

    @Test
    fun aChatSavedBeforeTheTimesWereKeptLoadsWithZeroTimes() {
        directory.mkdirs()
        File(directory, "index.json").writeText("""[{"id":"old","title":"Old"}]""")

        assertEquals(listOf(ChatSummary("old", "Old", createdAt = 0L, updatedAt = 0L)), repository().loadChats())
    }

    @Test
    fun aChatIsReadBackWithTheModelItWasLastSentTo() {
        val model = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        repository().saveChat(chat("chat-1").copy(model = model))

        assertEquals(model, repository().loadChat("chat-1")?.model)
        assertEquals(model, repository().loadChats().single().model)
    }

    @Test
    fun aChatSavedWithoutAModelHasNoModel() {
        repository().saveChat(chat("chat-1"))

        assertNull(repository().loadChat("chat-1")?.model)
    }

    @Test
    fun aChatSavedAgainKeepsTheModelOfTheLastSend() {
        val model = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        val other = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")
        repository().saveChat(chat("chat-1").copy(model = model))
        repository().saveChat(chat("chat-1").copy(model = other))

        assertEquals(other, repository().loadChat("chat-1")?.model)
    }

    @Test
    fun aChatThatIsNotSavedIsNotLoaded() {
        assertNull(repository().loadChat("missing"))
    }


    @Test
    fun theSizesOfSentPicturesAreReadBackInTheirOrder() {
        val message = ChatMessage(
            ChatRole.USER,
            "Look",
            images = listOf(storedPicture(), storedPicture()),
            imageSizes = listOf(PictureSize(5, 7), null),
        )
        repository().saveChat(SavedChat("chat-1", "Look", listOf(message)))

        val saved = repository().loadChat("chat-1")!!.messages.single()

        assertEquals(listOf(PictureSize(5, 7), null), saved.imageSizes)
    }

    @Test
    fun theSizesOfSentVideoPreviewsAreReadBackInTheirOrder() {
        val preview = storedPicture()
        val message = ChatMessage(
            ChatRole.USER,
            "Look",
            videos = listOf(storedVideo()),
            videoPreviews = listOf(preview, null),
            videoSizes = listOf(PictureSize(16, 9), null),
        )
        repository().saveChat(SavedChat("chat-1", "Look", listOf(message)))

        val saved = repository().loadChat("chat-1")!!.messages.single()

        assertEquals(listOf(preview, null), saved.videoPreviews)
        assertEquals(listOf(PictureSize(16, 9), null), saved.videoSizes)
    }

    @Test
    fun generatedVideosAreSavedAndDeletedWithTheirChat() {
        val video = storedVideo()
        val repository = repository()
        val message = ChatMessage(ChatRole.ASSISTANT, "Generated", generatedVideos = listOf(video))
        repository.saveChat(SavedChat("chat-1", "Generated", listOf(message)))

        assertEquals(listOf(video), repository.loadChat("chat-1")!!.messages.single().generatedVideos)

        repository.deleteChat("chat-1")

        assertNull(attachments.read(video))
    }

    @Test
    fun generatedAudioIsSavedAndDeletedWithItsChat() {
        val audio = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val repository = repository()
        val message = ChatMessage(ChatRole.ASSISTANT, "", generatedAudios = listOf(audio))
        repository.saveChat(SavedChat("chat-1", "Generated", listOf(message)))

        assertEquals(listOf(audio), repository.loadChat("chat-1")!!.messages.single().generatedAudios)

        repository.deleteChat("chat-1")

        assertNull(attachments.read(audio))
    }

    @Test
    fun theMostRecentlySavedChatComesFirst() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        assertEquals(listOf("second", "first"), repository.loadChats().map { it.id })
    }

    @Test
    fun savingAChatAgainReplacesItsEarlierCopy() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val updated = repository.saveChat(SavedChat("first", "Edited", listOf(ChatMessage(ChatRole.USER, "more"))))

        assertEquals(listOf("first", "second"), updated.map { it.id })
        assertEquals("Edited", repository.loadChats().first().title)
        assertEquals(listOf(ChatMessage(ChatRole.USER, "more")), repository.loadChat("first")!!.messages)
        assertEquals(2, repository.loadChats().size)
    }

    @Test
    fun saveChatReturnsTheListItWrote() {
        val repository = repository()
        repository.saveChat(chat("first"))

        val returned = repository.saveChat(chat("second"))

        assertEquals(listOf("second", "first"), returned.map { it.id })
        assertEquals(returned, repository.loadChats())
    }

    @Test
    fun anIndexThatIsNotValidJsonLoadsAsNoChats() {
        directory.mkdirs()
        File(directory, "index.json").writeText("not json")

        assertEquals(emptyList<ChatSummary>(), repository().loadChats())
    }

    @Test
    fun anIndexThatCannotBeReadMakesSavingFailInsteadOfOverwritingIt() {
        // A directory where the index should be cannot be read, so saving must not replace it.
        val index = File(directory, "index.json")
        index.mkdirs()
        val repository = repository()

        assertEquals(emptyList<ChatSummary>(), repository.loadChats())
        assertThrows(IOException::class.java) { repository.saveChat(chat("first")) }
        assertTrue(index.isDirectory)
    }

    @Test
    fun aPinnedChatIsListedBeforeTheOthers() {
        val repository = repository()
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
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        repository.setChatPinned("first", true)

        val unpinned = repository.setChatPinned("first", false)

        assertEquals(listOf("first", "second"), unpinned.map { it.id })
        assertEquals(false, repository.loadChats().first().pinned)
    }

    @Test
    fun savingAPinnedChatAgainKeepsItPinned() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        repository.setChatPinned("first", true)

        repository.saveChat(chat("second"))

        assertEquals(listOf("first", "second"), repository.loadChats().map { it.id })
        assertTrue(repository.loadChats().first().pinned)
    }

    @Test
    fun settingTheModelOfAChatKeepsItsPlaceAndUpdateTime() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        val model = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")

        time = 5_000L
        val updated = repository.setChatModel("first", model)

        assertEquals(listOf("second", "first"), updated.map { it.id })
        assertEquals(1_000L, updated.last().updatedAt)
        assertEquals(model, repository.loadChat("first")?.model)
    }

    @Test
    fun renamingAChatKeepsItsPlaceInTheList() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val renamed = repository.renameChat("first", "Renamed")

        assertEquals(listOf("second", "first"), renamed.map { it.id })
        assertEquals("Renamed", repository.loadChats().last().title)
        assertEquals("Renamed", repository.loadChat("first")!!.title)
    }

    @Test
    fun deletingAChatRemovesOnlyThatChat() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))

        val remaining = repository.deleteChat("first")

        assertEquals(listOf("second"), remaining.map { it.id })
        assertEquals(remaining, repository.loadChats())
        assertNull(repository.loadChat("first"))
    }

    @Test
    fun deletingAChatDeletesTheFilesOfItsAttachments() {
        val picture = storedPicture()
        val repository = repository()
        repository.saveChat(SavedChat("chat-1", "Look", listOf(ChatMessage(ChatRole.USER, "Look", images = listOf(picture)))))
        val kept = storedPicture()
        repository.saveChat(SavedChat("chat-2", "Other", listOf(ChatMessage(ChatRole.USER, "Other", images = listOf(kept)))))

        repository.deleteChat("chat-1")

        assertNull(attachments.read(picture))
        assertNotNull(attachments.read(kept))
    }

    @Test
    fun savingOneChatDoesNotRewriteTheOthers() {
        val repository = repository()
        repository.saveChat(chat("first"))
        repository.saveChat(chat("second"))
        val firstFile = messageFiles().single { it.readText().contains("\"first\"") }
        firstFile.setLastModified(0L)

        repository.saveChat(SavedChat("second", "Edited", listOf(ChatMessage(ChatRole.USER, "more"))))

        assertEquals(0L, firstFile.lastModified())
    }

    @Test
    fun aMessageFileHoldsNoBytesOfItsAttachments() {
        repository().saveChat(
            SavedChat("chat-1", "Look", listOf(ChatMessage(ChatRole.USER, "Look", images = listOf(storedPicture())))),
        )

        assertEquals(1, messageFiles().size)
        assertFalse(messageFiles().single().readText().contains("data:"))
    }

    @Test
    fun aLegacyFileIsMovedIntoTheDirectoryWithItsDataUrlsAsFiles() {
        legacyFile.writeText(
            """[{"id":"chat-1","title":"Look","messages":[{"role":"user","content":"Look",""" +
                """"images":["data:image/png;base64,QUJD"],"videoPreviews":["data:image/jpeg;base64,REVG"]}]}]""",
        )

        val loaded = repository().loadChat("chat-1")!!

        assertEquals(listOf(ChatSummary("chat-1", "Look")), repository().loadChats())
        val message = loaded.messages.single()
        assertEquals("data:image/png;base64,QUJD", attachments.dataUrl(message.images.single()))
        assertEquals("data:image/jpeg;base64,REVG", attachments.dataUrl(message.videoPreviews.single()!!))
        assertFalse(legacyFile.exists())
        assertFalse(messageFiles().single().readText().contains("data:"))
    }

    @Test
    fun aLegacyFilePreservesTheOrderAndPinnedStateOfItsChats() {
        legacyFile.writeText(
            """[{"id":"b","title":"B","messages":[],"pinned":true},{"id":"a","title":"A","messages":[]}]""",
        )

        assertEquals(listOf("b", "a"), repository().loadChats().map { it.id })
        assertTrue(repository().loadChats().first().pinned)
    }

    @Test
    fun aLegacyFileLeftBehindAfterTheDirectoryWasWrittenIsDeletedWithoutBeingRead() {
        val repository = repository()
        repository.saveChat(chat("new"))
        legacyFile.writeText("""[{"id":"old","title":"Old","messages":[]}]""")

        assertEquals(listOf("new"), repository.loadChats().map { it.id })
        assertFalse(legacyFile.exists())
    }

    @Test
    fun aLegacyFileThatIsNotValidJsonIsLeftAsItIs() {
        legacyFile.writeText("not json")

        assertEquals(emptyList<ChatSummary>(), repository().loadChats())
        assertTrue(legacyFile.exists())
    }

    private fun messageFiles(): List<File> = directory.listFiles { file -> file.name.endsWith(".json") && file.name != "index.json" }!!.toList()

    private fun storedPicture(): String = attachments.save("image/png", byteArrayOf(1, 2, 3))

    private fun storedVideo(): String = attachments.save("video/mp4", byteArrayOf(4, 5, 6))

    private fun chat(id: String) = SavedChat(id, "Title $id", listOf(ChatMessage(ChatRole.USER, id)))
}
