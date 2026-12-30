package com.example.aichat.ui.reply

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
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.NoSuchAlgorithmException
import java.util.UUID

private const val LegacyTemporaryFileMaxAgeMillis = 24 * 60 * 60 * 1000L

internal fun generatedImageClipData(context: Context, image: GeneratedImage, label: String): ClipData? {
    val bytes = image.bytes() ?: return null
    return try {
        val directory = File(context.cacheDir, "generated_images")
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val file = File(directory, "${image.cacheId}.${image.fileExtension}")
        ensureCachedImageFile(file, bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        ClipData(ClipDescription(label, arrayOf(image.mimeType)), ClipData.Item(uri))
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: NoSuchAlgorithmException) {
        null
    }
}

internal fun generatedImageShareIntent(context: Context, image: GeneratedImage, label: String): Intent? {
    val clip = generatedImageClipData(context, image, label) ?: return null
    return Intent(Intent.ACTION_SEND).apply {
        type = image.mimeType
        putExtra(Intent.EXTRA_STREAM, clip.getItemAt(0).uri)
        this.clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

private fun ensureCachedImageFile(file: File, bytes: ByteArray) {
    if (file.hasBytes(bytes)) return
    val temporary = File(file.parentFile, ".${file.name}.${UUID.randomUUID()}.tmp")
    try {
        FileOutputStream(temporary).use { it.write(bytes) }
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (error: IOException) {
        temporary.delete()
        if (!file.hasBytes(bytes)) throw error
    } catch (error: SecurityException) {
        temporary.delete()
        if (!file.hasBytes(bytes)) throw error
    }
}

private fun File.hasBytes(bytes: ByteArray): Boolean = isFile && readBytes().contentEquals(bytes)

internal fun downloadGeneratedImage(context: Context, image: GeneratedImage): Boolean {
    val bytes = image.bytes() ?: return false
    var pendingUri: Uri? = null
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, downloadName(image))
                put(MediaStore.MediaColumns.MIME_TYPE, image.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            pendingUri = uri
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IOException("Couldn't open the download")
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, published, null, null) != 1) {
                throw IOException("Couldn't publish the download")
            }
        } else {
            val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!directory.isDirectory && !directory.mkdirs()) return false
            cleanupStaleLegacyTemporaryFiles(directory)
            val file = File(directory, downloadName(image))
            val temporary = File(directory, ".${file.name}.tmp")
            try {
                FileOutputStream(temporary).use { it.write(bytes) }
                if (!temporary.renameTo(file)) throw IOException("Couldn't finish the download")
            } catch (error: IOException) {
                temporary.delete()
                throw error
            } catch (error: SecurityException) {
                temporary.delete()
                throw error
            }
            scanDownloadedFile(context, file, image.mimeType)
        }
        true
    } catch (_: IOException) {
        pendingUri?.let { deletePendingDownload(context, it) }
        false
    } catch (_: SecurityException) {
        pendingUri?.let { deletePendingDownload(context, it) }
        false
    }
}

private fun cleanupStaleLegacyTemporaryFiles(directory: File) {
    val cutoff = System.currentTimeMillis() - LegacyTemporaryFileMaxAgeMillis
    directory.listFiles { file ->
        file.name.startsWith(".AIChat-") && file.name.endsWith(".tmp") && file.lastModified() < cutoff
    }?.forEach { it.delete() }
}

private fun scanDownloadedFile(context: Context, file: File, mimeType: String) {
    try {
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf(mimeType),
            null,
        )
    } catch (_: SecurityException) {
    }
}

private fun deletePendingDownload(context: Context, uri: Uri) {
    try {
        context.contentResolver.delete(uri, null, null)
    } catch (_: SecurityException) {
    }
}

private fun downloadName(image: GeneratedImage): String =
    "AIChat-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.${image.fileExtension}"
