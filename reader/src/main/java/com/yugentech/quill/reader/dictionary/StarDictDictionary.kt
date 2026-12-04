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
 * Keeps the raw `.idx` byte buffer and an integer table of record start offsets in RAM
 * rather than allocating hundreds of thousands of `String` objects on startup.
 */
class StarDictDictionary(
    val info: StarDictInfo,
    private val idxBytes: ByteArray,
    private val recordStarts: IntArray,
    private val dictReader: DictZipReader
) : Closeable {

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
            val cmp = compareAsciiLower(idxBytes, wordStart, wordEnd, targetLowerBytes)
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
            if (compareAsciiLower(idxBytes, start, end, targetLowerBytes) != 0) break
            val headword = String(idxBytes, start, end - start, Charsets.UTF_8)
            if (headword == target) {
                chosenIndex = idx
                break
            }
            idx++
        }

        val recStart = recordStarts[chosenIndex]
        val nulPos = findNullByte(recStart)
        val headword = String(idxBytes, recStart, nulPos - recStart, Charsets.UTF_8)
        val ptrBuf = ByteBuffer.wrap(idxBytes, nulPos + 1, pointerBytes).order(ByteOrder.BIG_ENDIAN)
        val dataOffset = if (is64BitOffsets) ptrBuf.long else (ptrBuf.int.toLong() and 0xFFFFFFFFL)
        val dataLength = ptrBuf.int
        return MatchedRecord(headword, dataOffset, dataLength)
    }

    private fun findNullByte(from: Int): Int {
        var i = from
        while (i < idxBytes.size && idxBytes[i] != 0.toByte()) {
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
        dictReader.close()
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

        fun buildRecordStarts(idxBytes: ByteArray, info: StarDictInfo): IntArray {
            val ptrSize = if (info.idxOffsetBits == 64) 12 else 8
            val starts = IntArray(info.wordCount.coerceAtLeast(16))
            var count = 0
            var pos = 0
            var out = starts

            while (pos < idxBytes.size) {
                val nul = findNullStatic(idxBytes, pos)
                if (nul < 0 || nul + 1 + ptrSize > idxBytes.size) break
                if (count == out.size) {
                    out = out.copyOf(out.size * 2)
                }
                out[count++] = pos
                pos = nul + 1 + ptrSize
            }
            return if (count == out.size) out else out.copyOf(count)
        }

        private fun findNullStatic(bytes: ByteArray, from: Int): Int {
            for (i in from until bytes.size) {
                if (bytes[i] == 0.toByte()) return i
            }
            return -1
        }

        private fun compareAsciiLower(
            bytes: ByteArray,
            start: Int,
            end: Int,
            targetLowerBytes: ByteArray
        ): Int {
            val lenA = end - start
            val lenB = targetLowerBytes.size
            val minLen = minOf(lenA, lenB)
            for (i in 0 until minLen) {
                val a = toAsciiLower(bytes[start + i].toInt() and 0xFF)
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
