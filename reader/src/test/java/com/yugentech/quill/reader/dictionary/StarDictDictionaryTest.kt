package com.yugentech.quill.reader.dictionary

import androidx.compose.ui.graphics.Color
import com.yugentech.quill.domain.dictionary.DictionaryContentType
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class StarDictDictionaryTest {

    @Test
    fun `isSingleWord distinguishes single words from multi-word selections`() {
        assertTrue(EnglishWordNormalizer.isSingleWord("ephemeral"))
        assertTrue(EnglishWordNormalizer.isSingleWord("  “ephemeral,” "))
        assertTrue(EnglishWordNormalizer.isSingleWord("well-known"))
        assertTrue(EnglishWordNormalizer.isSingleWord("author's"))

        assertFalse(EnglishWordNormalizer.isSingleWord(""))
        assertFalse(EnglishWordNormalizer.isSingleWord("   "))
        assertFalse(EnglishWordNormalizer.isSingleWord("two words"))
        assertFalse(EnglishWordNormalizer.isSingleWord("drag along a sentence"))
        assertFalse(EnglishWordNormalizer.isSingleWord("12345"))
    }

    @Test
    fun `candidateForms generates irregular and regular lemmas`() {
        assertTrue("run" in EnglishWordNormalizer.candidateForms("running"))
        assertTrue("run" in EnglishWordNormalizer.candidateForms("ran"))
        assertTrue("city" in EnglishWordNormalizer.candidateForms("cities"))
        assertTrue("study" in EnglishWordNormalizer.candidateForms("studied"))
        assertTrue("walk" in EnglishWordNormalizer.candidateForms("walked"))
        assertTrue("love" in EnglishWordNormalizer.candidateForms("loved"))
        assertTrue("happy" in EnglishWordNormalizer.candidateForms("happiest"))
        assertTrue("dog" in EnglishWordNormalizer.candidateForms("dog’s"))
    }

    @Test
    fun `DictZipReader and StarDictDictionary support random-access and cross-chunk lookups`() {
        // Build a synthetic multi-chunk StarDict bundle using small 32-byte dictzip chunks
        val entries = listOf(
            "although" to "<small>(conj.)</small> Grant all this; notwithstanding.",
            "ephemeral" to "<font class=\"pos\">adj.</font> lasting a very short time; <span style=\"color:green;\">ephemeral joys</span>",
            "run" to "<font class=\"pos\">v.</font> move fast by using one's feet.",
            "ubiquitous" to "<font class=\"pos\">adj.</font> being present everywhere at once."
        )

        val dictPayload = ByteArrayOutputStream()
        val idxPayload = ByteArrayOutputStream()

        for ((word, def) in entries) {
            val defBytes = def.toByteArray(Charsets.UTF_8)
            val offset = dictPayload.size()
            dictPayload.write(defBytes)

            idxPayload.write(word.toByteArray(Charsets.UTF_8))
            idxPayload.write(0)
            val ptr = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                .putInt(offset)
                .putInt(defBytes.size)
                .array()
            idxPayload.write(ptr)
        }

        val rawDict = dictPayload.toByteArray()
        val dzBytes = buildDictZip(rawDict, chunkSize = 32)
        val idxBytes = idxPayload.toByteArray()
        val info = StarDictDictionary.parseIfo(
            """
            StarDict's dict ifo file
            version=3.0.0
            bookname=Test Dict
            wordcount=${entries.size}
            idxfilesize=${idxBytes.size}
            idxoffsetbits=32
            sametypesequence=h
            """.trimIndent()
        )
        val starts = StarDictDictionary.buildRecordStarts(idxBytes, info)
        val reader = DictZipReader.open(InMemorySource(dzBytes), isDictZip = true)
        val dict = StarDictDictionary(info, idxBytes, starts, reader)

        // Exact cross-chunk lookup
        val ephemeral = dict.lookup("Ephemeral", EnglishWordNormalizer.candidateForms("Ephemeral"))
        assertNotNull(ephemeral)
        assertEquals("ephemeral", ephemeral!!.headword)
        assertEquals(DictionaryContentType.HTML, ephemeral.contentType)
        assertTrue(ephemeral.rawContent.contains("lasting a very short time"))

        // Inflected lookup ("running" -> "run")
        val running = dict.lookup("running", EnglishWordNormalizer.candidateForms("running"))
        assertNotNull(running)
        assertEquals("run", running!!.headword)

        // Missing word
        val missing = dict.lookup("nonexistentword", EnglishWordNormalizer.candidateForms("nonexistentword"))
        assertNull(missing)
    }

    @Test
    fun `DictionaryHtmlParser decodes entities and builds clean preview`() {
        val entry = DictionaryEntry(
            headword = "ephemeral",
            queriedWord = "ephemeral",
            dictionaryName = "Test",
            rawContent = "<font class=\"pos\">adj.</font> lasting &amp; fleeting<hr><font class=\"pos\">n.</font> short-lived thing",
            contentType = DictionaryContentType.HTML
        )

        val preview = DictionaryHtmlParser.extractPreview(entry)
        assertEquals("adj. lasting & fleeting", preview)

        val palette = DictionaryThemePalette(
            primary = Color.Blue,
            onSurface = Color.Black,
            onSurfaceVariant = Color.Gray,
            posColor = Color.Magenta
        )
        val sections = DictionaryHtmlParser.parseSections(entry, palette)
        assertEquals(2, sections.size)
        assertEquals("adj. lasting & fleeting", sections[0].text)
        assertEquals("n. short-lived thing", sections[1].text)
    }

    private class InMemorySource(private val data: ByteArray) : RandomAccessSource {
        override fun read(offset: Long, length: Int): ByteArray {
            val start = offset.toInt().coerceIn(0, data.size)
            val end = (start + length).coerceIn(start, data.size)
            return data.copyOfRange(start, end)
        }

        override fun close() = Unit
    }

    private fun buildDictZip(raw: ByteArray, chunkSize: Int): ByteArray {
        val chunks = mutableListOf<ByteArray>()
        var pos = 0
        while (pos < raw.size) {
            val end = minOf(pos + chunkSize, raw.size)
            val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
            deflater.setInput(raw, pos, end - pos)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            var len = deflater.deflate(buf, 0, buf.size, Deflater.FULL_FLUSH)
            while (len > 0) {
                out.write(buf, 0, len)
                len = deflater.deflate(buf, 0, buf.size, Deflater.FULL_FLUSH)
            }
            deflater.end()
            chunks.add(out.toByteArray())
            pos = end
        }

        val subLen = 6 + 2 * chunks.size
        val xlen = 4 + subLen
        val out = ByteArrayOutputStream()
        // Gzip header with FEXTRA
        out.write(byteArrayOf(0x1F.toByte(), 0x8B.toByte(), 8, 4, 0, 0, 0, 0, 0, 3))
        out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(xlen.toShort()).array())
        out.write('R'.code)
        out.write('A'.code)
        val raHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(subLen.toShort())
            .putShort(1)
            .putShort(chunkSize.toShort())
            .putShort(chunks.size.toShort())
            .array()
        out.write(raHeader)
        for (c in chunks) {
            out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(c.size.toShort()).array())
        }
        for (c in chunks) {
            out.write(c)
        }
        return out.toByteArray()
    }
}
