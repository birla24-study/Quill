package com.yugentech.quill.aira.chat.quickChat.service

import com.yugentech.quill.aira.chat.quickChat.model.QuickChatPayload

class QuickChatService {
    suspend fun getQuickChatResponse(payload: QuickChatPayload): String {
        throw UnsupportedOperationException("Aira quick chat will be wired to Gemini REST API in Phase 2")
    }
}
