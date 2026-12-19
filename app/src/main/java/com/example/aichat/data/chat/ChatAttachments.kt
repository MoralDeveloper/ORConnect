package com.example.aichat.data.chat

import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.UUID

/**
 * The files of the pictures, videos, audio files, and documents sent with chat messages, kept in one directory apart
 * from the chat history. A message keeps the reference of each file instead of its bytes, so the chat history stays
 * small. A reference is a file name: a random id, a dot, and the MIME label with its slash written as an underscore,
 * such as `0b7d2c1e-...-9a1f.image_png`. Only references that [save] returns name a file.
 */
class ChatAttachments(private val directory: File) {

    /** Writes [bytes] as a new file labelled [label], such as `image/png`, and returns its reference. */
    fun save(label: String, bytes: ByteArray): String {
        require(LabelPattern.matches(label)) { "Not a MIME label: $label" }
        directory.mkdirs()
        val reference = "${UUID.randomUUID()}.${label.replace('/', '_')}"
        File(directory, reference).writeBytes(bytes)
        return reference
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

    /** Deletes the files that [references] name. A file that is already gone is skipped. */
    fun delete(references: Iterable<String>) {
        references.forEach { reference -> fileOf(reference)?.delete() }
    }

    private fun fileOf(reference: String): File? =
        if (ReferencePattern.matches(reference)) File(directory, reference) else null

    private fun labelOf(reference: String): String? =
        if (ReferencePattern.matches(reference)) reference.substringAfter('.').replace('_', '/') else null

    private companion object {
        const val DataPrefix = "data:"
        const val Base64Marker = ";base64,"

        // A MIME label such as image/png or application/vnd.openxmlformats-officedocument.wordprocessingml.document.
        val LabelPattern = Regex("[a-z0-9][a-z0-9.+-]*/[a-z0-9][a-z0-9.+-]*")

        // A reference: the id that UUID.randomUUID writes, a dot, and a label with its slash as an underscore.
        val ReferencePattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[a-z0-9._+-]+")
    }
}
