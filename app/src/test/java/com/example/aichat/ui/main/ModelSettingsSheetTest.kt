package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.models.AudioGenerationCapabilities
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.serialization.json.JsonPrimitive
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
    fun aShortValueIsOnlyAsWideAsItsTextAndTheHeadlineTakesTheRest() {
        setSheet(reasoningEnabled = true, reasoningEffort = "medium")

        val headline = textBounds(context.getString(R.string.model_settings_reasoning_effort))
        val value = textBounds(context.getString(R.string.reasoning_effort_medium))

        assertTrue(value.width < 0.6f * (headline.width + value.width))
        assertEquals(headline.right.toDouble(), value.left.toDouble(), 1.0)
    }

    @Test
    fun aLongValueTakesAtMostSixtyPercentOfTheRowTextAndTheHeadlineKeepsTheRest() {
        // One word with no break points, so the value is as wide as it can get.
        val longName = "ProviderNameWithoutAnySpacesThatIsFarLongerThanTheRowTextAreaCanHold"
        val provider = ModelProvider(longName, "long")
        setSheet(modelProviders = listOf(provider), activeProvider = provider)

        val headline = textBounds(context.getString(R.string.model_settings_provider))
        val value = textBounds(longName)
        val textWidth = headline.width + value.width

        assertTrue(value.width <= 0.6f * textWidth + 1f)
        assertTrue(headline.width >= 0.4f * textWidth - 1f)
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
    fun theProviderRowShowsAutomaticWhenNoProviderIsPicked() {
        // The file parser row also shows Automatic by default, so it is set to another engine here.
        setSheet(
            modelProviders = listOf(GOOGLE, ANTHROPIC),
            activeProvider = null,
            fileParserEngine = FileParserEngine.Native,
        )

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider)).assertIsEnabled()
        composeTestRule
            .onNodeWithText(context.getString(R.string.model_settings_provider_automatic))
            .assertIsDisplayed()
    }

    @Test
    fun tappingTheProviderRowOpensTheProvidersAndPickingOneSavesIt() {
        val picks = mutableListOf<ModelProvider?>()
        setSheet(modelProviders = listOf(GOOGLE, ANTHROPIC), onProviderChange = { picks += it })

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider)).performClick()
        composeTestRule.onNodeWithText("Anthropic").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(ANTHROPIC), picks)
        composeTestRule.onNodeWithText("Google").assertDoesNotExist()
    }

    @Test
    fun pickingAutomaticInTheProviderMenuSavesNoProvider() {
        val picks = mutableListOf<ModelProvider?>()
        setSheet(
            modelProviders = listOf(GOOGLE, ANTHROPIC),
            activeProvider = GOOGLE,
            fileParserEngine = FileParserEngine.Native,
            onProviderChange = { picks += it },
        )

        composeTestRule.onNodeWithText("Google").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider_automatic)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf<ModelProvider?>(null), picks)
    }

    @Test
    fun theProviderRowIsGreyedOutWhileNoProvidersAreLoaded() {
        setSheet(modelProviders = emptyList())

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider)).assertIsNotEnabled()
    }

    @Test
    fun theFileParserEngineRowShowsTheEngineInUse() {
        setSheet(fileParserEngine = FileParserEngine.MistralOcr)

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_file_parser_engine)).assertIsEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.file_parser_engine_mistral_ocr)).assertIsDisplayed()
    }

    @Test
    fun tappingTheFileParserEngineRowOpensTheEnginesAndPickingOneSavesIt() {
        val picks = mutableListOf<FileParserEngine>()
        setSheet(onFileParserEngineChange = { picks += it })

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_file_parser_engine)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.file_parser_engine_cloudflare_ai)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(FileParserEngine.CloudflareAi), picks)
        composeTestRule.onNodeWithText(context.getString(R.string.file_parser_engine_mistral_ocr)).assertDoesNotExist()
    }

    @Test
    fun theNativeEngineIsListedOnlyWhenTheModelOffersIt() {
        setSheet(fileParserEngineOptions = listOf(FileParserEngine.Automatic, FileParserEngine.MistralOcr))

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_file_parser_engine)).performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.file_parser_engine_mistral_ocr)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.file_parser_engine_native)).assertDoesNotExist()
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
    fun aSamplingRowHasNoSwitchButHasASlider() {
        setSheet(samplingParameters = listOf("temperature", "top_p"))

        // Only the three model settings switches remain.
        composeTestRule.onAllNodes(isToggleable()).assertCountEquals(3)
        samplingSlider(R.string.model_settings_temperature).assertIsDisplayed().assertIsEnabled()
        samplingSlider(R.string.model_settings_top_p).assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun samplingFieldsUseDefaultSizingWithoutInsideLabels() {
        setSheet(
            samplingParameters = listOf("temperature", "seed"),
            sampling = ModelSamplingSettings(temperature = 0.7f, seed = 42),
        )

        samplingField(R.string.model_settings_temperature).assertHeightIsAtLeast(48.dp)
        samplingField(R.string.model_settings_seed).assertHeightIsAtLeast(48.dp)
        assertFieldText(R.string.model_settings_temperature, "0.70")
        assertFieldText(R.string.model_settings_seed, "42")
        composeTestRule.onNode(
            hasSetTextAction() and hasText(context.getString(R.string.model_settings_temperature)),
        ).assertDoesNotExist()
        composeTestRule.onNode(
            hasSetTextAction() and hasText(context.getString(R.string.model_settings_seed)),
        ).assertDoesNotExist()
    }

    @Test
    fun theSliderHandleKeepsEightDpFromTheFieldsAboveAndBelow() {
        setSheet(samplingParameters = listOf("temperature", "top_p"))
        val density = context.resources.displayMetrics.density

        val temperatureField = samplingField(R.string.model_settings_temperature).fetchSemanticsNode().boundsInRoot
        val temperatureSlider = samplingSlider(R.string.model_settings_temperature).fetchSemanticsNode().boundsInRoot
        val topPField = samplingField(R.string.model_settings_top_p).fetchSemanticsNode().boundsInRoot

        // The slider's 44dp handle fills its measured box, so the box edges are the handle edges.
        assertEquals(8f * density, temperatureSlider.top - temperatureField.bottom, 0.5f)
        assertEquals(8f * density, topPField.top - temperatureSlider.bottom, 0.5f)
    }

    @Test
    fun movingASliderSendsItsValueAndShowsItInTheField() {
        val topPs = mutableListOf<Float?>()
        setSheet(samplingParameters = listOf("top_p"), onSamplingChange = { topPs += it.topP })

        samplingSlider(R.string.model_settings_top_p)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        composeTestRule.waitForIdle()

        assertEquals(0.5f, topPs.last()!!, 0f)
        assertFieldText(R.string.model_settings_top_p, "0.50")
    }

    @Test
    fun anUnsavedValueShowsItsDefaultInTheFieldAndTheSliderStaysEnabled() {
        setSheet(samplingParameters = listOf("top_p"))

        assertFieldText(R.string.model_settings_top_p, "1.00")
        samplingSlider(R.string.model_settings_top_p).assertIsEnabled()
    }

    @Test
    fun aTopKDefaultOfZeroShowsInTheField() {
        setSheet(samplingParameters = listOf("top_k"))

        assertFieldText(R.string.model_settings_top_k, "0")
    }

    @Test
    fun aSamplingFieldShowsItsSavedValueOrTheDefaultWhenNotSet() {
        setSheet(
            samplingParameters = listOf("temperature", "top_p"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
        )

        assertFieldText(R.string.model_settings_temperature, "0.70")
        assertFieldText(R.string.model_settings_top_p, "1.00")
    }

    @Test
    fun typingADecimalSendsItsValueAsItIsTyped() {
        val temperatures = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("temperature"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
            onSamplingChange = { temperatures += it.temperature },
        )

        replaceText(samplingField(R.string.model_settings_temperature), "0.5")

        assertEquals(0.5f, temperatures.last()!!, 0f)
        assertFieldText(R.string.model_settings_temperature, "0.5")
    }

    @Test
    fun aCommaIsReadAsTheDecimalPoint() {
        val temperatures = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("temperature"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
            onSamplingChange = { temperatures += it.temperature },
        )

        replaceText(samplingField(R.string.model_settings_temperature), "1,5")

        assertEquals(1.5f, temperatures.last()!!, 0f)
    }

    @Test
    fun clearingTheFieldLeavesTheParameterOutWithoutAnError() {
        val temperatures = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("temperature"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
            onSamplingChange = { temperatures += it.temperature },
        )

        samplingField(R.string.model_settings_temperature).performTextClearance()
        composeTestRule.waitForIdle()

        assertEquals(listOf<Float?>(null), temperatures)
        assertFieldText(R.string.model_settings_temperature, "")
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_number_error, "0.0", "2.0"))
            .assertDoesNotExist()
    }

    @Test
    fun aValueOutsideTheRangeIsNotSentAndShowsAnError() {
        val temperatures = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("temperature"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
            onSamplingChange = { temperatures += it.temperature },
        )

        replaceText(samplingField(R.string.model_settings_temperature), "3")

        // Clearing the field sent null; the out-of-range number after it was not sent.
        assertEquals(listOf<Float?>(null), temperatures)
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_number_error, "0.0", "2.0"))
            .assertIsDisplayed()
    }

    @Test
    fun aPenaltyAcceptsANegativeValue() {
        val penalties = mutableListOf<Float?>()
        setSheet(
            samplingParameters = listOf("frequency_penalty"),
            sampling = ModelSamplingSettings(frequencyPenalty = 0.5f),
            onSamplingChange = { penalties += it.frequencyPenalty },
        )

        replaceText(samplingField(R.string.model_settings_frequency_penalty), "-1")

        assertEquals(-1f, penalties.last()!!, 0f)
    }

    @Test
    fun theTopKFieldDoesNotTakeAMinusSign() {
        val topKs = mutableListOf<Int?>()
        setSheet(
            samplingParameters = listOf("top_k"),
            sampling = ModelSamplingSettings(topK = 5),
            onSamplingChange = { topKs += it.topK },
        )

        replaceText(samplingField(R.string.model_settings_top_k), "-")

        // Clearing the field sent null; the minus sign was rejected, so no number followed it.
        assertEquals(listOf<Int?>(null), topKs)
    }

    @Test
    fun theTopKFieldAcceptsAValueAboveTheSliderTop() {
        val topKs = mutableListOf<Int?>()
        setSheet(
            samplingParameters = listOf("top_k"),
            sampling = ModelSamplingSettings(topK = 5),
            onSamplingChange = { topKs += it.topK },
        )

        replaceText(samplingField(R.string.model_settings_top_k), "250")

        assertEquals(250, topKs.last())
    }

    @Test
    fun theSeedFieldSendsEachWholeNumberTyped() {
        val seeds = mutableListOf<Int?>()
        setSheet(samplingParameters = listOf("seed"), onSamplingChange = { seeds += it.seed })

        // Each key is typed on its own, as a key press is, so each digit is a change of its own.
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

    @Test
    fun anEmptySeedFieldHasNoPlaceholderText() {
        setSheet(samplingParameters = listOf("seed"))

        assertFieldText(R.string.model_settings_seed, "")
        composeTestRule.onNodeWithText("null").assertDoesNotExist()
    }

    @Test
    fun aSavedSeedShowsOnlyItsNumber() {
        setSheet(samplingParameters = listOf("seed"), sampling = ModelSamplingSettings(seed = 42))

        assertFieldText(R.string.model_settings_seed, "42")
        composeTestRule.onNodeWithText("null").assertDoesNotExist()
    }

    private val GOOGLE = ModelProvider("Google", "google-vertex/global")
    private val ANTHROPIC = ModelProvider("Anthropic", "anthropic")
    private val outputFormatDescriptor = ParameterDescriptor(
        type = "enum",
        values = listOf(
            JsonPrimitive("jpeg"),
            JsonPrimitive("webp"),
            JsonPrimitive("gif"),
            JsonPrimitive("png"),
        ),
        default = JsonPrimitive("jpeg"),
    )
    private val conditionalImageParameters = mapOf(
        "output_format" to outputFormatDescriptor,
        "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
        "frame_count" to ParameterDescriptor(type = "integer", min = 1.0),
        "frame_duration_ms" to ParameterDescriptor(type = "integer", min = 1.0),
        "seed" to ParameterDescriptor(type = "integer"),
    )
    private val conditionalImageValues = mapOf(
        "output_compression" to "60",
        "frame_count" to "12",
        "frame_duration_ms" to "80",
        "seed" to "42",
    )

    private fun replaceText(field: SemanticsNodeInteraction, text: String) {
        field.performTextClearance()
        composeTestRule.waitForIdle()
        typeInto(field, text)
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

    private fun samplingSlider(@StringRes label: Int) = composeTestRule.onNode(
        hasTestTag(samplingSliderTestTag(label)),
    )

    private fun assertFieldText(@StringRes label: Int, expected: String) {
        val text = samplingField(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun imageField(name: String) = composeTestRule.onNode(
        hasTestTag(imageParameterFieldTestTag(name)),
    )

    private fun imageSlider(name: String) = composeTestRule.onNode(
        hasTestTag(imageParameterSliderTestTag(name)),
    )

    private fun assertImageFieldText(name: String, expected: String) {
        val text = imageField(name).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun assertImageFieldVisibility(name: String, visible: Boolean) {
        if (visible) {
            imageField(name).assertIsDisplayed()
        } else {
            imageField(name).assertDoesNotExist()
        }
    }

    private fun assertImageSliderProgress(name: String, current: Float, min: Float, max: Float) {
        val progress = imageSlider(name).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(current, progress.current, 0f)
        assertEquals(min, progress.range.start, 0f)
        assertEquals(max, progress.range.endInclusive, 0f)
    }

    private fun imageCountRangeError() = context.getString(
        R.string.image_parameter_error_range,
        "1",
        "4",
    )

    /** The bounds of the text node [text], in the unmerged tree, so a row's clickable area does not hide it. */
    private fun textBounds(text: String) = composeTestRule.onNodeWithText(text, useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    private fun zeroDataRetentionSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_zero_data_retention)),
    )

    private fun streamingSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_streaming)),
    )

    @Test
    fun aVideoChoiceUsesTheStandardRowAndSendsTheSelectedRawValue() {
        val changes = mutableListOf<Pair<String, String>>()
        val duration = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
            default = JsonPrimitive(4),
        )
        setSheet(
            videoParameters = mapOf("duration" to duration),
            videoParameterValues = mapOf("duration" to "4"),
            onVideoParameterChange = { name, value -> changes += name to value },
        )
        val headlineText = context.getString(R.string.video_parameter_duration)

        composeTestRule.onNodeWithText(headlineText).assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("4").assertIsDisplayed()
        assertEquals(textBounds(headlineText).right.toDouble(), textBounds("4").left.toDouble(), 1.0)

        composeTestRule.onNodeWithText(headlineText).performClick()
        composeTestRule.onNodeWithText("8").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("duration" to "8"), changes)
        composeTestRule.onNodeWithText("8").assertDoesNotExist()
    }

    @Test
    fun aDisabledVideoChoiceDoesNotOpen() {
        val changes = mutableListOf<Pair<String, String>>()
        val duration = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
        )
        setSheet(
            videoParameters = mapOf("duration" to duration),
            videoParameterValues = mapOf("duration" to "4"),
            onVideoParameterChange = { name, value -> changes += name to value },
            videoParametersEnabled = false,
        )
        val headline = context.getString(R.string.video_parameter_duration)

        composeTestRule.onNodeWithText(headline).assertIsNotEnabled().performClick()

        composeTestRule.onNodeWithText("8").assertDoesNotExist()
        assertEquals(emptyList<Pair<String, String>>(), changes)
    }

    @Test
    fun aVideoNumberSendsTheTypedRawValue() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            videoParameters = mapOf("seed" to ParameterDescriptor(type = "integer")),
            onVideoParameterChange = { name, value -> changes += name to value },
        )

        composeTestRule.onNode(hasSetTextAction()).performTextInput("42")

        assertEquals("seed" to "42", changes.last())
    }

    @Test
    fun anImageChoiceUsesTheStandardRowAndSendsTheSelectedRawValue() {
        val changes = mutableListOf<Pair<String, String>>()
        val aspectRatio = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("1:1"), JsonPrimitive("16:9")),
            default = JsonPrimitive("1:1"),
        )
        setSheet(
            imageParameters = mapOf("aspect_ratio" to aspectRatio),
            imageParameterValues = mapOf("aspect_ratio" to "1:1"),
            onImageParameterChange = { name, value -> changes += name to value },
        )
        val headline = context.getString(R.string.video_parameter_aspect_ratio)

        composeTestRule.onNodeWithText(headline).assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("1:1").assertIsDisplayed()

        composeTestRule.onNodeWithText(headline).performClick()
        composeTestRule.onNodeWithText("16:9").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("aspect_ratio" to "16:9"), changes)
        composeTestRule.onNodeWithText("1:1").assertDoesNotExist()
        composeTestRule.onNodeWithText("16:9").assertIsDisplayed()
    }

    @Test
    fun anImageNumberSendsTheTypedRawValue() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf("seed" to ParameterDescriptor(type = "integer")),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageField("seed").performTextInput("42")
        composeTestRule.waitForIdle()

        assertEquals("seed" to "42", changes.last())
    }

    @Test
    fun imageIntegerFieldEmitsRawTextWithLeadingZeros() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
            ),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        typeInto(imageField("n"), "04")

        assertImageFieldText("n", "04")
        assertEquals(listOf("n" to "0", "n" to "04"), changes)
    }

    @Test
    fun outOfRangeImageIntegerRemainsVisibleAndReplacesSavedValue() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
            ),
            imageParameterValues = mapOf("n" to "2"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageField("n").performTextClearance()
        imageField("n").performTextInput("5")
        composeTestRule.waitForIdle()

        assertImageFieldText("n", "5")
        assertEquals("n" to "5", changes.last())
        composeTestRule.onNodeWithText(imageCountRangeError()).assertIsDisplayed()
    }

    @Test
    fun clearingAnImageIntegerEmitsBlankAndLeavesItBlank() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
            ),
            imageParameterValues = mapOf("n" to "2"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageField("n").performTextClearance()
        composeTestRule.waitForIdle()

        assertImageFieldText("n", "")
        assertEquals(listOf("n" to ""), changes)
        composeTestRule.onNodeWithText(imageCountRangeError()).assertDoesNotExist()
    }

    @Test
    fun unsignedImageIntegerRejectsMinusLettersAndDecimals() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf("seed" to ParameterDescriptor(type = "integer")),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        typeInto(imageField("seed"), "1-a.2")

        assertImageFieldText("seed", "12")
        assertEquals(listOf("seed" to "1", "seed" to "12"), changes)
    }

    @Test
    fun imageRangeFieldRejectsLettersAndDecimals() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf("n" to ParameterDescriptor(type = "range")),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        typeInto(imageField("n"), "3b.4")

        assertImageFieldText("n", "34")
        assertEquals(listOf("n" to "3", "n" to "34"), changes)
    }

    @Test
    fun signedImageIntegerAcceptsALeadingMinusAndEmitsRawEdits() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "seed" to ParameterDescriptor(type = "integer", min = -10.0, max = 10.0),
            ),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        typeInto(imageField("seed"), "-")

        assertImageFieldText("seed", "-")
        assertEquals(listOf("seed" to "-"), changes)

        typeInto(imageField("seed"), "7")

        assertImageFieldText("seed", "-7")
        assertEquals(listOf("seed" to "-", "seed" to "-7"), changes)
    }

    @Test
    fun imageParameterStateFollowsNamesWhenRowsAreHiddenAndRestored() {
        val descriptor = ParameterDescriptor(type = "integer", min = 0.0, max = 10.0)
        val initialParameters = linkedMapOf("n" to descriptor, "seed" to descriptor)
        val parameters = mutableStateOf(initialParameters)
        val values = mutableStateOf<Map<String, String>>(mapOf("n" to "2", "seed" to "7"))
        composeTestRule.setContent {
            AIChatTheme {
                GenerationParameterSection(
                    parameters = parameters.value,
                    values = values.value,
                    enabled = true,
                    onValueChange = { name, value ->
                        values.value = values.value.toMutableMap().apply {
                            if (value.isBlank()) remove(name) else this[name] = value
                        }
                    },
                    trailingTextFields = true,
                )
            }
        }
        imageField("n").performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
        imageField("n").assertIsFocused()

        parameters.value = linkedMapOf("seed" to descriptor)
        composeTestRule.waitForIdle()

        assertImageFieldText("seed", "7")
        imageField("seed").assertIsNotFocused()
        imageField("seed").performTextClearance()
        imageField("seed").performTextInput("8")
        composeTestRule.waitForIdle()

        parameters.value = initialParameters
        composeTestRule.waitForIdle()

        assertImageFieldText("n", "2")
        assertImageFieldText("seed", "8")
        imageField("n").assertIsNotFocused()
        imageField("n").performTextClearance()
        imageField("n").performTextInput("3")
        composeTestRule.waitForIdle()
        assertEquals(mapOf("n" to "3", "seed" to "8"), values.value)
    }

    @Test
    fun nonIntegerImageFieldKeepsItsExistingTextBehavior() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf("ratio" to ParameterDescriptor(type = "number")),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageField("ratio").performTextInput("1.5")
        composeTestRule.waitForIdle()

        assertImageFieldText("ratio", "1.5")
        assertEquals("ratio" to "1.5", changes.last())
    }

    @Test
    fun imageCompressionFieldRejectsLettersAndDecimals() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        typeInto(imageField("output_compression"), "4a.2")

        assertImageFieldText("output_compression", "42")
        assertEquals(
            listOf("output_compression" to "4", "output_compression" to "42"),
            changes,
        )
    }

    @Test
    fun imageCompressionSliderEmitsRoundedValueAndSynchronizesField() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "20"),
            onImageParameterChange = { name, value -> changes += name to value },
        )
        val slider = imageSlider("output_compression")

        slider.assertIsDisplayed().assertIsEnabled()
        assertImageSliderProgress("output_compression", current = 20f, min = 0f, max = 100f)

        slider.performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(62.6f))
        }
        composeTestRule.waitForIdle()

        assertEquals("output_compression" to "63", changes.last())
        assertImageFieldText("output_compression", "63")
        assertImageSliderProgress("output_compression", current = 63f, min = 0f, max = 100f)
    }

    @Test
    fun imageCompressionSliderKeyboardMovesOneIntegerInBothDirections() {
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 10.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "5"),
        )
        val slider = imageSlider("output_compression")
        slider.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }

        slider.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "6")

        slider.performKeyInput { pressKey(Key.DirectionLeft) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "5")
    }

    @Test
    fun imageCompressionSliderKeyboardAutoRepeatDoesNotCollapseSteps() {
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 10.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "5"),
        )
        val slider = imageSlider("output_compression")
        slider.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }

        slider.performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionRight)
        }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "7")

        slider.performKeyInput {
            pressKey(Key.DirectionLeft)
            pressKey(Key.DirectionLeft)
        }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "5")
    }

    @Test
    fun imageCompressionSliderPageKeysMoveIntegerOnNarrowRange() {
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 1.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "0"),
        )
        val slider = imageSlider("output_compression")
        slider.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }

        slider.performKeyInput { pressKey(Key.PageUp) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "1")

        slider.performKeyInput { pressKey(Key.PageDown) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "0")
    }

    @Test
    fun imageCompressionSliderFallsBackToTextWhenFloatBoundsCollapse() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(
                    type = "integer",
                    min = 16_777_216.0,
                    max = 16_777_217.0,
                ),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageSlider("output_compression").assertDoesNotExist()
        typeInto(imageField("output_compression"), "16777217")

        assertImageFieldText("output_compression", "16777217")
        assertEquals("output_compression" to "16777217", changes.last())
    }

    @Test
    fun imageCompressionSliderFallsBackWhenFloatDomainIsInexact() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(
                    type = "integer",
                    min = 16_777_216.0,
                    max = 16_777_219.0,
                ),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "16777217"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        imageSlider("output_compression").assertDoesNotExist()
        assertImageFieldText("output_compression", "16777217")
        imageField("output_compression").performTextClearance()
        imageField("output_compression").performTextInput("16777218")
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "16777218")
        assertEquals("output_compression" to "16777218", changes.last())
    }

    @Test
    fun imageCompressionSliderSemanticsStayExactAtFloatIntegerLimit() {
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(
                    type = "integer",
                    min = 16_777_215.0,
                    max = 16_777_216.0,
                ),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "16777216"),
        )
        val slider = imageSlider("output_compression")
        slider.assertIsDisplayed()
        assertImageSliderProgress(
            "output_compression",
            current = 16_777_216f,
            min = 16_777_215f,
            max = 16_777_216f,
        )
        assertEquals(
            "16777216",
            slider.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        slider.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }

        slider.performKeyInput { pressKey(Key.DirectionLeft) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "16777215")
        assertImageSliderProgress(
            "output_compression",
            current = 16_777_215f,
            min = 16_777_215f,
            max = 16_777_216f,
        )

        slider.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "16777216")
        assertImageSliderProgress(
            "output_compression",
            current = 16_777_216f,
            min = 16_777_215f,
            max = 16_777_216f,
        )
    }

    @Test
    fun imageCompressionSliderKeyboardRespectsRtl() {
        val values = mutableStateOf(mapOf("output_format" to "jpeg", "output_compression" to "5"))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AIChatTheme {
                    GenerationParameterSection(
                        parameters = mapOf(
                            "output_format" to outputFormatDescriptor,
                            "output_compression" to ParameterDescriptor(
                                type = "integer",
                                min = 0.0,
                                max = 10.0,
                            ),
                        ),
                        values = values.value,
                        enabled = true,
                        onValueChange = { name, value -> values.value = values.value + (name to value) },
                        trailingTextFields = true,
                    )
                }
            }
        }
        val slider = imageSlider("output_compression")
        slider.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }

        slider.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "4")

        slider.performKeyInput { pressKey(Key.DirectionLeft) }
        composeTestRule.waitForIdle()
        assertImageFieldText("output_compression", "5")
    }

    @Test
    fun blankImageCompressionStaysBlankAndRestsSliderAtMinimum() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg"),
            onImageParameterChange = { name, value -> changes += name to value },
        )

        assertImageFieldText("output_compression", "")
        assertImageSliderProgress("output_compression", current = 0f, min = 0f, max = 100f)

        imageSlider("output_compression").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(40f))
        }
        composeTestRule.waitForIdle()

        assertEquals("output_compression" to "40", changes.last())
        assertImageFieldText("output_compression", "40")

        imageField("output_compression").performTextClearance()
        composeTestRule.waitForIdle()

        assertEquals("output_compression" to "", changes.last())
        assertImageFieldText("output_compression", "")
        assertImageSliderProgress("output_compression", current = 0f, min = 0f, max = 100f)
    }

    @Test
    fun disabledImageCompressionDisablesFieldAndSlider() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            imageParameters = mapOf(
                "output_format" to outputFormatDescriptor,
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            ),
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "40"),
            onImageParameterChange = { name, value -> changes += name to value },
            imageParametersEnabled = false,
        )

        imageField("output_compression").assertIsNotEnabled()
        imageSlider("output_compression").assertIsDisplayed().assertIsNotEnabled()
        assertEquals(emptyList<Pair<String, String>>(), changes)
    }

    @Test
    fun imageConditionalRowsFollowOutputFormat() {
        val values = mutableStateOf(conditionalImageValues + ("output_format" to "jpeg"))
        composeTestRule.setContent {
            AIChatTheme {
                GenerationParameterSection(
                    parameters = conditionalImageParameters,
                    values = values.value,
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
        val formats = listOf(
            Triple("jpeg", true, false),
            Triple("webp", true, false),
            Triple("gif", false, true),
            Triple("png", false, false),
            Triple("", false, false),
            Triple("Automatic", false, false),
            Triple("bmp", false, false),
        )

        formats.forEach { (format, compressionVisible, framesVisible) ->
            values.value = conditionalImageValues + ("output_format" to format)
            composeTestRule.waitForIdle()

            assertImageFieldVisibility("output_compression", compressionVisible)
            assertImageFieldVisibility("frame_count", framesVisible)
            assertImageFieldVisibility("frame_duration_ms", framesVisible)
            imageField("seed").assertIsDisplayed()
            composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_output_format))
                .assertIsDisplayed()
        }
    }

    @Test
    fun imageRowsWithoutOutputFormatDescriptorKeepOnlyLegacyCompression() {
        val parameters = conditionalImageParameters - "output_format"
        val values = mutableStateOf(conditionalImageValues + ("output_format" to "gif"))
        composeTestRule.setContent {
            AIChatTheme {
                GenerationParameterSection(
                    parameters = parameters,
                    values = values.value,
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }

        imageField("output_compression").assertIsDisplayed()
        imageField("frame_count").assertDoesNotExist()
        imageField("frame_duration_ms").assertDoesNotExist()
        imageField("seed").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_output_format))
            .assertDoesNotExist()

        values.value = conditionalImageValues
        composeTestRule.waitForIdle()

        imageField("output_compression").assertIsDisplayed()
        imageField("frame_count").assertDoesNotExist()
        imageField("frame_duration_ms").assertDoesNotExist()
    }

    @Test
    fun hiddenImageConditionalRowsRestoreTheirSavedValues() {
        val values = mutableStateOf(conditionalImageValues + ("output_format" to "jpeg"))
        composeTestRule.setContent {
            AIChatTheme {
                GenerationParameterSection(
                    parameters = conditionalImageParameters,
                    values = values.value,
                    enabled = true,
                    onValueChange = { name, value ->
                        values.value = values.value.toMutableMap().apply {
                            if (value.isBlank()) remove(name) else this[name] = value
                        }
                    },
                    trailingTextFields = true,
                )
            }
        }
        replaceText(imageField("output_compression"), "65")

        values.value = values.value + ("output_format" to "gif")
        composeTestRule.waitForIdle()

        imageField("output_compression").assertDoesNotExist()
        assertImageFieldText("frame_count", "12")
        assertImageFieldText("frame_duration_ms", "80")
        replaceText(imageField("frame_count"), "16")

        values.value = values.value + ("output_format" to "png")
        composeTestRule.waitForIdle()

        imageField("output_compression").assertDoesNotExist()
        imageField("frame_count").assertDoesNotExist()
        imageField("frame_duration_ms").assertDoesNotExist()
        imageField("seed").assertIsDisplayed()
        assertEquals("65", values.value["output_compression"])
        assertEquals("16", values.value["frame_count"])
        assertEquals("80", values.value["frame_duration_ms"])

        values.value = values.value + ("output_format" to "jpeg")
        composeTestRule.waitForIdle()

        assertImageFieldText("output_compression", "65")
        imageField("frame_count").assertDoesNotExist()
        imageField("frame_duration_ms").assertDoesNotExist()

        values.value = values.value + ("output_format" to "gif")
        composeTestRule.waitForIdle()

        imageField("output_compression").assertDoesNotExist()
        assertImageFieldText("frame_count", "16")
        assertImageFieldText("frame_duration_ms", "80")
    }

    @Test
    fun videoRowsWithImageConditionalNamesRemainVisible() {
        setSheet(
            videoParameters = mapOf(
                "output_compression" to ParameterDescriptor(type = "integer"),
                "frame_count" to ParameterDescriptor(type = "integer"),
                "frame_duration_ms" to ParameterDescriptor(type = "integer"),
            ),
            videoParameterValues = mapOf(
                "output_format" to "png",
                "output_compression" to "60",
                "frame_count" to "12",
                "frame_duration_ms" to "80",
            ),
        )

        composeTestRule.onNodeWithText("output_compression").assertIsDisplayed()
        composeTestRule.onNodeWithText("frame_count").assertIsDisplayed()
        composeTestRule.onNodeWithText("frame_duration_ms").assertIsDisplayed()
        composeTestRule.onAllNodes(hasSetTextAction()).assertCountEquals(3)
    }

    @Test
    fun imageCountUsesItsImageSpecificLabel() {
        setSheet(imageParameters = mapOf("n" to ParameterDescriptor(type = "integer")))

        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_count))
            .assertIsDisplayed()
    }

    @Test
    fun imageSpecificNameKeepsItsRawVideoLabel() {
        setSheet(videoParameters = mapOf("n" to ParameterDescriptor(type = "integer")))

        composeTestRule.onNodeWithText("n").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_count))
            .assertDoesNotExist()
    }

    @Test
    fun anImageTextFieldHasAnExternalLabelAndNoInsideDefaultOrPlaceholder() {
        setSheet(
            imageParameters = mapOf(
                "seed" to ParameterDescriptor(type = "integer", default = JsonPrimitive(7)),
            ),
        )
        val label = context.getString(R.string.video_parameter_seed)
        val field = imageField("seed")

        assertImageFieldText("seed", "")
        field.assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText(label).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_default, "7"))
            .assertDoesNotExist()
        composeTestRule.onNode(hasSetTextAction() and hasText(label)).assertDoesNotExist()
        assertTrue(textBounds(label).right <= field.fetchSemanticsNode().boundsInRoot.left)
        assertEquals(
            120.0 * context.resources.displayMetrics.density,
            field.fetchSemanticsNode().boundsInRoot.width.toDouble(),
            0.5,
        )

        field.performTextInput("42")

        assertImageFieldText("seed", "42")
    }

    @Test
    fun disabledImageControlsAreNotEnabledAndDoNotOpen() {
        val changes = mutableListOf<Pair<String, String>>()
        val quality = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("standard"), JsonPrimitive("hd")),
        )
        setSheet(
            imageParameters = mapOf(
                "quality" to quality,
                "seed" to ParameterDescriptor(type = "integer"),
            ),
            imageParameterValues = mapOf("quality" to "standard", "seed" to "42"),
            onImageParameterChange = { name, value -> changes += name to value },
            imageParametersEnabled = false,
        )
        val headline = context.getString(R.string.video_parameter_quality)

        composeTestRule.onNodeWithText(headline).assertIsNotEnabled().performClick()
        composeTestRule.onNodeWithText("42").assertIsNotEnabled()

        composeTestRule.onNodeWithText("hd").assertDoesNotExist()
        assertEquals(emptyList<Pair<String, String>>(), changes)
    }

    @Test
    fun imageChoiceOptionsRespectNarrowedIntegerBounds() {
        setSheet(
            imageParameters = mapOf(
                "n" to ParameterDescriptor(
                    type = "integer",
                    values = listOf(JsonPrimitive(1), JsonPrimitive(4)),
                    min = 1.0,
                    max = 2.0,
                ),
            ),
            imageParameterValues = mapOf("n" to "1"),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_count)).performClick()

        composeTestRule.onNodeWithText("4").assertDoesNotExist()
        composeTestRule.onAllNodes(hasText("1")).assertCountEquals(2)
    }

    @Test
    fun imageChoiceOptionsRejectNonIntegerValues() {
        setSheet(
            imageParameters = mapOf(
                "seed" to ParameterDescriptor(
                    type = "integer",
                    values = listOf(JsonPrimitive("1.5"), JsonPrimitive(2)),
                    min = 1.0,
                    max = 2.0,
                ),
            ),
            imageParameterValues = mapOf("seed" to "2"),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_seed)).performClick()

        composeTestRule.onNodeWithText("1.5").assertDoesNotExist()
        composeTestRule.onAllNodes(hasText("2")).assertCountEquals(2)
    }

    @Test
    fun openingAnImageMenuDoesNotOpenTheVideoMenu() {
        val duration = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
        )
        val resolution = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("1024x1024"), JsonPrimitive("1792x1024")),
        )
        setSheet(
            videoParameters = mapOf("duration" to duration),
            videoParameterValues = mapOf("duration" to "4"),
            imageParameters = mapOf("resolution" to resolution),
            imageParameterValues = mapOf("resolution" to "1024x1024"),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_resolution)).performClick()

        composeTestRule.onNodeWithText("1792x1024").assertIsDisplayed()
        composeTestRule.onNodeWithText("8").assertDoesNotExist()
    }

    @Test
    fun audioChoiceOpensAndReportsTheSelectedValue() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            audioModel = speechAudioModel(),
            audioParameterValues = mapOf("voice" to "alloy"),
            onAudioParameterChange = { name, value -> changes += name to value },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.audio_parameter_voice)).performClick()
        composeTestRule.onNodeWithText("nova").assertIsDisplayed().performClick()

        assertEquals(listOf("voice" to "nova"), changes)
        composeTestRule.onAllNodes(hasText("nova")).assertCountEquals(1)
    }

    @Test
    fun audioNumericFieldAcceptsDecimalValues() {
        val changes = mutableListOf<Pair<String, String>>()
        setSheet(
            audioModel = speechAudioModel(),
            onAudioParameterChange = { name, value -> changes += name to value },
        )

        composeTestRule.onNode(hasTestTag("audio_parameter_field_speed")).performTextInput("1.1")

        assertEquals("speed" to "1.1", changes.last())
        composeTestRule.onNodeWithText("1.1").assertIsDisplayed()
    }

    @Test
    fun transcriptionOmitsVerboseMetadataControls() {
        setSheet(
            audioModel = transcriptionAudioModel(),
            audioParameterValues = mapOf(
                "response_format" to "verbose_json",
                "timestamp_granularities" to "word",
                "diarize" to "true",
                "keyterms" to "AIChat",
            ),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.audio_parameter_timestamp_granularities))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.audio_parameter_diarize)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_output_format)).assertDoesNotExist()
        composeTestRule.onNode(hasTestTag("audio_parameter_field_keyterms")).assertIsDisplayed()
    }

    @Test
    fun audioSettingsShowRoutingAndHideChatOnlyControls() {
        setSheet(audioModel = speechAudioModel())

        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_provider)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_zero_data_retention))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_streaming)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_reasoning)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_file_parser_engine))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.audio_parameter_voice)).assertIsDisplayed()
    }

    private fun reasoningSwitch() = composeTestRule.onNode(
        isToggleable() and hasContentDescription(context.getString(R.string.model_settings_reasoning)),
    )

    private fun setSheet(
        zeroDataRetentionEnabled: Boolean = false,
        onZeroDataRetentionChange: (Boolean) -> Unit = {},
        modelProviders: List<ModelProvider> = emptyList(),
        activeProvider: ModelProvider? = null,
        onProviderChange: (ModelProvider?) -> Unit = {},
        streamingEnabled: Boolean = true,
        onStreamingChange: (Boolean) -> Unit = {},
        reasoningEnabled: Boolean = false,
        reasoningMandatory: Boolean = false,
        onReasoningChange: (Boolean) -> Unit = {},
        reasoningEffort: String? = "medium",
        reasoningEffortOptions: List<String> = listOf("high", "medium", "low"),
        onReasoningEffortChange: (String) -> Unit = {},
        fileParserEngine: FileParserEngine = FileParserEngine.Automatic,
        fileParserEngineOptions: List<FileParserEngine> = FileParserEngine.entries,
        onFileParserEngineChange: (FileParserEngine) -> Unit = {},
        sampling: ModelSamplingSettings = ModelSamplingSettings(),
        samplingParameters: List<String> = emptyList(),
        onSamplingChange: (ModelSamplingSettings) -> Unit = {},
        onDismissRequest: () -> Unit = {},
        videoParameters: Map<String, ParameterDescriptor> = emptyMap(),
        videoParameterValues: Map<String, String> = emptyMap(),
        onVideoParameterChange: (String, String) -> Unit = { _, _ -> },
        videoParametersEnabled: Boolean = true,
        imageParameters: Map<String, ParameterDescriptor> = emptyMap(),
        imageParameterValues: Map<String, String> = emptyMap(),
        onImageParameterChange: (String, String) -> Unit = { _, _ -> },
        imageParametersEnabled: Boolean = true,
        audioModel: OpenRouterModel? = null,
        audioParameterValues: Map<String, String> = emptyMap(),
        onAudioParameterChange: (String, String) -> Unit = { _, _ -> },
        audioParametersEnabled: Boolean = true,
    ) {
        composeTestRule.setContent {
            // The sampling value is kept as the sheet keeps it, so a change shows in the field.
            var currentSampling by remember { mutableStateOf(sampling) }
            var currentImageParameterValues by remember { mutableStateOf(imageParameterValues) }
            var currentAudioParameterValues by remember { mutableStateOf(audioParameterValues) }
            AIChatTheme {
                ModelSettingsSheet(
                    zeroDataRetentionEnabled = zeroDataRetentionEnabled,
                    onZeroDataRetentionChange = onZeroDataRetentionChange,
                    modelProviders = modelProviders,
                    activeProvider = activeProvider,
                    onProviderChange = onProviderChange,
                    streamingEnabled = streamingEnabled,
                    onStreamingChange = onStreamingChange,
                    reasoningEnabled = reasoningEnabled,
                    reasoningMandatory = reasoningMandatory,
                    onReasoningChange = onReasoningChange,
                    reasoningEffort = reasoningEffort,
                    reasoningEffortOptions = reasoningEffortOptions,
                    onReasoningEffortChange = onReasoningEffortChange,
                    fileParserEngine = fileParserEngine,
                    fileParserEngineOptions = fileParserEngineOptions,
                    onFileParserEngineChange = onFileParserEngineChange,
                    sampling = currentSampling,
                    samplingParameters = samplingParameters,
                    onSamplingChange = {
                        currentSampling = it
                        onSamplingChange(it)
                    },
                    onDismissRequest = onDismissRequest,
                    videoParameters = videoParameters,
                    videoParameterValues = videoParameterValues,
                    onVideoParameterChange = onVideoParameterChange,
                    videoParametersEnabled = videoParametersEnabled,
                    imageParameters = imageParameters,
                    imageParameterValues = currentImageParameterValues,
                    onImageParameterChange = { name, value ->
                        val updated = currentImageParameterValues.toMutableMap()
                        if (value.isBlank()) updated.remove(name) else updated[name] = value
                        currentImageParameterValues = updated
                        onImageParameterChange(name, value)
                    },
                    imageParametersEnabled = imageParametersEnabled,
                    audioModel = audioModel,
                    audioParameterValues = currentAudioParameterValues,
                    onAudioParameterChange = { name, value ->
                        val updated = currentAudioParameterValues.toMutableMap()
                        if (value.isBlank()) updated.remove(name) else updated[name] = value
                        currentAudioParameterValues = updated
                        onAudioParameterChange(name, value)
                    },
                    audioParametersEnabled = audioParametersEnabled,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun speechAudioModel() = OpenRouterModel(
        id = "speech-model",
        architecture = ModelArchitecture(
            inputModalities = listOf("text"),
            outputModalities = listOf("speech"),
        ),
        endpoints = listOf("/api/v1/audio/speech"),
        audioGeneration = AudioGenerationCapabilities(
            inputModalities = listOf(ModalityDescriptor(type = "text")),
            outputModalities = listOf(
                ModalityDescriptor(
                    type = "speech",
                    supportedParameters = mapOf(
                        "voice" to ParameterDescriptor(
                            type = "enum",
                            values = listOf(JsonPrimitive("alloy"), JsonPrimitive("nova")),
                        ),
                        "speed" to ParameterDescriptor(type = "range", min = 0.7, max = 1.2),
                    ),
                ),
            ),
        ),
    )

    private fun transcriptionAudioModel() = OpenRouterModel(
        id = "transcription-model",
        architecture = ModelArchitecture(
            inputModalities = listOf("audio"),
            outputModalities = listOf("transcription"),
        ),
        endpoints = listOf("/api/v1/audio/transcriptions"),
        audioGeneration = AudioGenerationCapabilities(
            inputModalities = listOf(ModalityDescriptor(type = "audio")),
            outputModalities = listOf(
                ModalityDescriptor(
                    type = "transcription",
                    supportedParameters = mapOf(
                        "response_format" to ParameterDescriptor(
                            type = "enum",
                            values = listOf(JsonPrimitive("json"), JsonPrimitive("verbose_json")),
                        ),
                        "timestamp_granularities" to ParameterDescriptor(
                            type = "array",
                            items = ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("word"), JsonPrimitive("segment")),
                            ),
                        ),
                        "diarize" to ParameterDescriptor(type = "boolean"),
                        "keyterms" to ParameterDescriptor(
                            type = "array",
                            items = ParameterDescriptor(type = "string"),
                        ),
                    ),
                ),
            ),
        ),
    )
}
