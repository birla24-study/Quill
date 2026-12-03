package com.yugentech.quill.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yugentech.quill.domain.ai.AiConfigProvider
import com.yugentech.quill.domain.ai.GeminiModelInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class CachedModelEntry(
    val id: String,
    val displayName: String,
    val description: String = "",
    val inputTokenLimit: Int = 0,
    val outputTokenLimit: Int = 0
)

class AiSettingsDataStore(
    private val dataStore: DataStore<Preferences>
) : AiConfigProvider {

    companion object {
        const val DEFAULT_CHAT_MODEL = "gemini-3.5-flash"
        const val DEFAULT_LITE_MODEL = "gemini-3.5-flash-lite"

        private val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        private val CHAT_MODEL_KEY = stringPreferencesKey("chat_model")
        private val LITE_MODEL_KEY = stringPreferencesKey("lite_model")
        private val AVAILABLE_MODELS_KEY = stringPreferencesKey("available_models_json")

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }

    override val apiKey: Flow<String> = dataStore.data
        .map { prefs -> prefs[GEMINI_API_KEY].orEmpty().trim() }
        .distinctUntilChanged()

    override val hasApiKey: Flow<Boolean> = apiKey
        .map { it.isNotBlank() }
        .distinctUntilChanged()

    override val chatModel: Flow<String> = dataStore.data
        .map { prefs -> prefs[CHAT_MODEL_KEY]?.takeIf { it.isNotBlank() } ?: DEFAULT_CHAT_MODEL }
        .distinctUntilChanged()

    override val liteModel: Flow<String> = dataStore.data
        .map { prefs -> prefs[LITE_MODEL_KEY]?.takeIf { it.isNotBlank() } ?: DEFAULT_LITE_MODEL }
        .distinctUntilChanged()

    val availableModels: Flow<List<GeminiModelInfo>> = dataStore.data
        .map { prefs ->
            val raw = prefs[AVAILABLE_MODELS_KEY].orEmpty()
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching {
                    json.decodeFromString<List<CachedModelEntry>>(raw).map {
                        GeminiModelInfo(
                            id = it.id,
                            displayName = it.displayName,
                            description = it.description,
                            inputTokenLimit = it.inputTokenLimit,
                            outputTokenLimit = it.outputTokenLimit
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }
        .distinctUntilChanged()

    override suspend fun currentApiKey(): String? =
        apiKey.first().takeIf { it.isNotBlank() }

    override suspend fun currentChatModel(): String =
        chatModel.first()

    override suspend fun currentLiteModel(): String =
        liteModel.first()

    suspend fun setApiKey(key: String) {
        dataStore.edit { prefs ->
            val trimmed = key.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(GEMINI_API_KEY)
                prefs.remove(AVAILABLE_MODELS_KEY)
            } else {
                prefs[GEMINI_API_KEY] = trimmed
            }
        }
    }

    suspend fun setChatModel(modelId: String) {
        dataStore.edit { prefs ->
            val trimmed = modelId.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(CHAT_MODEL_KEY)
            } else {
                prefs[CHAT_MODEL_KEY] = trimmed
            }
        }
    }

    suspend fun setLiteModel(modelId: String) {
        dataStore.edit { prefs ->
            val trimmed = modelId.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(LITE_MODEL_KEY)
            } else {
                prefs[LITE_MODEL_KEY] = trimmed
            }
        }
    }

    suspend fun saveAvailableModels(models: List<GeminiModelInfo>) {
        dataStore.edit { prefs ->
            val entries = models.map {
                CachedModelEntry(
                    id = it.id,
                    displayName = it.displayName,
                    description = it.description,
                    inputTokenLimit = it.inputTokenLimit,
                    outputTokenLimit = it.outputTokenLimit
                )
            }
            prefs[AVAILABLE_MODELS_KEY] = json.encodeToString(entries)
        }
    }

    suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.remove(GEMINI_API_KEY)
            prefs.remove(CHAT_MODEL_KEY)
            prefs.remove(LITE_MODEL_KEY)
            prefs.remove(AVAILABLE_MODELS_KEY)
        }
    }
}
