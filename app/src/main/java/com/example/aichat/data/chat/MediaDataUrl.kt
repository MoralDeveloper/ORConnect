package com.example.aichat.data.chat

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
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

/** The largest audio file that is sent, in megabytes. Like a video, its base64 form travels in one request. */
const val MaxAudioMegabytes = 20

private const val MaxAudioBytes = MaxAudioMegabytes * 1024 * 1024

/** The MIME types of the pictures the Responses API reads. */
private val PictureMimeTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

/**
 * The MIME types of the audio files the Responses API reads, mapped to the label each is sent with. Android reports some
 * WAV files as audio/x-wav, which is sent as audio/wav.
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

/** The outcome of reading a picked item for a request. */
sealed interface MediaRead {
    /**
     * The item as a data URL, such as `data:image/png;base64,...`, `data:video/mp4;base64,...`, or
     * `data:audio/wav;base64,...`. A video also has [preview], the same JPEG thumbnail the input shows for it, or null
     * when the system has none. An audio file has [name], the file name the picker gives it, or null when it has none.
     */
    data class Ready(val dataUrl: String, val preview: String? = null, val name: String? = null) : MediaRead

    /** The item is a video larger than [MaxVideoMegabytes]. */
    data object VideoTooLarge : MediaRead

    /** The item is an audio file larger than [MaxAudioMegabytes]. */
    data object AudioTooLarge : MediaRead

    /** The item is not a supported picture, video, or audio file, or it cannot be read. */
    data object Unreadable : MediaRead
}

/** True when [dataUrl] holds a video, which is sent as an input video rather than an input image. */
internal fun isVideoDataUrl(dataUrl: String): Boolean = dataUrl.startsWith("data:video/")

/** True when [dataUrl] holds an audio file, which is sent as an input audio rather than an input image. */
internal fun isAudioDataUrl(dataUrl: String): Boolean = dataUrl.startsWith("data:audio/")

/**
 * [bytes] as a base64 data URL labelled with [mimeType], such as `data:image/png;base64,...`. The label is the real type
 * of the file, which the API needs. Returns null when [mimeType] is not a supported picture, video, or audio type.
 */
internal fun mediaDataUrl(mimeType: String?, bytes: ByteArray): String? {
    val label = when {
        mimeType == null -> return null
        mimeType in PictureMimeTypes -> mimeType
        mimeType in AudioMimeTypes -> AudioMimeTypes.getValue(mimeType)
        else -> VideoMimeTypes[mimeType] ?: return null
    }
    return "data:$label;base64,${Base64.getEncoder().encodeToString(bytes)}"
}

/**
 * The picked item at [uri] for a request. Other types are not read. A video over [MaxVideoMegabytes] or an audio file
 * over [MaxAudioMegabytes] is not read in full. Call it off the main thread, as the whole file is read into memory.
 */
internal fun ContentResolver.readMediaDataUrl(uri: Uri): MediaRead {
    val mimeType = getType(uri)
    if (mimeType == null || (mimeType !in PictureMimeTypes && mimeType !in VideoMimeTypes && mimeType !in AudioMimeTypes)) {
        return MediaRead.Unreadable
    }
    val isVideo = mimeType in VideoMimeTypes
    val isAudio = mimeType in AudioMimeTypes
    val limit = when {
        isVideo -> MaxVideoBytes
        isAudio -> MaxAudioBytes
        else -> Int.MAX_VALUE
    }
    return try {
        val bytes = openInputStream(uri)?.use { stream -> stream.readUpTo(limit) } ?: return MediaRead.Unreadable
        when {
            bytes.size > limit && isVideo -> MediaRead.VideoTooLarge
            bytes.size > limit && isAudio -> MediaRead.AudioTooLarge
            else -> mediaDataUrl(mimeType, bytes)?.let { dataUrl ->
                MediaRead.Ready(
                    dataUrl,
                    preview = if (isVideo) loadMediaPreview(uri)?.toJpegDataUrl() else null,
                    name = if (isAudio) displayName(uri) else null,
                )
            } ?: MediaRead.Unreadable
        }
    } catch (error: IOException) {
        MediaRead.Unreadable
    } catch (error: SecurityException) {
        // The picker can revoke access to an item after it was chosen.
        MediaRead.Unreadable
    }
}

/** An audio file picked for the input, with the name the picker gives it, or null when it gives none. */
internal data class PickedAudio(val name: String?)

/**
 * The picked item at [uri] when it is an audio file, or null for any other item or one that cannot be described. Call
 * it off the main thread, as the picker may read the item to answer.
 */
internal fun ContentResolver.pickedAudio(uri: Uri): PickedAudio? = try {
    val mimeType = getType(uri)
    if (mimeType == null || mimeType !in AudioMimeTypes) null else PickedAudio(displayName(uri))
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
