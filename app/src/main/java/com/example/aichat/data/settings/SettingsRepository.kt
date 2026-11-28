package com.example.aichat.data.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.aichat.data.models.OpenRouterModel
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Saved app settings, in a private preferences file. The OpenRouter key is stored as typed. Favorite and recent
 * model ids are stored in order, newest first. Selected models are stored in the order they were picked, with
 * their names, so the main screen can show them without loading the catalog.
 */
class SettingsRepository(
    private val preferences: SharedPreferences,
) {
    fun loadOpenRouterKey(): String = preferences.getString(KeyOpenRouterKey, null).orEmpty()

    fun saveOpenRouterKey(key: String) {
        preferences.edit { putString(KeyOpenRouterKey, key) }
    }

    fun loadFavoriteModelIds(): List<String> = loadList(KeyFavoriteModelIds, String.serializer())

    fun saveFavoriteModelIds(ids: List<String>) {
        saveList(KeyFavoriteModelIds, ids, String.serializer())
    }

    fun loadRecentModelIds(): List<String> = loadList(KeyRecentModelIds, String.serializer())

    fun saveRecentModelIds(ids: List<String>) {
        saveList(KeyRecentModelIds, ids, String.serializer())
    }

    fun loadSelectedModels(): List<OpenRouterModel> = loadList(KeySelectedModels, OpenRouterModel.serializer())

    fun saveSelectedModels(models: List<OpenRouterModel>) {
        saveList(KeySelectedModels, models, OpenRouterModel.serializer())
    }

    /** Returns the list stored under [key], or an empty list when nothing is stored or it cannot be read. */
    private fun <T> loadList(key: String, itemSerializer: KSerializer<T>): List<T> {
        val stored = preferences.getString(key, null) ?: return emptyList()
        return try {
            Json.decodeFromString(ListSerializer(itemSerializer), stored)
        } catch (error: SerializationException) {
            emptyList()
        }
    }

    private fun <T> saveList(key: String, items: List<T>, itemSerializer: KSerializer<T>) {
        preferences.edit { putString(key, Json.encodeToString(ListSerializer(itemSerializer), items)) }
    }

    companion object {
        const val PreferencesName = "settings"
        private const val KeyOpenRouterKey = "openrouter_key"
        private const val KeyFavoriteModelIds = "favorite_model_ids"
        private const val KeyRecentModelIds = "recent_model_ids"
        private const val KeySelectedModels = "selected_models"
    }
}
