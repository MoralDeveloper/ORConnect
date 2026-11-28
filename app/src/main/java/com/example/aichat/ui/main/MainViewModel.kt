package com.example.aichat.ui.main

import androidx.lifecycle.ViewModel
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

data class MainUiState(
    /** Text typed into the input bar. */
    val inputText: String = "",
    /**
     * Random value picked when the ViewModel is created, so each app launch shows a different subtitle. The
     * screen maps it onto the localized subtitle list, which keeps the choice stable across recompositions.
     */
    val subtitleSeed: Int = 0,
    /** Whether the add models side sheet is open, opened from the "Add model" item in the header dropdown. */
    val addModelsOpen: Boolean = false,
    /** Models the user selected, in the order they were picked. */
    val selectedModels: List<OpenRouterModel> = emptyList(),
    /** Whether the model dropdown under the header is open. */
    val modelMenuOpen: Boolean = false,
)

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    random: Random = Random.Default,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        MainUiState(
            subtitleSeed = random.nextInt(),
            selectedModels = settingsRepository.loadSelectedModels(),
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    fun onInputChange(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun onAddModelsOpenChange(open: Boolean) {
        _uiState.update { it.copy(addModelsOpen = open) }
    }

    fun onModelMenuOpenChange(open: Boolean) {
        _uiState.update { it.copy(modelMenuOpen = open) }
    }

    /** Selects [model], or deselects it when it is already selected. New selections go to the end of the list. */
    fun onModelToggle(model: OpenRouterModel) {
        val current = _uiState.value.selectedModels
        val updated = if (current.any { it.id == model.id }) {
            current.filterNot { it.id == model.id }
        } else {
            current + model
        }
        settingsRepository.saveSelectedModels(updated)
        _uiState.update { it.copy(selectedModels = updated) }
    }
}
