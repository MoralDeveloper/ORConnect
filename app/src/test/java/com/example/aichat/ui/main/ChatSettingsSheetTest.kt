package com.example.aichat.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ChatSettingsSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSheetShowsTheChatSettingsTitleAndTheWebSearchRow() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.chat_settings)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.web_search)).assertIsDisplayed()
    }

    @Test
    fun theWebSearchSwitchShowsTheSavedValue() {
        setSheet(webSearchEnabled = true)

        composeTestRule.onNode(isToggleable()).assertIsOn()
    }

    @Test
    fun tappingTheWebSearchSwitchRequestsTheOppositeValue() {
        val requests = mutableListOf<Boolean>()
        setSheet(webSearchEnabled = false, onWebSearchChange = { requests += it })

        composeTestRule.onNode(isToggleable()).performClick()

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
    fun theCloseButtonDismissesTheSheet() {
        var dismissals = 0
        setSheet(onDismissRequest = { dismissals++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    private fun setSheet(
        webSearchEnabled: Boolean = false,
        onWebSearchChange: (Boolean) -> Unit = {},
        onWebSearchSettingsClick: () -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                ChatSettingsSheet(
                    webSearchEnabled = webSearchEnabled,
                    onWebSearchChange = onWebSearchChange,
                    onWebSearchSettingsClick = onWebSearchSettingsClick,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
