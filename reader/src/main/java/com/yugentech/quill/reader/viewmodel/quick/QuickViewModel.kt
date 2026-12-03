package com.yugentech.quill.reader.viewmodel.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.aira.repository.AiraChatRepository
import com.yugentech.quill.reader.repository.book.ReaderBookRepository
import com.yugentech.quill.aira.chat.quickChat.prompt.QuickPrompt
import com.yugentech.quill.aira.chat.quickChat.repository.QuickChatRepository
import com.yugentech.quill.aira.response.AiraResponse
import com.yugentech.quill.aira.util.AiraLog
import com.yugentech.quill.domain.ai.AiConfigProvider
import kotlinx.coroutines.CancellationException
import com.yugentech.theme.tokens.AppConstants.EMPTY
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.yugentech.quill.reader.localization.ReaderStrings
import com.yugentech.quill.reader.R

class QuickViewModel(
    private val airaChatRepository: AiraChatRepository,
    private val quickRepository: QuickChatRepository,
    private val readerRepository: ReaderBookRepository,
    private val aiConfigProvider: AiConfigProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickUiState())
    val uiState = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            aiConfigProvider.hasApiKey.collectLatest { hasKey ->
                _uiState.update { it.copy(hasApiKey = hasKey) }
            }
        }
    }

    fun observeIndexingStatus(bookId: String) {
        viewModelScope.launch {
            readerRepository.observeIsReady(bookId).collectLatest { isIndexed ->
                _uiState.update { it.copy(isReady = isIndexed) }
            }
        }
    }

    fun ask(bookId: String, query: String) {
        if (query.isBlank() || _uiState.value.isLoading) return

        prepareForNewQuery()

        activeJob = viewModelScope.launch {
            try {
                airaChatRepository.ask(bookId, query).collect { response ->
                    handleResponseStream(response) {}
                }
            } catch (e: Exception) {
                if (e !is CancellationException) AiraLog.failure("PeekBar ask", e)
                throw e
            } finally {
                _uiState.update { it.copy(isLoading = false, isStreaming = false) }
            }
        }
    }

    fun handleQuickPrompt(bookId: String, intent: QuickPrompt) {
        if (_uiState.value.isLoading) return

        prepareForNewQuery(isGeneratingImage = intent is QuickPrompt.VisualizeThis)

        activeJob = viewModelScope.launch {
            try {
                quickRepository.ask(bookId, intent).collect { response ->
                    handleResponseStream(response) {}
                }
            } catch (e: Exception) {
                if (e !is CancellationException) AiraLog.failure("PeekBar quick action ${intent.javaClass.simpleName}", e)
                throw e
            } finally {
                _uiState.update { it.copy(isLoading = false, isStreaming = false) }
            }
        }
    }

    private fun handleResponseStream(response: AiraResponse, onFirstSuccess: () -> Unit) {
        when (response) {
            is AiraResponse.Success -> {
                onFirstSuccess()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = true,
                        response = response.text,
                        imagePath = null,
                        error = null
                    )
                }
            }

            is AiraResponse.ImageSuccess -> {
                onFirstSuccess()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = false,
                        response = null,
                        imagePath = response.imagePath,
                        error = null
                    )
                }
            }

            is AiraResponse.Error -> {
                AiraLog.w("Peek bar showed an error")
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = false,
                        error = response.message
                    )
                }
            }
        }
    }

    private fun prepareForNewQuery(isGeneratingImage: Boolean = false) {
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                isStreaming = false,
                response = EMPTY,
                imagePath = null,
                isGeneratingImage = isGeneratingImage,
                error = null
            )
        }
    }

    fun stopGeneration() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { state ->
            val stoppedMsg = if (state.response.isNullOrBlank()) {
                ReaderStrings.get(R.string.reader_stopped)
            } else state.response

            state.copy(
                isLoading = false,
                isStreaming = false,
                response = stoppedMsg
            )
        }
    }

    fun clearResponse() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(
                isLoading = false,
                isStreaming = false,
                response = null,
                imagePath = null,
                error = null
            )
        }
    }
}