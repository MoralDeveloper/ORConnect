package com.example.aichat.data.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Saved app settings, in a private preferences file. The OpenRouter key is stored as typed. Favorite and recent
 * model ids are stored in order, newest first.
 */
class SettingsRepository(
    private val preferences: SharedPreferences,
) {
    fun loadOpenRouterKey(): String = preferences.getString(KeyOpenRouterKey, null).orEmpty()

    fun saveOpenRouterKey(key: String) {
        preferences.edit { putString(KeyOpenRouterKey, key) }
    }

    fun loadFavoriteModelIds(): List<String> = loadIds(KeyFavoriteModelIds)

    fun saveFavoriteModelIds(ids: List<String>) {
        saveIds(KeyFavoriteModelIds, ids)
    }

    fun loadRecentModelIds(): List<String> = loadIds(KeyRecentModelIds)

    fun saveRecentModelIds(ids: List<String>) {
        saveIds(KeyRecentModelIds, ids)
    }

    private fun loadIds(key: String): List<String> {
        val stored = preferences.getString(key, null) ?: return emptyList()
        return try {
            Json.decodeFromString(ListSerializer(String.serializer()), stored)
        } catch (error: SerializationException) {
            emptyList()
        }
    }

    private fun saveIds(key: String, ids: List<String>) {
        preferences.edit { putString(key, Json.encodeToString(ListSerializer(String.serializer()), ids)) }
    }

    companion object {
        const val PreferencesName = "settings"
        private const val KeyOpenRouterKey = "openrouter_key"
        private const val KeyFavoriteModelIds = "favorite_model_ids"
        private const val KeyRecentModelIds = "recent_model_ids"
    }
}
