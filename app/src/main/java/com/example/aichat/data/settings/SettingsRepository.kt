package com.example.aichat.data.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.time.ZoneId

const val MinChatMemory = 1
const val MaxChatMemory = 100

/**
 * Saved app settings, in a private preferences file. The OpenRouter key is encrypted with [cipher] before it is
 * stored. Favorite and recent model ids are stored in order, newest first. The selected model is stored with its
 * name, so the main screen can show it without loading the catalog.
 */
class SettingsRepository(
    private val preferences: SharedPreferences,
    private val cipher: SecretCipher = SecretCipher.androidKeystore(),
) {
    /**
     * Returns the saved key, or "" when none is saved. A stored value that cannot be decrypted also gives "", for
     * example after a restore to another device, where the Keystore key is not restored. The value is kept, and the
     * next save replaces it.
     */
    fun loadOpenRouterKey(): String {
        migratePlaintextKey()
        val stored = preferences.getString(KeyEncryptedOpenRouterKey, null) ?: return ""
        return try {
            cipher.decrypt(stored)
        } catch (error: GeneralSecurityException) {
            ""
        } catch (error: IllegalArgumentException) {
            ""
        } catch (error: ProviderException) {
            ""
        }
    }

    /**
     * Encrypts and saves [key]. An empty key removes the saved one. A plain-text copy from earlier builds is removed
     * too, so it cannot come back on the next load.
     */
    fun saveOpenRouterKey(key: String) {
        preferences.edit {
            remove(KeyPlainOpenRouterKey)
            if (key.isEmpty()) {
                remove(KeyEncryptedOpenRouterKey)
            } else {
                putString(KeyEncryptedOpenRouterKey, cipher.encrypt(key))
            }
        }
    }

    /** Earlier builds stored the key as typed. Moves it into encrypted storage the first time it is read. */
    private fun migratePlaintextKey() {
        val plainKey = preferences.getString(KeyPlainOpenRouterKey, null) ?: return
        saveOpenRouterKey(plainKey)
    }

    /**
     * Returns the favorite model ids for [output] models. Transcription models keep their own list, so they do not
     * show up among the chat models.
     */
    fun loadFavoriteModelIds(output: OutputModality = OutputModality.All): List<String> =
        loadList(favoriteKey(output), String.serializer())

    fun saveFavoriteModelIds(ids: List<String>, output: OutputModality = OutputModality.All) {
        saveList(favoriteKey(output), ids, String.serializer())
    }

    /** Returns the recent model ids for [output] models. Like favorites, each output keeps its own list. */
    fun loadRecentModelIds(output: OutputModality = OutputModality.All): List<String> =
        loadList(recentKey(output), String.serializer())

    fun saveRecentModelIds(ids: List<String>, output: OutputModality = OutputModality.All) {
        saveList(recentKey(output), ids, String.serializer())
    }

    private fun favoriteKey(output: OutputModality): String = when (output) {
        OutputModality.All -> KeyFavoriteModelIds
        OutputModality.Transcription -> KeyFavoriteTranscriptionModelIds
        OutputModality.Speech -> KeyFavoriteSpeechModelIds
        OutputModality.Video -> KeyFavoriteVideoModelIds
        OutputModality.Image -> KeyFavoriteImageModelIds
    }

    private fun recentKey(output: OutputModality): String = when (output) {
        OutputModality.All -> KeyRecentModelIds
        OutputModality.Transcription -> KeyRecentTranscriptionModelIds
        OutputModality.Speech -> KeyRecentSpeechModelIds
        OutputModality.Video -> KeyRecentVideoModelIds
        OutputModality.Image -> KeyRecentImageModelIds
    }

    /** Returns the model the user selected, or null when none is selected. */
    fun loadSelectedModel(): OpenRouterModel? = loadList(KeySelectedModel, OpenRouterModel.serializer()).firstOrNull()

    /** Saves [model] as the selected model, or clears the selection when [model] is null. */
    fun saveSelectedModel(model: OpenRouterModel?) {
        saveList(KeySelectedModel, listOfNotNull(model), OpenRouterModel.serializer())
    }

    /**
     * Returns whether the saved selection was taken from the catalog, so it lists its reasoning. A selection saved by an
     * earlier build was not, and is read from the catalog again.
     */
    fun loadSelectedModelFromCatalog(): Boolean = preferences.getBoolean(KeySelectedModelFromCatalog, false)

    fun saveSelectedModelFromCatalog(fromCatalog: Boolean) {
        preferences.edit { putBoolean(KeySelectedModelFromCatalog, fromCatalog) }
    }

    /** Returns the model chosen for audio input, or null when none is chosen. */
    fun loadAudioModel(): OpenRouterModel? = loadList(KeyAudioModel, OpenRouterModel.serializer()).firstOrNull()

    fun saveAudioModel(model: OpenRouterModel) {
        saveList(KeyAudioModel, listOf(model), OpenRouterModel.serializer())
    }

    /** Returns whether web search is on. It is off until the user turns it on. */
    fun loadWebSearchEnabled(): Boolean = preferences.getBoolean(KeyWebSearchEnabled, false)

    fun saveWebSearchEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyWebSearchEnabled, enabled) }
    }

    /** Returns the engine web search uses, or [DefaultWebSearchEngine] when none is saved or the saved name is unknown. */
    fun loadWebSearchEngine(): WebSearchEngine {
        val name = preferences.getString(KeyWebSearchEngine, null)
        return WebSearchEngine.entries.firstOrNull { it.name == name } ?: DefaultWebSearchEngine
    }

    fun saveWebSearchEngine(engine: WebSearchEngine) {
        preferences.edit { putString(KeyWebSearchEngine, engine.name) }
    }

    fun loadWebSearchMode(): WebSearchMode {
        val value = preferences.getString(KeyWebSearchMode, null)
        return WebSearchMode.fromStorage(value) ?: DefaultWebSearchMode
    }

    fun saveWebSearchMode(mode: WebSearchMode) {
        preferences.edit { putString(KeyWebSearchMode, mode.apiValue) }
    }

    fun loadWebSearchContextSize(): WebSearchContextSize {
        val name = preferences.getString(KeyWebSearchContextSize, null)
        return WebSearchContextSize.entries.firstOrNull { it.name == name } ?: DefaultWebSearchContextSize
    }

    fun saveWebSearchContextSize(contextSize: WebSearchContextSize) {
        preferences.edit { putString(KeyWebSearchContextSize, contextSize.name) }
    }

    /** Returns whether web fetch is on. It is off until the user turns it on. */
    fun loadWebFetchEnabled(): Boolean = preferences.getBoolean(KeyWebFetchEnabled, false)

    fun saveWebFetchEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyWebFetchEnabled, enabled) }
    }

    /** Returns the engine web fetch uses, or [DefaultWebFetchEngine] when none is saved or the saved name is unknown. */
    fun loadWebFetchEngine(): WebFetchEngine {
        val name = preferences.getString(KeyWebFetchEngine, null)
        return WebFetchEngine.entries.firstOrNull { it.name == name } ?: DefaultWebFetchEngine
    }

    fun saveWebFetchEngine(engine: WebFetchEngine) {
        preferences.edit { putString(KeyWebFetchEngine, engine.name) }
    }

    /** Returns how many fetches one request may make. A saved value below 1 is replaced by [DefaultWebFetchMaxUses]. */
    fun loadWebFetchMaxUses(): Int {
        val saved = preferences.getInt(KeyWebFetchMaxUses, DefaultWebFetchMaxUses)
        return if (saved >= 1) saved else DefaultWebFetchMaxUses
    }

    /** Saves [count] fetches per request. Throws [IllegalArgumentException] when it is below 1. */
    fun saveWebFetchMaxUses(count: Int) {
        require(count >= 1) { "Web fetches per request must be at least 1" }
        preferences.edit { putInt(KeyWebFetchMaxUses, count) }
    }

    /**
     * Returns the longest content one fetch returns, in approximate tokens. A saved value below 1 is replaced by
     * [DefaultWebFetchMaxContentTokens].
     */
    fun loadWebFetchMaxContentTokens(): Int {
        val saved = preferences.getInt(KeyWebFetchMaxContentTokens, DefaultWebFetchMaxContentTokens)
        return if (saved >= 1) saved else DefaultWebFetchMaxContentTokens
    }

    /** Saves [count] as the longest content one fetch returns. Throws [IllegalArgumentException] when it is below 1. */
    fun saveWebFetchMaxContentTokens(count: Int) {
        require(count >= 1) { "Web fetch content tokens must be at least 1" }
        preferences.edit { putInt(KeyWebFetchMaxContentTokens, count) }
    }

    /** Returns the engine that reads PDFs, or [DefaultFileParserEngine] when none is saved or the saved name is unknown. */
    fun loadFileParserEngine(): FileParserEngine {
        val name = preferences.getString(KeyFileParserEngine, null)
        return FileParserEngine.entries.firstOrNull { it.name == name } ?: DefaultFileParserEngine
    }

    fun saveFileParserEngine(engine: FileParserEngine) {
        preferences.edit { putString(KeyFileParserEngine, engine.name) }
    }

    /**
     * Returns how many results each search asks for. A saved value outside [MinWebSearchResults] to
     * [MaxWebSearchResults] is replaced by [DefaultWebSearchMaxResults].
     */
    fun loadWebSearchMaxResults(): Int {
        val saved = preferences.getInt(KeyWebSearchMaxResults, DefaultWebSearchMaxResults)
        return if (saved in MinWebSearchResults..MaxWebSearchResults) saved else DefaultWebSearchMaxResults
    }

    /** Saves [count] results per search. Throws [IllegalArgumentException] when it is outside the allowed range. */
    fun saveWebSearchMaxResults(count: Int) {
        require(count in MinWebSearchResults..MaxWebSearchResults) {
            "Web search results must be $MinWebSearchResults to $MaxWebSearchResults"
        }
        preferences.edit { putInt(KeyWebSearchMaxResults, count) }
    }

    fun loadWebSearchMaxSearches(): Int {
        val saved = preferences.getInt(KeyWebSearchMaxSearches, DefaultWebSearchMaxSearches)
        return if (saved >= MinWebSearchMaxSearches) saved else DefaultWebSearchMaxSearches
    }

    fun saveWebSearchMaxSearches(count: Int) {
        require(count >= MinWebSearchMaxSearches) {
            "Web search max searches must be at least $MinWebSearchMaxSearches"
        }
        preferences.edit { putInt(KeyWebSearchMaxSearches, count) }
    }

    fun loadWebSearchTotalResultsLimit(): Int {
        val saved = preferences.getInt(KeyWebSearchTotalResultsLimit, DefaultWebSearchTotalResultsLimit)
        return if (saved >= MinWebSearchTotalResultsLimit) saved else DefaultWebSearchTotalResultsLimit
    }

    fun saveWebSearchTotalResultsLimit(count: Int) {
        require(count >= MinWebSearchTotalResultsLimit) {
            "Web search total results must be at least $MinWebSearchTotalResultsLimit"
        }
        preferences.edit { putInt(KeyWebSearchTotalResultsLimit, count) }
    }

    /** Returns whether the shell server tool is on. It is off until the user turns it on. */
    fun loadShellEnabled(): Boolean = preferences.getBoolean(KeyShellEnabled, false)

    fun saveShellEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyShellEnabled, enabled) }
    }

    fun loadChatMemory(): Int? {
        val saved = preferences.getInt(KeyChatMemory, 0)
        return saved.takeIf { it in MinChatMemory..MaxChatMemory }
    }

    fun saveChatMemory(count: Int?) {
        if (count == null) {
            preferences.edit { remove(KeyChatMemory) }
        } else {
            require(count in MinChatMemory..MaxChatMemory) {
                "Chat memory must be $MinChatMemory to $MaxChatMemory or null"
            }
            preferences.edit { putInt(KeyChatMemory, count) }
        }
    }

    /** Returns whether the date and time server tool is on. It is off until the user turns it on. */
    fun loadDateTimeEnabled(): Boolean = preferences.getBoolean(KeyDateTimeEnabled, false)

    fun saveDateTimeEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyDateTimeEnabled, enabled) }
    }

    /** Returns whether requests are limited to providers with zero data retention. It is off until the user turns it on. */
    fun loadZeroDataRetentionEnabled(): Boolean = preferences.getBoolean(KeyZeroDataRetentionEnabled, false)

    fun saveZeroDataRetentionEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyZeroDataRetentionEnabled, enabled) }
    }

    /** Returns whether replies stream in as they are written. It is on until the user turns it off. */
    fun loadStreamingEnabled(): Boolean = preferences.getBoolean(KeyStreamingEnabled, true)

    fun saveStreamingEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(KeyStreamingEnabled, enabled) }
    }

    /**
     * Returns the reasoning settings saved for the model [modelId] the last time it was used, or null when none are
     * saved yet.
     */
    fun loadModelReasoning(modelId: String): ModelReasoningSettings? =
        loadMap(KeyModelReasoning, ModelReasoningSettings.serializer())[modelId]

    /** Saves [settings] for the model [modelId]. The settings of the other models are kept. */
    fun saveModelReasoning(modelId: String, settings: ModelReasoningSettings) {
        saveModelEntry(KeyModelReasoning, modelId, settings, ModelReasoningSettings.serializer())
    }

    /**
     * Returns the sampling settings saved for the model [modelId] the last time it was used, or null when none are
     * saved yet.
     */
    fun loadModelSampling(modelId: String): ModelSamplingSettings? =
        loadMap(KeyModelSampling, ModelSamplingSettings.serializer())[modelId]

    /** Saves [settings] as the sampling settings of the model [modelId]. The settings of the other models are kept. */
    fun saveModelSampling(modelId: String, settings: ModelSamplingSettings) {
        saveModelEntry(KeyModelSampling, modelId, settings, ModelSamplingSettings.serializer())
    }

    fun loadModelVideoSettings(modelId: String): ModelVideoSettings =
        loadMap(KeyModelVideoSettings, ModelVideoSettings.serializer())[modelId] ?: ModelVideoSettings()

    fun saveModelVideoSettings(modelId: String, settings: ModelVideoSettings) {
        saveModelEntry(KeyModelVideoSettings, modelId, settings, ModelVideoSettings.serializer())
    }

    fun loadModelImageSettings(modelId: String): ModelImageSettings =
        loadMap(KeyModelImageSettings, ModelImageSettings.serializer())[modelId] ?: ModelImageSettings()

    fun saveModelImageSettings(modelId: String, settings: ModelImageSettings) {
        saveModelEntry(KeyModelImageSettings, modelId, settings, ModelImageSettings.serializer())
    }

    fun loadModelAudioSettings(modelId: String): ModelAudioSettings =
        loadMap(KeyModelAudioSettings, ModelAudioSettings.serializer())[modelId] ?: ModelAudioSettings()

    fun saveModelAudioSettings(modelId: String, settings: ModelAudioSettings) {
        saveModelEntry(KeyModelAudioSettings, modelId, settings, ModelAudioSettings.serializer())
    }

    /**
     * Returns the provider tag picked for the model [modelId], or null when none is picked, so OpenRouter chooses the
     * provider. The tag is kept even when the model no longer lists that provider.
     */
    fun loadModelProvider(modelId: String): String? =
        loadMap(KeyModelProvider, String.serializer().nullable)[modelId]

    /**
     * Saves [tag] as the provider of the model [modelId], or null to let OpenRouter choose. The providers of the other
     * models are kept.
     */
    fun saveModelProvider(modelId: String, tag: String?) {
        saveModelEntry(KeyModelProvider, modelId, tag, String.serializer().nullable)
    }

    /**
     * Returns the map stored under [key], or an empty map when none is stored or it cannot be read.
     */
    private fun <T> loadMap(key: String, valueSerializer: KSerializer<T>): Map<String, T> {
        val stored = preferences.getString(key, null) ?: return emptyMap()
        return try {
            Json.decodeFromString(MapSerializer(String.serializer(), valueSerializer), stored)
        } catch (error: SerializationException) {
            emptyMap()
        }
    }

    /** Stores [map] under [key], replacing the map stored before. */
    private fun <T> saveMap(key: String, map: Map<String, T>, valueSerializer: KSerializer<T>) {
        preferences.edit {
            putString(key, Json.encodeToString(MapSerializer(String.serializer(), valueSerializer), map))
        }
    }

    /** Saves [value] under [key] for the model [modelId]. The values of the other models are kept. */
    private fun <T> saveModelEntry(key: String, modelId: String, value: T, valueSerializer: KSerializer<T>) {
        saveMap(key, loadMap(key, valueSerializer) + (modelId to value), valueSerializer)
    }

    /**
     * Returns the text typed in the input bar of each chat, keyed by chat id. The text is kept after the app restarts,
     * so the input bar shows it again.
     */
    fun loadInputDrafts(): Map<String, String> = loadMap(KeyInputDrafts, String.serializer())

    /** Saves the text of the input bar of each chat, replacing the drafts saved before. */
    fun saveInputDrafts(drafts: Map<String, String>) {
        saveMap(KeyInputDrafts, drafts, String.serializer())
    }

    /** Returns the id of the chat that was open when the app last closed, or null when a new chat was open. */
    fun loadOpenChatId(): String? = preferences.getString(KeyOpenChatId, null)

    /** Saves [id] as the chat that is open, or null when a new chat is open. */
    fun saveOpenChatId(id: String?) {
        preferences.edit {
            if (id == null) remove(KeyOpenChatId) else putString(KeyOpenChatId, id)
        }
    }

    /**
     * Returns the time zone the date and time tool uses, or null for the device's zone. A stored zone that is no longer
     * a known zone id is treated as the device's zone.
     */
    fun loadDateTimeZone(): String? =
        preferences.getString(KeyDateTimeZone, null)?.takeIf { it in ZoneId.getAvailableZoneIds() }

    /** Saves [zone] as the time zone of the date and time tool, or the device's zone when it is null. */
    fun saveDateTimeZone(zone: String?) {
        if (zone == null) {
            preferences.edit { remove(KeyDateTimeZone) }
            return
        }
        require(zone in ZoneId.getAvailableZoneIds()) { "Unknown time zone: $zone" }
        preferences.edit { putString(KeyDateTimeZone, zone) }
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
        private const val KeyPlainOpenRouterKey = "openrouter_key"
        private const val KeyEncryptedOpenRouterKey = "openrouter_key_encrypted"
        private const val KeyFavoriteModelIds = "favorite_model_ids"
        private const val KeyRecentModelIds = "recent_model_ids"
        private const val KeyFavoriteTranscriptionModelIds = "favorite_transcription_model_ids"
        private const val KeyRecentTranscriptionModelIds = "recent_transcription_model_ids"
        private const val KeyFavoriteSpeechModelIds = "favorite_speech_model_ids"
        private const val KeyRecentSpeechModelIds = "recent_speech_model_ids"
        private const val KeyFavoriteVideoModelIds = "favorite_video_model_ids"
        private const val KeyRecentVideoModelIds = "recent_video_model_ids"
        private const val KeyFavoriteImageModelIds = "favorite_image_model_ids"
        private const val KeyRecentImageModelIds = "recent_image_model_ids"
        // Stored as a list that holds at most one model. The key is unchanged, so a saved selection is kept after
        // an update. A list saved by an earlier build loads its first model.
        private const val KeySelectedModel = "selected_models"
        private const val KeySelectedModelFromCatalog = "selected_model_from_catalog"
        private const val KeyAudioModel = "audio_model"
        private const val KeyWebSearchEnabled = "web_search_enabled"
        private const val KeyWebSearchEngine = "web_search_engine"
        private const val KeyWebSearchMode = "web_search_mode"
        private const val KeyWebSearchContextSize = "web_search_context_size"
        private const val KeyWebSearchMaxSearches = "web_search_max_searches"
        private const val KeyWebSearchMaxResults = "web_search_max_results"
        private const val KeyWebSearchTotalResultsLimit = "web_search_total_results_limit"
        private const val KeyWebFetchEnabled = "web_fetch_enabled"
        private const val KeyWebFetchEngine = "web_fetch_engine"
        private const val KeyWebFetchMaxUses = "web_fetch_max_uses"
        private const val KeyWebFetchMaxContentTokens = "web_fetch_max_content_tokens"
        private const val KeyFileParserEngine = "file_parser_engine"
        private const val KeyShellEnabled = "shell_enabled"
        private const val KeyChatMemory = "chat_memory"
        private const val KeyDateTimeEnabled = "datetime_enabled"
        private const val KeyDateTimeZone = "datetime_timezone"
        private const val KeyZeroDataRetentionEnabled = "zero_data_retention_enabled"
        private const val KeyStreamingEnabled = "streaming_enabled"
        // Map each model id to its reasoning, sampling, and provider settings, so a model keeps the settings it was
        // last used with.
        private const val KeyModelReasoning = "model_reasoning"
        private const val KeyModelSampling = "model_sampling"
        private const val KeyModelVideoSettings = "model_video_settings"
        private const val KeyModelImageSettings = "model_image_settings"
        private const val KeyModelAudioSettings = "model_audio_settings"
        private const val KeyModelProvider = "model_provider"
        private const val KeyInputDrafts = "input_drafts"
        private const val KeyOpenChatId = "open_chat_id"
    }
}

/**
 * The reasoning settings of one model: whether reasoning is on, and the effort picked for it. A null [effort] means
 * none was picked, so the model's default effort is used.
 */
@Serializable
data class ModelReasoningSettings(
    val enabled: Boolean,
    val effort: String? = null,
)

@Serializable
data class ModelVideoSettings(
    val values: Map<String, String> = emptyMap(),
)

@Serializable
data class ModelImageSettings(
    val values: Map<String, String> = emptyMap(),
)

@Serializable
data class ModelAudioSettings(
    val values: Map<String, String> = emptyMap(),
)

/**
 * The sampling settings of one model. Each value is sent with the request, and a null value is left out, so the
 * provider applies its own default. [seed] makes the sampled replies repeatable when a request sends it.
 */
@Serializable
data class ModelSamplingSettings(
    val temperature: Float? = null,
    val topP: Float? = null,
    val topK: Int? = null,
    val minP: Float? = null,
    val topA: Float? = null,
    val frequencyPenalty: Float? = null,
    val presencePenalty: Float? = null,
    val repetitionPenalty: Float? = null,
    val seed: Int? = null,
)
