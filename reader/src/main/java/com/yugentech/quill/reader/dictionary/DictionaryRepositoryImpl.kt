package com.yugentech.quill.reader.dictionary

import android.content.Context
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import com.yugentech.quill.domain.dictionary.DictionaryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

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

    private val entryCache = object : LinkedHashMap<String, DictionaryEntry>(ENTRY_CACHE_SIZE + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DictionaryEntry>): Boolean {
            return size > ENTRY_CACHE_SIZE
        }
    }

    override suspend fun warmUp() {
        ensureLoaded()
    }

    override suspend fun lookup(word: String): DictionaryEntry? = withContext(Dispatchers.IO) {
        val cleaned = EnglishWordNormalizer.cleanToken(word)
        if (cleaned.isEmpty()) return@withContext null

        val cacheKey = cleaned.lowercase()
        synchronized(entryCache) {
            entryCache[cacheKey]?.let { return@withContext it }
        }

        val dict = ensureLoaded() ?: return@withContext null
        val candidates = EnglishWordNormalizer.candidateForms(cleaned)
        val entry = runCatching {
            dict.lookup(queriedWord = cleaned, candidates = candidates)
        }.getOrNull()

        if (entry != null) {
            synchronized(entryCache) {
                entryCache[cacheKey] = entry
            }
        }
        entry
    }

    override fun release() {
        val toClose = dictionary
        dictionary = null
        synchronized(entryCache) {
            entryCache.clear()
        }
        runCatching { toClose?.close() }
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
            val (idxBuffer, idxCloseable) = openIdxBuffer()
            val recordStarts = StarDictDictionary.buildRecordStarts(idxBuffer, info)

            val dictSource = openDictAssetSource()
            val dictReader = DictZipReader.open(dictSource, isDictZip = true)
            StarDictDictionary(
                info = info,
                idxBuffer = idxBuffer,
                recordStarts = recordStarts,
                dictReader = dictReader,
                idxCloseable = idxCloseable
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to load bundled StarDict dictionary")
            null
        }
    }

    private fun openIdxBuffer(): Pair<ByteBuffer, Closeable?> {
        val assetPath = "$ASSET_DIR/$BASE_NAME.idx"
        return try {
            val afd = context.assets.openFd(assetPath)
            val stream = FileInputStream(afd.fileDescriptor)
            val mapped = stream.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.length)
            val closeable = Closeable {
                runCatching { stream.close() }
                runCatching { afd.close() }
            }
            mapped to closeable
        } catch (_: Exception) {
            val bytes = context.assets.open(assetPath).use { it.readBytes() }
            ByteBuffer.wrap(bytes) to null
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
        private const val ENTRY_CACHE_SIZE = 32
    }
}
