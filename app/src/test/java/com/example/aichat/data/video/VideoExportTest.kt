package com.example.aichat.data.video

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.aichat.data.chat.ChatAttachments
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VideoExportTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val attachments get() = ChatAttachments(File(folder.root, "attachments"))

    @Before
    fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (field.get(null) as MutableMap<*, *>).clear()
    }

    @Test
    @Config(sdk = [29, 35])
    fun downloadPublishesTheMp4ToMediaStoreDownloads() {
        val bytes = ByteArray(40_000) { (it * 31 % 256).toByte() }
        val reference = attachments.save("video/mp4", bytes)
        val provider = FakeDownloadsProvider()
        val exportContext = exportContext(provider)

        val exported = downloadGeneratedVideo(exportContext, attachments, reference)

        assertTrue(
            "insert=${provider.insertUri}, files=${provider.files}, published=${provider.published}, deleted=${provider.deleted}",
            exported,
        )

        assertEquals(MediaStore.Downloads.EXTERNAL_CONTENT_URI, provider.insertUri)
        val values = provider.inserted.values.single()
        val name = values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME)
        assertTrue(name.startsWith("AIChat-"))
        assertTrue(name.endsWith(".mp4"))
        assertEquals("video/mp4", values.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals(
            Environment.DIRECTORY_DOWNLOADS,
            values.getAsString(MediaStore.MediaColumns.RELATIVE_PATH),
        )
        assertEquals(1, values.getAsInteger(MediaStore.MediaColumns.IS_PENDING).toInt())
        assertTrue(provider.published)
        assertArrayEquals(bytes, provider.files.values.single().readBytes())
    }

    @Test
    @Config(sdk = [29])
    fun failedMediaStoreWriteDeletesThePendingDownload() {
        val reference = attachments.save("video/mp4", byteArrayOf(1, 2, 3))
        val provider = FakeDownloadsProvider().apply { failOpen = true }

        assertFalse(downloadGeneratedVideo(exportContext(provider), attachments, reference))

        assertTrue("insert=${provider.insertUri}, deleted=${provider.deleted}", provider.deleted)
        assertTrue(provider.files.isEmpty())
        assertFalse(requireNotNull(provider.deletedFile).exists())
    }

    @Test
    @Config(sdk = [26, 28])
    fun legacyDownloadWritesTheMp4ToPublicDownloads() {
        val bytes = ByteArray(40_000) { (it * 17 % 256).toByte() }
        val reference = attachments.save("video/mp4", bytes)

        assertTrue(downloadGeneratedVideo(context, attachments, reference))

        val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val files = requireNotNull(
            directory.listFiles { file -> file.name.startsWith("AIChat-") && file.name.endsWith(".mp4") },
        )
        assertTrue(files.isNotEmpty())
        val downloaded = requireNotNull(files.maxByOrNull { it.lastModified() })
        assertArrayEquals(bytes, downloaded.readBytes())
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        files.forEach { it.delete() }
    }

    @Test
    fun invalidMissingAndNonVideoAttachmentsAreNotExported() {
        val image = attachments.save("image/png", byteArrayOf(1, 2, 3))
        val missing = attachments.save("video/mp4", byteArrayOf(4, 5, 6))
        File(folder.root, "attachments/$missing").delete()

        assertFalse(downloadGeneratedVideo(context, attachments, "../chats.json"))
        assertFalse(downloadGeneratedVideo(context, attachments, image))
        assertFalse(downloadGeneratedVideo(context, attachments, missing))
    }

    @Test
    @Suppress("DEPRECATION")
    fun shareIntentGrantsReadAccessToTheOriginalMp4() {
        val bytes = ByteArray(40_000) { (it * 13 % 256).toByte() }
        val reference = attachments.save("video/mp4", bytes)

        val share = requireNotNull(generatedVideoShareIntent(context, attachments, reference, "Generated video"))

        assertEquals(Intent.ACTION_SEND, share.action)
        assertEquals("video/mp4", share.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
            share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        val clip = requireNotNull(share.clipData)
        assertEquals("Generated video", clip.description.label)
        assertEquals("video/mp4", clip.description.getMimeType(0))
        val uri = clip.getItemAt(0).uri
        assertEquals(uri, share.getParcelableExtra(Intent.EXTRA_STREAM))
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(bytes, input.readBytes())
        }
    }

    @Test
    fun invalidMissingAndNonVideoAttachmentsHaveNoShareIntent() {
        val image = attachments.save("image/png", byteArrayOf(1, 2, 3))
        val missing = attachments.save("video/mp4", byteArrayOf(4, 5, 6))
        File(folder.root, "attachments/$missing").delete()

        assertNull(generatedVideoShareIntent(context, attachments, "../chats.json", "Generated video"))
        assertNull(generatedVideoShareIntent(context, attachments, image, "Generated video"))
        assertNull(generatedVideoShareIntent(context, attachments, missing, "Generated video"))
    }

    private fun exportContext(provider: FakeDownloadsProvider): Context {
        ShadowContentResolver.reset()
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, provider)
        return context
    }

    private inner class FakeDownloadsProvider : ContentProvider() {
        val inserted = mutableMapOf<Long, ContentValues>()
        val files = mutableMapOf<Long, File>()
        var insertUri: Uri? = null
        var published = false
        var failOpen = false
        var deleted = false
        var deletedFile: File? = null

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String = "video/mp4"

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val id = files.size + 1L
            val file = File(folder.root, "download-$id.mp4")
            check(file.createNewFile())
            insertUri = uri
            inserted[id] = values?.let(::ContentValues) ?: ContentValues()
            files[id] = file
            val result = ContentUris.withAppendedId(uri, id)
            val resolver = Shadows.shadowOf(this@VideoExportTest.context.contentResolver)
            if (failOpen) {
                resolver.registerOutputStream(
                    result,
                    object : OutputStream() {
                        override fun write(value: Int) {
                            throw IOException("Failed write")
                        }
                    },
                )
            } else {
                resolver.registerOutputStreamSupplier(result) { FileOutputStream(file) }
            }
            return result
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (failOpen) throw FileNotFoundException("Failed open")
            val file = files.getValue(ContentUris.parseId(uri))
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE)
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deletedFile = files.remove(ContentUris.parseId(uri))
            deletedFile?.delete()
            deleted = true
            return 1
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            published = values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING) == 0
            return 1
        }
    }
}
