package com.yugentech.quill.reader.settings.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReaderDataStore(
    private val dataStore: DataStore<Preferences>
) {

    companion object {
        private val EPUB_PREFS_KEY = stringPreferencesKey("epub_prefs_json")
        private val VOLUME_NAV_KEY = booleanPreferencesKey("volume_navigation")
        private val NIGHT_LIGHT_KEY = booleanPreferencesKey("night_light")
        private val AUTO_PLAY_SOUND_KEY = booleanPreferencesKey("auto_play_sound")
        private val LAST_SELECTED_SOUND_KEY = stringPreferencesKey("last_selected_sound")
        private val SOUND_ENABLED_KEY = booleanPreferencesKey("sound_enabled")
        private val IMAGE_TONE_KEY = stringPreferencesKey("image_tone")
        private val IMAGE_SIZE_PERCENT_KEY = intPreferencesKey("image_size_percent")
        private val IMAGE_BORDER_RADIUS_DP_KEY = intPreferencesKey("image_border_radius_dp")
        private val IGNORE_PUBLISHER_PADDING_BOOKS_KEY = stringSetPreferencesKey("ignore_publisher_padding_books")
    }

    val preferencesJsonFlow: Flow<String?> = dataStore.data.map { it[EPUB_PREFS_KEY] }
    val volumeNavFlow: Flow<Boolean> = dataStore.data.map { it[VOLUME_NAV_KEY] ?: false }
    val nightLightFlow: Flow<Boolean> = dataStore.data.map { it[NIGHT_LIGHT_KEY] ?: false }
    val autoPlaySoundFlow: Flow<Boolean> = dataStore.data.map { it[AUTO_PLAY_SOUND_KEY] ?: false }
    val lastSelectedSoundFlow: Flow<String?> = dataStore.data.map { it[LAST_SELECTED_SOUND_KEY] }
    val soundEnabledFlow: Flow<Boolean> = dataStore.data.map { it[SOUND_ENABLED_KEY] ?: true }
    val imageToneFlow: Flow<String?> = dataStore.data.map { it[IMAGE_TONE_KEY] }
    val imageSizePercentFlow: Flow<Int> = dataStore.data.map { (it[IMAGE_SIZE_PERCENT_KEY] ?: 100).coerceIn(40, 100) }
    val imageBorderRadiusDpFlow: Flow<Int> = dataStore.data.map { (it[IMAGE_BORDER_RADIUS_DP_KEY] ?: 0).coerceIn(0, 32) }
    val ignorePublisherPaddingBooksFlow: Flow<Set<String>> = dataStore.data.map { it[IGNORE_PUBLISHER_PADDING_BOOKS_KEY] ?: emptySet() }

    suspend fun savePreferencesJson(jsonString: String) {
        dataStore.edit { prefs -> prefs[EPUB_PREFS_KEY] = jsonString }
    }

    suspend fun saveVolumeNav(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[VOLUME_NAV_KEY] = enabled }
    }

    suspend fun saveNightLight(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[NIGHT_LIGHT_KEY] = enabled }
    }

    suspend fun saveAutoPlaySound(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[AUTO_PLAY_SOUND_KEY] = enabled }
    }

    suspend fun saveSoundEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[SOUND_ENABLED_KEY] = enabled }
    }

    suspend fun saveLastSelectedSound(soundId: String) {
        dataStore.edit { prefs -> prefs[LAST_SELECTED_SOUND_KEY] = soundId }
    }

    suspend fun saveImageTone(tone: String) {
        dataStore.edit { prefs -> prefs[IMAGE_TONE_KEY] = tone }
    }

    suspend fun saveImageSizePercent(percent: Int) {
        dataStore.edit { prefs -> prefs[IMAGE_SIZE_PERCENT_KEY] = percent.coerceIn(40, 100) }
    }

    suspend fun saveImageBorderRadiusDp(radiusDp: Int) {
        dataStore.edit { prefs -> prefs[IMAGE_BORDER_RADIUS_DP_KEY] = radiusDp.coerceIn(0, 32) }
    }

    fun observeBookImageSizePercent(bookId: String): Flow<Int> {
        val key = intPreferencesKey("book_image_size_$bookId")
        return dataStore.data.map { (it[key] ?: 100).coerceIn(40, 100) }
    }

    fun observeBookOrnamentSizePercent(bookId: String): Flow<Int> {
        val key = intPreferencesKey("book_ornament_size_$bookId")
        return dataStore.data.map { (it[key] ?: 100).coerceIn(20, 150) }
    }

    suspend fun setBookImageSizePercent(bookId: String, percent: Int) {
        val key = intPreferencesKey("book_image_size_$bookId")
        dataStore.edit { prefs -> prefs[key] = percent.coerceIn(40, 100) }
    }

    suspend fun setBookOrnamentSizePercent(bookId: String, percent: Int) {
        val key = intPreferencesKey("book_ornament_size_$bookId")
        dataStore.edit { prefs -> prefs[key] = percent.coerceIn(20, 150) }
    }

    suspend fun setIgnorePublisherPadding(bookId: String, ignore: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[IGNORE_PUBLISHER_PADDING_BOOKS_KEY] ?: emptySet()
            prefs[IGNORE_PUBLISHER_PADDING_BOOKS_KEY] = if (ignore) current + bookId else current - bookId
        }
    }
}