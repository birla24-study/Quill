package com.yugentech.quill.reader.dictionary

import com.yugentech.quill.domain.dictionary.DictionaryEntry

sealed interface WordLookupState {
    data object Idle : WordLookupState
    data class Loading(val word: String) : WordLookupState
    data class Found(val entry: DictionaryEntry) : WordLookupState
    data class NotFound(val word: String) : WordLookupState
}
