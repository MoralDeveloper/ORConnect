package com.example.aichat.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.main.ModelCatalog
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

data class SettingsUiState(
    /** OpenRouter API key shown in the settings text field. */
    val openRouterKey: String = "",
    /** Model chosen for audio input, or null when none is chosen. */
    val audioModel: OpenRouterModel? = null,
    /** True while the audio model dialog is open. */
    val audioModelDialogVisible: Boolean = false,
    /** Models that accept audio input. Loaded when the dialog opens. */
    val audioModelCatalog: ModelCatalog = ModelCatalog.Loading,
)

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val modelsRepository: ModelsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            openRouterKey = repository.loadOpenRouterKey(),
            audioModel = repository.loadAudioModel(),
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var audioCatalogJob: Job? = null

    /** Shows [key] in the field and saves it on every change. */
    fun onOpenRouterKeyChange(key: String) {
        _uiState.update { it.copy(openRouterKey = key) }
        repository.saveOpenRouterKey(key)
    }

    /** Opens the audio model dialog, loading the catalog unless it is already loaded. */
    fun onAudioModelClick() {
        _uiState.update { it.copy(audioModelDialogVisible = true) }
        if (_uiState.value.audioModelCatalog !is ModelCatalog.Loaded) loadAudioModels()
    }

    fun onAudioModelDismiss() {
        _uiState.update { it.copy(audioModelDialogVisible = false) }
    }

    /** Retries the audio model catalog request after it failed. */
    fun onAudioModelRetry() {
        loadAudioModels()
    }

    /** Saves [model] as the audio model and closes the dialog. */
    fun onAudioModelSelect(model: OpenRouterModel) {
        repository.saveAudioModel(model)
        _uiState.update { it.copy(audioModel = model, audioModelDialogVisible = false) }
    }

    private fun loadAudioModels() {
        audioCatalogJob?.cancel()
        _uiState.update { it.copy(audioModelCatalog = ModelCatalog.Loading) }
        audioCatalogJob = viewModelScope.launch {
            val catalog = try {
                val audioModels = modelsRepository.loadModels().filter { it.supportsAudioInput }
                ModelCatalog.Loaded(audioModels)
            } catch (error: IOException) {
                ModelCatalog.Failed
            } catch (error: SerializationException) {
                ModelCatalog.Failed
            }
            _uiState.update { it.copy(audioModelCatalog = catalog) }
        }
    }
}
