package com.example.aichat.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

enum class ModelTab { All, Favorite, Recent }

sealed interface ModelCatalog {
    data object Loading : ModelCatalog
    data class Loaded(val models: List<OpenRouterModel>) : ModelCatalog
    data object Failed : ModelCatalog
}

data class AddModelUiState(
    val catalog: ModelCatalog = ModelCatalog.Loading,
    /** Text typed into the search field. Matches model names and ids, ignoring case. */
    val query: String = "",
    val selectedTab: ModelTab = ModelTab.All,
    /** Favorite model ids, newest first. */
    val favoriteIds: List<String> = emptyList(),
    /** Model ids the user has picked, newest first. */
    val recentIds: List<String> = emptyList(),
) {
    /** The models under [selectedTab] that match [query], in the order the tab lists them. */
    val visibleModels: List<OpenRouterModel>
        get() {
            val models = (catalog as? ModelCatalog.Loaded)?.models ?: return emptyList()
            val byId = models.associateBy { it.id }
            val tabModels = when (selectedTab) {
                ModelTab.All -> models
                ModelTab.Favorite -> favoriteIds.mapNotNull { byId[it] }
                ModelTab.Recent -> recentIds.mapNotNull { byId[it] }
            }
            val search = query.trim()
            if (search.isEmpty()) return tabModels
            return tabModels.filter { model ->
                model.id.contains(search, ignoreCase = true) || model.name.contains(search, ignoreCase = true)
            }
        }
}

class AddModelViewModel(
    private val modelsRepository: ModelsRepository,
    private val settingsRepository: SettingsRepository,
    /** The kind of models listed: chat models, or transcription models for the microphone. */
    private val output: OutputModality = OutputModality.All,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AddModelUiState(
            favoriteIds = settingsRepository.loadFavoriteModelIds(output),
            recentIds = settingsRepository.loadRecentModelIds(output),
        ),
    )
    val uiState: StateFlow<AddModelUiState> = _uiState.asStateFlow()

    init {
        loadModels()
    }

    /** Retries the catalog request after it failed. */
    fun onRetry() {
        loadModels()
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun onTabSelect(tab: ModelTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    /** Adds [modelId] to the favorites, or removes it when it is already there. */
    fun onFavoriteToggle(modelId: String) {
        val current = _uiState.value.favoriteIds
        val updated = if (modelId in current) current - modelId else listOf(modelId) + current
        settingsRepository.saveFavoriteModelIds(updated, output)
        _uiState.update { it.copy(favoriteIds = updated) }
    }

    /** Moves [modelId] to the top of the recent models, keeping at most [MaxRecentModels]. */
    fun onModelPick(modelId: String) {
        val others = _uiState.value.recentIds.filterNot { it == modelId }
        val updated = (listOf(modelId) + others).take(MaxRecentModels)
        settingsRepository.saveRecentModelIds(updated, output)
        _uiState.update { it.copy(recentIds = updated) }
    }

    private fun loadModels() {
        _uiState.update { it.copy(catalog = ModelCatalog.Loading) }
        viewModelScope.launch {
            val catalog = try {
                val models = if (output == OutputModality.All) {
                    modelsRepository.loadModelsWithGenerationCapabilities()
                } else {
                    modelsRepository.loadModels(output)
                }
                ModelCatalog.Loaded(models)
            } catch (error: IOException) {
                ModelCatalog.Failed
            } catch (error: SerializationException) {
                ModelCatalog.Failed
            }
            _uiState.update { it.copy(catalog = catalog) }
        }
    }

    private companion object {
        const val MaxRecentModels = 20
    }
}
