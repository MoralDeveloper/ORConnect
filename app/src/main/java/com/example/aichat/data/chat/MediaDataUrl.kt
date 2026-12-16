package com.example.aichat.data.chat

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Base64

/**
 * The largest video that is sent, in megabytes. Its base64 form travels in one request, so the limit bounds the memory
 * a send needs.
 */
const val MaxVideoMegabytes = 20

private const val MaxVideoBytes = MaxVideoMegabytes * 1024 * 1024

/** The MIME types of the pictures the Responses API reads. */
private val PictureMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

/**
 * The MIME types of the videos the Responses API reads, mapped to the label each is sent with. Android reports a .mov
 * file as video/quicktime, which is sent as video/mov.
 */
private val VideoMimeTypes = mapOf(
    "video/mp4" to "video/mp4",
    "video/mpeg" to "video/mpeg",
    "video/mov" to "video/mov",
    "video/quicktime" to "video/mov",
    "video/webm" to "video/webm",
)

/** The outcome of reading a picked item for a request. */
sealed interface MediaRead {
    /**
     * The item as a data URL, such as `data:image/png;base64,...` or `data:video/mp4;base64,...`. A video also has
     * [preview], the same JPEG thumbnail the input shows for it, or null when the system has none.
     */
    data class Ready(val dataUrl: String, val preview: String? = null) : MediaRead

    /** The item is a video larger than [MaxVideoMegabytes]. */
    data object VideoTooLarge : MediaRead

    /** The item is not a supported picture or video, or it cannot be read. */
    data object Unreadable : MediaRead
}

/** True when [dataUrl] holds a video, which is sent as an input video rather than an input image. */
internal fun isVideoDataUrl(dataUrl: String): Boolean = dataUrl.startsWith("data:video/")

/**
 * [bytes] as a base64 data URL labelled with [mimeType], such as `data:image/png;base64,...`. The label is the real type
 * of the file, which the API needs. Returns null when [mimeType] is not a supported picture or video type.
 */
internal fun mediaDataUrl(mimeType: String?, bytes: ByteArray): String? {
    val label = when {
        mimeType == null -> return null
        mimeType in PictureMimeTypes -> mimeType
        else -> VideoMimeTypes[mimeType] ?: return null
    }
    return "data:$label;base64,${Base64.getEncoder().encodeToString(bytes)}"
}

/**
 * The picked item at [uri] for a request. Other types are not read, and a video over [MaxVideoMegabytes] is not read
 * in full. Call it off the main thread, as the whole file is read into memory.
 */
internal fun ContentResolver.readMediaDataUrl(uri: Uri): MediaRead {
    val mimeType = getType(uri)
    if (mimeType == null || (mimeType !in PictureMimeTypes && mimeType !in VideoMimeTypes)) {
        return MediaRead.Unreadable
    }
    val isVideo = mimeType in VideoMimeTypes
    return try {
        val bytes = openInputStream(uri)?.use { stream ->
            if (isVideo) stream.readUpTo(MaxVideoBytes) else stream.readBytes()
        } ?: return MediaRead.Unreadable
        when {
            isVideo && bytes.size > MaxVideoBytes -> MediaRead.VideoTooLarge
            else -> mediaDataUrl(mimeType, bytes)?.let { dataUrl ->
                MediaRead.Ready(dataUrl, preview = if (isVideo) loadMediaPreview(uri)?.toJpegDataUrl() else null)
            } ?: MediaRead.Unreadable
        }
    } catch (error: IOException) {
        MediaRead.Unreadable
    } catch (error: SecurityException) {
        // The picker can revoke access to an item after it was chosen.
        MediaRead.Unreadable
    }
}

/**
 * Reads the bytes of this stream, up to just past [limit], so a stream over [limit] is found without reading all of it.
 * A stream no longer than [limit] is read whole.
 */
internal fun InputStream.readUpTo(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (out.size() <= limit) {
        val count = read(buffer)
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}
