package com.example.aichat.data.chat

import android.net.Uri
import okio.BufferedSink
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The files of the pictures, videos, audio files, and documents sent with chat messages, kept in one directory apart
 * from the chat history. A message keeps the reference of each file instead of its bytes, so the chat history stays
 * small. A reference is a file name: a random id, a dot, and the MIME label with its slash written as an underscore,
 * such as `0b7d2c1e-...-9a1f.image_png`. Only references that [save] returns name a file.
 */
class ChatAttachments(private val directory: File) {

    /** Writes [bytes] as a new file labelled [label], such as `image/png`, and returns its reference. */
    fun save(label: String, bytes: ByteArray): String = write(label) { output -> output.write(bytes) }

    fun write(label: String, block: (OutputStream) -> Unit): String {
        require(LabelPattern.matches(label)) { "Not a MIME label: $label" }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Couldn't create the attachment directory")
        val reference = "${UUID.randomUUID()}.${label.replace('/', '_')}"
        val file = File(directory, reference)
        val temporary = File.createTempFile(".$reference.", ".tmp", directory)
        var complete = false
        try {
            temporary.outputStream().buffered().use(block)
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            complete = true
            return reference
        } finally {
            if (!complete) temporary.delete()
        }
    }

    suspend fun writeStreaming(label: String, block: suspend (OutputStream) -> Unit): String {
        require(LabelPattern.matches(label)) { "Not a MIME label: $label" }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Couldn't create the attachment directory")
        val reference = "${UUID.randomUUID()}.${label.replace('/', '_')}"
        val file = File(directory, reference)
        val temporary = File.createTempFile(".$reference.", ".tmp", directory)
        var complete = false
        try {
            temporary.outputStream().buffered().use { output -> block(output) }
            currentCoroutineContext().ensureActive()
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            complete = true
            return reference
        } finally {
            if (!complete) temporary.delete()
        }
    }

    /**
     * Writes the base64 data URL [dataUrl], such as `data:image/png;base64,...`, as a new file, and returns its
     * reference. Returns null when [dataUrl] is not a base64 data URL with a MIME label.
     */
    fun saveDataUrl(dataUrl: String): String? {
        if (!dataUrl.startsWith(DataPrefix)) return null
        val marker = dataUrl.indexOf(Base64Marker)
        if (marker < 0) return null
        val label = dataUrl.substring(DataPrefix.length, marker)
        if (!LabelPattern.matches(label)) return null
        val bytes = try {
            Base64.getDecoder().decode(dataUrl.substring(marker + Base64Marker.length))
        } catch (error: IllegalArgumentException) {
            return null
        }
        return save(label, bytes)
    }

    fun openInput(reference: String): InputStream? {
        val file = fileOf(reference)?.takeIf { it.isFile } ?: return null
        return try {
            file.inputStream()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** The bytes of the file [reference], or null when it is missing, cannot be read, or is not a reference. */
    fun read(reference: String): ByteArray? {
        val file = fileOf(reference) ?: return null
        return try {
            file.readBytes()
        } catch (error: IOException) {
            null
        }
    }

    /**
     * The file [reference] as a base64 data URL, such as `data:image/png;base64,...`, which is the form the API takes.
     * Returns null when the file cannot be read.
     */
    fun dataUrl(reference: String): String? {
        val label = labelOf(reference) ?: return null
        val bytes = read(reference) ?: return null
        return "$DataPrefix$label$Base64Marker${Base64.getEncoder().encodeToString(bytes)}"
    }

    /**
     * Opens the file [reference] to be written as a data URL by [DataUrlFile.writeTo]. Returns null when the file is
     * missing or cannot be read. The result must be closed.
     */
    fun openDataUrl(reference: String): DataUrlFile? {
        val label = labelOf(reference) ?: return null
        val input = openInput(reference) ?: return null
        return DataUrlFile(label, input)
    }

    /** The size in bytes of the file [reference], or null when it is missing or is not a reference. */
    fun sizeOf(reference: String): Long? = fileOf(reference)?.takeIf { it.isFile }?.length()

    /** Deletes the files that [references] name. A file that is already gone is skipped. */
    fun delete(references: Iterable<String>) {
        references.forEach { reference -> fileOf(reference)?.delete() }
    }

    private fun fileOf(reference: String): File? =
        if (ReferencePattern.matches(reference)) File(directory, reference) else null

    /** The MIME label of the file [reference], such as `image/png`, or null when [reference] is not a reference. */
    internal fun labelOf(reference: String): String? =
        if (ReferencePattern.matches(reference)) reference.substringAfter('.').replace('_', '/') else null

    internal fun playableUri(reference: String): Uri? =
        fileOf(reference)?.takeIf { it.isFile }?.let(Uri::fromFile)

    /**
     * An attachment file, open to be written as a base64 data URL in chunks, so the whole URL is never held in memory.
     * Close it when done.
     */
    class DataUrlFile internal constructor(private val label: String, private val input: InputStream) : Closeable {

        /**
         * Writes the data URL, such as `data:image/png;base64,...`, to [sink], reading and encoding the file in chunks.
         */
        fun writeTo(sink: BufferedSink) {
            sink.writeUtf8("$DataPrefix$label$Base64Marker")
            val encoder = Base64.getEncoder()
            val chunk = ByteArray(ChunkBytes)
            while (true) {
                val count = readChunk(chunk)
                if (count == 0) return
                // Each full chunk is a multiple of three bytes, so its encoding has no padding and the chunks join up.
                // Only the last chunk can be shorter, and its padding is the padding of the whole data.
                sink.write(encoder.encode(chunk.copyOf(count)))
            }
        }

        /**
         * Fills [buffer] from the file and returns how many bytes it holds. It is shorter only at the end of the file.
         */
        private fun readChunk(buffer: ByteArray): Int {
            var total = 0
            while (total < buffer.size) {
                val count = input.read(buffer, total, buffer.size - total)
                if (count < 0) break
                total += count
            }
            return total
        }

        override fun close() {
            input.close()
        }

        private companion object {
            // A multiple of three, so every chunk but the last encodes without padding.
            const val ChunkBytes = 3 * 16 * 1024
        }
    }

    private companion object {
        const val DataPrefix = "data:"
        const val Base64Marker = ";base64,"

        // A MIME label such as image/png or application/vnd.openxmlformats-officedocument.wordprocessingml.document.
        val LabelPattern = Regex("[a-z0-9][a-z0-9.+-]*/[a-z0-9][a-z0-9.+-]*")

        // A reference: the id that UUID.randomUUID writes, a dot, and a label with its slash as an underscore.
        val ReferencePattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[a-z0-9._+-]+")
    }
}
