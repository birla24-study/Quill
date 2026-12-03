package com.yugentech.quill.ui.config.ai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.ai.AiSettingsDataStore
import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiApiException
import com.yugentech.quill.domain.ai.GeminiModelInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiSetupUiState(
    val apiKeyInput: String = "",
    val savedApiKey: String = "",
    val selectedChatModel: String = AiSettingsDataStore.DEFAULT_CHAT_MODEL,
    val selectedLiteModel: String = AiSettingsDataStore.DEFAULT_LITE_MODEL,
    val availableModels: List<GeminiModelInfo> = emptyList(),
    val isFetchingModels: Boolean = false,
    val fetchError: String? = null,
    val statusMessage: String? = null
) {
    val hasSavedKey: Boolean get() = savedApiKey.isNotBlank()
    val hasUnsavedChanges: Boolean get() = apiKeyInput.trim() != savedApiKey
}

class AiSetupViewModel(
    private val aiSettingsDataStore: AiSettingsDataStore,
    private val geminiApiClient: GeminiApiClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiSetupUiState())
    val uiState: StateFlow<AiSetupUiState> = _uiState.asStateFlow()

    private var hasSeededInput = false

    init {
        viewModelScope.launch {
            combine(
                aiSettingsDataStore.apiKey,
                aiSettingsDataStore.chatModel,
                aiSettingsDataStore.liteModel,
                aiSettingsDataStore.availableModels
            ) { key, chatModel, liteModel, models ->
                Quad(key, chatModel, liteModel, models)
            }.collect { (key, chatModel, liteModel, models) ->
                _uiState.update { current ->
                    val input = if (!hasSeededInput) {
                        hasSeededInput = true
                        key
                    } else {
                        current.apiKeyInput
                    }
                    current.copy(
                        apiKeyInput = input,
                        savedApiKey = key,
                        selectedChatModel = chatModel,
                        selectedLiteModel = liteModel,
                        availableModels = models
                    )
                }
            }
        }
    }

    fun onApiKeyChanged(value: String) {
        val trimmed = value.trim()
        val shouldAutoFetch = trimmed.startsWith("AIza") &&
            trimmed.length >= 30 &&
            trimmed != _uiState.value.savedApiKey &&
            !_uiState.value.isFetchingModels

        _uiState.update {
            it.copy(
                apiKeyInput = value,
                fetchError = null,
                statusMessage = null
            )
        }

        if (shouldAutoFetch) {
            saveAndFetchModels(trimmed)
        }
    }

    fun saveAndFetchModels(explicitKey: String? = null) {
        val key = (explicitKey ?: _uiState.value.apiKeyInput).trim()
        if (key.isBlank()) {
            _uiState.update {
                it.copy(fetchError = "Please enter a Gemini API key.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFetchingModels = true,
                    fetchError = null,
                    statusMessage = null
                )
            }
            try {
                val models = geminiApiClient.fetchAvailableModels(key)
                aiSettingsDataStore.setApiKey(key)
                aiSettingsDataStore.saveAvailableModels(models)

                if (models.isNotEmpty()) {
                    val currentChat = _uiState.value.selectedChatModel
                    if (models.none { it.id == currentChat }) {
                        val preferredChat = models.firstOrNull {
                            it.id.contains("flash", ignoreCase = true) &&
                                !it.id.contains("lite", ignoreCase = true) &&
                                !it.id.contains("image", ignoreCase = true)
                        } ?: models.first()
                        aiSettingsDataStore.setChatModel(preferredChat.id)
                    }

                    val currentLite = _uiState.value.selectedLiteModel
                    if (models.none { it.id == currentLite }) {
                        val preferredLite = models.firstOrNull {
                            it.id.contains("lite", ignoreCase = true)
                        } ?: models.firstOrNull {
                            it.id.contains("flash", ignoreCase = true) &&
                                !it.id.contains("image", ignoreCase = true)
                        } ?: models.first()
                        aiSettingsDataStore.setLiteModel(preferredLite.id)
                    }
                }

                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        fetchError = null,
                        statusMessage = if (models.isEmpty()) {
                            "Key saved, but no compatible Gemini models were returned."
                        } else {
                            "${models.size} Gemini models available"
                        }
                    )
                }
            } catch (e: GeminiApiException) {
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        fetchError = e.message ?: "Failed to verify API key."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        fetchError = e.message ?: "Failed to fetch available models."
                    )
                }
            }
        }
    }

    fun selectChatModel(modelId: String) {
        viewModelScope.launch {
            aiSettingsDataStore.setChatModel(modelId)
        }
    }

    fun selectLiteModel(modelId: String) {
        viewModelScope.launch {
            aiSettingsDataStore.setLiteModel(modelId)
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            aiSettingsDataStore.clearAll()
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    fetchError = null,
                    statusMessage = null
                )
            }
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
