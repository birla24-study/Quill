package com.yugentech.quill.dictionary

import com.yugentech.quill.reader.dictionary.DictZipReader
import com.yugentech.quill.reader.dictionary.EnglishWordNormalizer
import com.yugentech.quill.reader.dictionary.FileChannelSource
import com.yugentech.quill.reader.dictionary.StarDictDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledDictionaryTest {

    private fun resolveAssetsDir(): File {
        val candidates = listOf(
            File("src/main/assets/dictionaries"),
            File("app/src/main/assets/dictionaries")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate bundled dictionaries directory from ${File(".").absolutePath}")
    }

    @Test
    fun `bundled quill_en dictzip resolves WordNet, GCIDE, and inflected forms`() {
        val dir = resolveAssetsDir()
        val ifoFile = File(dir, "quill_en.ifo")
        val idxFile = File(dir, "quill_en.idx")
        val dzFile = File(dir, "quill_en.dict.dz")

        assertTrue(ifoFile.exists())
        assertTrue(idxFile.exists())
        assertTrue(dzFile.exists())

        val info = StarDictDictionary.parseIfo(ifoFile.readText(Charsets.UTF_8))
        val idxBytes = idxFile.readBytes()
        val starts = StarDictDictionary.buildRecordStarts(idxBytes, info)
        assertTrue("Expected >200k words, got ${starts.size}", starts.size > 200_000)

        DictZipReader.open(FileChannelSource.fromFile(dzFile), isDictZip = true).use { dz ->
            val dict = StarDictDictionary(info, idxBytes, starts, dz)

            // WordNet modern entries
            val software = dict.lookup("software", EnglishWordNormalizer.candidateForms("software"))
            assertNotNull(software)
            assertEquals("software", software!!.headword)

            val serendipity = dict.lookup("serendipity", EnglishWordNormalizer.candidateForms("serendipity"))
            assertNotNull(serendipity)

            // GCIDE closed-class / literary entries
            val although = dict.lookup("Although", EnglishWordNormalizer.candidateForms("Although"))
            assertNotNull(although)
            assertEquals("although", although!!.headword)

            val theWord = dict.lookup("the", EnglishWordNormalizer.candidateForms("the"))
            assertNotNull(theWord)

            // Inflected words via lemmatizer
            val walked = dict.lookup("walked", EnglishWordNormalizer.candidateForms("walked"))
            assertNotNull(walked)
            assertEquals("walk", walked!!.headword)

            val cities = dict.lookup("cities", EnglishWordNormalizer.candidateForms("cities"))
            assertNotNull(cities)
            assertEquals("city", cities!!.headword)

            val happiest = dict.lookup("happiest", EnglishWordNormalizer.candidateForms("happiest"))
            assertNotNull(happiest)
            assertEquals("happy", happiest!!.headword)

            val ran = dict.lookup("ran", EnglishWordNormalizer.candidateForms("ran"))
            assertNotNull(ran)
        }
    }
}
