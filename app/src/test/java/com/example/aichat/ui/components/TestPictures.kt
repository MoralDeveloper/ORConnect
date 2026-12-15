package com.example.aichat.ui.components

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.util.Base64

/** A PNG picture of [width] by [height] pixels, as its bytes. Needs Robolectric for the platform bitmap. */
internal fun pngBytes(width: Int, height: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }
}

/** A PNG picture of [width] by [height] pixels, as a base64 data URL like the ones the app stores. */
internal fun pngDataUrl(width: Int, height: Int): String =
    "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes(width, height))
