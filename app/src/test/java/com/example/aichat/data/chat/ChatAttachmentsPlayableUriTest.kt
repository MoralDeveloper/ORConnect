package com.example.aichat.data.chat

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ChatAttachmentsPlayableUriTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val directory: File get() = File(folder.root, "attachments")
    private val attachments: ChatAttachments get() = ChatAttachments(directory)

    @Test
    fun aSavedFileHasAPlayableUri() {
        val reference = attachments.save("video/mp4", byteArrayOf(1, 2, 3))

        assertEquals(Uri.fromFile(File(directory, reference)), attachments.playableUri(reference))
    }

    @Test
    fun anInvalidOrMissingFileHasNoPlayableUri() {
        val reference = attachments.save("video/mp4", byteArrayOf(1))
        File(directory, reference).delete()

        assertNull(attachments.playableUri(reference))
        assertNull(attachments.playableUri("../chats.json"))
    }
}
