package com.example.aichat.ui.main

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MediaThumbnailTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val picture by lazy {
        Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }.asImageBitmap()
    }

    @Test
    fun tappingAnImageRequestsTheImagePreview() {
        var previews = 0
        setContent(isImage = true, onPreviewClick = { previews++ })

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.selected_media),
            useUnmergedTree = true,
        ).performClick()

        assertEquals(1, previews)
    }

    @Test
    fun tappingAVideoRequestsTheVideoPreview() {
        var previews = 0
        setContent(isImage = false, isVideo = true, onPreviewClick = { previews++ })

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.selected_media),
            useUnmergedTree = true,
        ).performClick()

        assertEquals(1, previews)
    }

    @Test
    fun aVideoWithoutAPreviewHasAViewAction() {
        setContent(isImage = false, isVideo = true, hasPreview = false, onPreviewClick = {})

        composeTestRule.onNode(
            hasContentDescription(context.getString(R.string.selected_media)) and hasClickAction(),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun anImageThumbnailHasAViewAction() {
        setContent(isImage = true, onPreviewClick = {})

        composeTestRule.onNode(
            hasContentDescription(context.getString(R.string.selected_media)) and hasClickAction(),
            useUnmergedTree = true,
        ).assertExists()
    }

    private fun setContent(
        isImage: Boolean,
        isVideo: Boolean = false,
        hasPreview: Boolean = true,
        onPreviewClick: () -> Unit,
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                MediaThumbnailContent(
                    preview = if (hasPreview) picture else null,
                    isImage = isImage,
                    isVideo = isVideo,
                    onRemove = {},
                    onPreviewClick = onPreviewClick,
                    modifier = Modifier.size(120.dp, 80.dp),
                )
            }
        }
    }
}
