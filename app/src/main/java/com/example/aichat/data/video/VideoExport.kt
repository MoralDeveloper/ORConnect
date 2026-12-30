package com.example.aichat.data.video

import android.content.ClipData
import android.content.ClipDescription
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.aichat.data.chat.ChatAttachments
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

fun downloadGeneratedVideo(context: Context, attachments: ChatAttachments, reference: String): Boolean {
    if (attachments.labelOf(reference) != VideoMimeType) return false
    var pendingUri: Uri? = null
    var temporary: File? = null
    return try {
        attachments.openInput(reference)?.use { input ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, downloadName())
                    put(MediaStore.MediaColumns.MIME_TYPE, VideoMimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                pendingUri = uri
                resolver.openOutputStream(uri)?.use { output -> input.copyTo(output, CopyBufferBytes) }
                    ?: throw IOException("Couldn't open the download")
                val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                if (resolver.update(uri, published, null, null) != 1) {
                    throw IOException("Couldn't publish the download")
                }
            } else {
                val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!directory.isDirectory && !directory.mkdirs()) return false
                val file = File(directory, downloadName())
                val temporaryFile = File.createTempFile(".AIChat-", ".mp4.tmp", directory)
                temporary = temporaryFile
                FileOutputStream(temporaryFile).buffered().use { output -> input.copyTo(output, CopyBufferBytes) }
                moveIntoPlace(temporaryFile, file)
                temporary = null
                scanDownloadedFile(context, file)
            }
        } ?: return false
        true
    } catch (_: IOException) {
        cleanupFailedExport(context, pendingUri, temporary)
        false
    } catch (_: RuntimeException) {
        cleanupFailedExport(context, pendingUri, temporary)
        false
    }
}

fun generatedVideoShareIntent(
    context: Context,
    attachments: ChatAttachments,
    reference: String,
    label: String,
): Intent? {
    if (attachments.labelOf(reference) != VideoMimeType || attachments.sizeOf(reference) == null) return null
    var temporary: File? = null
    return try {
        val directory = File(context.cacheDir, "generated_videos")
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val file = File(directory, "${reference.substringBeforeLast('.')}.mp4")
        if (!file.isFile) {
            val input = attachments.openInput(reference) ?: return null
            val temporaryFile = File.createTempFile(".${file.name}.", ".tmp", directory)
            temporary = temporaryFile
            input.use { source ->
                FileOutputStream(temporaryFile).buffered().use { output ->
                    source.copyTo(output, CopyBufferBytes)
                }
            }
            moveIntoPlace(temporaryFile, file)
            temporary = null
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val clip = ClipData(ClipDescription(label, arrayOf(VideoMimeType)), ClipData.Item(uri))
        Intent(Intent.ACTION_SEND).apply {
            type = VideoMimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            this.clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    } finally {
        try {
            temporary?.delete()
        } catch (_: RuntimeException) {
        }
    }
}

private fun downloadName(): String =
    "AIChat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.mp4"

private fun moveIntoPlace(temporary: File, file: File) {
    try {
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

private fun scanDownloadedFile(context: Context, file: File) {
    try {
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf(VideoMimeType),
            null,
        )
    } catch (_: RuntimeException) {
    }
}

private fun cleanupFailedExport(context: Context, pendingUri: Uri?, temporary: File?) {
    pendingUri?.let { deletePendingDownload(context, it) }
    try {
        temporary?.delete()
    } catch (_: RuntimeException) {
    }
}

private fun deletePendingDownload(context: Context, uri: Uri) {
    try {
        context.contentResolver.delete(uri, null, null)
    } catch (_: RuntimeException) {
    }
}

private const val VideoMimeType = "video/mp4"
private const val CopyBufferBytes = 16 * 1024
