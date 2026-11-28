package com.example.aichat.data.settings

import android.content.SharedPreferences
import androidx.core.content.edit

/** Saved app settings. The OpenRouter key is stored as typed, in a private preferences file. */
class SettingsRepository(
    private val preferences: SharedPreferences,
) {
    fun loadOpenRouterKey(): String = preferences.getString(KeyOpenRouterKey, null).orEmpty()

    fun saveOpenRouterKey(key: String) {
        preferences.edit { putString(KeyOpenRouterKey, key) }
    }

    companion object {
        const val PreferencesName = "settings"
        private const val KeyOpenRouterKey = "openrouter_key"
    }
}
