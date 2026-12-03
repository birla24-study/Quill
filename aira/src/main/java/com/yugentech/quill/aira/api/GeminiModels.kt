package com.yugentech.quill.aira.api

enum class ThinkingLevel(val apiValue: String, val budgetTokens: Int?) {
    MINIMAL("MINIMAL", 0),
    LOW("LOW", 1024),
    MEDIUM("MEDIUM", 2048),
    HIGH("HIGH", 4096)
}

data class EndpointConfig(
    val thinkingLevel: ThinkingLevel,
    val maxOutputTokens: Int
)

object GeminiModels {
    const val DEFAULT_CHAT_MODEL = "gemini-2.5-flash"
    const val DEFAULT_LITE_MODEL = "gemini-2.5-flash-lite"
    const val IMAGE_MODEL = "gemini-2.5-flash-image"

    val BOOK_CHAT = EndpointConfig(
        thinkingLevel = ThinkingLevel.MEDIUM,
        maxOutputTokens = 8192
    )

    val GENERAL_CHAT = EndpointConfig(
        thinkingLevel = ThinkingLevel.LOW,
        maxOutputTokens = 8192
    )

    val QUICK_CHAT = EndpointConfig(
        thinkingLevel = ThinkingLevel.LOW,
        maxOutputTokens = 4096
    )

    val DETECT_INTENT = EndpointConfig(
        thinkingLevel = ThinkingLevel.MINIMAL,
        maxOutputTokens = 1024
    )
}
