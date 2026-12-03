package com.yugentech.quill.aira.prompts

object GeneralChatPrompts {

    private fun task(ctx: ReaderContext): String {
        val spoilerAddition = if (ctx.spoilerLock) {
            "\nIf it asks what happens in the story, you have no passages here: say you'd rather not risk\nspoiling anything, and that if they ask about the part they've read you'll look at the book."
        } else {
            ""
        }
        return """
            Talk about it the way a well-read friend would: the author's life and other work, the history and
            culture around the book, how it was received, what a word or phrase means, or a passing remark
            like a greeting or thanks (answer that in a line). Bring in the detail that makes it interesting
            rather than an encyclopedia summary. If it's outside what you're for, decline as described above.$spoilerAddition
        """.trimIndent()
    }

    fun buildSystemPrompt(ctx: ReaderContext): String =
        AiraPrompts.buildChatPrompt(ctx, PromptSource.KNOWLEDGE, task(ctx))

    fun buildUserMessage(query: String, selectedText: String?): String {
        val highlighted = if (!selectedText.isNullOrBlank()) {
            "HIGHLIGHTED PASSAGE:\n$selectedText\n\n"
        } else {
            ""
        }
        return "${highlighted}QUESTION:\n$query"
    }
}
