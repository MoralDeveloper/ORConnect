package com.example.aichat.ui.components

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.data.chat.exifOrientation
import com.example.aichat.data.chat.oriented
import java.io.ByteArrayInputStream
import kotlin.math.max

/**
 * The longest side, in pixels, of a picture that is kept decoded. A square of this size is about 9 MB as ARGB, so
 * the picture caches, which hold 16 MB, keep several of them.
 */
internal const val MaxDecodedImageSide = 1536

/** The size of this decoded picture in pixels, as it is recorded with a chat message. */
internal fun ImageBitmap.pictureSize(): PictureSize = PictureSize(width, height)


/**
 * Decodes [bytes] into a bitmap whose longer side is at most [maxSide] pixels. The picture is sampled down by a power
 * of two until it fits, so a large picture is decoded at a lower resolution instead of at full size. The picture is
 * turned as its EXIF orientation says, so a photo taken with a phone is shown upright. Call it off the main thread.
 * Returns null when the platform cannot read [bytes].
 */
internal fun decodeDownsampledImage(bytes: ByteArray, maxSide: Int = MaxDecodedImageSide): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longestSide = max(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longestSide / sampleSize > maxSide) sampleSize *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val orientation = exifOrientation(ByteArrayInputStream(bytes))
    return decoded.oriented(orientation).asImageBitmap()
}
