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
class AudioCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theCardShowsTheNameOfTheAudioFile() {
        setCard(name = "interview.wav")

        composeTestRule.onNodeWithText("interview.wav").assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioCardTestTag).assertIsDisplayed()
    }

    @Test
    fun aPickedCardHasARemoveButtonThatCallsOnRemove() {
        var removed = 0
        setCard(name = "interview.wav", onRemove = { removed++ })

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))
            .assertCountEquals(1)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))[0].performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, removed)
    }

    @Test
    fun aSentCardHasNoRemoveButton() {
        setCard(name = "interview.wav")

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.remove_media))
            .assertCountEquals(0)
    }

    private fun setCard(name: String, onRemove: (() -> Unit)? = null) {
        composeTestRule.setContent {
            AIChatTheme {
                AudioCard(name = name, onRemove = onRemove)
            }
        }
    }
}
