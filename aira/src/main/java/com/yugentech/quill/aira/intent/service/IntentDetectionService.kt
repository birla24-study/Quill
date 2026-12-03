package com.yugentech.quill.aira.intent.service

class IntentDetectionService {
    suspend fun detectIntent(
        query: String,
        bookTitle: String,
        bookAuthor: String,
        selectedText: String? = null,
        lastQuestion: String? = null,
        lastAnswer: String? = null
    ): String {
        throw UnsupportedOperationException("Aira intent detection will be wired to Gemini REST API in Phase 2")
    }
}