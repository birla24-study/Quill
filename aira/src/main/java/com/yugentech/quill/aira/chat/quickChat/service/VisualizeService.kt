package com.yugentech.quill.aira.chat.quickChat.service

data class VisualizeResult(
    val imageBase64: String,
    val mimeType: String
)

class VisualizeService {
    suspend fun visualize(
        bookTitle: String,
        bookAuthor: String,
        passage: String
    ): VisualizeResult {
        throw UnsupportedOperationException("Aira visualize will be wired to Gemini REST API in Phase 2")
    }
}
