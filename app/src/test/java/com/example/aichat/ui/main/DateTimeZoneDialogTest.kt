package com.example.aichat.ui.main

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class DateTimeZoneDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theAutoOptionIsSelectedWhenNoZoneIsChosen() {
        setDialog(selectedZone = null)

        composeTestRule.onNode(isSelectable() and hasText(context.getString(R.string.auto_time_zone)))
            .assertIsSelected()
    }

    @Test
    fun theChosenZoneIsSelected() {
        setDialog(selectedZone = "America/New_York")

        composeTestRule.onNode(hasSetTextAction()).performTextInput("newyork")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("America/New_York").assertIsDisplayed()
        composeTestRule.onNode(isSelectable() and hasText("America/New_York")).assertIsSelected()
    }

    @Test
    fun theSearchFieldRejectsCharactersThatAreNotLetters() {
        setDialog(selectedZone = null)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("new")
        composeTestRule.onNode(hasSetTextAction()).performTextInput("_york")
        composeTestRule.waitForIdle()

        assertSearchText("new")
        composeTestRule.onNodeWithText("America/New_York").assertIsDisplayed()
    }

    @Test
    fun theSearchFieldHasAnInsideLabel() {
        setDialog(selectedZone = null)

        composeTestRule.onNode(
            hasSetTextAction() and hasText(context.getString(R.string.search_time_zones)),
        ).assertIsDisplayed()
    }

    @Test
    fun tappingAutoSavesNoZoneAndClosesTheDialog() {
        val picks = mutableListOf<String?>()
        var dismissals = 0
        setDialog(
            selectedZone = "Europe/Paris",
            onZoneSelect = { picks += it },
            onDismissRequest = { dismissals++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.auto_time_zone)).performClick()

        assertEquals(listOf<String?>(null), picks)
        assertEquals(1, dismissals)
    }

    @Test
    fun searchingNarrowsTheZonesAndPickingOneSavesItAndClosesTheDialog() {
        val picks = mutableListOf<String?>()
        var dismissals = 0
        setDialog(
            selectedZone = null,
            onZoneSelect = { picks += it },
            onDismissRequest = { dismissals++ },
        )

        composeTestRule.onNode(hasSetTextAction()).performTextInput("newyork")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("America/New_York").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Europe/Paris").assertCountEquals(0)

        composeTestRule.onNodeWithText("America/New_York").performClick()

        assertEquals(listOf<String?>("America/New_York"), picks)
        assertEquals(1, dismissals)
    }

    private fun assertSearchText(expected: String) {
        val text = composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun setDialog(
        selectedZone: String? = null,
        onZoneSelect: (String?) -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                DateTimeZoneDialog(
                    selectedZone = selectedZone,
                    onZoneSelect = onZoneSelect,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
