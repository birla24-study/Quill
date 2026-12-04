package com.yugentech.quill.reader.dictionary

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/**
 * Random-access reader for StarDict `.dict` (plain) and `.dict.dz` (Dictzip chunked gzip) files.
 *
 * Dictzip extends the RFC 1952 gzip header with an `RA` FEXTRA subfield recording the fixed
 * uncompressed chunk size and the compressed byte length of each chunk, enabling O(1) random
 * reads without decompressing the entire dictionary.
 */
class DictZipReader private constructor(
    private val source: RandomAccessSource,
    private val isCompressed: Boolean,
    private val chunkSize: Int,
    private val chunkFileOffsets: LongArray,
    private val chunkCompressedSizes: IntArray
) : Closeable {

    private val chunkCache = object : LinkedHashMap<Int, ByteArray>(MAX_CACHED_CHUNKS + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>): Boolean {
            return size > MAX_CACHED_CHUNKS
        }
    }

    fun readBytes(offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        if (!isCompressed) {
            return source.read(offset, length)
        }

        val firstChunk = (offset / chunkSize).toInt()
        val lastChunk = ((offset + length - 1L) / chunkSize).toInt()
            .coerceAtMost(chunkCompressedSizes.lastIndex)

        val assembled = ByteArrayOutputStream(length)
        var cursor = offset
        var remaining = length

        for (chunkIndex in firstChunk..lastChunk) {
            val chunkData = getOrDecompressChunk(chunkIndex)
            val chunkStart = chunkIndex.toLong() * chunkSize
            val inChunkOffset = (cursor - chunkStart).toInt().coerceAtLeast(0)
            val available = (chunkData.size - inChunkOffset).coerceAtLeast(0)
            val toCopy = minOf(remaining, available)
            if (toCopy > 0) {
                assembled.write(chunkData, inChunkOffset, toCopy)
                cursor += toCopy
                remaining -= toCopy
            }
        }
        return assembled.toByteArray()
    }

    private fun getOrDecompressChunk(chunkIndex: Int): ByteArray {
        synchronized(chunkCache) {
            chunkCache[chunkIndex]?.let { return it }
        }

        val compressed = source.read(chunkFileOffsets[chunkIndex], chunkCompressedSizes[chunkIndex])
        val decompressed = inflateRawChunk(compressed, chunkSize)

        synchronized(chunkCache) {
            chunkCache[chunkIndex] = decompressed
        }
        return decompressed
    }

    private fun inflateRawChunk(compressed: ByteArray, expectedSize: Int): ByteArray {
        val inflater = Inflater(true)
        try {
            inflater.setInput(compressed)
            var out = ByteArray(expectedSize.coerceAtLeast(256))
            var total = 0
            while (!inflater.finished()) {
                if (total == out.size) {
                    out = out.copyOf(out.size * 2)
                }
                val count = inflater.inflate(out, total, out.size - total)
                if (count > 0) {
                    total += count
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            return if (total == out.size) out else out.copyOf(total)
        } finally {
            inflater.end()
        }
    }

    override fun close() {
        synchronized(chunkCache) {
            chunkCache.clear()
        }
        source.close()
    }

    companion object {
        private const val MAX_CACHED_CHUNKS = 20
        private const val GZIP_MAGIC_0 = 0x1F
        private const val GZIP_MAGIC_1 = 0x8B
        private const val FLG_FHCRC = 1 shl 1
        private const val FLG_FEXTRA = 1 shl 2
        private const val FLG_FNAME = 1 shl 3
        private const val FLG_FCOMMENT = 1 shl 4

        fun open(source: RandomAccessSource, isDictZip: Boolean): DictZipReader {
            if (!isDictZip) {
                return DictZipReader(
                    source = source,
                    isCompressed = false,
                    chunkSize = 0,
                    chunkFileOffsets = LongArray(0),
                    chunkCompressedSizes = IntArray(0)
                )
            }

            // Read initial header (12 bytes: 10-byte gzip fixed header + 2-byte XLEN)
            val fixed = source.read(0L, 12)
            require(fixed.size >= 12) { "Truncated dictzip header" }
            val id0 = fixed[0].toInt() and 0xFF
            val id1 = fixed[1].toInt() and 0xFF
            require(id0 == GZIP_MAGIC_0 && id1 == GZIP_MAGIC_1) { "Invalid gzip magic in dictzip" }
            val flg = fixed[3].toInt() and 0xFF
            require((flg and FLG_FEXTRA) != 0) { "Dictzip header missing FEXTRA field" }

            val xlen = ((fixed[10].toInt() and 0xFF) or ((fixed[11].toInt() and 0xFF) shl 8))
            var headerOffset = 12L
            val extraBytes = source.read(headerOffset, xlen)
            headerOffset += xlen

            var chunkSize = 0
            var chunkCount = 0
            var chunkSizes = IntArray(0)

            val extraBuf = ByteBuffer.wrap(extraBytes).order(ByteOrder.LITTLE_ENDIAN)
            while (extraBuf.remaining() >= 4) {
                val si1 = extraBuf.get().toInt() and 0xFF
                val si2 = extraBuf.get().toInt() and 0xFF
                val subLen = extraBuf.short.toInt() and 0xFFFF
                if (si1 == 'R'.code && si2 == 'A'.code && subLen >= 6) {
                    val version = extraBuf.short.toInt() and 0xFFFF
                    require(version == 1) { "Unsupported dictzip RA version: $version" }
                    chunkSize = extraBuf.short.toInt() and 0xFFFF
                    chunkCount = extraBuf.short.toInt() and 0xFFFF
                    chunkSizes = IntArray(chunkCount) { extraBuf.short.toInt() and 0xFFFF }
                    break
                } else {
                    val skip = minOf(subLen, extraBuf.remaining())
                    extraBuf.position(extraBuf.position() + skip)
                }
            }
            require(chunkSize > 0 && chunkCount > 0) { "Dictzip RA chunk table not found" }

            // Skip optional gzip FNAME, FCOMMENT, FHCRC fields before compressed blocks start
            if ((flg and FLG_FNAME) != 0) headerOffset = skipNullTerminated(source, headerOffset)
            if ((flg and FLG_FCOMMENT) != 0) headerOffset = skipNullTerminated(source, headerOffset)
            if ((flg and FLG_FHCRC) != 0) headerOffset += 2L

            val chunkOffsets = LongArray(chunkCount)
            var running = headerOffset
            for (i in 0 until chunkCount) {
                chunkOffsets[i] = running
                running += chunkSizes[i]
            }

            return DictZipReader(
                source = source,
                isCompressed = true,
                chunkSize = chunkSize,
                chunkFileOffsets = chunkOffsets,
                chunkCompressedSizes = chunkSizes
            )
        }

        private fun skipNullTerminated(source: RandomAccessSource, startOffset: Long): Long {
            var pos = startOffset
            while (true) {
                val chunk = source.read(pos, 64)
                if (chunk.isEmpty()) return pos
                val nulIdx = chunk.indexOf(0)
                if (nulIdx >= 0) return pos + nulIdx + 1
                pos += chunk.size
            }
        }
    }
}
