package com.example.aichat.ui.components

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

/** A PNG picture of [width] by [height] pixels, as its bytes. Needs Robolectric for the platform bitmap. */
internal fun pngBytes(width: Int, height: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }
}

/**
 * [bitmap] as JPEG bytes whose EXIF orientation tag is [orientation], the way a phone camera saves a photo. The pixels
 * are stored as they are, and only the tag says how they should be turned for display.
 */
internal fun jpegBytesWithOrientation(bitmap: Bitmap, orientation: Int): ByteArray {
    val file = File.createTempFile("picture", ".jpg")
    try {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file.readBytes()
    } finally {
        file.delete()
    }
}


/** A PNG picture of [width] by [height] pixels, as a base64 data URL like the ones the app stores. */
internal fun pngDataUrl(width: Int, height: Int): String =
    "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes(width, height))
