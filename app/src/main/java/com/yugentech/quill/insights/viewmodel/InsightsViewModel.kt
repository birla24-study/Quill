package com.yugentech.quill.insights.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.insights.engine.InsightsEngine
import com.yugentech.quill.insights.repository.InsightsRepository
import com.yugentech.quill.insights.state.InsightsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.time.ZoneId

class InsightsViewModel(
    private val insightsRepository: InsightsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InsightsUiState())
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    init {
        loadInsights()
    }

    // Everything Quill keeps about the reader, worked into one report whenever any of it changes
    private fun loadInsights() {
        combine(
            insightsRepository.getAllSessionsFlow(),
            insightsRepository.getStreakFlow(),
            insightsRepository.getAllBooksFlow(),
            insightsRepository.getAllHighlightsFlow()
        ) { sessions, streak, books, highlights ->
            InsightsEngine.analyze(
                now = System.currentTimeMillis(),
                zone = ZoneId.systemDefault(),
                sessions = sessions,
                books = books,
                highlights = highlights,
                streak = streak
            )
        }
            .flowOn(Dispatchers.Default)
            .onEach { report -> _uiState.update { InsightsUiState(report = report, isLoading = false) } }
            .catch { e ->
                Timber.e(e, "Error loading insights")
                _uiState.update { it.copy(errorMessage = e.message, isLoading = false) }
            }
            .launchIn(viewModelScope)
    }
}
