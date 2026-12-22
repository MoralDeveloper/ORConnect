package com.example.aichat.ui.settings

import androidx.lifecycle.ViewModel
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    /** OpenRouter API key shown in the settings text field. */
    val openRouterKey: String = "",
    /** Model chosen for the microphone, or null when none is chosen. */
    val audioModel: OpenRouterModel? = null,
    /** True while the add microphone model sheet is open. */
    val audioModelSheetVisible: Boolean = false,
)

class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            openRouterKey = repository.loadOpenRouterKey(),
            audioModel = repository.loadAudioModel(),
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** Shows [key] in the field and saves it on every change. */
    fun onOpenRouterKeyChange(key: String) {
        _uiState.update { it.copy(openRouterKey = key) }
        repository.saveOpenRouterKey(key)
    }

    /** Opens the add microphone model sheet, which lists the transcription models. */
    fun onAudioModelClick() {
        _uiState.update { it.copy(audioModelSheetVisible = true) }
    }

    fun onAudioModelDismiss() {
        _uiState.update { it.copy(audioModelSheetVisible = false) }
    }

    /** Saves [model] as the microphone model and closes the sheet. */
    fun onAudioModelSelect(model: OpenRouterModel) {
        repository.saveAudioModel(model)
        _uiState.update { it.copy(audioModel = model, audioModelSheetVisible = false) }
    }
}
