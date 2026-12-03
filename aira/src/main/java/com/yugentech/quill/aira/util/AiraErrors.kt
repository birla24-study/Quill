package com.yugentech.quill.aira.util

object AiraErrors {
    /**
     * Whether Gemini's safety filters refused the request.
     * Phase 2 will inspect the Gemini REST response directly.
     */
    fun isContentBlocked(e: Throwable): Boolean = false
}
