package com.example.aichat.ui.main

import androidx.lifecycle.ViewModel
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
    /** Whether the add models side sheet is open, opened from the model button in the header. */
    val addModelsOpen: Boolean = false,
)

class MainViewModel @JvmOverloads constructor(
    random: Random = Random.Default,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MainUiState(subtitleSeed = random.nextInt()))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    fun onInputChange(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun onAddModelsOpenChange(open: Boolean) {
        _uiState.update { it.copy(addModelsOpen = open) }
    }
}
