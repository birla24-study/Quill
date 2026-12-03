package com.yugentech.quill.aira.chat.generalChat.service

import com.yugentech.quill.aira.chat.generalChat.payload.GeneralChatPayload

class GeneralChatService {
    suspend fun getChatResponse(payload: GeneralChatPayload): String {
        throw UnsupportedOperationException("Aira general chat will be wired to Gemini REST API in Phase 2")
    }
}