package com.example.aichat.ui.main

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class MainScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun modelMenuClosesBeforeTheAddModelAction() {
        val state = mutableStateOf(MainUiState())
        val events = mutableListOf<String>()
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = state.value,
                    onInputChange = {},
                    onSend = {},
                    onAddModelOpenChange = { open ->
                        events += "add:$open"
                        state.value = state.value.copy(addModelOpen = open)
                    },
                    onModelMenuOpenChange = { open ->
                        events += "menu:$open"
                        state.value = state.value.copy(modelMenuOpen = open)
                    },
                    onModelRemove = {},
                    onChatsOpenChange = {},
                    onNewChat = {},
                    onOpenSettings = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("menu:true", "menu:false", "add:true"), events)
        assertFalse(state.value.modelMenuOpen)
    }
}
