package com.yugentech.quill.reader.dictionary

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Positioned binary reader abstracting files and uncompressed APK asset descriptors. */
interface RandomAccessSource : Closeable {
    fun read(offset: Long, length: Int): ByteArray
}

class FileChannelSource(
    private val channel: FileChannel,
    private val baseOffset: Long = 0L,
    private val totalLength: Long = channel.size(),
    private val closeable: Closeable? = null
) : RandomAccessSource {

    override fun read(offset: Long, length: Int): ByteArray {
        require(offset >= 0 && length >= 0) { "Invalid read bounds: offset=$offset length=$length" }
        if (length == 0) return ByteArray(0)
        val clampedLength = minOf(length.toLong(), (totalLength - offset).coerceAtLeast(0L)).toInt()
        if (clampedLength == 0) return ByteArray(0)

        val buffer = ByteBuffer.allocate(clampedLength)
        synchronized(channel) {
            var pos = baseOffset + offset
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer, pos)
                if (read <= 0) break
                pos += read
            }
        }
        return if (buffer.position() == clampedLength) {
            buffer.array()
        } else {
            buffer.array().copyOf(buffer.position())
        }
    }

    override fun close() {
        runCatching { closeable?.close() }
        runCatching { channel.close() }
    }

    companion object {
        fun fromFile(file: File): FileChannelSource {
            val stream = FileInputStream(file)
            return FileChannelSource(
                channel = stream.channel,
                baseOffset = 0L,
                totalLength = file.length(),
                closeable = stream
            )
        }
    }
}
