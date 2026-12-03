package com.yugentech.quill.domain.ai

import kotlinx.coroutines.flow.Flow

data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String = "",
    val inputTokenLimit: Int = 0,
    val outputTokenLimit: Int = 0
)

/**
 * Runtime AI configuration contract read by `:aira` and `:reader` without depending on `:app`.
 * All values live strictly on-device.
 */
interface AiConfigProvider {
    val apiKey: Flow<String>
    val hasApiKey: Flow<Boolean>
    val chatModel: Flow<String>
    val liteModel: Flow<String>

    suspend fun currentApiKey(): String?
    suspend fun currentChatModel(): String
    suspend fun currentLiteModel(): String
}
