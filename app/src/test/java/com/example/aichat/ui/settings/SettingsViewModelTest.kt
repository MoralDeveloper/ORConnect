package com.example.aichat.ui.settings

import android.content.Context
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)

    private fun viewModel(repository: SettingsRepository = SettingsRepository(preferences, testSecretCipher())) =
        SettingsViewModel(repository)

    @Test
    fun theStateShowsTheSavedKey() {
        SettingsRepository(preferences, testSecretCipher()).saveOpenRouterKey("sk-or-v1-saved")

        val viewModel = viewModel()

        assertEquals("sk-or-v1-saved", viewModel.uiState.value.openRouterKey)
    }

    @Test
    fun typingUpdatesTheStateAndSavesTheKey() {
        val repository = SettingsRepository(preferences, testSecretCipher())
        val viewModel = viewModel(repository)

        viewModel.onOpenRouterKeyChange("sk-or-v1-new")

        assertEquals("sk-or-v1-new", viewModel.uiState.value.openRouterKey)
        assertEquals("sk-or-v1-new", repository.loadOpenRouterKey())
    }

    @Test
    fun theStateShowsTheSavedAudioModel() {
        SettingsRepository(preferences, testSecretCipher()).saveAudioModel(GPT_AUDIO)

        assertEquals(GPT_AUDIO, viewModel().uiState.value.audioModel)
    }

    @Test
    fun clickingTheAudioModelOpensTheSheet() {
        val viewModel = viewModel()

        viewModel.onAudioModelClick()

        assertTrue(viewModel.uiState.value.audioModelSheetVisible)
    }

    @Test
    fun choosingAModelSavesItAndClosesTheSheet() {
        val repository = SettingsRepository(preferences, testSecretCipher())
        val viewModel = viewModel(repository)
        viewModel.onAudioModelClick()

        viewModel.onAudioModelSelect(GPT_AUDIO)

        assertFalse(viewModel.uiState.value.audioModelSheetVisible)
        assertEquals(GPT_AUDIO, viewModel.uiState.value.audioModel)
        assertEquals(GPT_AUDIO, repository.loadAudioModel())
    }

    @Test
    fun dismissingTheSheetKeepsTheCurrentAudioModel() {
        val viewModel = viewModel()
        viewModel.onAudioModelClick()

        viewModel.onAudioModelDismiss()

        assertFalse(viewModel.uiState.value.audioModelSheetVisible)
        assertEquals(null, viewModel.uiState.value.audioModel)
    }

    private companion object {
        val GPT_AUDIO = OpenRouterModel(
            id = "openai/gpt-4o-audio-preview",
            name = "OpenAI: GPT-4o Audio",
            architecture = ModelArchitecture(listOf("text", "audio")),
        )
    }
}
