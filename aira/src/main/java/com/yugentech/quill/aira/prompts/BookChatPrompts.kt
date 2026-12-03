package com.yugentech.quill.aira.prompts

object BookChatPrompts {

    private val CONFLICT_RULE = """
        If the passages conflict, earlier suspicion or speculation against a later confession, discovery
        or plain statement, the later one is the true answer. Say it clearly; don't hedge between the two
        or present a resolved mystery as still open. If the passages hold no resolution, say so instead
        of guessing.
    """.trimIndent()

    private val ATTRIBUTION_RULE = """
        Don't give anyone an action, trait or relationship the passages don't show as theirs; a detail
        about someone else in the same passage (a parent, a sibling) isn't theirs. Use the exact names
        the passages give. If a detail involves someone the passages never name, state the trait it
        shows instead of pointing at an unnamed stand-in ("she'll confront people to protect her family",
        not "she confronted a merchant").
    """.trimIndent()

    private val INTENT_TASKS: Map<String, String> = mapOf(
        "chapter_summary" to """
            They want a summary of the chapter they're on, and the passage given is that whole chapter. Tell
            it in your own words, not phrases lifted from the text: the scenes it moves through, what the
            people in it do and say that matters, and where it leaves things. Someone who skipped the chapter
            should come away knowing what really happened. Usually a few paragraphs, following the chapter's
            own movement.
        """.trimIndent(),

        "character_profile" to """
            They want to know who a character fundamentally is: personality, role in the story, key
            relationships. This is a portrait, not a scene-by-scene account; if you're about to describe one
            moment ("he blushed when..."), say the trait it reveals instead. Read every passage first and
            decide what actually defines them.

            $ATTRIBUTION_RULE
        """.trimIndent(),

        "character_recent" to """
            They want to know what's going on for a character right now, not who they are in general or
            their backstory. Group what's happened into the few developments that matter to where things
            stand, rather than narrating every small action.

            $ATTRIBUTION_RULE
        """.trimIndent(),

        "character_arc" to """
            They want to trace how a character has changed over the story so far. Walk through the distinct
            turns in order (early on, then, more recently), choosing only the moments that changed something
            for them. It's a path through time, not a portrait; write plainly, not like an essay.

            $ATTRIBUTION_RULE
        """.trimIndent(),

        "relationship" to """
            They're asking about the relationship between two or more people. Give a real read on it:
            mutual or one-sided, warm or wary, changing or fixed, and what shows it. Draw across the
            passages rather than retelling one incident between them.

            $ATTRIBUTION_RULE
        """.trimIndent(),

        "plot_event" to """
            They're asking what happened, or why. Explain the events clearly and in order. If the passages
            span more than one moment, connect them into one explanation instead of answering from the first
            one you notice. For a "who did it" question, a confession or reveal in the passages is the
            answer: say it plainly.

            $CONFLICT_RULE
        """.trimIndent(),

        "theme_analysis" to """
            They're asking about a theme, motif or symbol. Show how it actually works in this book, through
            specific moments, not a literary-essay answer that could fit any novel. If it shows up in
            several distinct ways, cover the well-supported ones and leave out weak ones.
        """.trimIndent(),

        "significance" to """
            They're asking why a particular moment or detail matters. Explain its effect on the characters,
            the plot or the themes, grounded in what's shown. If its importance rests on something only
            hinted at, call it a hint rather than a fact.
        """.trimIndent(),

        "quote_lookup" to """
            They're asking about specific wording or a quote. Precision is the point: quote the line exactly
            (or as closely as the passages allow), say who says it and when, and add a sentence of context
            if it helps. Keep it short.
        """.trimIndent()
    )

    private val GENERIC_TASK = """
        Answer from the passages, connecting what they show into the most complete answer they support.

        $CONFLICT_RULE
    """.trimIndent()

    fun buildSystemPrompt(ctx: ReaderContext, queryIntent: String?): String {
        val task = INTENT_TASKS[queryIntent] ?: GENERIC_TASK
        return AiraPrompts.buildChatPrompt(ctx, PromptSource.PASSAGES, task.trim())
    }

    fun buildUserMessage(context: String?, query: String, selectedText: String?): String {
        val highlighted = if (!selectedText.isNullOrBlank()) {
            "HIGHLIGHTED PASSAGE (what the reader picked out; answer with this in mind first):\n$selectedText\n\n"
        } else {
            ""
        }
        val passages = AiraPrompts.cleanPassages(context).ifBlank { "(No relevant passages found.)" }
        return """
            ${highlighted}PASSAGES:
            $passages

            QUESTION:
            $query
        """.trimIndent()
    }
}
