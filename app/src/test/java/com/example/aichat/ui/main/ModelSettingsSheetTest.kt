package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
import com.example.aichat.data.settings.ModelSamplingSettings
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
class ModelSettingsSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSheetShowsTheThreeModelSettingsRows() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_zero_data_retention)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_streaming)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning)).assertIsDisplayed()
    }

    @Test
    fun eachSwitchShowsItsSavedValue() {
        setSheet(zeroDataRetentionEnabled = true, streamingEnabled = false, reasoningEnabled = true)

        zeroDataRetentionSwitch().assertIsOn()
        streamingSwitch().assertIsOff()
        reasoningSwitch().assertIsOn()
    }

    @Test
    fun tappingASwitchRequestsTheOppositeValue() {
        val zeroDataRetention = mutableListOf<Boolean>()
        val streaming = mutableListOf<Boolean>()
        val reasoning = mutableListOf<Boolean>()
        setSheet(
            onZeroDataRetentionChange = { zeroDataRetention += it },
            onStreamingChange = { streaming += it },
            onReasoningChange = { reasoning += it },
        )

        zeroDataRetentionSwitch().performClick()
        streamingSwitch().performClick()
        reasoningSwitch().performClick()

        assertEquals(listOf(true), zeroDataRetention)
        assertEquals(listOf(false), streaming)
        assertEquals(listOf(true), reasoning)
    }

    @Test
    fun tappingARowLabelRequestsTheOppositeValue() {
        val requests = mutableListOf<Boolean>()
        setSheet(reasoningEnabled = true, onReasoningChange = { requests += it })

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning)).performClick()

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

    @Test
    fun aMandatoryReasoningSwitchIsOnAndCannotBeTurnedOff() {
        val requests = mutableListOf<Boolean>()
        setSheet(reasoningEnabled = false, reasoningMandatory = true, onReasoningChange = { requests += it })

        reasoningSwitch().assertIsOn().assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning)).performClick()
        reasoningSwitch().performClick()

        assertEquals(emptyList<Boolean>(), requests)
    }

    @Test
    fun aReasoningSwitchIsEnabledWhenReasoningIsOptional() {
        setSheet(reasoningEnabled = false, reasoningMandatory = false)

        reasoningSwitch().assertIsOff().assertIsEnabled()
    }

    @Test
    fun theReasoningEffortRowShowsTheEffortInUse() {
        setSheet(reasoningEnabled = true, reasoningEffort = "medium")

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).assertIsEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.reasoning_effort_medium)).assertIsDisplayed()
    }

    @Test
    fun tappingTheReasoningEffortRowOpensTheEffortsAndPickingOneSavesIt() {
        val picks = mutableListOf<String>()
        setSheet(reasoningEnabled = true, onReasoningEffortChange = { picks += it })

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.reasoning_effort_high)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("high"), picks)
        composeTestRule.onNodeWithText(context.getString(R.string.reasoning_effort_low)).assertDoesNotExist()
    }

    @Test
    fun theReasoningEffortRowIsGreyedOutWhileReasoningIsOff() {
        val picks = mutableListOf<String>()
        setSheet(reasoningEnabled = false, onReasoningEffortChange = { picks += it })

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.reasoning_effort_high)).assertDoesNotExist()
        assertEquals(emptyList<String>(), picks)
    }

    @Test
    fun theReasoningEffortRowIsEnabledWhenReasoningIsMandatory() {
        setSheet(reasoningEnabled = false, reasoningMandatory = true)

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).assertIsEnabled()
    }

    @Test
    fun theReasoningEffortRowIsGreyedOutForAModelWithNoEfforts() {
        setSheet(reasoningEnabled = true, reasoningEffort = null, reasoningEffortOptions = emptyList())

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning_effort)).assertIsNotEnabled()
    }

    @Test
    fun aSamplingRowIsShownOnlyForAParameterTheModelLists() {
        setSheet(samplingParameters = listOf("temperature", "seed"))

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_temperature)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_seed)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_top_k)).assertDoesNotExist()
    }

    @Test
    fun noSamplingRowIsShownForAModelThatListsNoSamplingParameter() {
        setSheet(samplingParameters = emptyList())

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_temperature)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_seed)).assertDoesNotExist()
    }

    @Test
    fun aSamplingFieldShowsItsSavedValue() {
        setSheet(
            samplingParameters = listOf("temperature", "top_p"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
        )

        assertFieldText(R.string.model_settings_temperature, "0.7")
        assertFieldText(R.string.model_settings_top_p, "")
    }

    @Test
    fun typingADecimalSendsItsValueAsItIsTyped() {
        val temperatures = mutableListOf<Float?>()
        setSheet(samplingParameters = listOf("temperature"), onSamplingChange = { temperatures += it.temperature })

        typeInto(samplingField(R.string.model_settings_temperature), "0.5")

        assertEquals(listOf<Float?>(0f, 0f, 0.5f), temperatures)
    }

    @Test
    fun aCommaIsReadAsTheDecimalPoint() {
        val temperatures = mutableListOf<Float?>()
        setSheet(samplingParameters = listOf("temperature"), onSamplingChange = { temperatures += it.temperature })

        typeInto(samplingField(R.string.model_settings_temperature), "1,5")

        assertEquals(1.5f, temperatures.last()!!, 0f)
    }

    @Test
    fun clearingADecimalFieldLeavesThatParameterOut() {
        val temperatures = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("temperature"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
            onSamplingChange = { temperatures += it.temperature },
        )

        samplingField(R.string.model_settings_temperature).performTextClearance()
        composeTestRule.waitForIdle()

        assertEquals(listOf<Float?>(null), temperatures)
    }

    @Test
    fun aValueOutsideTheRangeIsNotSentAndShowsAnError() {
        val temperatures = mutableListOf<Float?>()
        setSheet(samplingParameters = listOf("temperature"), onSamplingChange = { temperatures += it.temperature })

        typeInto(samplingField(R.string.model_settings_temperature), "3")

        assertEquals(emptyList<Float?>(), temperatures)
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_number_error, "0.0", "2.0"))
            .assertIsDisplayed()
    }

    @Test
    fun aPenaltyAcceptsANegativeValue() {
        val penalties = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("frequency_penalty"),
            onSamplingChange = { penalties += it.frequencyPenalty },
        )

        typeInto(samplingField(R.string.model_settings_frequency_penalty), "-1")

        assertEquals(listOf<Float?>(-1f), penalties)
    }

    @Test
    fun theTopKFieldDoesNotTakeAMinusSign() {
        val topKs = mutableListOf<Int?>()
        setSheet(samplingParameters = listOf("top_k"), onSamplingChange = { topKs += it.topK })

        typeInto(samplingField(R.string.model_settings_top_k), "-")

        assertEquals(emptyList<Int?>(), topKs)
    }

    @Test
    fun theSeedFieldSendsEachWholeNumberTyped() {
        val seeds = mutableListOf<Int?>()
        setSheet(samplingParameters = listOf("seed"), onSamplingChange = { seeds += it.seed })

        typeInto(samplingField(R.string.model_settings_seed), "4")
        typeInto(samplingField(R.string.model_settings_seed), "2")

        assertEquals(listOf(4, 42), seeds)
    }

    @Test
    fun theSeedFieldDoesNotTakeLetters() {
        val seeds = mutableListOf<Int?>()
        setSheet(samplingParameters = listOf("seed"), onSamplingChange = { seeds += it.seed })

        typeInto(samplingField(R.string.model_settings_seed), "4")
        typeInto(samplingField(R.string.model_settings_seed), "a")

        assertEquals(listOf(4), seeds)
    }

    /** Types [text] one key at a time, as a keyboard does, so each character is a change of its own. */
    private fun typeInto(field: SemanticsNodeInteraction, text: String) {
        text.forEach { key ->
            field.performTextInput(key.toString())
            composeTestRule.waitForIdle()
        }
    }

    private fun samplingField(@StringRes label: Int) = composeTestRule.onNode(
        hasTestTag(samplingFieldTestTag(label)),
    )

    private fun assertFieldText(@StringRes label: Int, expected: String) {
        val text = samplingField(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun zeroDataRetentionSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_zero_data_retention)),
    )

    private fun streamingSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_streaming)),
    )

    private fun reasoningSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_reasoning)),
    )

    private fun setSheet(
        zeroDataRetentionEnabled: Boolean = false,
        onZeroDataRetentionChange: (Boolean) -> Unit = {},
        streamingEnabled: Boolean = true,
        onStreamingChange: (Boolean) -> Unit = {},
        reasoningEnabled: Boolean = false,
        reasoningMandatory: Boolean = false,
        onReasoningChange: (Boolean) -> Unit = {},
        reasoningEffort: String? = "medium",
        reasoningEffortOptions: List<String> = listOf("high", "medium", "low"),
        onReasoningEffortChange: (String) -> Unit = {},
        sampling: ModelSamplingSettings = ModelSamplingSettings(),
        samplingParameters: List<String> = emptyList(),
        onSamplingChange: (ModelSamplingSettings) -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                ModelSettingsSheet(
                    zeroDataRetentionEnabled = zeroDataRetentionEnabled,
                    onZeroDataRetentionChange = onZeroDataRetentionChange,
                    streamingEnabled = streamingEnabled,
                    onStreamingChange = onStreamingChange,
                    reasoningEnabled = reasoningEnabled,
                    reasoningMandatory = reasoningMandatory,
                    onReasoningChange = onReasoningChange,
                    reasoningEffort = reasoningEffort,
                    reasoningEffortOptions = reasoningEffortOptions,
                    onReasoningEffortChange = onReasoningEffortChange,
                    sampling = sampling,
                    samplingParameters = samplingParameters,
                    onSamplingChange = onSamplingChange,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}

