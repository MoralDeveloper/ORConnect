package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChatAttachmentsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val directory: File get() = File(folder.root, "attachments")
    private val attachments: ChatAttachments get() = ChatAttachments(directory)

    @Test
    fun savedBytesAreReadBackByTheirReference() {
        val reference = attachments.save("image/png", byteArrayOf(1, 2, 3))

        assertEquals(listOf<Byte>(1, 2, 3), attachments.read(reference)!!.toList())
    }

    @Test
    fun aSavedFileIsNamedWithItsLabelAndNotItsBytes() {
        val reference = attachments.save("application/pdf", byteArrayOf(9))

        assertTrue(reference.endsWith(".application_pdf"))
        assertEquals(listOf(reference), directory.list()!!.toList())
    }

    @Test
    fun aReferenceIsReadBackAsItsDataUrl() {
        val reference = attachments.save("video/mp4", byteArrayOf(1, 2, 3))

        assertEquals("data:video/mp4;base64,AQID", attachments.dataUrl(reference))
    }

    @Test
    fun aDataUrlIsSavedAsAFileAndReadBackAsTheSameDataUrl() {
        val reference = requireNotNull(attachments.saveDataUrl("data:audio/wav;base64,AQID"))

        assertEquals("data:audio/wav;base64,AQID", attachments.dataUrl(reference))
    }

    @Test
    fun aValueThatIsNotABase64DataUrlIsNotSaved() {
        assertNull(attachments.saveDataUrl("https://example.com/picture.png"))
        assertNull(attachments.saveDataUrl("data:image/png,not-base64"))
        assertNull(attachments.saveDataUrl("data:image/png;base64,!!!"))
    }

    @Test
    fun aValueThatIsNotAReferenceNamesNoFile() {
        attachments.save("image/png", byteArrayOf(1))

        assertNull(attachments.read("../chats.json"))
        assertNull(attachments.read("data:image/png;base64,AQID"))
        assertNull(attachments.dataUrl("not-a-reference"))
    }

    @Test
    fun aMissingFileIsReadAsNothing() {
        val reference = attachments.save("image/png", byteArrayOf(1))
        File(directory, reference).delete()

        assertNull(attachments.read(reference))
        assertNull(attachments.dataUrl(reference))
    }

    @Test
    fun deletingReferencesRemovesOnlyTheirFiles() {
        val removed = attachments.save("image/png", byteArrayOf(1))
        val kept = attachments.save("image/png", byteArrayOf(2))

        attachments.delete(listOf(removed, "not-a-reference"))

        assertNull(attachments.read(removed))
        assertNotNull(attachments.read(kept))
        assertFalse(File(directory, removed).exists())
    }
}
