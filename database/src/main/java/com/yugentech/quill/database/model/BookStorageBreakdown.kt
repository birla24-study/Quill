package com.yugentech.quill.database.model

data class BookStorageBreakdown(
    val bookId: String,
    val fileSizeBytes: Long
) {
    val totalBytes: Long
        get() = fileSizeBytes
}