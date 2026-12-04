package com.yugentech.quill.reader.dictionary

import android.content.Context
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import com.yugentech.quill.domain.dictionary.DictionaryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream

/**
 * Loads the bundled StarDict (`quill_en`) dictionary from app assets using zero-copy
 * [android.content.res.AssetFileDescriptor] random access when uncompressed, with an
 * internal-cache extraction fallback.
 */
class DictionaryRepositoryImpl(
    private val context: Context
) : DictionaryRepository {

    private val initMutex = Mutex()
    @Volatile
    private var dictionary: StarDictDictionary? = null

    override suspend fun warmUp() {
        ensureLoaded()
    }

    override suspend fun lookup(word: String): DictionaryEntry? = withContext(Dispatchers.IO) {
        val cleaned = EnglishWordNormalizer.cleanToken(word)
        if (cleaned.isEmpty()) return@withContext null

        val dict = ensureLoaded() ?: return@withContext null
        val candidates = EnglishWordNormalizer.candidateForms(cleaned)
        dict.lookup(queriedWord = cleaned, candidates = candidates)
    }

    private suspend fun ensureLoaded(): StarDictDictionary? {
        dictionary?.let { return it }
        return initMutex.withLock {
            dictionary?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                loadBundledStarDict()?.also { dictionary = it }
            }
        }
    }

    private fun loadBundledStarDict(): StarDictDictionary? {
        return try {
            val ifoText = context.assets.open("$ASSET_DIR/$BASE_NAME.ifo").bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
            val info = StarDictDictionary.parseIfo(ifoText)
            val idxBytes = context.assets.open("$ASSET_DIR/$BASE_NAME.idx").use { it.readBytes() }
            val recordStarts = StarDictDictionary.buildRecordStarts(idxBytes, info)

            val dictSource = openDictAssetSource()
            val dictReader = DictZipReader.open(dictSource, isDictZip = true)
            StarDictDictionary(
                info = info,
                idxBytes = idxBytes,
                recordStarts = recordStarts,
                dictReader = dictReader
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to load bundled StarDict dictionary")
            null
        }
    }

    private fun openDictAssetSource(): RandomAccessSource {
        val assetPath = "$ASSET_DIR/$BASE_NAME.dict.dz"
        return try {
            val afd = context.assets.openFd(assetPath)
            val stream = FileInputStream(afd.fileDescriptor)
            FileChannelSource(
                channel = stream.channel,
                baseOffset = afd.startOffset,
                totalLength = afd.length,
                closeable = java.io.Closeable {
                    runCatching { stream.close() }
                    runCatching { afd.close() }
                }
            )
        } catch (_: Exception) {
            // Fallback if the asset happened to be compressed inside the APK
            val cacheDir = File(context.cacheDir, "dictionaries").apply { mkdirs() }
            val cachedFile = File(cacheDir, "$BASE_NAME.dict.dz")
            if (!cachedFile.exists() || cachedFile.length() == 0L) {
                context.assets.open(assetPath).use { input ->
                    cachedFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            FileChannelSource.fromFile(cachedFile)
        }
    }

    companion object {
        private const val ASSET_DIR = "dictionaries"
        private const val BASE_NAME = "quill_en"
    }
}
