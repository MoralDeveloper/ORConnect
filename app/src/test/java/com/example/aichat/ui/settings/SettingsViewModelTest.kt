package com.example.aichat.ui.settings

import android.content.Context
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import com.example.aichat.ui.main.ModelCatalog
import java.io.IOException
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
    private val transport = FakeTransport()

    private fun viewModel(repository: SettingsRepository = SettingsRepository(preferences, testSecretCipher())) =
        SettingsViewModel(repository, ModelsRepository(repository, transport))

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
    fun openingTheDialogListsOnlyModelsThatAcceptAudioInput() {
        val viewModel = viewModel()

        viewModel.onAudioModelClick()

        assertTrue(viewModel.uiState.value.audioModelDialogVisible)
        assertEquals(ModelCatalog.Loaded(listOf(GPT_AUDIO)), viewModel.uiState.value.audioModelCatalog)
    }

    @Test
    fun aFailedAudioModelLoadCanBeRetried() {
        transport.failNext = true
        val viewModel = viewModel()

        viewModel.onAudioModelClick()
        assertEquals(ModelCatalog.Failed, viewModel.uiState.value.audioModelCatalog)

        viewModel.onAudioModelRetry()
        assertEquals(ModelCatalog.Loaded(listOf(GPT_AUDIO)), viewModel.uiState.value.audioModelCatalog)
    }

    @Test
    fun choosingAModelSavesItAndClosesTheDialog() {
        val repository = SettingsRepository(preferences, testSecretCipher())
        val viewModel = viewModel(repository)
        viewModel.onAudioModelClick()

        viewModel.onAudioModelSelect(GPT_AUDIO)

        assertFalse(viewModel.uiState.value.audioModelDialogVisible)
        assertEquals(GPT_AUDIO, viewModel.uiState.value.audioModel)
        assertEquals(GPT_AUDIO, repository.loadAudioModel())
    }

    @Test
    fun dismissingTheDialogKeepsTheCurrentAudioModel() {
        val viewModel = viewModel()
        viewModel.onAudioModelClick()

        viewModel.onAudioModelDismiss()

        assertFalse(viewModel.uiState.value.audioModelDialogVisible)
        assertEquals(null, viewModel.uiState.value.audioModel)
    }

    /** Serves one catalog page with an audio model, a text-only model, and a model with no architecture listed. */
    private class FakeTransport : ModelsTransport {
        var failNext = false

        override suspend fun get(url: String, bearerToken: String?): String {
            if (failNext) {
                failNext = false
                throw IOException("offline")
            }
            return if (url.contains("offset=0")) CATALOG_JSON else "{\"data\":[]}"
        }
    }

    private companion object {
        val GPT_AUDIO = OpenRouterModel(
            id = "openai/gpt-4o-audio-preview",
            name = "OpenAI: GPT-4o Audio",
            architecture = ModelArchitecture(listOf("text", "audio")),
        )

        const val CATALOG_JSON = "{\"data\":[" +
            "{\"id\":\"openai/gpt-4o-audio-preview\",\"name\":\"OpenAI: GPT-4o Audio\"," +
            "\"architecture\":{\"input_modalities\":[\"text\",\"audio\"]}}," +
            "{\"id\":\"openai/gpt-4o\",\"name\":\"OpenAI: GPT-4o\"," +
            "\"architecture\":{\"input_modalities\":[\"text\",\"image\"]}}," +
            "{\"id\":\"a/unlisted\",\"name\":\"Unlisted\"}" +
            "]}"
    }
}
