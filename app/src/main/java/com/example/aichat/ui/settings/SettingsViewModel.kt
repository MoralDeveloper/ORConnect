package com.example.aichat.ui.settings

import androidx.lifecycle.ViewModel
import com.example.aichat.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    /** OpenRouter API key shown in the settings text field. */
    val openRouterKey: String = "",
)

class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState(openRouterKey = repository.loadOpenRouterKey()))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** Shows [key] in the field and saves it on every change. */
    fun onOpenRouterKeyChange(key: String) {
        _uiState.update { it.copy(openRouterKey = key) }
        repository.saveOpenRouterKey(key)
    }
}
