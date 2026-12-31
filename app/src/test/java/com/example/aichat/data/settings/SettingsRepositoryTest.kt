package com.example.aichat.data.settings

import android.content.Context
import androidx.core.content.edit
import com.example.aichat.data.models.ImageGenerationCapabilities
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.models.ParameterDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val repository = SettingsRepository(preferences, testSecretCipher())

    @Test
    fun theOpenRouterKeyIsEmptyUntilTheUserSavesOne() {
        assertEquals("", repository.loadOpenRouterKey())
    }

    @Test
    fun aSavedKeyIsLoadedByANewRepository() {
        repository.saveOpenRouterKey("sk-or-v1-abc")

        assertEquals("sk-or-v1-abc", SettingsRepository(preferences, testSecretCipher()).loadOpenRouterKey())
    }

    @Test
    fun theSavedKeyIsNotWrittenToPreferencesAsTypedText() {
        repository.saveOpenRouterKey("sk-or-v1-abc")

        val stored = preferences.getString("openrouter_key_encrypted", null)
        assertNotNull(stored)
        assertFalse(stored!!.contains("sk-or-v1-abc"))
        assertNull(preferences.getString("openrouter_key", null))
    }

    @Test
    fun aKeyEncryptedWithAnotherKeyLoadsAsEmpty() {
        repository.saveOpenRouterKey("sk-or-v1-abc")

        assertEquals("", SettingsRepository(preferences, otherTestSecretCipher()).loadOpenRouterKey())
    }

    @Test
    fun aStoredValueThatIsNotValidCiphertextLoadsAsEmpty() {
        preferences.edit().putString("openrouter_key_encrypted", "not base64!").commit()
        assertEquals("", repository.loadOpenRouterKey())

        preferences.edit().putString("openrouter_key_encrypted", "AAAA").commit()
        assertEquals("", repository.loadOpenRouterKey())
    }

    @Test
    fun aKeyWrittenAsTypedTextByAnEarlierBuildIsMovedIntoEncryptedStorage() {
        preferences.edit().putString("openrouter_key", "sk-or-v1-old").commit()

        assertEquals("sk-or-v1-old", repository.loadOpenRouterKey())
        assertNull(preferences.getString("openrouter_key", null))
        assertFalse(preferences.getString("openrouter_key_encrypted", null)!!.contains("sk-or-v1-old"))
    }

    @Test
    fun savingANewKeyRemovesAnEarlierTypedCopyInsteadOfRestoringIt() {
        preferences.edit().putString("openrouter_key", "sk-or-v1-old").commit()

        repository.saveOpenRouterKey("sk-or-v1-new")

        assertEquals("sk-or-v1-new", repository.loadOpenRouterKey())
        assertNull(preferences.getString("openrouter_key", null))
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
        assertNull(preferences.getString("openrouter_key_encrypted", null))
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
            SettingsRepository(preferences, testSecretCipher()).loadFavoriteModelIds(),
        )
    }

    @Test
    fun recentModelIdsAreSavedSeparatelyFromFavorites() {
        repository.saveRecentModelIds(listOf("google/gemini"))

        assertEquals(listOf("google/gemini"), repository.loadRecentModelIds())
        assertEquals(emptyList<String>(), repository.loadFavoriteModelIds())
    }

    @Test
    fun transcriptionFavoritesAndRecentsAreKeptApartFromChatModels() {
        repository.saveFavoriteModelIds(listOf("openai/gpt-4o"))
        repository.saveRecentModelIds(listOf("openai/gpt-4o"))

        repository.saveFavoriteModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)
        repository.saveRecentModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)

        assertEquals(listOf("openai/gpt-4o"), repository.loadFavoriteModelIds())
        assertEquals(listOf("openai/gpt-4o"), repository.loadRecentModelIds())
        assertEquals(listOf("openai/whisper-1"), repository.loadFavoriteModelIds(OutputModality.Transcription))
        assertEquals(listOf("openai/whisper-1"), repository.loadRecentModelIds(OutputModality.Transcription))
    }

    @Test
    fun videoFavoritesAndRecentsAreKeptApartFromOtherOutputModes() {
        repository.saveFavoriteModelIds(listOf("openai/gpt-4o"))
        repository.saveRecentModelIds(listOf("openai/gpt-4o"))
        repository.saveFavoriteModelIds(listOf("google/veo-3.1"), OutputModality.Video)
        repository.saveRecentModelIds(listOf("google/veo-3.1"), OutputModality.Video)

        val next = SettingsRepository(preferences, testSecretCipher())

        assertEquals(listOf("openai/gpt-4o"), next.loadFavoriteModelIds())
        assertEquals(listOf("openai/gpt-4o"), next.loadRecentModelIds())
        assertEquals(listOf("google/veo-3.1"), next.loadFavoriteModelIds(OutputModality.Video))
        assertEquals(listOf("google/veo-3.1"), next.loadRecentModelIds(OutputModality.Video))
        assertEquals(emptyList<String>(), next.loadFavoriteModelIds(OutputModality.Transcription))
        assertEquals(emptyList<String>(), next.loadRecentModelIds(OutputModality.Transcription))
    }

    @Test
    fun imageFavoritesAndRecentsAreKeptApartFromOtherOutputModes() {
        repository.saveFavoriteModelIds(listOf("openai/gpt-4o"))
        repository.saveRecentModelIds(listOf("openai/gpt-4o"))
        repository.saveFavoriteModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)
        repository.saveRecentModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)
        repository.saveFavoriteModelIds(listOf("google/veo-3.1"), OutputModality.Video)
        repository.saveRecentModelIds(listOf("google/veo-3.1"), OutputModality.Video)
        repository.saveFavoriteModelIds(listOf("google/gemini-3-pro-image"), OutputModality.Image)
        repository.saveRecentModelIds(listOf("black-forest-labs/flux.2"), OutputModality.Image)

        val next = SettingsRepository(preferences, testSecretCipher())

        assertEquals(listOf("openai/gpt-4o"), next.loadFavoriteModelIds())
        assertEquals(listOf("openai/gpt-4o"), next.loadRecentModelIds())
        assertEquals(
            listOf("openai/whisper-1"),
            next.loadFavoriteModelIds(OutputModality.Transcription),
        )
        assertEquals(listOf("openai/whisper-1"), next.loadRecentModelIds(OutputModality.Transcription))
        assertEquals(listOf("google/veo-3.1"), next.loadFavoriteModelIds(OutputModality.Video))
        assertEquals(listOf("google/veo-3.1"), next.loadRecentModelIds(OutputModality.Video))
        assertEquals(
            listOf("google/gemini-3-pro-image"),
            next.loadFavoriteModelIds(OutputModality.Image),
        )
        assertEquals(listOf("black-forest-labs/flux.2"), next.loadRecentModelIds(OutputModality.Image))
    }

    @Test
    fun speechFavoritesAndRecentsAreKeptApartFromOtherOutputModes() {
        repository.saveFavoriteModelIds(listOf("openai/gpt-4o"))
        repository.saveRecentModelIds(listOf("openai/gpt-4o"))
        repository.saveFavoriteModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)
        repository.saveRecentModelIds(listOf("openai/whisper-1"), OutputModality.Transcription)
        repository.saveFavoriteModelIds(listOf("openai/tts-1"), OutputModality.Speech)
        repository.saveRecentModelIds(listOf("openai/tts-1"), OutputModality.Speech)

        val next = SettingsRepository(preferences, testSecretCipher())

        assertEquals(listOf("openai/gpt-4o"), next.loadFavoriteModelIds())
        assertEquals(listOf("openai/gpt-4o"), next.loadRecentModelIds())
        assertEquals(
            listOf("openai/whisper-1"),
            next.loadFavoriteModelIds(OutputModality.Transcription),
        )
        assertEquals(listOf("openai/whisper-1"), next.loadRecentModelIds(OutputModality.Transcription))
        assertEquals(listOf("openai/tts-1"), next.loadFavoriteModelIds(OutputModality.Speech))
        assertEquals(listOf("openai/tts-1"), next.loadRecentModelIds(OutputModality.Speech))
    }

    @Test
    fun unreadableStoredModelIdsLoadAsEmpty() {
        preferences.edit().putString("favorite_model_ids", "not a list").commit()

        assertEquals(emptyList<String>(), repository.loadFavoriteModelIds())
    }

    @Test
    fun selectedModelIsNoneUntilSaved() {
        assertNull(repository.loadSelectedModel())
    }

    @Test
    fun selectedModelKeepsItsNameAcrossRepositories() {
        val model = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        repository.saveSelectedModel(model)

        assertEquals(model, SettingsRepository(preferences, testSecretCipher()).loadSelectedModel())
    }

    @Test
    fun runtimeSingleImageEndpointStateIsNotPersisted() {
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(singleImageOnly = true),
        )
        repository.saveSelectedModel(model)

        val loaded = SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()

        assertNotNull(loaded?.imageGeneration)
        assertNull(loaded?.imageGeneration?.singleImageOnly)
    }

    @Test
    fun runtimeEndpointParameterRangesAreNotPersisted() {
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(
                endpointParameterRanges = mapOf(
                    "output_compression" to ParameterDescriptor(type = "integer", min = 10.0, max = 90.0),
                ),
            ),
        )
        repository.saveSelectedModel(model)

        val loaded = SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()

        assertNotNull(loaded?.imageGeneration)
        assertEquals(emptyMap<String, ParameterDescriptor>(), loaded?.imageGeneration?.endpointParameterRanges)
    }

    @Test
    fun runtimeEndpointDescriptorsAreNotPersisted() {
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(
                endpointDescriptors = mapOf(
                    "output_format" to ParameterDescriptor(type = "enum"),
                    "frame_count" to ParameterDescriptor(type = "integer", min = 1.0, max = 8.0),
                ),
            ),
        )
        repository.saveSelectedModel(model)

        val loaded = SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()

        assertNotNull(loaded?.imageGeneration)
        assertEquals(emptyMap<String, ParameterDescriptor>(), loaded?.imageGeneration?.endpointDescriptors)
    }

    @Test
    fun selectedModelKeepsItsSupportedParameters() {
        val tools = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o", listOf("temperature", "tools"))
        repository.saveSelectedModel(tools)

        val loaded = SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()

        assertEquals(tools, loaded)
        assertEquals(true, loaded?.supportsTools)
    }

    @Test
    fun savingNoModelClearsTheSelection() {
        repository.saveSelectedModel(OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o"))
        repository.saveSelectedModel(null)

        assertNull(SettingsRepository(preferences, testSecretCipher()).loadSelectedModel())
    }

    @Test
    fun aListSavedByAnEarlierBuildLoadsItsFirstModel() {
        val gpt = """{"id":"openai/gpt-4o","name":"OpenAI: GPT-4o"}"""
        val claude = """{"id":"anthropic/claude-sonnet-4.5","name":"Anthropic: Claude Sonnet 4.5"}"""
        preferences.edit().putString("selected_models", "[$gpt,$claude]").commit()

        assertEquals("openai/gpt-4o", repository.loadSelectedModel()?.id)
    }

    @Test
    fun aSelectedModelSavedBeforeParametersWereKeptLoadsWithoutTools() {
        preferences.edit()
            .putString("selected_models", """[{"id":"openai/gpt-4o","name":"OpenAI: GPT-4o"}]""")
            .commit()

        val loaded = repository.loadSelectedModel()

        assertEquals(emptyList<String>(), loaded?.supportedParameters)
        assertEquals(false, loaded?.supportsTools)
    }

    @Test
    fun aSelectedModelSavedBeforeVideoCapabilitiesLoadsWithDefaults() {
        preferences.edit()
            .putString(
                "selected_models",
                """[{"id":"openai/gpt-4o","name":"OpenAI: GPT-4o",
                    "architecture":{"input_modalities":["text","image"]}}]""",
            )
            .commit()

        val loaded = repository.loadSelectedModel()

        assertEquals(emptyList<String>(), loaded?.endpoints)
        assertEquals(emptyList<String>(), loaded?.architecture?.outputModalities)
        assertNull(loaded?.videoGeneration)
        assertEquals(false, loaded?.supportsVideoGeneration)
    }

    @Test
    fun noAudioModelIsChosenUntilSaved() {
        assertNull(repository.loadAudioModel())
    }

    @Test
    fun theAudioModelIsKeptWithItsNameAndInputTypesAcrossRepositories() {
        val model = OpenRouterModel(
            id = "openai/gpt-4o-audio-preview",
            name = "OpenAI: GPT-4o Audio",
            architecture = ModelArchitecture(listOf("text", "audio")),
        )
        repository.saveAudioModel(model)

        assertEquals(model, SettingsRepository(preferences, testSecretCipher()).loadAudioModel())
    }

    @Test
    fun webSearchIsOffUntilSaved() {
        assertFalse(repository.loadWebSearchEnabled())
    }

    @Test
    fun theWebSearchChoiceIsKeptAcrossRepositories() {
        repository.saveWebSearchEnabled(true)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadWebSearchEnabled())

        repository.saveWebSearchEnabled(false)
        assertFalse(SettingsRepository(preferences, testSecretCipher()).loadWebSearchEnabled())
    }

    @Test
    fun shellIsOffUntilSaved() {
        assertFalse(repository.loadShellEnabled())
    }

    @Test
    fun theShellChoiceIsKeptAcrossRepositories() {
        repository.saveShellEnabled(true)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadShellEnabled())

        repository.saveShellEnabled(false)
        assertFalse(SettingsRepository(preferences, testSecretCipher()).loadShellEnabled())
    }

    @Test
    fun chatMemoryIsInfiniteUntilSaved() {
        assertNull(repository.loadChatMemory())
    }

    @Test
    fun theChatMemoryChoiceIsKeptAcrossRepositories() {
        repository.saveChatMemory(10)
        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(10, next.loadChatMemory())

        repository.saveChatMemory(null)
        assertNull(next.loadChatMemory())
    }

    @Test
    fun anInvalidSavedChatMemoryLoadsAsInfinite() {
        preferences.edit { putInt("chat_memory", 0) }
        assertNull(repository.loadChatMemory())

        preferences.edit { putInt("chat_memory", MaxChatMemory + 1) }
        assertNull(repository.loadChatMemory())
    }

    @Test
    fun aChatMemoryOutsideTheAllowedRangeIsNotSaved() {
        repository.saveChatMemory(10)

        assertThrows(IllegalArgumentException::class.java) { repository.saveChatMemory(0) }
        assertThrows(IllegalArgumentException::class.java) { repository.saveChatMemory(MaxChatMemory + 1) }
        assertEquals(10, repository.loadChatMemory())
    }

    @Test
    fun dateTimeIsOffUntilSaved() {
        assertFalse(repository.loadDateTimeEnabled())
    }

    @Test
    fun zeroDataRetentionIsOffUntilSaved() {
        assertFalse(repository.loadZeroDataRetentionEnabled())
    }

    @Test
    fun theZeroDataRetentionChoiceIsKeptAcrossRepositories() {
        repository.saveZeroDataRetentionEnabled(true)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadZeroDataRetentionEnabled())

        repository.saveZeroDataRetentionEnabled(false)
        assertFalse(SettingsRepository(preferences, testSecretCipher()).loadZeroDataRetentionEnabled())
    }

    @Test
    fun streamingIsOnUntilSaved() {
        assertTrue(repository.loadStreamingEnabled())
    }

    @Test
    fun theStreamingChoiceIsKeptAcrossRepositories() {
        repository.saveStreamingEnabled(false)
        assertFalse(SettingsRepository(preferences, testSecretCipher()).loadStreamingEnabled())

        repository.saveStreamingEnabled(true)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadStreamingEnabled())
    }

    @Test
    fun aModelHasNoReasoningSettingsUntilTheyAreSaved() {
        assertNull(repository.loadModelReasoning("openai/gpt-5.2"))
    }

    @Test
    fun theReasoningSettingsOfEachModelAreKeptAcrossRepositories() {
        repository.saveModelReasoning("openai/gpt-5.2", ModelReasoningSettings(enabled = true, effort = "high"))
        repository.saveModelReasoning("anthropic/claude-sonnet-4.5", ModelReasoningSettings(enabled = false))

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())
        assertEquals(
            ModelReasoningSettings(enabled = true, effort = "high"),
            nextLaunch.loadModelReasoning("openai/gpt-5.2"),
        )
        assertEquals(
            ModelReasoningSettings(enabled = false),
            nextLaunch.loadModelReasoning("anthropic/claude-sonnet-4.5"),
        )
    }

    @Test
    fun savingAModelsReasoningSettingsReplacesOnlyThatModel() {
        repository.saveModelReasoning("openai/gpt-5.2", ModelReasoningSettings(enabled = true, effort = "high"))
        repository.saveModelReasoning("openai/gpt-5.2", ModelReasoningSettings(enabled = true, effort = null))

        assertEquals(ModelReasoningSettings(enabled = true), repository.loadModelReasoning("openai/gpt-5.2"))
    }

    @Test
    fun aModelHasNoSamplingSettingsUntilTheyAreSaved() {
        assertNull(repository.loadModelSampling("openai/gpt-5.2"))
    }

    @Test
    fun theSamplingSettingsOfEachModelAreKeptAcrossRepositories() {
        val gpt = ModelSamplingSettings(temperature = 0.7f, seed = 42)
        val claude = ModelSamplingSettings(topK = 40, minP = 0.05f, presencePenalty = -0.5f)
        repository.saveModelSampling("openai/gpt-5.2", gpt)
        repository.saveModelSampling("anthropic/claude-sonnet-4.5", claude)

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())
        assertEquals(gpt, nextLaunch.loadModelSampling("openai/gpt-5.2"))
        assertEquals(claude, nextLaunch.loadModelSampling("anthropic/claude-sonnet-4.5"))
    }

    @Test
    fun savingAModelsSamplingSettingsReplacesOnlyThatModelAndKeepsItsReasoning() {
        repository.saveModelReasoning("openai/gpt-5.2", ModelReasoningSettings(enabled = true, effort = "high"))
        repository.saveModelSampling("openai/gpt-5.2", ModelSamplingSettings(temperature = 0.2f))
        repository.saveModelSampling("anthropic/claude-sonnet-4.5", ModelSamplingSettings(seed = 1))
        repository.saveModelSampling("openai/gpt-5.2", ModelSamplingSettings(topP = 0.9f))

        assertEquals(ModelSamplingSettings(topP = 0.9f), repository.loadModelSampling("openai/gpt-5.2"))
        assertEquals(ModelSamplingSettings(seed = 1), repository.loadModelSampling("anthropic/claude-sonnet-4.5"))
        assertEquals(
            ModelReasoningSettings(enabled = true, effort = "high"),
            repository.loadModelReasoning("openai/gpt-5.2"),
        )
    }

    @Test
    fun videoSettingsAreKeptPerModelAcrossRepositories() {
        val video = ModelVideoSettings(mapOf("duration" to "8", "generate_audio" to "false"))
        repository.saveModelVideoSettings("google/veo-3.1", video)
        repository.saveModelVideoSettings("openai/sora", ModelVideoSettings(mapOf("resolution" to "720p")))

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())

        assertEquals(video, nextLaunch.loadModelVideoSettings("google/veo-3.1"))
        assertEquals(
            ModelVideoSettings(mapOf("resolution" to "720p")),
            nextLaunch.loadModelVideoSettings("openai/sora"),
        )
        assertEquals(ModelVideoSettings(), nextLaunch.loadModelVideoSettings("openai/gpt-5.2"))
    }

    @Test
    fun imageSettingsAreEmptyByDefault() {
        assertEquals(ModelImageSettings(), repository.loadModelImageSettings("google/gemini-3-pro-image"))
    }

    @Test
    fun imageSettingsRoundTripAcrossRepositories() {
        val settings = ModelImageSettings(mapOf("aspect_ratio" to "16:9", "resolution" to "2K"))
        repository.saveModelImageSettings("google/gemini-3-pro-image", settings)

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())

        assertEquals(settings, nextLaunch.loadModelImageSettings("google/gemini-3-pro-image"))
        assertNotNull(preferences.getString("model_image_settings", null))
    }

    @Test
    fun imageSettingsAreIsolatedPerModel() {
        val gemini = ModelImageSettings(mapOf("aspect_ratio" to "16:9"))
        val flux = ModelImageSettings(mapOf("width" to "1024", "height" to "1024"))
        repository.saveModelImageSettings("google/gemini-3-pro-image", gemini)
        repository.saveModelImageSettings("black-forest-labs/flux.2", flux)

        assertEquals(gemini, repository.loadModelImageSettings("google/gemini-3-pro-image"))
        assertEquals(flux, repository.loadModelImageSettings("black-forest-labs/flux.2"))
        assertEquals(ModelImageSettings(), repository.loadModelImageSettings("openai/gpt-image-1.5"))
    }

    @Test
    fun savingImageSettingsPreservesOtherModels() {
        val flux = ModelImageSettings(mapOf("width" to "1024"))
        repository.saveModelImageSettings("google/gemini-3-pro-image", ModelImageSettings(mapOf("resolution" to "1K")))
        repository.saveModelImageSettings("black-forest-labs/flux.2", flux)

        repository.saveModelImageSettings(
            "google/gemini-3-pro-image",
            ModelImageSettings(mapOf("resolution" to "2K")),
        )

        assertEquals(
            ModelImageSettings(mapOf("resolution" to "2K")),
            repository.loadModelImageSettings("google/gemini-3-pro-image"),
        )
        assertEquals(flux, repository.loadModelImageSettings("black-forest-labs/flux.2"))
    }

    @Test
    fun audioSettingsAreEmptyByDefault() {
        assertEquals(ModelAudioSettings(), repository.loadModelAudioSettings("openai/tts-1"))
    }

    @Test
    fun audioSettingsRoundTripAcrossRepositoriesAndRemainIsolatedPerModel() {
        val speech = ModelAudioSettings(mapOf("voice" to "alloy", "speed" to "1.2"))
        val transcription = ModelAudioSettings(mapOf("response_format" to "verbose_json"))
        repository.saveModelAudioSettings("openai/tts-1", speech)
        repository.saveModelAudioSettings("openai/whisper-1", transcription)

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())

        assertEquals(speech, nextLaunch.loadModelAudioSettings("openai/tts-1"))
        assertEquals(transcription, nextLaunch.loadModelAudioSettings("openai/whisper-1"))
        assertNotNull(preferences.getString("model_audio_settings", null))

        val updated = ModelAudioSettings(mapOf("voice" to "nova"))
        nextLaunch.saveModelAudioSettings("openai/tts-1", updated)

        assertEquals(updated, repository.loadModelAudioSettings("openai/tts-1"))
        assertEquals(transcription, repository.loadModelAudioSettings("openai/whisper-1"))
    }

    @Test
    fun aModelHasNoProviderUntilOneIsPicked() {
        assertNull(repository.loadModelProvider("openai/gpt-5.2"))
    }

    @Test
    fun thePickedProviderOfEachModelIsKeptAcrossRepositories() {
        repository.saveModelProvider("openai/gpt-5.2", "azure/global")
        repository.saveModelProvider("anthropic/claude-sonnet-4.5", "anthropic")

        val nextLaunch = SettingsRepository(preferences, testSecretCipher())
        assertEquals("azure/global", nextLaunch.loadModelProvider("openai/gpt-5.2"))
        assertEquals("anthropic", nextLaunch.loadModelProvider("anthropic/claude-sonnet-4.5"))
    }

    @Test
    fun choosingAutomaticClearsTheProviderOfOnlyThatModel() {
        repository.saveModelProvider("openai/gpt-5.2", "azure/global")
        repository.saveModelProvider("anthropic/claude-sonnet-4.5", "anthropic")

        repository.saveModelProvider("openai/gpt-5.2", null)

        assertNull(repository.loadModelProvider("openai/gpt-5.2"))
        assertEquals("anthropic", repository.loadModelProvider("anthropic/claude-sonnet-4.5"))
    }

    @Test
    fun savingAModelsProviderKeepsItsSamplingSettings() {
        repository.saveModelSampling("openai/gpt-5.2", ModelSamplingSettings(temperature = 0.2f))
        repository.saveModelProvider("openai/gpt-5.2", "azure/global")

        assertEquals(ModelSamplingSettings(temperature = 0.2f), repository.loadModelSampling("openai/gpt-5.2"))
    }

    @Test
    fun theDateTimeZoneIsTheDeviceZoneUntilOneIsSaved() {
        assertNull(repository.loadDateTimeZone())
    }

    @Test
    fun theDateTimeZoneChoiceIsKeptAcrossRepositories() {
        repository.saveDateTimeZone("America/New_York")
        assertEquals("America/New_York", SettingsRepository(preferences, testSecretCipher()).loadDateTimeZone())

        repository.saveDateTimeZone(null)
        assertNull(SettingsRepository(preferences, testSecretCipher()).loadDateTimeZone())
    }

    @Test
    fun aSavedZoneThatIsNotAKnownZoneIsReadAsTheDeviceZone() {
        preferences.edit { putString("datetime_timezone", "Mars/Olympus") }

        assertNull(repository.loadDateTimeZone())
    }

    @Test
    fun savingAZoneThatIsNotKnownIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { repository.saveDateTimeZone("Mars/Olympus") }
    }

    @Test
    fun theDateTimeChoiceIsKeptAcrossRepositories() {
        repository.saveDateTimeEnabled(true)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadDateTimeEnabled())

        repository.saveDateTimeEnabled(false)
        assertFalse(SettingsRepository(preferences, testSecretCipher()).loadDateTimeEnabled())
    }

    @Test
    fun webSearchUsesExaAutoModeMediumContextAndTheDefaultLimitsUntilSaved() {
        assertEquals(WebSearchEngine.Exa, repository.loadWebSearchEngine())
        assertEquals(WebSearchMode.Auto, repository.loadWebSearchMode())
        assertEquals(WebSearchContextSize.Medium, repository.loadWebSearchContextSize())
        assertEquals(5, repository.loadWebSearchMaxSearches())
        assertEquals(5, repository.loadWebSearchMaxResults())
        assertEquals(50, repository.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun theWebSearchEngineModeContextSizeAndLimitsAreKeptAcrossRepositories() {
        repository.saveWebSearchEngine(WebSearchEngine.Parallel)
        repository.saveWebSearchMode(WebSearchMode.Advanced)
        repository.saveWebSearchContextSize(WebSearchContextSize.High)
        repository.saveWebSearchMaxSearches(3)
        repository.saveWebSearchMaxResults(12)
        repository.saveWebSearchTotalResultsLimit(75)

        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(WebSearchEngine.Parallel, next.loadWebSearchEngine())
        assertEquals(WebSearchMode.Advanced, next.loadWebSearchMode())
        assertEquals(WebSearchContextSize.High, next.loadWebSearchContextSize())
        assertEquals(3, next.loadWebSearchMaxSearches())
        assertEquals(12, next.loadWebSearchMaxResults())
        assertEquals(75, next.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun anUnknownSavedEngineFallsBackToTheDefault() {
        preferences.edit { putString("web_search_engine", "Google") }

        assertEquals(DefaultWebSearchEngine, repository.loadWebSearchEngine())
    }

    @Test
    fun legacySavedModeNamesAreReadAsApiValues() {
        val legacyModes = mapOf(
            "Instant" to WebSearchMode.Instant,
            "Fast" to WebSearchMode.Fast,
            "Auto" to WebSearchMode.Auto,
            "DeepLite" to WebSearchMode.DeepLite,
            "Deep" to WebSearchMode.Deep,
            "DeepReasoning" to WebSearchMode.DeepReasoning,
            "Turbo" to WebSearchMode.Turbo,
            "Basic" to WebSearchMode.Basic,
            "Advanced" to WebSearchMode.Advanced,
        )

        legacyModes.forEach { (name, mode) ->
            preferences.edit { putString("web_search_mode", name) }
            assertEquals(mode, repository.loadWebSearchMode())
        }
    }

    @Test
    fun anArbitrarySavedModeIsKeptForTheRuntimeCatalog() {
        val mode = WebSearchMode("ultra-deep")
        repository.saveWebSearchMode(mode)

        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(mode, next.loadWebSearchMode())
    }

    @Test
    fun anUnknownSavedContextSizeFallsBackToTheDefault() {
        preferences.edit { putString("web_search_context_size", "Huge") }

        assertEquals(DefaultWebSearchContextSize, repository.loadWebSearchContextSize())
    }

    @Test
    fun webFetchIsOffAndUsesExaUntilSaved() {
        assertFalse(repository.loadWebFetchEnabled())
        assertEquals(WebFetchEngine.Exa, repository.loadWebFetchEngine())
    }

    @Test
    fun theWebFetchChoiceAndEngineAreKeptAcrossRepositories() {
        repository.saveWebFetchEnabled(true)
        repository.saveWebFetchEngine(WebFetchEngine.OpenRouter)

        val next = SettingsRepository(preferences, testSecretCipher())
        assertTrue(next.loadWebFetchEnabled())
        assertEquals(WebFetchEngine.OpenRouter, next.loadWebFetchEngine())
    }

    @Test
    fun anUnknownSavedWebFetchEngineFallsBackToTheDefault() {
        preferences.edit { putString("web_fetch_engine", "Perplexity") }

        assertEquals(DefaultWebFetchEngine, repository.loadWebFetchEngine())
    }

    @Test
    fun theWebFetchLimitsAreTheDefaultsUntilSaved() {
        assertEquals(DefaultWebFetchMaxUses, repository.loadWebFetchMaxUses())
        assertEquals(DefaultWebFetchMaxContentTokens, repository.loadWebFetchMaxContentTokens())
    }

    @Test
    fun theWebFetchLimitsAreKeptAcrossRepositories() {
        repository.saveWebFetchMaxUses(3)
        repository.saveWebFetchMaxContentTokens(20000)

        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(3, next.loadWebFetchMaxUses())
        assertEquals(20000, next.loadWebFetchMaxContentTokens())
    }

    @Test
    fun aSavedWebFetchLimitBelowOneFallsBackToTheDefault() {
        preferences.edit {
            putInt("web_fetch_max_uses", 0)
            putInt("web_fetch_max_content_tokens", -5)
        }

        assertEquals(DefaultWebFetchMaxUses, repository.loadWebFetchMaxUses())
        assertEquals(DefaultWebFetchMaxContentTokens, repository.loadWebFetchMaxContentTokens())
    }

    @Test
    fun aWebFetchLimitBelowOneIsNotSaved() {
        assertThrows(IllegalArgumentException::class.java) { repository.saveWebFetchMaxUses(0) }
        assertThrows(IllegalArgumentException::class.java) { repository.saveWebFetchMaxContentTokens(0) }
        assertEquals(DefaultWebFetchMaxUses, repository.loadWebFetchMaxUses())
        assertEquals(DefaultWebFetchMaxContentTokens, repository.loadWebFetchMaxContentTokens())
    }

    @Test
    fun theFileParserEngineIsAutomaticUntilSaved() {
        assertEquals(DefaultFileParserEngine, repository.loadFileParserEngine())
    }

    @Test
    fun theFileParserEngineIsKeptAcrossRepositories() {
        repository.saveFileParserEngine(FileParserEngine.CloudflareAi)

        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(FileParserEngine.CloudflareAi, next.loadFileParserEngine())
    }

    @Test
    fun anUnknownSavedFileParserEngineFallsBackToAutomatic() {
        preferences.edit { putString("file_parser_engine", "pdf-text") }

        assertEquals(DefaultFileParserEngine, repository.loadFileParserEngine())
    }

    @Test
    fun aSavedMaxResultsOutsideTheAllowedRangeFallsBackToTheDefault() {
        preferences.edit { putInt("web_search_max_results", -1) }
        assertEquals(5, repository.loadWebSearchMaxResults())

        preferences.edit { putInt("web_search_max_results", MaxWebSearchResults + 1) }
        assertEquals(5, repository.loadWebSearchMaxResults())
    }

    @Test
    fun aSavedMaxSearchesBelowZeroFallsBackToTheDefault() {
        preferences.edit { putInt("web_search_max_searches", -1) }

        assertEquals(5, repository.loadWebSearchMaxSearches())
    }

    @Test
    fun aSavedTotalResultsLimitBelowZeroFallsBackToTheDefault() {
        preferences.edit { putInt("web_search_total_results_limit", -1) }

        assertEquals(50, repository.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun aMaxResultsOutsideTheAllowedRangeIsNotSaved() {
        repository.saveWebSearchMaxResults(7)

        assertThrows(IllegalArgumentException::class.java) { repository.saveWebSearchMaxResults(-1) }
        assertThrows(IllegalArgumentException::class.java) { repository.saveWebSearchMaxResults(MaxWebSearchResults + 1) }
        assertEquals(7, repository.loadWebSearchMaxResults())
    }

    @Test
    fun aNegativeMaxSearchesIsNotSaved() {
        repository.saveWebSearchMaxSearches(3)

        assertThrows(IllegalArgumentException::class.java) { repository.saveWebSearchMaxSearches(-1) }
        assertEquals(3, repository.loadWebSearchMaxSearches())
    }

    @Test
    fun aNegativeTotalResultsLimitIsNotSaved() {
        repository.saveWebSearchTotalResultsLimit(75)

        assertThrows(IllegalArgumentException::class.java) { repository.saveWebSearchTotalResultsLimit(-1) }
        assertEquals(75, repository.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun aLargeMaxSearchesCountIsSaved() {
        repository.saveWebSearchMaxSearches(Int.MAX_VALUE)

        assertEquals(Int.MAX_VALUE, repository.loadWebSearchMaxSearches())
    }

    @Test
    fun zeroLimitsAreSaved() {
        repository.saveWebSearchMaxSearches(0)
        repository.saveWebSearchMaxResults(0)
        repository.saveWebSearchTotalResultsLimit(0)

        assertEquals(0, repository.loadWebSearchMaxSearches())
        assertEquals(0, repository.loadWebSearchMaxResults())
        assertEquals(0, repository.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun theInputDraftsAndTheOpenChatAreKeptForANewRepository() {
        repository.saveInputDrafts(mapOf("chat-1" to "Hello", "" to "New chat"))
        repository.saveOpenChatId("chat-1")

        val next = SettingsRepository(preferences, testSecretCipher())
        assertEquals(mapOf("chat-1" to "Hello", "" to "New chat"), next.loadInputDrafts())
        assertEquals("chat-1", next.loadOpenChatId())
    }

    @Test
    fun noInputDraftsOrOpenChatAreLoadedBeforeAnyIsSaved() {
        assertEquals(emptyMap<String, String>(), repository.loadInputDrafts())
        assertNull(repository.loadOpenChatId())
    }

    @Test
    fun savingNoOpenChatForgetsTheOpenChat() {
        repository.saveOpenChatId("chat-1")

        repository.saveOpenChatId(null)

        assertNull(repository.loadOpenChatId())
    }
}
