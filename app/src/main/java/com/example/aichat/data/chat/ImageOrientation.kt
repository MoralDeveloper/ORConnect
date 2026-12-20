package com.example.aichat.data.chat

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import java.io.InputStream

/**
 * The EXIF orientation tag that [input] carries, such as [ExifInterface.ORIENTATION_ROTATE_90]. Returns
 * [ExifInterface.ORIENTATION_NORMAL] when the tag is missing or the data has no EXIF block.
 */
internal fun exifOrientation(input: InputStream): Int = try {
    ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
} catch (error: IOException) {
    ExifInterface.ORIENTATION_NORMAL
}

/**
 * This bitmap turned or mirrored as the EXIF [orientation] says, so its pixels are upright. A quarter turn swaps the
 * width and the height. Returns this bitmap when no change is needed.
 */
internal fun Bitmap.oriented(orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return this
    }
    val oriented = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    if (oriented != this) recycle()
    return oriented
}
