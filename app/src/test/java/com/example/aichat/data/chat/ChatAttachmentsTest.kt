package com.example.aichat.data.chat

import okio.Buffer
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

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

    @Test
    fun aFileWrittenInChunksIsTheSameDataUrlAsItsWholeDataUrl() {
        // Sizes around the chunk size and in each remainder mod 3, so the padding of the last chunk is covered.
        val chunk = 3 * 16 * 1024
        for (size in listOf(0, 1, 2, 3, 4, chunk - 1, chunk, chunk + 1, 2 * chunk + 2)) {
            val bytes = ByteArray(size) { (it * 31 % 256).toByte() }
            val reference = attachments.save("image/png", bytes)

            val written = Buffer()
            attachments.openDataUrl(reference)!!.use { it.writeTo(written) }

            assertEquals("size $size", attachments.dataUrl(reference), written.readUtf8())
        }
    }

    @Test
    fun aMissingFileIsNotOpenedForChunkedWriting() {
        val reference = attachments.save("image/png", byteArrayOf(1))
        File(directory, reference).delete()

        assertNull(attachments.openDataUrl(reference))
        assertNull(attachments.openDataUrl("not-a-reference"))
    }

    @Test
    fun chunkedWriteReturnsAReferenceToTheCompletedFile() {
        val reference = attachments.write("video/mp4") { output ->
            output.write(byteArrayOf(1, 2))
            output.write(byteArrayOf(3, 4))
        }

        assertEquals(listOf<Byte>(1, 2, 3, 4), attachments.read(reference)!!.toList())
        assertEquals(listOf(reference), directory.list()!!.toList())
    }

    @Test
    fun failedChunkedWriteDeletesTemporaryAndFinalOutput() {
        assertThrows(IOException::class.java) {
            attachments.write("video/mp4") { output ->
                output.write(byteArrayOf(1, 2, 3))
                throw IOException("Failed write")
            }
        }

        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }

    @Test
    fun suspendingChunkedWriteReturnsOnlyTheCompletedFile() = runBlocking {
        val reference = attachments.writeStreaming("video/mp4") { output ->
            output.write(byteArrayOf(1, 2))
            output.write(byteArrayOf(3, 4))
        }

        assertEquals(listOf<Byte>(1, 2, 3, 4), attachments.read(reference)!!.toList())
        assertEquals(listOf(reference), directory.list()!!.toList())
    }

    @Test
    fun failedSuspendingChunkedWriteDeletesTemporaryOutput() {
        assertThrows(IOException::class.java) {
            runBlocking {
                attachments.writeStreaming("video/mp4") { output ->
                    output.write(byteArrayOf(1, 2, 3))
                    throw IOException("Failed write")
                }
            }
        }

        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }

    @Test
    fun cancelledSuspendingWriteDoesNotCommitTheFile() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                attachments.writeStreaming("video/mp4") {
                    currentCoroutineContext().job.cancel()
                }
            }
        }

        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }

    @Test
    fun openInputStreamsTheFileAndRejectsInvalidOrMissingReferences() {
        val reference = attachments.save("video/mp4", byteArrayOf(4, 5, 6))

        attachments.openInput(reference)!!.use { input ->
            assertEquals(listOf<Byte>(4, 5, 6), input.readBytes().toList())
        }
        assertNull(attachments.openInput("../chats.json"))
        assertNull(attachments.openInput("not-a-reference"))
        File(directory, reference).delete()
        assertNull(attachments.openInput(reference))
    }
}
