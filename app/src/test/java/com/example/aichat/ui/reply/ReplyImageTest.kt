package com.example.aichat.ui.reply

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.FileProvider
import com.example.aichat.R
import com.example.aichat.ui.components.pngDataUrl
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ReplyImageTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (field.get(null) as MutableMap<*, *>).clear()
    }

    private val context = RuntimeEnvironment.getApplication()
    private val imageDescription by lazy { context.getString(R.string.generated_image_description) }
    private val closeDescription by lazy { context.getString(R.string.close) }

    @Test
    fun tappingAGeneratedImageOpensItAndItsCloseButtonClosesIt() {
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3), immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(imageDescription).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(closeDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription(closeDescription).assertCountEquals(0)
    }

    @Test
    fun anImageThatCannotBeDecodedHasNothingToOpen() {
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(GeneratedImage("https://a.example/cat.png", width = 4, height = 3), immediate = true)
            }
        }

        composeTestRule.onAllNodesWithContentDescription(imageDescription).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.image_options)).assertCountEquals(0)
    }

    @Test
    fun copyMenuItemCopiesTheOriginalImageToTheClipboard() {
        val image = GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText(null, "old"))
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(image, immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            clipboard.primaryClip?.getItemAt(0)?.uri != null
        }

        val clip = requireNotNull(clipboard.primaryClip)
        assertEquals(image.mimeType, clip.description.getMimeType(0))
        val uri = requireNotNull(clip.getItemAt(0).uri)
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(image.bytes(), input.readBytes())
        }
        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)
    }

    @Test
    fun holdingCopyMenuItemInsideMessageSelectionDoesNotCrash() {
        val image = GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3)
        val expanded = mutableStateOf(false)
        var copies = 0
        composeTestRule.setContent {
            AIChatTheme {
                SelectionContainer {
                    ReplyImageContent(
                        bitmap = prewarmGeneratedImage(image),
                        ratio = image.aspectRatio,
                        menuExpanded = expanded.value,
                        onMenuExpandedChange = { expanded.value = it },
                        onCopy = { copies++ },
                    )
                }
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).performTouchInput {
            down(center)
            advanceEventTime(1_000)
            cancel()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()
        assertEquals(0, copies)
    }

    @Test
    @Suppress("DEPRECATION")
    fun shareMenuItemLaunchesTheShareSheetAndClosesTheMenu() {
        val image = GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3)
        val shadow = shadowOf(composeTestRule.activity)
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(image, immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.share_image)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.share_image)).performClick()
        var chooser: Intent? = null
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            chooser = shadow.nextStartedActivity
            chooser != null
        }

        val startedChooser = requireNotNull(chooser)
        assertEquals(Intent.ACTION_CHOOSER, startedChooser.action)
        assertEquals(
            context.getString(R.string.share_image),
            startedChooser.getCharSequenceExtra(Intent.EXTRA_TITLE),
        )
        val share = requireNotNull(startedChooser.getParcelableExtra(Intent.EXTRA_INTENT) as Intent?)
        assertEquals(Intent.ACTION_SEND, share.action)
        assertEquals(image.mimeType, share.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
            share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        val uri = requireNotNull(share.clipData).getItemAt(0).uri
        assertEquals(uri, share.getParcelableExtra(Intent.EXTRA_STREAM))
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            assertArrayEquals(image.bytes(), input.readBytes())
        }
        composeTestRule.onAllNodesWithText(context.getString(R.string.share_image)).assertCountEquals(0)
    }

    @Test
    fun downloadMenuItemRunsItsActionAndClosesTheMenu() {
        val image = GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3)
        val expanded = mutableStateOf(false)
        var downloads = 0
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImageContent(
                    bitmap = prewarmGeneratedImage(image),
                    ratio = image.aspectRatio,
                    menuExpanded = expanded.value,
                    onMenuExpandedChange = { expanded.value = it },
                    onDownload = { downloads++ },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.download_image)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.download_image)).performClick()

        assertEquals(1, downloads)
        assertFalse(expanded.value)
        composeTestRule.onAllNodesWithText(context.getString(R.string.download_image)).assertCountEquals(0)
    }

    @Test
    @Suppress("DEPRECATION")
    @Config(sdk = [28])
    fun deniedLegacyPermissionRequestOffersRetryAndSettings() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val activity = composeTestRule.activity
        val shadow = shadowOf(activity)
        shadow.denyPermissions(permission)
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3), immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.download_image)).performClick()
        val first = requireNotNull(shadow.lastRequestedPermission)
        assertArrayEquals(arrayOf(permission), first.requestedPermissions)
        activity.onRequestPermissionsResult(
            first.requestCode,
            first.requestedPermissions,
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.download_permission_denied)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.continue_action)).performClick()
        composeTestRule.waitForIdle()

        assertNotSame(first, shadow.lastRequestedPermission)
    }

    @Test
    @Suppress("DEPRECATION")
    @Config(sdk = [28])
    fun permissionResultForAPreviousImageIsIgnored() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val firstImage = GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3)
        val secondImage = GeneratedImage(pngDataUrl(5, 4), width = 5, height = 4)
        val currentImage = mutableStateOf(firstImage)
        val activity = composeTestRule.activity
        val shadow = shadowOf(activity)
        shadow.denyPermissions(permission)
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(currentImage.value, immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.download_image)).performClick()
        val first = requireNotNull(shadow.lastRequestedPermission)
        currentImage.value = secondImage
        composeTestRule.waitForIdle()
        activity.onRequestPermissionsResult(
            first.requestCode,
            first.requestedPermissions,
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(context.getString(R.string.download_permission_denied)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(context.getString(R.string.download_permission_rationale)).assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.image_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.download_image)).performClick()
        assertNotSame(first, shadow.lastRequestedPermission)
    }
}
