package com.example.aichat.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FileCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theCardShowsTheNameOfTheAudioFile() {
        setCard(name = "interview.wav", isAudio = true)

        composeTestRule.onNodeWithText("interview.wav").assertIsDisplayed()
        composeTestRule.onNodeWithTag(FileCardTestTag).assertIsDisplayed()
    }

    @Test
    fun theCardShowsTheNameOfADocument() {
        setCard(name = "report.pdf", isAudio = false)

        composeTestRule.onNodeWithText("report.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithTag(FileCardTestTag).assertIsDisplayed()
    }

    @Test
    fun aFileWithoutANameIsLabelledByItsKind() {
        setCard(name = null, isAudio = true)
        composeTestRule.onNodeWithText(context.getString(R.string.audio_file)).assertIsDisplayed()
    }

    @Test
    fun aDocumentWithoutANameIsLabelledAsAFile() {
        setCard(name = null, isAudio = false)
        composeTestRule.onNodeWithText(context.getString(R.string.file)).assertIsDisplayed()
    }

    @Test
    fun aPickedCardHasARemoveButtonThatCallsOnRemove() {
        var removed = 0
        setCard(name = "report.pdf", isAudio = false, onRemove = { removed++ })

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))
            .assertCountEquals(1)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))[0].performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, removed)
    }

    @Test
    fun aSentCardHasNoRemoveButton() {
        setCard(name = "report.pdf", isAudio = false)

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))
            .assertCountEquals(0)
    }

    private fun setCard(name: String?, isAudio: Boolean, onRemove: (() -> Unit)? = null) {
        composeTestRule.setContent {
            AIChatTheme {
                FileCard(name = name, isAudio = isAudio, onRemove = onRemove)
            }
        }
    }
}
