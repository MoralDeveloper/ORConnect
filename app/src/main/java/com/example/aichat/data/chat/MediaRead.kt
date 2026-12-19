package com.example.aichat.data.chat

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * The largest video that is sent, in megabytes. Its base64 form travels in one request, so the limit bounds the memory
 * a send needs.
 */
const val MaxVideoMegabytes = 20

private const val MaxVideoBytes = MaxVideoMegabytes * 1024 * 1024

/** The largest audio file that is sent, in megabytes. Like a video, its base64 form travels in one request. */
const val MaxAudioMegabytes = 20

private const val MaxAudioBytes = MaxAudioMegabytes * 1024 * 1024

/** The largest document that is sent, in megabytes, such as a PDF, an Office document, or a text file. */
const val MaxFileMegabytes = 50

private const val MaxFileBytes = MaxFileMegabytes * 1024 * 1024

/** The MIME types of the pictures the Responses API reads. */
private val PictureMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

/**
 * The MIME types of the audio files the Responses API reads, mapped to the label each is sent with. Android reports
 * some WAV files as audio/x-wav, which is sent as audio/wav.
 */
private val AudioMimeTypes = mapOf(
    "audio/wav" to "audio/wav",
    "audio/x-wav" to "audio/wav",
    "audio/mpeg" to "audio/mpeg",
)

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

/**
 * The MIME types of the documents the Responses API reads as input files: PDFs, Office documents, and text. Text files
 * are identified by their content, so each is sent under its own type.
 */
private val FileMimeTypes = setOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "text/plain",
    "text/markdown",
    "text/csv",
    "text/html",
    "application/json",
    "application/x-ndjson",
)

/** The kinds of picked item. Each kind is sent and shown differently. */
enum class MediaKind { Picture, Video, Audio, File }

/** The outcome of reading a picked item for a request. */
sealed interface MediaRead {
    /**
     * The bytes of the item, and [label], the MIME type it is sent with, such as `image/png`, `video/mp4`, `audio/wav`,
     * or `application/pdf`. A video also has [preview], the JPEG bytes of the thumbnail the input shows for it, or null
     * when the system has none. An audio file or a document has [name], the file name the picker gives it, or null when
     * it has none.
     */
    data class Ready(
        val label: String,
        val bytes: ByteArray,
        val preview: ByteArray? = null,
        val name: String? = null,
    ) : MediaRead {
        val kind: MediaKind get() = mediaKindOf(label)
    }

    /** The item is a video larger than [MaxVideoMegabytes]. */
    data object VideoTooLarge : MediaRead

    /** The item is an audio file larger than [MaxAudioMegabytes]. */
    data object AudioTooLarge : MediaRead

    /** The item is a document larger than [MaxFileMegabytes]. */
    data object FileTooLarge : MediaRead

    /** The item is not a supported picture, video, audio file, or document, or it cannot be read. */
    data object Unreadable : MediaRead
}

/**
 * The label the item of MIME type [mimeType] is sent with, such as `video/mov` for a QuickTime file, or null when the
 * type is not a supported picture, video, audio, or document type.
 */
internal fun mediaLabel(mimeType: String?): String? = when {
    mimeType == null -> null
    mimeType in PictureMimeTypes || mimeType in FileMimeTypes -> mimeType
    mimeType in AudioMimeTypes -> AudioMimeTypes.getValue(mimeType)
    else -> VideoMimeTypes[mimeType]
}

/** The kind of the item sent with [label], a label that [mediaLabel] returns. */
internal fun mediaKindOf(label: String): MediaKind = when {
    label in PictureMimeTypes -> MediaKind.Picture
    label in FileMimeTypes -> MediaKind.File
    label.startsWith("audio/") -> MediaKind.Audio
    else -> MediaKind.Video
}

/**
 * The picked item at [uri] for a request. Other types are not read. A video over [MaxVideoMegabytes], an audio file
 * over [MaxAudioMegabytes], or a document over [MaxFileMegabytes] is not read in full. Call it off the main thread, as
 * the whole file is read into memory.
 */
internal fun ContentResolver.readMedia(uri: Uri): MediaRead {
    val label = mediaLabel(getType(uri)) ?: return MediaRead.Unreadable
    val kind = mediaKindOf(label)
    val limit = when (kind) {
        MediaKind.Video -> MaxVideoBytes
        MediaKind.Audio -> MaxAudioBytes
        MediaKind.File -> MaxFileBytes
        MediaKind.Picture -> Int.MAX_VALUE
    }
    return try {
        val bytes = openInputStream(uri)?.use { stream -> stream.readUpTo(limit) } ?: return MediaRead.Unreadable
        if (bytes.size > limit) return tooLarge(kind)
        MediaRead.Ready(
            label = label,
            bytes = bytes,
            preview = if (kind == MediaKind.Video) loadMediaPreview(uri)?.toJpegBytes() else null,
            name = if (kind == MediaKind.Audio || kind == MediaKind.File) displayName(uri) else null,
        )
    } catch (error: IOException) {
        MediaRead.Unreadable
    } catch (error: SecurityException) {
        // The picker can revoke access to an item after it was chosen.
        MediaRead.Unreadable
    }
}

/** The outcome of an item of [kind] that is over its limit. */
private fun tooLarge(kind: MediaKind): MediaRead = when (kind) {
    MediaKind.Video -> MediaRead.VideoTooLarge
    MediaKind.Audio -> MediaRead.AudioTooLarge
    MediaKind.File -> MediaRead.FileTooLarge
    MediaKind.Picture -> MediaRead.Unreadable
}

/**
 * A file picked for the input: an audio file or a document, with the name the picker gives it, or null when it gives
 * none. [isAudio] tells the two apart, as an audio file and a document are shown with different icons.
 */
internal data class PickedFile(val name: String?, val isAudio: Boolean)

/**
 * The picked item at [uri] when it is an audio file or a document, or null for any other item or one that cannot be
 * described. Call it off the main thread, as the picker may read the item to answer.
 */
internal fun ContentResolver.pickedFile(uri: Uri): PickedFile? = try {
    when (getType(uri)) {
        null -> null
        in AudioMimeTypes -> PickedFile(displayName(uri), isAudio = true)
        in FileMimeTypes -> PickedFile(displayName(uri), isAudio = false)
        else -> null
    }
} catch (error: Exception) {
    // As for a preview, an item the resolver cannot describe is shown as any other picked item.
    null
}

/**
 * The file name the picker gives the item at [uri], or null when it gives none. Call it off the main thread, as the
 * picker may read the item to answer.
 */
internal fun ContentResolver.displayName(uri: Uri): String? = try {
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
} catch (error: SecurityException) {
    null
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
