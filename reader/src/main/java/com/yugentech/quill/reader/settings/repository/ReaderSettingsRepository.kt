package com.yugentech.quill.reader.settings.repository

import com.yugentech.quill.reader.sound.model.BackgroundSound
import com.yugentech.quill.reader.settings.model.ImageTone
import com.yugentech.quill.reader.settings.model.ReaderSettings
import kotlinx.coroutines.flow.Flow
import org.readium.r2.navigator.epub.EpubPreferences

interface ReaderSettingsRepository {
    val readerSettings: Flow<ReaderSettings>
    val ignorePublisherPaddingBooks: Flow<Set<String>>
    suspend fun saveEpubPreferences(preferences: EpubPreferences)
    suspend fun saveVolumeNavigation(enabled: Boolean)
    suspend fun saveNightLight(enabled: Boolean)
    suspend fun saveAutoPlaySound(enabled: Boolean)
    suspend fun saveLastSelectedSound(sound: BackgroundSound)
    suspend fun saveSoundEnabled(enabled: Boolean)
    suspend fun saveImageTone(tone: ImageTone)
    suspend fun saveImageSizePercent(percent: Int)
    suspend fun saveImageBorderRadiusDp(radiusDp: Int)
    suspend fun setIgnorePublisherPadding(bookId: String, ignore: Boolean)
    fun observeBookImageSizePercent(bookId: String): Flow<Int>
    fun observeBookOrnamentSizePercent(bookId: String): Flow<Int>
    suspend fun setBookImageSizePercent(bookId: String, percent: Int)
    suspend fun setBookOrnamentSizePercent(bookId: String, percent: Int)
}
