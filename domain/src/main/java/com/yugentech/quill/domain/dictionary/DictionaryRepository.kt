package com.yugentech.quill.domain.dictionary

/** Offline dictionary lookup contract used by the reader. */
interface DictionaryRepository {
    suspend fun warmUp()
    suspend fun lookup(word: String): DictionaryEntry?
    fun release() {}
}
