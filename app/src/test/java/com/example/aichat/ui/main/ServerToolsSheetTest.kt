package com.example.aichat.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun theChatMemoryRowIsBelowTheShellRowAndShowsTheSavedValue() {
        setSheet(chatMemory = 10)

        composeTestRule.onNodeWithText(context.getString(R.string.chat_memory)).assertIsDisplayed()
        val shellTop = composeTestRule.onNodeWithText(context.getString(R.string.shell))
            .fetchSemanticsNode().positionInRoot.y
        val chatMemoryTop = chatMemoryField().fetchSemanticsNode().positionInRoot.y
        assertTrue(shellTop < chatMemoryTop)
        assertChatMemoryFieldText("10")
    }

    @Test
    fun chatMemoryIsInfiniteByDefault() {
        setSheet()

        assertChatMemoryFieldText(context.getString(R.string.chat_memory_infinite))
        chatMemorySlider().assertIsDisplayed()
    }

    @Test
    fun typingChatMemoryRequestsTheWholeNumber() {
        val requests = mutableListOf<Int?>()
        setSheet(onChatMemoryChange = { requests += it })

        chatMemoryField().performTextReplacement("10")
        composeTestRule.waitForIdle()

        assertEquals(listOf(10), requests)
        assertChatMemoryFieldText("10")
    }

    @Test
    fun typingInfiniteChatMemoryRequestsNoLimit() {
        val requests = mutableListOf<Int?>()
        setSheet(chatMemory = 10, onChatMemoryChange = { requests += it })

        chatMemoryField().performTextReplacement(context.getString(R.string.chat_memory_infinite))
        composeTestRule.waitForIdle()

        assertEquals(listOf<Int?>(null), requests)
        assertChatMemoryFieldText(context.getString(R.string.chat_memory_infinite))
    }

    @Test
    fun movingTheChatMemorySliderRequestsItsValue() {
        val requests = mutableListOf<Int?>()
        setSheet(onChatMemoryChange = { requests += it })

        chatMemorySlider().performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        composeTestRule.waitForIdle()

        assertEquals(10, requests.last())
        assertChatMemoryFieldText("10")
    }

    @Test
    fun movingTheChatMemorySliderToItsEndRequestsInfinite() {
        val requests = mutableListOf<Int?>()
        setSheet(chatMemory = 10, onChatMemoryChange = { requests += it })

        chatMemorySlider().performSemanticsAction(SemanticsActions.SetProgress) { it(101f) }
        composeTestRule.waitForIdle()

        assertNull(requests.last())
        assertChatMemoryFieldText(context.getString(R.string.chat_memory_infinite))
    }

    @Test
    fun theChatMemorySliderAnnouncesFiniteAndInfiniteValues() {
        setSheet()
        assertChatMemorySliderState(context.getString(R.string.chat_memory_infinite))

        chatMemorySlider().performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        composeTestRule.waitForIdle()
        assertChatMemorySliderState("10")

        chatMemorySlider().performSemanticsAction(SemanticsActions.SetProgress) { it(101f) }
        composeTestRule.waitForIdle()
        assertChatMemorySliderState(context.getString(R.string.chat_memory_infinite))
    }

    @Test
    fun anInvalidChatMemoryValueShowsAnErrorWithoutRequestingAChange() {
        val requests = mutableListOf<Int?>()
        setSheet(chatMemory = 10, onChatMemoryChange = { requests += it })

        chatMemoryField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        assertTrue(requests.isEmpty())
        composeTestRule.onNodeWithText(
            context.getString(
                R.string.chat_memory_error,
                1,
                100,
                context.getString(R.string.chat_memory_infinite),
            ),
        ).assertIsDisplayed()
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

    private fun chatMemoryField() = composeTestRule.onNode(
        hasTestTag(samplingFieldTestTag(R.string.chat_memory)),
    )

    private fun chatMemorySlider() = composeTestRule.onNode(
        hasTestTag(samplingSliderTestTag(R.string.chat_memory)),
    )

    private fun assertChatMemoryFieldText(expected: String) {
        val text = chatMemoryField().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun assertChatMemorySliderState(expected: String) {
        val state = chatMemorySlider().fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals(expected, state)
    }

    private fun setSheet(
        webSearchEnabled: Boolean = false,
        onWebSearchChange: (Boolean) -> Unit = {},
        onWebSearchSettingsClick: () -> Unit = {},
        webFetchEnabled: Boolean = false,
        onWebFetchChange: (Boolean) -> Unit = {},
        onWebFetchSettingsClick: () -> Unit = {},
        shellEnabled: Boolean = false,
        onShellChange: (Boolean) -> Unit = {},
        chatMemory: Int? = null,
        onChatMemoryChange: (Int?) -> Unit = {},
        datetimeEnabled: Boolean = false,
        onDateTimeChange: (Boolean) -> Unit = {},
        onDateTimeSettingsClick: () -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            var currentChatMemory by remember { mutableStateOf(chatMemory) }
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
                    chatMemory = currentChatMemory,
                    onChatMemoryChange = {
                        currentChatMemory = it
                        onChatMemoryChange(it)
                    },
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
