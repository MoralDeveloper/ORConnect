package com.example.aichat.ui.main

import android.content.Context
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val settings = SettingsRepository(preferences)
    private val viewModel = MainViewModel(settings)

    @Test
    fun initialInputIsEmpty() {
        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun onInputChangeReplacesTheInputText() {
        viewModel.onInputChange("hello")
        assertEquals("hello", viewModel.uiState.value.inputText)

        viewModel.onInputChange("hello there")
        assertEquals("hello there", viewModel.uiState.value.inputText)
    }

    @Test
    fun clearingTheInputEmptiesIt() {
        viewModel.onInputChange("hello")
        viewModel.onInputChange("")

        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun addModelsSheetIsClosedInitially() {
        assertFalse(viewModel.uiState.value.addModelsOpen)
    }

    @Test
    fun onAddModelsOpenChangeOpensAndClosesTheSheet() {
        viewModel.onAddModelsOpenChange(true)
        assertTrue(viewModel.uiState.value.addModelsOpen)

        viewModel.onAddModelsOpenChange(false)
        assertFalse(viewModel.uiState.value.addModelsOpen)
    }

    @Test
    fun theModelMenuIsClosedInitiallyAndOpensAndCloses() {
        assertFalse(viewModel.uiState.value.modelMenuOpen)

        viewModel.onModelMenuOpenChange(true)
        assertTrue(viewModel.uiState.value.modelMenuOpen)

        viewModel.onModelMenuOpenChange(false)
        assertFalse(viewModel.uiState.value.modelMenuOpen)
    }

    @Test
    fun noModelIsSelectedInitially() {
        assertEquals(emptyList<OpenRouterModel>(), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun togglingAModelSelectsIt() {
        viewModel.onModelToggle(GPT)

        assertEquals(listOf(GPT), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun togglingASelectedModelDeselectsIt() {
        viewModel.onModelToggle(GPT)
        viewModel.onModelToggle(GPT)

        assertEquals(emptyList<OpenRouterModel>(), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun selectedModelsKeepTheOrderTheyWerePicked() {
        viewModel.onModelToggle(CLAUDE)
        viewModel.onModelToggle(GPT)

        assertEquals(listOf(CLAUDE, GPT), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun selectedModelsAreSavedForTheNextLaunch() {
        viewModel.onModelToggle(GPT)
        viewModel.onModelToggle(CLAUDE)

        val nextLaunch = MainViewModel(SettingsRepository(preferences))

        assertEquals(listOf(GPT, CLAUDE), nextLaunch.uiState.value.selectedModels)
    }

    @Test
    fun subtitleSeedIsPickedWhenTheViewModelIsCreated() {
        val seededViewModel = MainViewModel(settings, Random(42))

        assertEquals(Random(42).nextInt(), seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun inputChangesKeepTheSubtitleSeed() {
        val seededViewModel = MainViewModel(settings, Random(42))
        val seed = seededViewModel.uiState.value.subtitleSeed

        seededViewModel.onInputChange("hello")

        assertEquals(seed, seededViewModel.uiState.value.subtitleSeed)
    }

    private companion object {
        val GPT = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        val CLAUDE = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")
    }
}
