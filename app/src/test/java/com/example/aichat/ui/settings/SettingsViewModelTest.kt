package com.example.aichat.ui.settings

import android.content.Context
import com.example.aichat.data.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)

    @Test
    fun theStateShowsTheSavedKey() {
        SettingsRepository(preferences).saveOpenRouterKey("sk-or-v1-saved")

        val viewModel = SettingsViewModel(SettingsRepository(preferences))

        assertEquals("sk-or-v1-saved", viewModel.uiState.value.openRouterKey)
    }

    @Test
    fun typingUpdatesTheStateAndSavesTheKey() {
        val repository = SettingsRepository(preferences)
        val viewModel = SettingsViewModel(repository)

        viewModel.onOpenRouterKeyChange("sk-or-v1-new")

        assertEquals("sk-or-v1-new", viewModel.uiState.value.openRouterKey)
        assertEquals("sk-or-v1-new", repository.loadOpenRouterKey())
    }
}
