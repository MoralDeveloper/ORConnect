package com.example.aichat.ui.main

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ServerToolsSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSheetShowsTheServerToolsTitleAndTheWebSearchRow() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.chat_settings)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.web_search)).assertIsDisplayed()
    }

    @Test
    fun theWebSearchSwitchShowsTheSavedValue() {
        setSheet(webSearchEnabled = true)

        webSearchSwitch().assertIsOn()
    }

    @Test
    fun tappingTheWebSearchSwitchRequestsTheOppositeValue() {
        val requests = mutableListOf<Boolean>()
        setSheet(webSearchEnabled = false, onWebSearchChange = { requests += it })

        webSearchSwitch().performClick()

        assertEquals(listOf(true), requests)
    }

    @Test
    fun tappingTheWebSearchLabelOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            webSearchEnabled = false,
            onWebSearchChange = { requests += it },
            onWebSearchSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.web_search)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun theArrowAfterTheWebSearchSwitchOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            webSearchEnabled = false,
            onWebSearchChange = { requests += it },
            onWebSearchSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.web_search_settings)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun theWebFetchRowIsBelowTheWebSearchRowAndAboveTheDateTimeRow() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.web_fetch)).assertIsDisplayed()
        val webSearchTop = composeTestRule.onNodeWithText(context.getString(R.string.web_search))
            .fetchSemanticsNode().positionInRoot.y
        val webFetchTop = composeTestRule.onNodeWithText(context.getString(R.string.web_fetch))
            .fetchSemanticsNode().positionInRoot.y
        val dateTimeTop = composeTestRule.onNodeWithText(context.getString(R.string.date_time))
            .fetchSemanticsNode().positionInRoot.y
        assertTrue(webSearchTop < webFetchTop)
        assertTrue(webFetchTop < dateTimeTop)
    }

    @Test
    fun theWebFetchSwitchShowsTheSavedValue() {
        setSheet(webFetchEnabled = true)

        webFetchSwitch().assertIsOn()
        webSearchSwitch().assertIsOff()
    }

    @Test
    fun tappingTheWebFetchSwitchRequestsTheOppositeValue() {
        val requests = mutableListOf<Boolean>()
        setSheet(webFetchEnabled = false, onWebFetchChange = { requests += it })

        webFetchSwitch().performClick()

        assertEquals(listOf(true), requests)
    }

    @Test
    fun tappingTheWebFetchLabelOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            webFetchEnabled = false,
            onWebFetchChange = { requests += it },
            onWebFetchSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.web_fetch)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun theArrowAfterTheWebFetchSwitchOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            webFetchEnabled = false,
            onWebFetchChange = { requests += it },
            onWebFetchSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.web_fetch_settings)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun theSheetShowsTheShellRowWithOnlyASwitch() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.shell)).assertIsDisplayed()
        shellSwitch().assertIsDisplayed()
        // The Web Search, Web Fetch, and Date and time rows have settings arrows. The Shell row has none.
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.web_search_settings))
            .assertCountEquals(1)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.web_fetch_settings))
            .assertCountEquals(1)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.date_time_settings))
            .assertCountEquals(1)
    }

    @Test
    fun theShellSwitchShowsTheSavedValue() {
        setSheet(shellEnabled = true)

        shellSwitch().assertIsOn()
        webSearchSwitch().assertIsOff()
    }

    @Test
    fun tappingTheShellSwitchRequestsTheOppositeValue() {
        val requests = mutableListOf<Boolean>()
        setSheet(shellEnabled = false, onShellChange = { requests += it })

        shellSwitch().performClick()

        assertEquals(listOf(true), requests)
    }

    @Test
    fun tappingTheShellLabelRequestsTheOppositeValueWithoutOpeningSettings() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            shellEnabled = false,
            onShellChange = { requests += it },
            onWebSearchSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.shell)).performClick()

        assertEquals(listOf(true), requests)
        assertEquals(0, settingsOpened)
    }

    @Test
    fun tappingTheShellRowTurnsAnOnSwitchOff() {
        val requests = mutableListOf<Boolean>()
        setSheet(shellEnabled = true, onShellChange = { requests += it })

        composeTestRule.onNodeWithText(context.getString(R.string.shell)).performClick()

        assertEquals(listOf(false), requests)
    }

    @Test
    fun theDateTimeRowShowsItsSwitchAndTheRowIsAboveTheShellRow() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.date_time)).assertIsDisplayed()
        dateTimeSwitch().assertIsOff()
        val dateTimeTop = composeTestRule.onNodeWithText(context.getString(R.string.date_time))
            .fetchSemanticsNode().positionInRoot.y
        val shellTop = composeTestRule.onNodeWithText(context.getString(R.string.shell))
            .fetchSemanticsNode().positionInRoot.y
        assertTrue(dateTimeTop < shellTop)
    }

    @Test
    fun tappingTheDateTimeLabelOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            datetimeEnabled = false,
            onDateTimeChange = { requests += it },
            onDateTimeSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.date_time)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun theArrowAfterTheDateTimeSwitchOpensItsSettingsWithoutChangingTheSwitch() {
        val requests = mutableListOf<Boolean>()
        var settingsOpened = 0
        setSheet(
            datetimeEnabled = false,
            onDateTimeChange = { requests += it },
            onDateTimeSettingsClick = { settingsOpened++ },
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.date_time_settings)).performClick()

        assertEquals(1, settingsOpened)
        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun tappingTheDateTimeSwitchTurnsAnOnSwitchOff() {
        val requests = mutableListOf<Boolean>()
        setSheet(datetimeEnabled = true, onDateTimeChange = { requests += it })

        dateTimeSwitch().assertIsOn()
        dateTimeSwitch().performClick()

        assertEquals(listOf(false), requests)
    }

    @Test
    fun theCloseButtonDismissesTheSheet() {
        var dismissals = 0
        setSheet(onDismissRequest = { dismissals++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    private fun webSearchSwitch() =
        composeTestRule.onNode(isToggleable() and hasContentDescription(context.getString(R.string.web_search)))

    private fun shellSwitch() =
        composeTestRule.onNode(isToggleable() and hasContentDescription(context.getString(R.string.shell)))

    private fun webFetchSwitch() =
        composeTestRule.onNode(isToggleable() and hasContentDescription(context.getString(R.string.web_fetch)))

    private fun dateTimeSwitch() =
        composeTestRule.onNode(isToggleable() and hasContentDescription(context.getString(R.string.date_time)))

    private fun setSheet(
        webSearchEnabled: Boolean = false,
        onWebSearchChange: (Boolean) -> Unit = {},
        onWebSearchSettingsClick: () -> Unit = {},
        webFetchEnabled: Boolean = false,
        onWebFetchChange: (Boolean) -> Unit = {},
        onWebFetchSettingsClick: () -> Unit = {},
        shellEnabled: Boolean = false,
        onShellChange: (Boolean) -> Unit = {},
        datetimeEnabled: Boolean = false,
        onDateTimeChange: (Boolean) -> Unit = {},
        onDateTimeSettingsClick: () -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                ServerToolsSheet(
                    webSearchEnabled = webSearchEnabled,
                    onWebSearchChange = onWebSearchChange,
                    onWebSearchSettingsClick = onWebSearchSettingsClick,
                    webFetchEnabled = webFetchEnabled,
                    onWebFetchChange = onWebFetchChange,
                    onWebFetchSettingsClick = onWebFetchSettingsClick,
                    shellEnabled = shellEnabled,
                    onShellChange = onShellChange,
                    datetimeEnabled = datetimeEnabled,
                    onDateTimeChange = onDateTimeChange,
                    onDateTimeSettingsClick = onDateTimeSettingsClick,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
