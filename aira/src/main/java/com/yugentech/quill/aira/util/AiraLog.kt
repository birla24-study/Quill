package com.yugentech.quill.aira.util

import timber.log.Timber

/**
 * Aira's logs, all under one tag so a Logcat filter of `tag:Aira` shows every question, quick
 * action and failure, from the reader's peek bar to the chat screen.
 */
object AiraLog {
    private const val TAG = "Aira"

    fun w(message: String) = Timber.tag(TAG).w(message)

    fun failure(where: String, e: Throwable) {
        Timber.tag(TAG).e(e, "$where failed: ${e.javaClass.simpleName}: ${e.message}")
    }
}
