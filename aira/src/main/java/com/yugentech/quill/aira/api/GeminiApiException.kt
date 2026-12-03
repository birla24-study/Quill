package com.yugentech.quill.aira.api

sealed class GeminiApiException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause) {

    class MissingApiKey : GeminiApiException(
        "Gemini API key is not configured."
    )

    class InvalidApiKey(
        statusCode: Int,
        detail: String? = null
    ) : GeminiApiException(
        detail ?: "Invalid or unauthorized Gemini API key (HTTP $statusCode)."
    )

    class QuotaExceeded(
        detail: String? = null
    ) : GeminiApiException(
        detail ?: "Gemini API rate limit or quota exceeded."
    )

    class ContentBlocked(
        val blockReason: String
    ) : GeminiApiException(
        "Gemini declined this request ($blockReason)."
    )

    class MaxTokensEmpty : GeminiApiException(
        "No text content in Gemini response (MAX_TOKENS)."
    )

    class NoVisualDetail : GeminiApiException(
        "This passage doesn't have enough visual detail to generate an image."
    )

    class HttpError(
        val statusCode: Int,
        detail: String? = null
    ) : GeminiApiException(
        detail ?: "Gemini API failed with HTTP $statusCode."
    )

    class NetworkError(
        cause: Throwable
    ) : GeminiApiException(
        "Network error communicating with Gemini API: ${cause.message ?: "unknown error"}",
        cause
    )
}
