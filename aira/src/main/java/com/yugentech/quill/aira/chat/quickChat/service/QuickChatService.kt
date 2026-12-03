package com.yugentech.quill.aira.chat.quickChat.service

import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiModels
import com.yugentech.quill.aira.chat.quickChat.model.QuickChatPayload
import com.yugentech.quill.aira.prompts.ChatHistoryMessage
import com.yugentech.quill.aira.prompts.QuickChatPrompts
import com.yugentech.quill.domain.ai.AiConfigProvider

class QuickChatService(
    private val geminiApiClient: GeminiApiClient,
    private val aiConfigProvider: AiConfigProvider
) {
    suspend fun getQuickChatResponse(payload: QuickChatPayload): String {
        val model = aiConfigProvider.currentLiteModel()
        return geminiApiClient.generateText(
            model = model,
            contents = listOf(
                ChatHistoryMessage(
                    role = "user",
                    text = QuickChatPrompts.buildUserMessage(payload)
                )
            ),
            systemInstruction = QuickChatPrompts.buildSystemPrompt(payload),
            config = GeminiModels.QUICK_CHAT
        )
    }
}
