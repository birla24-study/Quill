package com.yugentech.quill.reader.viewmodel.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.database.entity.HighlightEntity
import com.yugentech.quill.domain.dictionary.DictionaryRepository
import com.yugentech.quill.reader.dictionary.EnglishWordNormalizer
import com.yugentech.quill.reader.dictionary.WordLookupState
import com.yugentech.quill.reader.settings.model.ReaderSettings
import com.yugentech.quill.reader.settings.repository.ReaderSettingsRepository
import com.yugentech.quill.reader.repository.book.ReaderBookRepository
import com.yugentech.quill.reader.sound.repository.BackgroundSoundRepository
import com.yugentech.quill.reader.repository.session.ReadingSessionRepository
import com.yugentech.quill.reader.ui.components.engine.ReaderDefaults
import com.yugentech.quill.reader.sound.model.BackgroundSound
import com.yugentech.quill.reader.settings.model.ImageTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.util.UUID
import com.yugentech.quill.reader.localization.ReaderStrings
import com.yugentech.quill.reader.R

sealed class ReaderCommand {
    object NextPage : ReaderCommand()
    object PreviousPage : ReaderCommand()
}

class ReaderViewModel(
    application: Application,
    private val readerRepository: ReaderBookRepository,
    private val sessionRepository: ReadingSessionRepository,
    private val preferencesRepository: ReaderSettingsRepository,
    private val backgroundSoundRepository: BackgroundSoundRepository,
    private val dictionaryRepository: DictionaryRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Idle)
    val uiState = _uiState.asStateFlow()

    private val _highlights = MutableStateFlow<List<HighlightEntity>>(emptyList())
    val highlights = _highlights.asStateFlow()

    val decorations = _highlights
        .map { list ->
            list.mapNotNull { entity ->
                try {
                    Locator.fromJSON(JSONObject(entity.locatorJson))?.let { locator ->
                        Decoration(
                            id = entity.id,
                            locator = locator,
                            style = Decoration.Style.Highlight(tint = entity.colorInt)
                        )
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _positions = MutableStateFlow<List<Locator>>(emptyList())
    val positions = _positions.asStateFlow()

    private val _activeSound = MutableStateFlow<BackgroundSound>(BackgroundSound.NONE)
    val activeSound = _activeSound.asStateFlow()

    private val _wordLookupState = MutableStateFlow<WordLookupState>(WordLookupState.Idle)
    val wordLookupState = _wordLookupState.asStateFlow()

    val readerPreferences = preferencesRepository.readerSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReaderSettings(ReaderDefaults.getPreferences())
    )

    val ignorePublisherPaddingBooks = preferencesRepository.ignorePublisherPaddingBooks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    private val currentBookId = MutableStateFlow<String?>(null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val bookImageSizePercent = currentBookId
        .flatMapLatest { bookId ->
            if (bookId == null) flowOf(100) else preferencesRepository.observeBookImageSizePercent(bookId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 100
        )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val bookOrnamentSizePercent = currentBookId
        .flatMapLatest { bookId ->
            if (bookId == null) flowOf(100) else preferencesRepository.observeBookOrnamentSizePercent(bookId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 100
        )

    private val _commands = Channel<ReaderCommand>(Channel.BUFFERED)
    val commands = _commands.receiveAsFlow()

    private var publication: Publication? = null
    private var saveJob: Job? = null
    private var highlightsJob: Job? = null
    private var lookupJob: Job? = null
    private var tocMap: Map<String, String> = emptyMap()

    private var sessionStartTime: Long = 0L

    fun loadBook(bookId: String, initialHref: String?, locatorJson: String? = null) {
        currentBookId.value = bookId
        viewModelScope.launch {
            _uiState.value = ReaderUiState.Idle

            withContext(Dispatchers.IO) {
                try {
                    val bookEntity = readerRepository.getBook(bookId).firstOrNull()
                    val path = bookEntity?.localFilePath
                    val totalPages = bookEntity?.totalPages ?: 0

                    if (path == null) {
                        _uiState.value = ReaderUiState.Error(ReaderStrings.get(R.string.reader_book_path_missing))
                        return@withContext
                    }

                    val file = File(path)
                    val context = getApplication<Application>()
                    val httpClient = DefaultHttpClient()
                    val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
                    val parser = DefaultPublicationParser(context, httpClient, assetRetriever, null)
                    val publicationOpener =
                        PublicationOpener(parser, emptyList(), onCreatePublication = {})

                    val asset = assetRetriever.retrieve(file)
                        .getOrElse { error -> throw Exception("Failed to retrieve asset: $error") }

                    val pub = publicationOpener.open(asset, allowUserInteraction = false)
                        .getOrElse { error -> throw Exception("Failed to open publication: $error") }

                    publication = pub
                    tocMap = flattenToc(pub.tableOfContents)

                    val targetLocator = locatorJson?.let { jsonStr ->
                        try {
                            Locator.fromJSON(JSONObject(jsonStr))
                        } catch (_: Exception) {
                            null
                        }
                    }

                    val explicitLocator = initialHref?.let { href ->
                        Url.Companion(href)?.let { url ->
                            pub.linkWithHref(url)?.let { link ->
                                pub.locatorFromLink(link)
                            }
                        }
                    }

                    val savedLocator = bookEntity.lastLocatorJson?.let { jsonStr ->
                        try {
                            Locator.fromJSON(JSONObject(jsonStr))
                        } catch (_: Exception) {
                            null
                        }
                    }

                    val finalLocator = targetLocator ?: explicitLocator ?: savedLocator

                    sessionStartTime = System.currentTimeMillis()

                    _uiState.value = ReaderUiState.Success(
                        bookId = bookId,
                        publication = pub,
                        totalPages = totalPages,
                        initialLocator = finalLocator
                    )

                    observeHighlights(bookId)

                    // Compute full position list after emitting Success so the navigator starts
                    // rendering immediately, then warm up the dictionary once I/O settles.
                    viewModelScope.launch(Dispatchers.IO) {
                        _positions.value = runCatching { pub.positions() }.getOrDefault(emptyList())
                        delay(300)
                        dictionaryRepository.warmUp()
                    }

                    // Auto-play sound if enabled
                    viewModelScope.launch {
                        val prefs = preferencesRepository.readerSettings.first()
                        if (prefs.soundEnabled && prefs.autoPlaySound && prefs.lastSelectedSound != BackgroundSound.NONE) {
                            playBackgroundSound(prefs.lastSelectedSound)
                        }
                    }

                } catch (e: Exception) {
                    _uiState.value = ReaderUiState.Error(e.message ?: ReaderStrings.get(R.string.reader_open_failed))
                }
            }
        }
    }

    private fun observeHighlights(bookId: String) {
        highlightsJob?.cancel()
        highlightsJob = viewModelScope.launch {
            readerRepository.getHighlights(bookId).collect { highlightList ->
                _highlights.value = highlightList
            }
        }
    }

    fun addHighlight(
        bookId: String,
        locatorJson: String,
        colorInt: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val newEntity = HighlightEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                locatorJson = locatorJson,
                colorInt = colorInt,
                createdAt = System.currentTimeMillis()
            )
            readerRepository.saveHighlight(newEntity)
        }
    }

    fun lookupWord(rawText: String) {
        val cleaned = EnglishWordNormalizer.cleanToken(rawText)
        if (cleaned.isEmpty()) {
            _wordLookupState.value = WordLookupState.Idle
            return
        }

        val current = _wordLookupState.value
        if (current is WordLookupState.Found && current.entry.queriedWord.equals(cleaned, ignoreCase = true)) {
            return
        }

        lookupJob?.cancel()
        _wordLookupState.value = WordLookupState.Loading(cleaned)
        lookupJob = viewModelScope.launch {
            val entry = dictionaryRepository.lookup(cleaned)
            _wordLookupState.value = if (entry != null) {
                WordLookupState.Found(entry)
            } else {
                WordLookupState.NotFound(cleaned)
            }
        }
    }

    fun clearWordLookup() {
        lookupJob?.cancel()
        _wordLookupState.value = WordLookupState.Idle
    }

    fun deleteHighlight(highlightId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            readerRepository.deleteHighlight(highlightId)
        }
    }

    fun saveProgress(bookId: String, locator: Locator) {
        saveJob?.cancel()

        saveJob = viewModelScope.launch {
            delay(2000)

            val pub = publication ?: return@launch

            val currentHref = locator.href.toString().substringBefore("#")
            val chapterIndex = pub.readingOrder
                .indexOfFirst { it.href.toString().substringBefore("#") == currentHref }
                .coerceAtLeast(0)

            val totalProgress = locator.locations.totalProgression?.toFloat() ?: 0f

            val chapterTitle = tocMap[locator.href.toString()]
                ?: pub.readingOrder.getOrNull(chapterIndex)?.title

            val locatorJson = locator.toJSON().toString()

            readerRepository.saveProgress(
                bookId = bookId,
                progress = totalProgress,
                chapterTitle = chapterTitle,
                chapterIndex = chapterIndex,
                locatorJson = locatorJson
            )
        }
    }

    fun updateEpubPreferences(newPreferences: EpubPreferences) {
        viewModelScope.launch {
            preferencesRepository.saveEpubPreferences(newPreferences)
        }
    }

    fun updateVolumeNavigation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveVolumeNavigation(enabled)
        }
    }

    fun updateNightLight(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveNightLight(enabled)
        }
    }

    fun updateAutoPlaySound(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveAutoPlaySound(enabled)
        }
    }

    fun updateImageTone(tone: ImageTone) {
        viewModelScope.launch {
            preferencesRepository.saveImageTone(tone)
        }
    }

    fun updateImageSizePercent(percent: Int) {
        viewModelScope.launch {
            preferencesRepository.saveImageSizePercent(percent)
        }
    }

    fun updateImageBorderRadiusDp(radiusDp: Int) {
        viewModelScope.launch {
            preferencesRepository.saveImageBorderRadiusDp(radiusDp)
        }
    }

    fun updateIgnorePublisherPadding(bookId: String, ignore: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setIgnorePublisherPadding(bookId, ignore)
        }
    }

    fun updateBookImageSizePercent(bookId: String, percent: Int) {
        viewModelScope.launch {
            preferencesRepository.setBookImageSizePercent(bookId, percent)
        }
    }

    fun updateBookOrnamentSizePercent(bookId: String, percent: Int) {
        viewModelScope.launch {
            preferencesRepository.setBookOrnamentSizePercent(bookId, percent)
        }
    }

    fun onVolumeUp() {
        viewModelScope.launch {
            _commands.send(ReaderCommand.PreviousPage)
        }
    }

    fun onVolumeDown() {
        viewModelScope.launch {
            _commands.send(ReaderCommand.NextPage)
        }
    }

    fun toggleBackgroundSound(sound: BackgroundSound) {
        if (_activeSound.value == sound) {
            stopBackgroundSound()
        } else {
            playBackgroundSound(sound)
        }
    }

    fun previewSound(sound: BackgroundSound) {
        viewModelScope.launch {
            preferencesRepository.saveLastSelectedSound(sound)
        }

        if (sound == BackgroundSound.NONE) {
            stopBackgroundSound()
            return
        }

        if (_activeSound.value != BackgroundSound.NONE) {
            playBackgroundSound(sound)
            return
        }

        backgroundSoundRepository.playPreview(sound, 1.0f)
    }

    /** Fades the background sound out as the reader closes, starting with its exit animation. */
    fun stopSoundOnExit() {
        backgroundSoundRepository.stop()
    }

    fun stopPreview() {
        if (_activeSound.value == BackgroundSound.NONE) {
            backgroundSoundRepository.stop()
        }
    }

    private fun playBackgroundSound(sound: BackgroundSound) {
        backgroundSoundRepository.play(sound, 1.0f)
        _activeSound.value = sound
        if (sound != BackgroundSound.NONE) {
            viewModelScope.launch {
                preferencesRepository.saveLastSelectedSound(sound)
            }
        }
    }

    private fun stopBackgroundSound() {
        backgroundSoundRepository.stop()
        _activeSound.value = BackgroundSound.NONE
    }

    // Master switch for the ambient sound feature -- it never starts real playback (that's the
    // overlay sound button's job). Turning it on previews the selected sound, same as tapping its
    // card; turning it off stops anything playing or previewing.
    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.saveSoundEnabled(enabled)
        }
        if (enabled) {
            // Older builds could persist NONE via the removed "None" card; fall back to the default.
            val lastSound = readerPreferences.value.lastSelectedSound
                .takeIf { it != BackgroundSound.NONE } ?: BackgroundSound.RAIN
            previewSound(lastSound)
        } else {
            stopBackgroundSound()
        }
    }

    fun quickToggleSound() {
        if (!readerPreferences.value.soundEnabled) return
        // Older builds could persist NONE via the removed "None" card; fall back to the default.
        val lastSound = readerPreferences.value.lastSelectedSound
            .takeIf { it != BackgroundSound.NONE } ?: BackgroundSound.RAIN
        if (_activeSound.value == BackgroundSound.NONE) {
            toggleBackgroundSound(lastSound)
        } else {
            toggleBackgroundSound(_activeSound.value)
        }
    }

    private fun flattenToc(links: List<Link>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        fun recurse(list: List<Link>) {
            for (link in list) {
                link.title?.let { title ->
                    map[link.href.toString()] = title
                }
                recurse(link.children)
            }
        }
        recurse(links)
        return map
    }

    override fun onCleared() {
        saveReadingSession()
        backgroundSoundRepository.stop()
        dictionaryRepository.release()
        super.onCleared()
        publication?.close()
    }

    private fun saveReadingSession() {
        val currentState = _uiState.value
        if (currentState is ReaderUiState.Success && sessionStartTime > 0L) {
            val endTime = System.currentTimeMillis()
            val duration = endTime - sessionStartTime

            if (duration > 10_000L) {
                CoroutineScope(Dispatchers.IO).launch {
                    sessionRepository.insertSession(
                        bookId = currentState.bookId,
                        startTime = sessionStartTime,
                        endTime = endTime
                    )
                }
            }
        }
    }
}