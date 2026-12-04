package com.yugentech.quill.domain.dictionary

enum class DictionaryContentType {
    PLAIN_TEXT,
    HTML
}

/** Result of an offline dictionary lookup for a single queried word. */
data class DictionaryEntry(
    val headword: String,
    val queriedWord: String,
    val dictionaryName: String,
    val rawContent: String,
    val contentType: DictionaryContentType
)
