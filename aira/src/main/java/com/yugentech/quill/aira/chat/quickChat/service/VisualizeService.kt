package com.yugentech.quill.aira.chat.quickChat.service

import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiModels
import com.yugentech.quill.aira.prompts.VisualizePrompts

data class VisualizeResult(
    val imageBase64: String,
    val mimeType: String
)

class VisualizeService(
    private val geminiApiClient: GeminiApiClient
) {
    suspend fun visualize(
        bookTitle: String,
        bookAuthor: String,
        passage: String
    ): VisualizeResult {
        val prompt = VisualizePrompts.buildPrompt(
            bookTitle = bookTitle,
            bookAuthor = bookAuthor,
            passage = passage
        )
        return geminiApiClient.generateImage(
            prompt = prompt,
            model = GeminiModels.IMAGE_MODEL
        )
    }
}
