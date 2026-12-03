package com.yugentech.quill.aira.util

import com.yugentech.quill.aira.R
import com.yugentech.quill.aira.api.GeminiApiException
import com.yugentech.quill.aira.localization.AiraStrings

object AiraErrors {

    fun isContentBlocked(e: Throwable): Boolean =
        e is GeminiApiException.ContentBlocked

    fun resolveMessage(e: Throwable, isImage: Boolean = false): String = when (e) {
        is GeminiApiException.MissingApiKey ->
            AiraStrings.get(R.string.airachat_missing_api_key)

        is GeminiApiException.InvalidApiKey ->
            AiraStrings.get(R.string.airachat_invalid_api_key)

        is GeminiApiException.QuotaExceeded ->
            AiraStrings.get(R.string.airachat_rate_limited)

        is GeminiApiException.ContentBlocked ->
            AiraStrings.get(R.string.airachat_blocked)

        is GeminiApiException.MaxTokensEmpty ->
            AiraStrings.get(R.string.airachat_max_tokens)

        is GeminiApiException.NoVisualDetail ->
            AiraStrings.get(R.string.airachat_image_no_detail)

        else -> AiraStrings.get(
            if (isImage) R.string.airachat_image_error else R.string.airachat_error
        )
    }
}
