package com.example.aichat.ui.main

import android.content.Context
import com.example.aichat.data.models.HttpStatusException
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class AddModelViewModelTest {

    private val settings = SettingsRepository(
        RuntimeEnvironment.getApplication()
            .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE),
        testSecretCipher(),
    )
    private val transport = FakeTransport()

    private fun viewModel(): AddModelViewModel =
        AddModelViewModel(ModelsRepository(settings, transport), settings)

    @Test
    fun theCatalogLoadsWhenTheViewModelIsCreated() {
        val viewModel = viewModel()

        val catalog = viewModel.uiState.value.catalog
        assertEquals(ModelCatalog.Loaded(MODELS), catalog)
    }

    @Test
    fun aFailedLoadCanBeRetried() {
        transport.failNext = true
        val viewModel = viewModel()
        assertEquals(ModelCatalog.Failed, viewModel.uiState.value.catalog)

        viewModel.onRetry()

        assertEquals(ModelCatalog.Loaded(MODELS), viewModel.uiState.value.catalog)
    }

    @Test
    fun theSearchMatchesNamesAndIdsIgnoringCase() {
        val viewModel = viewModel()

        viewModel.onQueryChange("CLAUDE")
        assertEquals(listOf(CLAUDE), viewModel.uiState.value.visibleModels)

        viewModel.onQueryChange("gpt-4o")
        assertEquals(listOf(GPT), viewModel.uiState.value.visibleModels)
    }

    @Test
    fun aBlankSearchShowsEveryModelOfTheTab() {
        val viewModel = viewModel()

        viewModel.onQueryChange("   ")

        assertEquals(MODELS, viewModel.uiState.value.visibleModels)
    }

    @Test
    fun togglingAFavoriteAddsAndRemovesIt() {
        val viewModel = viewModel()

        viewModel.onFavoriteToggle(GPT.id)
        assertEquals(listOf(GPT.id), viewModel.uiState.value.favoriteIds)

        viewModel.onFavoriteToggle(GPT.id)
        assertEquals(emptyList<String>(), viewModel.uiState.value.favoriteIds)
    }

    @Test
    fun favoritesArePersistedAndNewestFirst() {
        val viewModel = viewModel()
        viewModel.onFavoriteToggle(GPT.id)
        viewModel.onFavoriteToggle(CLAUDE.id)

        val reopened = viewModel()

        assertEquals(listOf(CLAUDE.id, GPT.id), reopened.uiState.value.favoriteIds)
    }

    @Test
    fun theFavoriteTabShowsOnlyFavorites() {
        val viewModel = viewModel()
        viewModel.onFavoriteToggle(CLAUDE.id)

        viewModel.onTabSelect(ModelTab.Favorite)

        assertEquals(listOf(CLAUDE), viewModel.uiState.value.visibleModels)
    }

    @Test
    fun pickingAModelRecordsItAsRecentWithTheLatestFirst() {
        val viewModel = viewModel()

        viewModel.onModelPick(GPT.id)
        viewModel.onModelPick(CLAUDE.id)
        viewModel.onModelPick(GPT.id)

        assertEquals(listOf(GPT.id, CLAUDE.id), viewModel.uiState.value.recentIds)
        assertEquals(listOf(GPT.id, CLAUDE.id), viewModel().uiState.value.recentIds)
    }

    @Test
    fun theRecentListKeepsOnlyTheLatestTwentyModels() {
        val viewModel = viewModel()

        repeat(25) { viewModel.onModelPick("provider/model-$it") }

        val recent = viewModel.uiState.value.recentIds
        assertEquals(20, recent.size)
        assertEquals("provider/model-24", recent.first())
        assertTrue(recent.none { it == "provider/model-4" })
    }

    @Test
    fun theRecentTabShowsPickedModelsInPickOrder() {
        val viewModel = viewModel()
        viewModel.onModelPick(CLAUDE.id)
        viewModel.onModelPick(GPT.id)

        viewModel.onTabSelect(ModelTab.Recent)

        assertEquals(listOf(GPT, CLAUDE), viewModel.uiState.value.visibleModels)
    }

    @Test
    fun aRejectedKeyStillLoadsThePublicCatalog() {
        settings.saveOpenRouterKey("sk-or-v1-rejected")
        transport.rejectAuthenticatedRequests = true

        val viewModel = viewModel()

        assertEquals(ModelCatalog.Loaded(MODELS), viewModel.uiState.value.catalog)
    }

    @Test
    fun theTranscriptionListRequestsTranscriptionModelsOnly() {
        AddModelViewModel(ModelsRepository(settings, transport), settings, OutputModality.Transcription)

        assertEquals(
            "https://openrouter.ai/api/v1/models?output_modalities=transcription&limit=1000&offset=0",
            transport.requestedUrls.first(),
        )
        assertTrue(transport.requestedUrls.all { it.contains("output_modalities=transcription") })
    }

    @Test
    fun theTranscriptionListKeepsItsFavoritesApartFromTheChatModels() {
        val transcription = AddModelViewModel(
            ModelsRepository(settings, transport),
            settings,
            OutputModality.Transcription,
        )

        transcription.onFavoriteToggle(GPT.id)

        assertEquals(listOf(GPT.id), transcription.uiState.value.favoriteIds)
        assertEquals(emptyList<String>(), viewModel().uiState.value.favoriteIds)
    }

    private class FakeTransport : ModelsTransport {
        var failNext = false
        var rejectAuthenticatedRequests = false
        val requestedUrls = mutableListOf<String>()

        override suspend fun get(url: String, bearerToken: String?): String {
            requestedUrls += url
            if (failNext) {
                failNext = false
                throw IOException("offline")
            }
            if (bearerToken != null && rejectAuthenticatedRequests) throw HttpStatusException(401)
            return if (url.contains("offset=0")) CATALOG_JSON else "{\"data\":[]}"
        }
    }

    private companion object {
        val GPT = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        val CLAUDE = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")
        val MODELS = listOf(GPT, CLAUDE)

        const val CATALOG_JSON = "{\"data\":[" +
            "{\"id\":\"openai/gpt-4o\",\"name\":\"OpenAI: GPT-4o\"}," +
            "{\"id\":\"anthropic/claude-sonnet-4.5\",\"name\":\"Anthropic: Claude Sonnet 4.5\"}" +
            "]}"
    }
}
