package com.yugentech.quill.aira.api

import com.yugentech.quill.aira.util.AiraErrors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiApiExceptionTest {

    @Test
    fun `isContentBlocked returns true only for ContentBlocked`() {
        assertTrue(AiraErrors.isContentBlocked(GeminiApiException.ContentBlocked("SAFETY")))
        assertFalse(AiraErrors.isContentBlocked(GeminiApiException.QuotaExceeded()))
        assertFalse(AiraErrors.isContentBlocked(GeminiApiException.InvalidApiKey(401)))
        assertFalse(AiraErrors.isContentBlocked(RuntimeException("other")))
    }

    @Test
    fun `GeminiApiException types carry expected descriptive messages`() {
        val missing = GeminiApiException.MissingApiKey()
        val invalid = GeminiApiException.InvalidApiKey(401)
        val quota = GeminiApiException.QuotaExceeded()
        val maxTokens = GeminiApiException.MaxTokensEmpty()
        val noVisual = GeminiApiException.NoVisualDetail()

        assertTrue(missing.message!!.contains("not configured"))
        assertTrue(invalid.message!!.contains("401"))
        assertTrue(quota.message!!.contains("quota"))
        assertTrue(maxTokens.message!!.contains("MAX_TOKENS"))
        assertTrue(noVisual.message!!.contains("visual detail"))
    }
}
