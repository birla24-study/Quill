package com.yugentech.quill.reader.settings.repository

import com.yugentech.quill.reader.sound.model.BackgroundSound
import com.yugentech.quill.reader.settings.datastore.ReaderDataStore
import com.yugentech.quill.reader.settings.model.ImageTone
import com.yugentech.quill.reader.settings.model.ReaderSettings
import com.yugentech.quill.reader.ui.components.engine.ReaderDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.EpubPreferencesSerializer
import timber.log.Timber

class ReaderSettingsRepositoryImpl(
    private val readerDataStore: ReaderDataStore
) : ReaderSettingsRepository {

    private val serializer = EpubPreferencesSerializer()

    override val ignorePublisherPaddingBooks: Flow<Set<String>> =
        readerDataStore.ignorePublisherPaddingBooksFlow

    private val epubPreferencesFlow: Flow<EpubPreferences> =
        readerDataStore.preferencesJsonFlow
            .distinctUntilChanged()
            .map { jsonString ->
                if (jsonString != null) {
                    try {
                        serializer.deserialize(jsonString)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to parse saved EpubPreferences")
                        ReaderDefaults.getPreferences()
                    }
                } else {
                    ReaderDefaults.getPreferences()
                }
            }

    override val readerSettings: Flow<ReaderSettings> = combine<Any?, ReaderSettings>(
        epubPreferencesFlow,
        readerDataStore.volumeNavFlow,
        readerDataStore.nightLightFlow,
        readerDataStore.autoPlaySoundFlow,
        readerDataStore.lastSelectedSoundFlow,
        readerDataStore.soundEnabledFlow,
        readerDataStore.imageToneFlow,
        readerDataStore.imageSizePercentFlow,
        readerDataStore.imageBorderRadiusDpFlow
    ) { args ->
        val epub = args[0] as EpubPreferences
        val volumeNav = args[1] as Boolean
        val nightLight = args[2] as Boolean
        val autoPlay = args[3] as Boolean
        val lastSoundId = args[4] as? String
        val soundEnabled = args[5] as Boolean
        val imageToneName = args[6] as? String
        val imageSizePercent = args[7] as Int
        val imageBorderRadiusDp = args[8] as Int

        val lastSound = BackgroundSound.fromId(lastSoundId)
        val imageTone = imageToneName?.let {
            runCatching { ImageTone.valueOf(it) }.getOrNull()
        } ?: ImageTone.NONE
        ReaderSettings(
            epub = epub,
            volumeNavigation = volumeNav,
            nightLight = nightLight,
            autoPlaySound = autoPlay,
            lastSelectedSound = lastSound,
            soundEnabled = soundEnabled,
            imageTone = imageTone,
            imageSizePercent = imageSizePercent,
            imageBorderRadiusDp = imageBorderRadiusDp
        )
    }

    override suspend fun saveEpubPreferences(preferences: EpubPreferences) {
        try {
            val jsonString = serializer.serialize(preferences)
            readerDataStore.savePreferencesJson(jsonString)
        } catch (e: Exception) {
            Timber.e(e, "Failed to serialize EpubPreferences for saving")
        }
    }

    override suspend fun saveVolumeNavigation(enabled: Boolean) {
        readerDataStore.saveVolumeNav(enabled)
    }

    override suspend fun saveNightLight(enabled: Boolean) {
        readerDataStore.saveNightLight(enabled)
    }

    override suspend fun saveAutoPlaySound(enabled: Boolean) {
        readerDataStore.saveAutoPlaySound(enabled)
    }

    override suspend fun saveLastSelectedSound(sound: BackgroundSound) {
        readerDataStore.saveLastSelectedSound(sound.id)
    }

    override suspend fun saveSoundEnabled(enabled: Boolean) {
        readerDataStore.saveSoundEnabled(enabled)
    }

    override suspend fun saveImageTone(tone: ImageTone) {
        readerDataStore.saveImageTone(tone.name)
    }

    override suspend fun saveImageSizePercent(percent: Int) {
        readerDataStore.saveImageSizePercent(percent)
    }

    override suspend fun saveImageBorderRadiusDp(radiusDp: Int) {
        readerDataStore.saveImageBorderRadiusDp(radiusDp)
    }

    override suspend fun setIgnorePublisherPadding(bookId: String, ignore: Boolean) {
        readerDataStore.setIgnorePublisherPadding(bookId, ignore)
    }

    override fun observeBookImageSizePercent(bookId: String): Flow<Int> =
        readerDataStore.observeBookImageSizePercent(bookId)

    override fun observeBookOrnamentSizePercent(bookId: String): Flow<Int> =
        readerDataStore.observeBookOrnamentSizePercent(bookId)

    override suspend fun setBookImageSizePercent(bookId: String, percent: Int) {
        readerDataStore.setBookImageSizePercent(bookId, percent)
    }

    override suspend fun setBookOrnamentSizePercent(bookId: String, percent: Int) {
        readerDataStore.setBookOrnamentSizePercent(bookId, percent)
    }
}