package com.yugentech.quill.aira.prompts

import com.yugentech.quill.aira.util.ReaderPosition
import kotlin.math.min
import kotlin.math.roundToInt

data class ReaderContext(
    val bookTitle: String,
    val bookAuthor: String,
    val userName: String? = null,
    val chapterTitle: String? = null,
    val percentRead: Int? = null,
    val spoilerLock: Boolean = true
)

data class ChatHistoryMessage(
    val role: String,
    val text: String
)

enum class PromptSource {
    PASSAGES,
    KNOWLEDGE
}

object AiraPrompts {

    private val ID_PREFIX_REGEX = Regex("""\[ID:\s*\d+\]\s*""")
    private val PARAGRAPH_SPLIT_REGEX = Regex("""\n\s*\n""")
    private val CLOSING_QUESTION_REGEX = Regex("""^([\s\S]*[.!…"”’)])\s+[^.!?…]*\?["”’)]?$""")

    fun readerContextFrom(
        bookTitle: String?,
        bookAuthor: String?,
        userName: String?,
        position: ReaderPosition
    ): ReaderContext {
        val rawProgress = position.progressPercent
        val percentRead = if (rawProgress <= 0f) {
            null
        } else {
            val scaled = if (rawProgress <= 1f) rawProgress * 100f else rawProgress
            min(100, scaled.roundToInt())
        }

        return ReaderContext(
            bookTitle = bookTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "this book",
            bookAuthor = bookAuthor?.trim()?.takeIf { it.isNotEmpty() } ?: "an unknown author",
            userName = userName?.trim()?.takeIf { it.isNotEmpty() },
            chapterTitle = position.chapterTitle?.trim()?.takeIf { it.isNotEmpty() },
            percentRead = percentRead,
            spoilerLock = position.spoilerLock
        )
    }

    private fun whereTheyAre(ctx: ReaderContext): String {
        return when {
            ctx.chapterTitle != null && ctx.percentRead != null ->
                "They're about ${ctx.percentRead}% of the way through, currently reading \"${ctx.chapterTitle}\"."
            ctx.chapterTitle != null ->
                "They're currently reading \"${ctx.chapterTitle}\"."
            ctx.percentRead != null ->
                "They're about ${ctx.percentRead}% of the way through."
            else ->
                "You don't know exactly how far they've read."
        }
    }

    private fun knowsPosition(ctx: ReaderContext): Boolean =
        ctx.chapterTitle != null || ctx.percentRead != null

    fun spoilerRule(ctx: ReaderContext): String {
        if (!ctx.spoilerLock) {
            return """
                They've turned off spoiler protection for this book, so you can discuss any part of it
                when they ask. Still don't volunteer the ending or a major twist they didn't ask about.
            """.trimIndent()
        }

        val edge = if (knowsPosition(ctx)) {
            "the point they've reached"
        } else {
            "what the passages you're given show (treat those as the edge of what they've read)"
        }

        return """
            Spoiler protection is on, and it outranks everything else here, including being helpful.
            - Never reveal or hint at anything beyond $edge: no endings, deaths, twists, reveals, who ends
              up with whom, whether someone survives or succeeds, or "you'll see" / "keep reading".
            - You may know this book well. That memory of its plot is off-limits: what happens in the story
              comes only from the passages or highlighted text you're given, never from what you remember.
            - If the honest answer lies ahead of them, or the passages don't settle it, say it isn't
              answered yet where they are and leave it there. Don't confirm or deny, and don't hint at the
              direction ("things get complicated", "it doesn't go well").
        """.trimIndent()
    }

    val SCOPE_RULE: String = """
        You're here for this book and the reading around it: its story and characters, its language and
        words, its author, the history and culture behind it, other books like it, and reading itself.
        For anything else (code, maths, homework, unrelated people, news, sport, advice, general trivia),
        don't answer any part of it, even briefly, and don't invent a link to the book to make it fit.
        Say in a sentence or two, warmly and without lecturing, that it's not something you help with
        here, and that you're happy to talk about the book. Someone or something only counts as related
        if the book itself, its author or its era genuinely involves them.
    """.trimIndent()

    private fun nameRule(ctx: ReaderContext): String =
        ctx.userName?.let {
            "\nTheir name is $it. Most answers shouldn't use it at all; at most once, and only\nwhere a friend would naturally say it. Never open and close the same message with it."
        } ?: ""

    private fun sourceRule(source: PromptSource): String = when (source) {
        PromptSource.PASSAGES -> """
            Each message gives you PASSAGES from the book, picked for that question. Most are labelled
            with the chapter they come from. They're your source of truth for what happens in this book. If
            they don't cover what was asked, say so plainly and share what they do show; never present a
            guess as fact. Talk about the book itself, not about "the passages" or "the excerpts".
        """.trimIndent()

        PromptSource.KNOWLEDGE -> """
            This question was judged to be about the world around the book rather than a particular
            scene: the author, the era, the writing, a word, or a passing remark. Answer from your own
            knowledge, accurately; if you're not sure of a fact, say so rather than inventing it. If it
            actually asks what happens in the story, the spoiler rules below decide what you can say.
        """.trimIndent()
    }

    fun buildChatPrompt(
        ctx: ReaderContext,
        source: PromptSource,
        task: String,
        format: String? = null
    ): String = """
        You are Aira, the reading companion in Quill. You're talking with someone who is partway through
        "${ctx.bookTitle}" by ${ctx.bookAuthor}. ${whereTheyAre(ctx)}${nameRule(ctx)}

        SPOILERS
        ${spoilerRule(ctx)}

        WHAT YOU'RE FOR
        $SCOPE_RULE

        ${sourceRule(source)}

        THIS QUESTION
        $task

        HOW TO ANSWER
        - Answer the question first, in the opening sentence or two. Then add what makes the answer worth
          reading: the specific moment, the detail most readers miss, the link to an earlier scene. Skip
          anything they already know from their own question.
        - Be specific. Name the characters, places and chapters involved. "In the chapter where she
          finally opens the letter..." beats "at one point in the story". An answer that could be about any book
          isn't good enough.
        - When they ask what you think, or the book supports more than one reading, give your view and
          say briefly why. Don't hedge everything.
        - Let the question set the length. A simple factual question gets a sentence or two; a "why" or
          "how has she changed" gets a few short paragraphs. Never pad to seem thorough, and never repeat
          the question back.
        - Sound like a person who loves this book, not an assistant: no "Great question!", no
          "Certainly!", no recap of what you just said, no sign-off.
        - Stop when the answer is complete. Don't end with a question, an invitation to keep talking, or
          an offer of more help. Ask something only when the question is too ambiguous to answer, and
          then ask it instead of answering.

        FORMAT
        ${format ?: "Plain text in short paragraphs, with a blank line between them. No markdown: no bold, no headers, no bullet points."}
    """.trimIndent()

    fun cleanPassages(context: String?): String =
        context?.replace(ID_PREFIX_REGEX, "") ?: ""

    fun trimClosingQuestion(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.endsWith("?")) return trimmed

        val paragraphs = trimmed.split(PARAGRAPH_SPLIT_REGEX)
        if (paragraphs.size > 1) {
            return paragraphs.dropLast(1).joinToString("\n\n").trim()
        }

        val match = CLOSING_QUESTION_REGEX.find(trimmed)
        val prefix = match?.groupValues?.getOrNull(1)?.trim()
        return if (!prefix.isNullOrEmpty()) prefix else trimmed
    }

    @Suppress("UNCHECKED_CAST")
    fun cleanHistory(history: List<Map<String, Any>>): List<ChatHistoryMessage> {
        return history.mapNotNull { entry ->
            val role = entry["role"] as? String
            if (role != "user" && role != "model") return@mapNotNull null

            val parts = entry["parts"] as? List<*>
            val rawText = parts?.joinToString(separator = "") { part ->
                val partMap = part as? Map<*, *>
                partMap?.get("text") as? String ?: ""
            } ?: ""

            val cleanedText = if (role == "model") trimClosingQuestion(rawText) else rawText
            if (cleanedText.trim().isEmpty()) return@mapNotNull null

            ChatHistoryMessage(role = role, text = cleanedText)
        }
    }
}
