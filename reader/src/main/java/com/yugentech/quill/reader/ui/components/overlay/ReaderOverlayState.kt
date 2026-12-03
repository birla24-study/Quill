package com.yugentech.quill.reader.ui.components.overlay

data class ReaderOverlayState(
    val bookTitle: String,
    val chapterTitle: String,
    val chapterPagesLeft: Int,
    val progress: Float,
    val totalPages: Int
)