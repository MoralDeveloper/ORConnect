package com.example.aichat.ui.main

import android.Manifest
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class InputBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val input = mutableStateOf("")
    private val imeBottom = mutableStateOf(0)
    private val keyboard = FakeKeyboardController()

    @Test
    fun typingUpdatesTheInputText() {
        showInputBar()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("hello")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { input.value == "hello" }
    }

    @Test
    fun anOlderInputEchoDoesNotOverwriteNewerTyping() {
        val echoes = mutableListOf<String>()
        composeTestRule.setContent {
            AIChatTheme {
                InputBar(
                    text = input.value,
                    onTextChange = { echoes += it },
                    imeInsets = FakeImeInsets(imeBottom),
                )
            }
        }
        val field = composeTestRule.onNode(hasSetTextAction())
        field.performTextInput("a")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { echoes.lastOrNull() == "a" }
        field.performTextInput("b")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { echoes.lastOrNull() == "ab" }

        input.value = "a"
        composeTestRule.waitForIdle()

        field.assertTextEquals("ab")
        input.value = "reset"
        composeTestRule.waitForIdle()
        field.assertTextEquals("reset")
    }

    @Test
    fun editingBackToTheLastComposedTextIsStillReported() {
        var viewModelText = ""
        composeTestRule.setContent {
            AIChatTheme {
                InputBar(
                    text = input.value,
                    onTextChange = { viewModelText = it },
                    imeInsets = FakeImeInsets(imeBottom),
                )
            }
        }
        val field = composeTestRule.onNode(hasSetTextAction())
        field.performClick()
        field.performTextInput("a")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { viewModelText == "a" }

        field.performKeyInput { pressKey(Key.Backspace) }

        composeTestRule.waitUntil(timeoutMillis = 5_000) { viewModelText.isEmpty() }
    }

    @Test
    fun placeholderShowsWhileTheInputIsEmpty() {
        showInputBar()

        composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder)).assertExists()
    }

    @Test
    fun typedTextIsShownInsteadOfThePlaceholder() {
        input.value = "hello"
        showInputBar()

        composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder)).assertDoesNotExist()
        assertEquals("hello", input.value)
    }

    @Test
    fun tappingTheBarWidensItByTheFocusedExpansion() {
        showInputBar()
        val collapsedWidth = barWidth()

        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitForIdle()

        val expectedGrowth = with(composeTestRule.density) { InputBarFocusedExpansion.toPx() }
        assertEquals(expectedGrowth, barWidth() - collapsedWidth, 0.5f)
    }

    @Test
    fun hidingTheKeyboardReturnsTheBarToItsNormalWidth() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        imeBottom.value = 0
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
    }

    @Test
    fun theBarCollapsesAsSoonAsTheKeyboardStartsToHide() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        // The keyboard is only partly hidden, so its inset is still above zero.
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
        assertEquals(KeyboardHeight / 2, imeBottom.value)
    }

    @Test
    fun theBarStaysWideWhileTheKeyboardOpens() {
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitForIdle()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()

        val expectedGrowth = with(composeTestRule.density) { InputBarFocusedExpansion.toPx() }
        assertEquals(expectedGrowth, barWidth() - collapsedWidth, 0.5f)
    }

    @Test
    fun tappingTheBarWhileItCollapsesReopensTheKeyboard() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
        val showsBeforeTap = keyboard.shows

        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitForIdle()

        assertTrue(keyboard.shows > showsBeforeTap)
        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun hideFramesThatFollowAReopenDoNotCollapseTheBar() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()

        // The hide that was already running keeps going for a few frames before the keyboard rises again.
        imeBottom.value = KeyboardHeight / 4
        composeTestRule.waitForIdle()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()
        assertTrue(barWidth() > collapsedWidth + 1f)

        // A later hide collapses the bar again.
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
    }

    @Test
    fun aSmallSettleDipAfterReopeningDoesNotCollapseTheBar() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()

        // The keyboard finishes rising, then settles a few pixels lower. That is not a hide.
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()
        imeBottom.value = KeyboardHeight - 20
        composeTestRule.waitForIdle()

        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun aBarWithTextStaysWideAfterTheKeyboardHides() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("hello")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }
        val expandedWidth = barWidth()

        imeBottom.value = 0
        composeTestRule.waitForIdle()

        assertEquals(expandedWidth, barWidth(), 0.5f)
    }

    @Test
    fun tappingWhileTheKeyboardStartsToHideKeepsTheBarWide() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        // The tap lands while the keyboard is still hiding, before the bar has collapsed.
        imeBottom.value = KeyboardHeight - 10
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()

        // The hide that was already running carries on, then the keyboard rises back to full height.
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitForIdle()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()

        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun tappingTheBarRightAfterTheKeyboardHidesKeepsItWide() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }
        imeBottom.value = 0
        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }

        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()

        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun clearingTheTextAfterReopeningTheKeyboardKeepsTheBarWide() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("hello")
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitForIdle()
        imeBottom.value = 0
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performKeyInput { repeat(5) { pressKey(Key.Backspace) } }
        composeTestRule.waitForIdle()

        assertTrue(input.value.isEmpty())
        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun aKeyboardThatComesBackAfterAPartialHideWidensTheBarAgain() {
        imeBottom.value = KeyboardHeight
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("hello")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        // The hide starts, then the keyboard springs back up without the bar being tapped.
        imeBottom.value = KeyboardHeight / 2
        composeTestRule.waitForIdle()
        imeBottom.value = KeyboardHeight
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performKeyInput { repeat(5) { pressKey(Key.Backspace) } }
        composeTestRule.waitForIdle()

        assertEquals("", input.value)
        assertTrue(barWidth() > collapsedWidth + 1f)
    }

    @Test
    fun tappingThePlusButtonShowsTheMenuAsIconsInTheBar() {
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        listOf(R.string.camera, R.string.gallery, R.string.files, R.string.chat_settings).forEach { label ->
            composeTestRule.onNodeWithContentDescription(context.getString(label)).assertIsDisplayed()
        }
    }

    @Test
    fun openingTheMenuShrinksTheBarToWrapTheIcons() {
        showInputBar()
        val initialWidth = barWidth()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val expectedWidth = with(composeTestRule.density) { inputBarMenuSize(false, Dp.Infinity).width.toPx() }
        assertEquals(expectedWidth, barWidth(), 0.5f)
        assertTrue(barWidth() < initialWidth)
        val bar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        val lastIcon = composeTestRule.onNodeWithContentDescription(context.getString(R.string.chat_settings))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(lastIcon.left >= bar.left)
        assertTrue(lastIcon.right <= bar.right)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(initialWidth, barWidth(), 0.5f)
    }

    @Test
    @Config(qualifiers = "w411dp-h800dp")
    fun theWideMenuBarWrapsAllFiveIcons() {
        showInputBar(modelSelected = true)
        val initialWidth = barWidth()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val expectedWidth = with(composeTestRule.density) { inputBarMenuSize(true, Dp.Infinity).width.toPx() }
        assertEquals(expectedWidth, barWidth(), 0.5f)
        assertTrue(barWidth() < initialWidth)
        val bar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        val lastIcon = composeTestRule.onNodeWithContentDescription(context.getString(R.string.model_settings))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(lastIcon.left >= bar.left)
        assertTrue(lastIcon.right <= bar.right)
    }

    @Test
    fun menuIconsSlideLeftToRightWhenOpeningAndRightToLeftWhenClosing() {
        showInputBar()
        composeTestRule.mainClock.autoAdvance = false

        val add = composeTestRule.onNodeWithContentDescription(context.getString(R.string.add))
        val camera = composeTestRule.onNodeWithContentDescription(context.getString(R.string.camera))
        val slidingIcon = composeTestRule.onNodeWithContentDescription(context.getString(R.string.chat_settings))
        val voiceInput = composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_input))

        add.performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        val openingStartLeft = slidingIcon.fetchSemanticsNode().boundsInRoot.left
        composeTestRule.mainClock.advanceTimeBy(125)
        composeTestRule.waitForIdle()
        val openingLaterLeft = slidingIcon.fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "Expected $openingLaterLeft to be greater than $openingStartLeft",
            openingLaterLeft > openingStartLeft,
        )
        camera.assertIsEnabled()
        voiceInput.assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        camera.assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()

        composeTestRule.mainClock.autoAdvance = false
        add.performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        val closingStartLeft = slidingIcon.fetchSemanticsNode().boundsInRoot.left
        composeTestRule.mainClock.advanceTimeBy(125)
        composeTestRule.waitForIdle()
        val closingLaterLeft = slidingIcon.fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "Expected $closingLaterLeft to be less than $closingStartLeft",
            closingLaterLeft < closingStartLeft,
        )
        camera.assertIsNotEnabled()
        voiceInput.assertIsEnabled()
        composeTestRule.onNode(hasSetTextAction()).assertExists()

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        camera.assertDoesNotExist()
        composeTestRule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun theMenuIconsHaveNoTextLabels() {
        showInputBar(modelSelected = true)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        listOf(R.string.camera, R.string.gallery, R.string.files, R.string.chat_settings, R.string.model_settings)
            .forEach { label ->
                composeTestRule.onAllNodesWithText(context.getString(label)).assertCountEquals(0)
            }
    }

    @Test
    fun theMenuIconsReplaceTheTextFieldAndTheVoiceAndSendButtons() {
        input.value = "hello"
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.voice_input)).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.voice_mode)).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.send)).assertCountEquals(0)
    }

    @Test
    fun choosingChatSettingsFromThePlusMenuRequestsTheChatSettings() {
        var requests = 0
        showInputBar(onChatSettingsClick = { requests++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.chat_settings)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, requests)
    }

    @Test
    fun theModelSettingsItemIsNotListedWhenNoModelIsSelected() {
        showInputBar(modelSelected = false)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.model_settings))
            .assertCountEquals(0)
    }

    @Test
    fun choosingModelSettingsFromThePlusMenuRequestsTheModelSettings() {
        var requests = 0
        showInputBar(modelSelected = true, onModelSettingsClick = { requests++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.model_settings)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, requests)
    }

    @Test
    fun choosingGalleryFromThePlusMenuRequestsTheGalleryAndClosesTheMenu() {
        var requests = 0
        val menuExpanded = mutableStateOf(false)
        composeTestRule.setContent {
            AIChatTheme {
                // The bar sits at the bottom of the screen, as in the main screen, so the menu has room above it.
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    InputBarContent(
                        fieldState = rememberTextFieldState(),
                        showPlaceholder = true,
                        expansion = 0.dp,
                        menuExpanded = menuExpanded.value,
                        onMenuExpandedChange = { menuExpanded.value = it },
                        onGalleryClick = { requests++ },
                    )
                }
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.gallery)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, requests)
        assertFalse(menuExpanded.value)
    }

    @Test
    fun choosingCameraFromThePlusMenuOpensTheCameraSheet() {
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.camera)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.take_photo)).assertIsDisplayed()
    }

    @Test
    fun theBackButtonClosesTheCameraSheet() {
        showInputBar()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.camera)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.take_photo))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun pickedMediaShowsAsThumbnailsAboveThePlaceholder() {
        composeTestRule.setContent {
            AIChatTheme {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    media = listOf(
                        Uri.parse("content://media/picker/0/item/1"),
                        Uri.parse("content://media/picker/0/item/2"),
                    ),
                )
            }
        }

        composeTestRule.onAllNodesWithTag(MediaThumbnailTestTag, useUnmergedTree = true)[0].assertExists()
        val thumbnailBottom = composeTestRule.onAllNodesWithTag(MediaThumbnailTestTag, useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot.bottom
        val placeholderTop = composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder))
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(thumbnailBottom <= placeholderTop)
    }

    @Test
    fun noThumbnailsAreShownWithoutPickedMedia() {
        showInputBar()

        composeTestRule.onAllNodesWithTag(MediaThumbnailTestTag, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun removeButtonPassesItsMediaToOnMediaRemove() {
        val picked = Uri.parse("content://media/picker/0/item/1")
        val removed = mutableListOf<Uri>()
        composeTestRule.setContent {
            AIChatTheme {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    media = listOf(picked),
                    onMediaRemove = { removed += it },
                )
            }
        }

        composeTestRule.onAllNodesWithContentDescription(
            context.getString(R.string.remove_media),
            useUnmergedTree = true,
        )[0].performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(picked), removed)
    }

    @Test
    fun theOpenPlusMenuSurvivesAStateRestore() {
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            AIChatTheme {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    InputBar(
                        text = input.value,
                        onTextChange = { input.value = it },
                        imeInsets = FakeImeInsets(imeBottom),
                    )
                }
            }
        }
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        restorationTester.emulateSavedInstanceStateRestore()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.camera)).assertIsDisplayed()
    }

    @Test
    fun tappingAMenuIconClosesTheMenu() {
        showInputBar()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        // A real touch goes through hit testing, so this also checks that the menu icons receive it.
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.camera)).performTouchInput { click() }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.camera))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun tappingTheBarWhileTheMenuIsOpenClosesIt() {
        showInputBar()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        // The right edge of the bar is padding, so the tap lands on the bar rather than on an icon.
        composeTestRule.onNodeWithTag(InputBarTestTag).performTouchInput {
            click(Offset(width - 4f, height / 2f))
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.camera))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp")
    fun theMenuIconsShrinkWhenTheWindowIsTooNarrowForThemAtFullSize() {
        showInputBar(modelSelected = true)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val menu = inputBarMenuSize(modelSelected = true, availableWidth = 320.dp - 16.dp)
        assertTrue(menu.buttonSize < 48.dp)
        assertEquals(with(composeTestRule.density) { (320.dp - 16.dp).toPx() }, barWidth(), 0.5f)
        val bar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        listOf(R.string.camera, R.string.gallery, R.string.files, R.string.chat_settings, R.string.model_settings)
            .forEach { label ->
                val icon = composeTestRule.onNodeWithContentDescription(context.getString(label))
                    .fetchSemanticsNode().boundsInRoot
                assertTrue(icon.left >= bar.left)
                assertTrue(icon.right <= bar.right)
                assertEquals(with(composeTestRule.density) { menu.buttonSize.toPx() }, icon.width, 1f)
            }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp")
    fun theMenuWidensTheBarPastItsParentUpToTheScreenMargins() {
        composeTestRule.setContent {
            AIChatTheme {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Box(modifier = Modifier.width(200.dp)) {
                        InputBarContent(
                            fieldState = rememberTextFieldState(),
                            showPlaceholder = true,
                            expansion = 0.dp,
                            menuExpanded = true,
                            onMenuExpandedChange = {},
                            modelSelected = true,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val bar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        assertEquals(with(composeTestRule.density) { 8.dp.toPx() }, bar.left, 0.5f)
        assertEquals(with(composeTestRule.density) { 312.dp.toPx() }, bar.right, 0.5f)
    }

    @Test
    @Config(qualifiers = "w411dp-h800dp")
    fun theBarHeightAndWidthAnimateTogetherWhenTheMenuOpens() {
        // Three lines make the idle bar taller than the menu, so the height has a change to animate through.
        input.value = "first\nsecond\nthird"
        showInputBar()
        val idleWidth = barWidth()
        val idleHeight = barHeight()
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.mainClock.advanceTimeBy(40)
        composeTestRule.waitForIdle()
        val midWidth = barWidth()
        val midHeight = barHeight()

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        val menuWidth = barWidth()
        val menuHeight = barHeight()

        assertTrue(midWidth > menuWidth && midWidth < idleWidth)
        assertTrue(midHeight > menuHeight && midHeight < idleHeight)
    }

    @Test
    fun openingTheMenuKeepsThePlusButtonInPlaceAndTheBarBottomFixed() {
        showInputBar()
        val before = barAndPlusBounds()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val after = barAndPlusBounds()
        // The bar grows and shrinks from its bottom edge, while the plus button keeps its place.
        assertEquals(before[0].bottom, after[0].bottom, 0.5f)
        assertEquals(before[1].top, after[1].top, 0.5f)
        assertEquals(before[1].center.y, after[1].center.y, 0.5f)
        assertEquals(before[1].bottom, after[1].bottom, 0.5f)
    }

    @Test
    fun theTranslucentSendButtonShowsWhileTheInputIsEmpty() {
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_mode)).assertDoesNotExist()
    }

    @Test
    fun voiceModeCanStillBeUsedForTheEmptyInput() {
        composeTestRule.setContent {
            AIChatTheme {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    useSendIconForEmptyInput = false,
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_mode)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertDoesNotExist()
    }

    @Test
    fun theSendButtonRemainsVisibleOnceTextIsTyped() {
        input.value = "hello"
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_mode)).assertDoesNotExist()
    }

    @Test
    fun blankTextStillShowsTheEmptyInputIcon() {
        input.value = "   "
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_mode)).assertDoesNotExist()
    }

    @Test
    fun tappingSendCallsOnSend() {
        var sends = 0
        input.value = "hello"
        showInputBar(onSend = { sends++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).performClick()

        assertEquals(1, sends)
    }

    @Test
    fun availableEmptyInputCanBeSent() {
        var sends = 0
        showInputBar(sendAvailable = true, onSend = { sends++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).performClick()

        assertEquals(1, sends)
    }

    @Test
    fun theSendButtonIsDisabledWhenSendingIsNotAllowed() {
        input.value = "hello"
        showInputBar(sendEnabled = false)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertIsNotEnabled()
    }

    @Test
    fun whileStreamingTheButtonStopsTheReply() {
        var stops = 0
        showInputBar(streaming = true, onStop = { stops++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop)).performClick()

        assertEquals(1, stops)
    }

    @Test
    fun whileStreamingTheStopButtonReplacesVoiceModeEvenWhenTyping() {
        input.value = "hello"
        showInputBar(streaming = true)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop)).assertIsEnabled()
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.send)).assertCountEquals(0)
    }

    @Test
    fun microphoneClickStartsRecordingWhenPermissionIsGranted() {
        shadowOf(context).grantPermissions(Manifest.permission.RECORD_AUDIO)
        var starts = 0
        showInputBar(onStartRecording = { starts++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_input)).performClick()

        assertEquals(1, starts)
    }

    @Test
    fun recordingReplacesTheFieldWithAWaveformAndTheMicrophoneStopsIt() {
        var stops = 0
        showInputBar(
            voiceInputState = VoiceInputUiState(
                status = VoiceInputStatus.Recording,
                samples = listOf(0.1f, 0.5f, 1f),
                sampleCount = 3,
            ),
            onStopRecording = { stops++ },
        )

        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.recording_audio))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop_recording)).performClick()
        assertEquals(1, stops)
    }

    @Test
    fun recordingStopRemainsEnabledDuringAReply() {
        var stops = 0
        showInputBar(
            streaming = true,
            voiceInputState = VoiceInputUiState(status = VoiceInputStatus.Recording),
            onStopRecording = { stops++ },
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop_recording))
            .assertIsEnabled()
            .performClick()
        assertEquals(1, stops)
    }

    @Test
    fun startingRecordingShowsAnEnabledStopButton() {
        var stops = 0
        showInputBar(
            voiceInputState = VoiceInputUiState(status = VoiceInputStatus.Starting),
            onStopRecording = { stops++ },
        )

        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop_recording))
            .assertIsEnabled()
            .performClick()
        assertEquals(1, stops)
    }

    @Test
    fun transcribingShowsProgressAndDisablesVoiceInput() {
        showInputBar(
            voiceInputState = VoiceInputUiState(status = VoiceInputStatus.Transcribing),
        )

        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.transcribing_audio))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_input))
            .assertIsNotEnabled()
    }

    @Test
    fun theBarGrowsAsTheTextTakesMoreLines() {
        showInputBar()
        val oneLineHeight = barHeight()

        input.value = "first\nsecond\nthird"
        composeTestRule.waitForIdle()

        assertTrue(barHeight() > oneLineHeight)
    }

    @Test
    fun theMenuIconsStayInsideAGrownBar() {
        input.value = "first\nsecond\nthird"
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val bar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        val chatSettings = composeTestRule.onNodeWithContentDescription(context.getString(R.string.chat_settings))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(chatSettings.top >= bar.top)
        assertTrue(chatSettings.bottom <= bar.bottom)
    }

    @Test
    fun aMenuIconStaysTappableWhenTheBarHasGrown() {
        var chatSettingsOpens = 0
        input.value = "first\nsecond\nthird"
        showInputBar(onChatSettingsClick = { chatSettingsOpens++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.chat_settings))
            .performTouchInput { click() }

        assertEquals(1, chatSettingsOpens)
    }

    /** Bounds of the bar and the plus button, in the same order every time. */
    private fun barAndPlusBounds(): List<Rect> = listOf(
        composeTestRule.onNodeWithTag(InputBarTestTag),
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)),
    ).map { it.fetchSemanticsNode().boundsInRoot }

    private fun barWidth(): Float =
        composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot.width

    private fun barHeight(): Float =
        composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot.height

    /** Places the bar at the bottom of a full-size screen, as the main screen does, so the menu has room above it. */
    private fun showInputBar(
        onSend: () -> Unit = {},
        sendEnabled: Boolean = true,
        sendAvailable: Boolean = false,
        streaming: Boolean = false,
        onStop: () -> Unit = {},
        onChatSettingsClick: () -> Unit = {},
        modelSelected: Boolean = false,
        onModelSettingsClick: () -> Unit = {},
        voiceInputState: VoiceInputUiState = VoiceInputUiState(),
        onStartRecording: () -> Unit = {},
        onStopRecording: () -> Unit = {},
        onMicrophonePermissionDenied: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                        InputBar(
                            text = input.value,
                            onTextChange = { input.value = it },
                            onSend = onSend,
                            sendEnabled = sendEnabled,
                            sendAvailable = sendAvailable,
                            streaming = streaming,
                            onStop = onStop,
                            onChatSettingsClick = onChatSettingsClick,
                            modelSelected = modelSelected,
                            onModelSettingsClick = onModelSettingsClick,
                            voiceInputState = voiceInputState,
                            onStartRecording = onStartRecording,
                            onStopRecording = onStopRecording,
                            onMicrophonePermissionDenied = onMicrophonePermissionDenied,
                            imeInsets = FakeImeInsets(imeBottom),
                        )
                    }
                }
            }
        }
    }

    /** Counts keyboard show requests, so a test can check that a tap asks for the keyboard. */
    private class FakeKeyboardController : SoftwareKeyboardController {
        var shows = 0
            private set

        override fun show() {
            shows++
        }

        override fun hide() = Unit
    }

    /** Insets that report the keyboard's bottom height from [bottom], so a test can move the keyboard. */
    private class FakeImeInsets(private val bottom: State<Int>) : WindowInsets {
        override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
        override fun getTop(density: Density) = 0
        override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
        override fun getBottom(density: Density) = bottom.value
    }

    private companion object {
        const val KeyboardHeight = 800
    }
}
