package com.yugentech.quill.reader.viewmodel.quick

data class QuickUiState(
    val isReady: Boolean = false,
    val response: String? = null,
    val imagePath: String? = null,
    val isGeneratingImage: Boolean = false,
    val isLoading: Boolean = false,
    val isStreaming: Boolean = false,
    val error: String? = null,
    val hasApiKey: Boolean = true
)