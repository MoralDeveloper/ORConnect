package com.example.aichat.data.chat

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
import java.util.Base64

/** The MIME types of the pictures the Responses API reads. Other types, such as video, are not sent. */
private val SupportedImageMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

/**
 * [bytes] as a base64 data URL labelled with [mimeType], such as `data:image/png;base64,...`. The label is the real type of
 * the file, which the API needs. Returns null when [mimeType] is not a supported picture type.
 */
internal fun imageDataUrl(mimeType: String?, bytes: ByteArray): String? {
    if (mimeType !in SupportedImageMimeTypes) return null
    return "data:$mimeType;base64,${Base64.getEncoder().encodeToString(bytes)}"
}

/**
 * The picture at [uri] as a data URL, or null when it is not a supported picture or cannot be read. Call it off the main
 * thread, as the whole file is read into memory.
 */
internal fun ContentResolver.readImageDataUrl(uri: Uri): String? {
    val mimeType = getType(uri)
    if (mimeType !in SupportedImageMimeTypes) return null
    return try {
        val bytes = openInputStream(uri)?.use { it.readBytes() } ?: return null
        imageDataUrl(mimeType, bytes)
    } catch (error: IOException) {
        null
    } catch (error: SecurityException) {
        // The picker can revoke access to an item after it was chosen.
        null
    }
}
