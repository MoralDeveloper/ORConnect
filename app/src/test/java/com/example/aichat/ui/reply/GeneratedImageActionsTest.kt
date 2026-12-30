package com.example.aichat.ui.reply

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.aichat.ui.components.pngDataUrl
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeneratedImageActionsTest {

    @Before
    fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (field.get(null) as MutableMap<*, *>).clear()
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    @Config(sdk = [26, 35])
    fun clipboardDataExposesTheOriginalImageBytesAndMimeType() {
        val image = GeneratedImage(pngDataUrl(4, 3))

        val clip = requireNotNull(generatedImageClipData(context, image, "Generated image"))

        assertEquals("image/png", clip.description.getMimeType(0))
        val uri = requireNotNull(clip.getItemAt(0).uri)
        assertTrue(requireNotNull(uri.path).startsWith("/generated_images/"))
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(image.bytes(), input.readBytes())
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun shareIntentExposesTheOriginalImageWithReadPermission() {
        val image = GeneratedImage(pngDataUrl(4, 3))

        val intent = requireNotNull(generatedImageShareIntent(context, image, "Generated image"))

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(image.mimeType, intent.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        val uri = requireNotNull(intent.clipData).getItemAt(0).uri
        assertEquals(uri, intent.getParcelableExtra(Intent.EXTRA_STREAM) as Uri?)
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(image.bytes(), input.readBytes())
        }
    }

    @Test
    fun clipboardCopyRebuildsAPartialCachedFile() {
        val image = GeneratedImage(pngDataUrl(4, 3))
        val first = requireNotNull(generatedImageClipData(context, image, "Generated image"))
        val uri = requireNotNull(first.getItemAt(0).uri)
        val directory = File(context.cacheDir, "generated_images")
        val cached = requireNotNull(directory.listFiles { file -> file.name.endsWith(".png") }).single()
        cached.writeBytes(byteArrayOf(1, 2, 3))

        val second = requireNotNull(generatedImageClipData(context, image, "Generated image"))

        assertEquals(uri, second.getItemAt(0).uri)
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(image.bytes(), input.readBytes())
        }
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun concurrentClipboardCopiesKeepACompleteCacheFile() {
        val image = GeneratedImage(pngDataUrl(64, 64))
        val directory = File(context.cacheDir, "generated_images")
        directory.mkdirs()
        val cached = File(directory, "${image.cacheId}.png")
        cached.writeBytes(byteArrayOf(1, 2, 3))
        val executor = Executors.newFixedThreadPool(4)

        try {
            val copies = (1..8).map {
                executor.submit(Callable { generatedImageClipData(context, image, "Generated image") })
            }
            copies.forEach { copy ->
                val clip = requireNotNull(copy.get())
                val uri = requireNotNull(clip.getItemAt(0).uri)
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    assertArrayEquals(image.bytes(), input.readBytes())
                }
            }
        } finally {
            executor.shutdownNow()
        }

        assertArrayEquals(image.bytes(), cached.readBytes())
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    @Config(sdk = [29, 35])
    fun downloadAddsTheOriginalImageToMediaStoreDownloads() {
        val image = GeneratedImage(pngDataUrl(4, 3))

        assertTrue(downloadGeneratedImage(context, image))

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.RELATIVE_PATH,
        )
        requireNotNull(
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null,
            ),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.getString(1).startsWith("AIChat-"))
            assertEquals("image/png", cursor.getString(2))
            assertTrue(cursor.getString(3).startsWith(Environment.DIRECTORY_DOWNLOADS))
            val uri = ContentUris.withAppendedId(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                cursor.getLong(0),
            )
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                assertArrayEquals(image.bytes(), input.readBytes())
            }
        }
    }

    @Test
    @Config(sdk = [26, 27, 28])
    fun legacyDownloadWritesTheOriginalImageToThePublicDownloadsFolder() {
        val image = GeneratedImage(pngDataUrl(4, 3))

        assertTrue(downloadGeneratedImage(context, image))

        val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val files = requireNotNull(
            directory.listFiles { file ->
                file.name.startsWith("AIChat-") && file.name.endsWith(".png")
            },
        )
        assertTrue(files.isNotEmpty())
        val downloaded = requireNotNull(files.maxByOrNull { it.lastModified() })
        assertArrayEquals(image.bytes(), downloaded.readBytes())
        assertTrue(directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        downloaded.delete()
    }

    @Test
    @Config(sdk = [28])
    fun legacyDownloadRemovesOnlyStaleTemporaryFiles() {
        val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        directory.mkdirs()
        val stale = File(directory, ".AIChat-stale.png.tmp")
        stale.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(stale.setLastModified(System.currentTimeMillis() - 25 * 60 * 60 * 1000L))
        val active = File(directory, ".AIChat-active.png.tmp")
        active.writeBytes(byteArrayOf(4, 5, 6))

        assertTrue(downloadGeneratedImage(context, GeneratedImage(pngDataUrl(4, 3))))

        assertFalse(stale.exists())
        assertTrue(active.exists())
        active.delete()
    }

    @Test
    fun invalidImageDataFailsWithoutCreatingAClipShareOrDownload() {
        val image = GeneratedImage("data:image/png;base64,%%%")

        assertNull(generatedImageClipData(context, image, "Generated image"))
        assertNull(generatedImageShareIntent(context, image, "Generated image"))
        assertFalse(downloadGeneratedImage(context, image))
    }
}
