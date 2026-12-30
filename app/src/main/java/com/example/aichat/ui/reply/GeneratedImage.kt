package com.example.aichat.ui.reply

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Base64

/** The info string of a fence that starts a generated image block. */
internal const val GeneratedImageInfo = "generated-image"

private const val DataUrlPrefix = "data:image/"
private const val Base64Marker = ";base64,"

/**
 * An image the model generated, written by the app as a fenced block whose info string is `generated-image`, as JSON
 * such as `{"url": "data:image/jpeg;base64,...", "width": 1024, "height": 768}`. [url] is a data URL, so the image is
 * kept with the reply. [width] and [height] are the picture's size in pixels, stored so its height is known before it
 * is decoded. They are null in blocks saved before they were recorded.
 */
@Serializable
internal data class GeneratedImage(val url: String, val width: Int? = null, val height: Int? = null) {
    /** The width over the height, or null when the size was not recorded. */
    val aspectRatio: Float?
        get() {
            val w = width ?: return null
            val h = height ?: return null
            return if (w > 0 && h > 0) w.toFloat() / h else null
        }
}

/** The image as a fenced block, set apart by blank lines. The block is shown in the reply and stored with it. */
internal fun GeneratedImage.asBlock(): String = "\n\n```$GeneratedImageInfo\n${toJson()}\n```\n\n"

/**
 * Reads the JSON of a generated image block. Returns null when the JSON is malformed or [GeneratedImage.url] is not a
 * base64 image data URL, so the block is shown as code.
 */
internal fun parseGeneratedImage(json: String): GeneratedImage? {
    val image = runCatching { Json.decodeFromString<GeneratedImage>(json) }.getOrNull() ?: return null
    val isBase64ImageUrl = image.url.startsWith(DataUrlPrefix) && image.url.contains(Base64Marker)
    return image.takeIf { isBase64ImageUrl }
}

internal fun GeneratedImage.toJson(): String = Json.encodeToString(this)

/** The base64 payload of a data URL, or null when the URL has none. */
internal fun GeneratedImage.base64Payload(): String? =
    url.substringAfter(Base64Marker, missingDelimiterValue = "").takeIf { it.isNotEmpty() }

internal val GeneratedImage.mimeType: String
    get() = url.removePrefix("data:").substringBefore(';')

internal val GeneratedImage.fileExtension: String
    get() = when (mimeType) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "img"
    }

internal val GeneratedImage.cacheId: String
    get() = MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray())
        .joinToString("") { "%02x".format(it) }

internal fun GeneratedImage.bytes(): ByteArray? {
    val payload = base64Payload() ?: return null
    return runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull()?.takeIf { it.isNotEmpty() }
}

/**
 * Removes the generated image blocks from [text], so the image data is not sent back to the model. A block is written
 * as its own paragraph, so it is matched with the blank lines around it. Each block is replaced by one blank line, which
 * keeps the text before and after it apart.
 */
internal fun withoutGeneratedImages(text: String): String =
    text.replace(GeneratedImageBlock, "\n\n")

/**
 * The image in [fragment] when the fragment is exactly one generated image block, or null for any other text. A
 * streamed reply sends each image as one such fragment.
 */
internal fun generatedImageOfBlock(fragment: String): GeneratedImage? {
    val json = GeneratedImageBlock.matchEntire(fragment)?.groupValues?.get(1) ?: return null
    return parseGeneratedImage(json)
}

private val GeneratedImageBlock = Regex("\n\n```$GeneratedImageInfo\n([^\n]*)\n```\n\n")
