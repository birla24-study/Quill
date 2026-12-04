package com.yugentech.quill.reader.dictionary

import com.yugentech.quill.domain.dictionary.DictionaryContentType
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class StarDictInfo(
    val bookName: String,
    val wordCount: Int,
    val idxOffsetBits: Int,
    val sameTypeSequence: String
)

/**
 * Memory-compact StarDict dictionary reader.
 *
 * Reads directly from a [ByteBuffer] (backed by a read-only `mmap` in production or a
 * `ByteArray` in tests) and an integer table of record start offsets rather than allocating
 * hundreds of thousands of `String` objects on startup.
 */
class StarDictDictionary(
    val info: StarDictInfo,
    idxBuffer: ByteBuffer,
    private val recordStarts: IntArray,
    private val dictReader: DictZipReader,
    private val idxCloseable: Closeable? = null
) : Closeable {

    constructor(
        info: StarDictInfo,
        idxBytes: ByteArray,
        recordStarts: IntArray,
        dictReader: DictZipReader
    ) : this(
        info = info,
        idxBuffer = ByteBuffer.wrap(idxBytes),
        recordStarts = recordStarts,
        dictReader = dictReader,
        idxCloseable = null
    )

    private val idxBuf: ByteBuffer = idxBuffer.duplicate().order(ByteOrder.BIG_ENDIAN)
    private val idxLimit: Int = idxBuf.limit()
    private val is64BitOffsets = info.idxOffsetBits == 64
    private val pointerBytes = if (is64BitOffsets) 12 else 8

    fun lookup(queriedWord: String, candidates: List<String>): DictionaryEntry? {
        for (candidate in candidates) {
            val match = findExactOrIgnoreCase(candidate)
            if (match != null) {
                val rawBytes = dictReader.readBytes(match.dataOffset, match.dataLength)
                val (content, type) = decodePayload(rawBytes)
                if (content.isNotBlank()) {
                    return DictionaryEntry(
                        headword = match.headword,
                        queriedWord = queriedWord,
                        dictionaryName = info.bookName,
                        rawContent = content,
                        contentType = type
                    )
                }
            }
        }
        return null
    }

    private data class MatchedRecord(
        val headword: String,
        val dataOffset: Long,
        val dataLength: Int
    )

    private fun findExactOrIgnoreCase(target: String): MatchedRecord? {
        if (recordStarts.isEmpty()) return null
        val targetLowerBytes = target.lowercase().toByteArray(Charsets.UTF_8)

        // Binary search for the first record >= target (ASCII case-insensitive)
        var low = 0
        var high = recordStarts.size - 1
        var firstMatch = -1

        while (low <= high) {
            val mid = (low + high) ushr 1
            val wordStart = recordStarts[mid]
            val wordEnd = findNullByte(wordStart)
            val cmp = compareAsciiLower(idxBuf, wordStart, wordEnd, targetLowerBytes)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> {
                    firstMatch = mid
                    high = mid - 1
                }
            }
        }

        if (firstMatch < 0) return null

        // Scan matching case-insensitive bucket (usually 1-2 entries) and prefer exact case match
        var chosenIndex = firstMatch
        var idx = firstMatch
        while (idx < recordStarts.size) {
            val start = recordStarts[idx]
            val end = findNullByte(start)
            if (compareAsciiLower(idxBuf, start, end, targetLowerBytes) != 0) break
            val headword = readUtf8String(start, end)
            if (headword == target) {
                chosenIndex = idx
                break
            }
            idx++
        }

        val recStart = recordStarts[chosenIndex]
        val nulPos = findNullByte(recStart)
        val headword = readUtf8String(recStart, nulPos)
        val dataOffset = if (is64BitOffsets) {
            idxBuf.getLong(nulPos + 1)
        } else {
            idxBuf.getInt(nulPos + 1).toLong() and 0xFFFFFFFFL
        }
        val dataLength = idxBuf.getInt(nulPos + 1 + if (is64BitOffsets) 8 else 4)
        return MatchedRecord(headword, dataOffset, dataLength)
    }

    private fun readUtf8String(start: Int, end: Int): String {
        val len = end - start
        if (len <= 0) return ""
        val bytes = ByteArray(len)
        for (i in 0 until len) {
            bytes[i] = idxBuf.get(start + i)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun findNullByte(from: Int): Int {
        var i = from
        while (i < idxLimit && idxBuf.get(i) != 0.toByte()) {
            i++
        }
        return i
    }

    private fun decodePayload(rawBytes: ByteArray): Pair<String, DictionaryContentType> {
        if (rawBytes.isEmpty()) return "" to DictionaryContentType.PLAIN_TEXT
        val seq = info.sameTypeSequence
        if (seq.isNotEmpty()) {
            val primaryType = seq[0]
            val text = String(rawBytes, Charsets.UTF_8)
            val contentType = when (primaryType) {
                'h', 'g', 'x' -> DictionaryContentType.HTML
                else -> DictionaryContentType.PLAIN_TEXT
            }
            return text to contentType
        }

        // Without sametypesequence, each field begins with a 1-byte type tag followed by null-terminated data
        val tag = rawBytes[0].toInt().toChar()
        val end = rawBytes.indexOf(0.toByte()).let { if (it > 0) it else rawBytes.size }
        val text = String(rawBytes, 1, end - 1, Charsets.UTF_8)
        val contentType = if (tag == 'h' || tag == 'g' || tag == 'x') {
            DictionaryContentType.HTML
        } else {
            DictionaryContentType.PLAIN_TEXT
        }
        return text to contentType
    }

    override fun close() {
        runCatching { dictReader.close() }
        runCatching { idxCloseable?.close() }
    }

    companion object {
        fun parseIfo(ifoText: String): StarDictInfo {
            val props = mutableMapOf<String, String>()
            ifoText.lineSequence().forEach { line ->
                val eq = line.indexOf('=')
                if (eq > 0) {
                    val key = line.substring(0, eq).trim()
                    val value = line.substring(eq + 1).trim()
                    props[key] = value
                }
            }
            return StarDictInfo(
                bookName = props["bookname"] ?: "Dictionary",
                wordCount = props["wordcount"]?.toIntOrNull() ?: 0,
                idxOffsetBits = props["idxoffsetbits"]?.toIntOrNull() ?: 32,
                sameTypeSequence = props["sametypesequence"].orEmpty()
            )
        }

        fun buildRecordStarts(idxBytes: ByteArray, info: StarDictInfo): IntArray =
            buildRecordStarts(ByteBuffer.wrap(idxBytes), info)

        fun buildRecordStarts(idxBuffer: ByteBuffer, info: StarDictInfo): IntArray {
            val ptrSize = if (info.idxOffsetBits == 64) 12 else 8
            val limit = idxBuffer.limit()
            val starts = IntArray(info.wordCount.coerceAtLeast(16))
            var count = 0
            var pos = 0
            var out = starts

            while (pos < limit) {
                val nul = findNullStatic(idxBuffer, pos, limit)
                if (nul < 0 || nul + 1 + ptrSize > limit) break
                if (count == out.size) {
                    out = out.copyOf(out.size * 2)
                }
                out[count++] = pos
                pos = nul + 1 + ptrSize
            }
            return if (count == out.size) out else out.copyOf(count)
        }

        private fun findNullStatic(buf: ByteBuffer, from: Int, limit: Int): Int {
            for (i in from until limit) {
                if (buf.get(i) == 0.toByte()) return i
            }
            return -1
        }

        private fun compareAsciiLower(
            buf: ByteBuffer,
            start: Int,
            end: Int,
            targetLowerBytes: ByteArray
        ): Int {
            val lenA = end - start
            val lenB = targetLowerBytes.size
            val minLen = minOf(lenA, lenB)
            for (i in 0 until minLen) {
                val a = toAsciiLower(buf.get(start + i).toInt() and 0xFF)
                val b = toAsciiLower(targetLowerBytes[i].toInt() and 0xFF)
                if (a != b) return a - b
            }
            return lenA - lenB
        }

        private fun toAsciiLower(byteVal: Int): Int {
            return if (byteVal in 'A'.code..'Z'.code) byteVal + 32 else byteVal
        }
    }
}
