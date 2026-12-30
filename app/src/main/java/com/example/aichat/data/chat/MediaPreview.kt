package com.example.aichat.data.chat

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

// Previews are loaded at nine times the size of a tile, so they stay sharp on dense screens. The tile is cropped to
// fill its bounds, so the preview keeps the same aspect ratio as the tile.
private const val PreviewWidthPixels = 1350
private const val PreviewHeightPixels = 450

// A JPEG keeps a preview small, because a saved chat stores each preview with its message.
private const val PreviewJpegQuality = 90

private const val VideoPreviewMaxDimensionPixels = 1350
private const val VideoFrameMicrosPerMillis = 1000L

/**
 * The preview the system gives the picked item at [uri], which is the preview the input shows before the item is sent.
 * Call it off the main thread. Returns null when the system has no preview for the item.
 */
internal fun ContentResolver.loadMediaPreview(uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        loadThumbnail(uri, Size(PreviewWidthPixels, PreviewHeightPixels), null)
    } else {
        legacyMediaPreview(uri)
    }
} catch (e: Exception) {
    null
}

internal fun ContentResolver.loadVideoPreview(uri: Uri): Bitmap? =
    loadMediaPreview(uri) ?: loadVideoFrame(uri, 0L)?.toVideoPreview()

internal fun ContentResolver.loadVideoFrame(
    uri: Uri,
    positionMs: Long,
    maxWidth: Int? = null,
    maxHeight: Int? = null,
): Bitmap? {
    if (maxWidth != null && maxHeight != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
        return null
    }
    return try {
        val retriever = MediaMetadataRetriever()
        try {
            val dataSourceReady = when (uri.scheme) {
                "file" -> {
                    val path = uri.path
                    if (path == null) {
                        false
                    } else {
                        retriever.setDataSource(path)
                        true
                    }
                }
                "content" -> openFileDescriptor(uri, "r")?.use {
                    retriever.setDataSource(it.fileDescriptor)
                    true
                } ?: false
                else -> {
                    retriever.setDataSource(uri.toString())
                    true
                }
            }
            if (dataSourceReady) {
                val timeUs = positionMs.toVideoFrameMicros()
                if (maxWidth != null && maxHeight != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1
                ) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        maxWidth,
                        maxHeight,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                }
            } else {
                null
            }
        } finally {
            retriever.release()
        }
    } catch (failed: Exception) {
        null
    }
}

private fun Long.toVideoFrameMicros(): Long =
    coerceIn(0L, Long.MAX_VALUE / VideoFrameMicrosPerMillis) * VideoFrameMicrosPerMillis

private fun Bitmap.toVideoPreview(): Bitmap {
    val largestDimension = maxOf(width, height)
    if (largestDimension <= VideoPreviewMaxDimensionPixels) return this
    val scale = VideoPreviewMaxDimensionPixels / largestDimension.toFloat()
    val scaled = Bitmap.createScaledBitmap(
        this,
        (width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1),
        true,
    )
    recycle()
    return scaled
}

// Before API 29 there is no loadThumbnail. A video gives one frame, and an image is decoded at a reduced sample size
// that keeps it at least as large as the preview.
private fun ContentResolver.legacyMediaPreview(uri: Uri): Bitmap? {
    if (getType(uri)?.startsWith("video/") == true) {
        val retriever = MediaMetadataRetriever()
        return try {
            openFileDescriptor(uri, "r")?.use { retriever.setDataSource(it.fileDescriptor) }
            retriever.frameAtTime
        } finally {
            retriever.release()
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= PreviewWidthPixels &&
        bounds.outHeight / (sampleSize * 2) >= PreviewHeightPixels
    ) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val orientation = openInputStream(uri)?.use { exifOrientation(it) } ?: ExifInterface.ORIENTATION_NORMAL
    return decoded.oriented(orientation)
}

/** The MIME type of a preview, which is kept as a JPEG file. */
internal const val JpegPreviewLabel = "image/jpeg"

/** This bitmap as JPEG bytes, which a saved chat keeps as a file. */
internal fun Bitmap.toJpegBytes(): ByteArray {
    val out = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.JPEG, PreviewJpegQuality, out)
    return out.toByteArray()
}
