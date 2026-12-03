package com.yugentech.quill.aira.chat.bookChat.service

import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.api.GeminiModels
import com.yugentech.quill.aira.chat.bookChat.payload.BookChatPayload
import com.yugentech.quill.aira.prompts.AiraPrompts
import com.yugentech.quill.aira.prompts.BookChatPrompts
import com.yugentech.quill.aira.prompts.ChatHistoryMessage
import com.yugentech.quill.domain.ai.AiConfigProvider

class BookChatService(
    private val geminiApiClient: GeminiApiClient,
    private val aiConfigProvider: AiConfigProvider
) {
    suspend fun bookChat(payload: BookChatPayload): String {
        val ctx = AiraPrompts.readerContextFrom(
            bookTitle = payload.bookTitle,
            bookAuthor = payload.bookAuthor,
            userName = payload.userName,
            position = payload.position
        )

        val contents = AiraPrompts.cleanHistory(payload.history) + ChatHistoryMessage(
            role = "user",
            text = BookChatPrompts.buildUserMessage(
                context = payload.context,
                query = payload.query,
                selectedText = payload.selectedText
            )
        )

        val model = aiConfigProvider.currentChatModel()
        return geminiApiClient.generateText(
            model = model,
            contents = contents,
            systemInstruction = BookChatPrompts.buildSystemPrompt(ctx, payload.queryIntent),
            config = GeminiModels.BOOK_CHAT
        )
    }
}
