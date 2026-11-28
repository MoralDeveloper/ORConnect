package com.example.aichat.data.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val repository = SettingsRepository(preferences)

    @Test
    fun theOpenRouterKeyIsEmptyUntilTheUserSavesOne() {
        assertEquals("", repository.loadOpenRouterKey())
    }

    @Test
    fun aSavedKeyIsLoadedByANewRepository() {
        repository.saveOpenRouterKey("sk-or-v1-abc")

        assertEquals("sk-or-v1-abc", SettingsRepository(preferences).loadOpenRouterKey())
    }

    @Test
    fun savingAKeyReplacesThePreviousOne() {
        repository.saveOpenRouterKey("sk-or-v1-old")
        repository.saveOpenRouterKey("sk-or-v1-new")

        assertEquals("sk-or-v1-new", repository.loadOpenRouterKey())
    }

    @Test
    fun savingAnEmptyKeyClearsTheSavedKey() {
        repository.saveOpenRouterKey("sk-or-v1-abc")
        repository.saveOpenRouterKey("")

        assertEquals("", repository.loadOpenRouterKey())
    }

    @Test
    fun favoriteModelIdsAreEmptyUntilSaved() {
        assertEquals(emptyList<String>(), repository.loadFavoriteModelIds())
    }

    @Test
    fun favoriteModelIdsKeepTheirOrderAcrossRepositories() {
        repository.saveFavoriteModelIds(listOf("openai/gpt-4o", "anthropic/claude:free"))

        assertEquals(
            listOf("openai/gpt-4o", "anthropic/claude:free"),
            SettingsRepository(preferences).loadFavoriteModelIds(),
        )
    }

    @Test
    fun recentModelIdsAreSavedSeparatelyFromFavorites() {
        repository.saveRecentModelIds(listOf("google/gemini"))

        assertEquals(listOf("google/gemini"), repository.loadRecentModelIds())
        assertEquals(emptyList<String>(), repository.loadFavoriteModelIds())
    }

    @Test
    fun unreadableStoredModelIdsLoadAsEmpty() {
        preferences.edit().putString("favorite_model_ids", "not a list").commit()

        assertEquals(emptyList<String>(), repository.loadFavoriteModelIds())
    }
}
