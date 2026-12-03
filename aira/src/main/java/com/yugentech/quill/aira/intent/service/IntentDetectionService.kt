package com.yugentech.quill.aira.intent.service

import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiModels
import com.yugentech.quill.aira.prompts.ChatHistoryMessage
import com.yugentech.quill.aira.prompts.IntentPrompts
import com.yugentech.quill.domain.ai.AiConfigProvider

class IntentDetectionService(
    private val geminiApiClient: GeminiApiClient,
    private val aiConfigProvider: AiConfigProvider
) {
    suspend fun detectIntent(
        query: String,
        bookTitle: String,
        bookAuthor: String,
        selectedText: String? = null,
        lastQuestion: String? = null,
        lastAnswer: String? = null
    ): String {
        val prompt = IntentPrompts.buildRouterPrompt(
            bookTitle = bookTitle,
            bookAuthor = bookAuthor,
            query = query,
            selectedText = selectedText?.takeIf { it.isNotBlank() },
            lastQuestion = lastQuestion?.takeIf { it.isNotBlank() },
            lastAnswer = lastAnswer?.takeIf { it.isNotBlank() }
        )

        val model = aiConfigProvider.currentLiteModel()
        return geminiApiClient.generateText(
            model = model,
            contents = listOf(ChatHistoryMessage(role = "user", text = prompt)),
            systemInstruction = null,
            config = GeminiModels.DETECT_INTENT,
            jsonOutput = true
        )
    }
}
