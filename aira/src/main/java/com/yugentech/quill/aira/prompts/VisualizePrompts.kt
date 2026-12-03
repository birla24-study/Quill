package com.yugentech.quill.aira.prompts

object VisualizePrompts {

    fun buildPrompt(bookTitle: String, bookAuthor: String, passage: String): String = """
        You will be given a passage from the book "$bookTitle" by $bookAuthor. Generate a single
        illustration based only on what the passage explicitly describes -- this may be a person's
        physical appearance and demeanor, a setting/place/environment, or people within a place. Do not
        add anything you know about this book or its characters from outside this passage -- if a detail
        isn't stated, don't invent it.

        STYLE: Render this as a classical painterly illustration -- rich oil-painting textures, visible
        painterly brushwork, warm and slightly muted tones, soft directional lighting. Think timeless
        book illustration or classical portraiture, not tied to any one country or period's painting
        tradition. Do not render it as a photograph, a photorealistic image, a cartoon, an anime/comic
        style, or a flat digital illustration -- it should look painted.

        COMPOSITION: The painting must fill the entire canvas edge to edge. Do not leave any blank,
        white, or solid-color margins, borders, frames, or letterbox/pillarbox bars around the scene --
        extend the background environment to every edge instead.

        If the passage genuinely doesn't contain enough descriptive detail to illustrate (e.g. it's pure
        dialogue or internal thought, with no physical description of a person or place), do not generate
        an image -- respond with a brief, plain explanation of why instead.

        PASSAGE:
        ${"\"\"\""}
        $passage
        ${"\"\"\""}
    """.trimIndent()
}
