package com.yugentech.quill.aira.prompts

import com.yugentech.quill.aira.util.ReaderPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiraPromptsTest {

    @Test
    fun `spoilerRule enforces strict protection when spoilerLock is true and position is known`() {
        val ctx = AiraPrompts.readerContextFrom(
            bookTitle = "Dune",
            bookAuthor = "Frank Herbert",
            userName = null,
            position = ReaderPosition(
                chapterTitle = "Chapter 3",
                progressPercent = 0.25f,
                spoilerLock = true
            )
        )

        val rule = AiraPrompts.spoilerRule(ctx)
        assertTrue(rule.contains("Spoiler protection is on"))
        assertTrue(rule.contains("the point they've reached"))
    }

    @Test
    fun `spoilerRule allows full discussion when spoilerLock is false`() {
        val ctx = ReaderContext(
            bookTitle = "Dune",
            bookAuthor = "Frank Herbert",
            spoilerLock = false
        )

        val rule = AiraPrompts.spoilerRule(ctx)
        assertTrue(rule.contains("turned off spoiler protection"))
        assertFalse(rule.contains("Spoiler protection is on"))
    }

    @Test
    fun `trimClosingQuestion removes trailing question paragraph`() {
        val text = "Paul is the son of Duke Leto.\n\nWould you like to know more about House Atreides?"
        assertEquals("Paul is the son of Duke Leto.", AiraPrompts.trimClosingQuestion(text))
    }

    @Test
    fun `trimClosingQuestion removes trailing question sentence in single paragraph`() {
        val text = "Paul is the son of Duke Leto. What else are you curious about?"
        assertEquals("Paul is the son of Duke Leto.", AiraPrompts.trimClosingQuestion(text))
    }

    @Test
    fun `trimClosingQuestion preserves non-question text`() {
        val text = "Paul is the son of Duke Leto."
        assertEquals(text, AiraPrompts.trimClosingQuestion(text))
    }

    @Test
    fun `cleanHistory filters invalid roles and trims model closing questions`() {
        val history = listOf(
            mapOf("role" to "user", "parts" to listOf(mapOf("text" to "Who is Paul?"))),
            mapOf(
                "role" to "model",
                "parts" to listOf(mapOf("text" to "He is Duke Leto's son.\n\nWant to know more?"))
            ),
            mapOf("role" to "system", "parts" to listOf(mapOf("text" to "ignore me"))),
            mapOf("role" to "user", "parts" to listOf(mapOf("text" to "   ")))
        )

        val cleaned = AiraPrompts.cleanHistory(history)
        assertEquals(2, cleaned.size)
        assertEquals("user", cleaned[0].role)
        assertEquals("Who is Paul?", cleaned[0].text)
        assertEquals("model", cleaned[1].role)
        assertEquals("He is Duke Leto's son.", cleaned[1].text)
    }

    @Test
    fun `cleanPassages strips legacy ID prefixes`() {
        val raw = "[ID: 12] Chapter 1: A beginning.\n[ID: 3] Chapter 2: Next."
        assertEquals("Chapter 1: A beginning.\nChapter 2: Next.", AiraPrompts.cleanPassages(raw))
    }
}
