package com.yugentech.quill.aira.chat.generalChat.service

import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiModels
import com.yugentech.quill.aira.chat.generalChat.payload.GeneralChatPayload
import com.yugentech.quill.aira.prompts.AiraPrompts
import com.yugentech.quill.aira.prompts.ChatHistoryMessage
import com.yugentech.quill.aira.prompts.GeneralChatPrompts
import com.yugentech.quill.domain.ai.AiConfigProvider

class GeneralChatService(
    private val geminiApiClient: GeminiApiClient,
    private val aiConfigProvider: AiConfigProvider
) {
    suspend fun getChatResponse(payload: GeneralChatPayload): String {
        val ctx = AiraPrompts.readerContextFrom(
            bookTitle = payload.bookTitle,
            bookAuthor = payload.bookAuthor,
            userName = payload.userName,
            position = payload.position
        )

        val contents = AiraPrompts.cleanHistory(payload.history) + ChatHistoryMessage(
            role = "user",
            text = GeneralChatPrompts.buildUserMessage(
                query = payload.query,
                selectedText = payload.selectedText
            )
        )

        val model = aiConfigProvider.currentChatModel()
        return geminiApiClient.generateText(
            model = model,
            contents = contents,
            systemInstruction = GeneralChatPrompts.buildSystemPrompt(ctx),
            config = GeminiModels.GENERAL_CHAT
        )
    }
}
