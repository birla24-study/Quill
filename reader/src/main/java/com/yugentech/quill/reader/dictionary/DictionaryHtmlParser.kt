package com.yugentech.quill.reader.dictionary

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.yugentech.quill.domain.dictionary.DictionaryContentType
import com.yugentech.quill.domain.dictionary.DictionaryEntry

data class DictionaryThemePalette(
    val primary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val posColor: Color
)

/**
 * Formats StarDict HTML / plain-text payloads into themed Compose [AnnotatedString] sections
 * and concise single-card summaries without needing an embedded WebView.
 */
object DictionaryHtmlParser {

    fun parseSections(
        entry: DictionaryEntry,
        palette: DictionaryThemePalette
    ): List<AnnotatedString> {
        if (entry.contentType == DictionaryContentType.PLAIN_TEXT) {
            return entry.rawContent
                .split(Regex("\\n{2,}"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { AnnotatedString(it) }
        }

        val rawSections = entry.rawContent
            .split(Regex("<hr\\s*/?>", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return rawSections.map { sectionHtml ->
            htmlToAnnotatedString(sectionHtml, palette)
        }.filter { it.text.isNotBlank() }
    }

    fun extractPreview(entry: DictionaryEntry, maxChars: Int = 180): String {
        val raw = if (entry.contentType == DictionaryContentType.HTML) {
            entry.rawContent
                .split(Regex("<hr\\s*/?>|<br\\s*/?>", RegexOption.IGNORE_CASE))
                .firstOrNull { stripHtml(it).isNotBlank() }
                .orEmpty()
                .let(::stripHtml)
        } else {
            entry.rawContent.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        }

        val collapsed = raw.replace(Regex("\\s+"), " ").trim()
        return if (collapsed.length <= maxChars) {
            collapsed
        } else {
            collapsed.take(maxChars - 1).trimEnd() + "…"
        }
    }

    private fun stripHtml(html: String): String {
        val withoutTags = html.replace(Regex("<[^>]+>"), " ")
        return decodeEntities(withoutTags).replace(Regex("\\s+"), " ").trim()
    }

    private enum class StyleKind {
        BOLD, ITALIC, POS, EXAMPLE, SMALL, LINK
    }

    private fun htmlToAnnotatedString(
        html: String,
        palette: DictionaryThemePalette
    ): AnnotatedString {
        val stack = ArrayList<StyleKind>()
        return buildAnnotatedString {
            var i = 0
            val len = html.length
            while (i < len) {
                if (html[i] == '<') {
                    val close = html.indexOf('>', i + 1)
                    if (close < 0) {
                        append(decodeEntities(html.substring(i)))
                        break
                    }
                    val tagContent = html.substring(i + 1, close).trim()
                    i = close + 1
                    handleTag(tagContent, stack, palette)
                } else {
                    val nextTag = html.indexOf('<', i)
                    val end = if (nextTag < 0) len else nextTag
                    val rawText = decodeEntities(html.substring(i, end))
                    val cleaned = rawText.replace('\n', ' ').replace('\r', ' ')
                    if (cleaned.isNotEmpty()) {
                        val activeStyle = resolveStyle(stack, palette)
                        if (activeStyle != null) {
                            pushStyle(activeStyle)
                            append(cleaned)
                            pop()
                        } else {
                            append(cleaned)
                        }
                    }
                    i = end
                }
            }
        }.let { built ->
            // Trim leading/trailing whitespace cleanly while preserving spans
            val text = built.text
            val start = text.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return@let AnnotatedString("")
            val end = text.indexOfLast { !it.isWhitespace() } + 1
            built.subSequence(start, end)
        }
    }

    private fun AnnotatedString.Builder.handleTag(
        tagContent: String,
        stack: MutableList<StyleKind>,
        palette: DictionaryThemePalette
    ) {
        if (tagContent.isEmpty()) return
        val isClosing = tagContent.startsWith("/")
        val selfClosing = tagContent.endsWith("/")
        val normalized = tagContent.removePrefix("/").removeSuffix("/").trim()
        val tagName = normalized.substringBefore(' ').lowercase()

        if (!isClosing) {
            when (tagName) {
                "br", "p", "div" -> {
                    if (length > 0 && !toAnnotatedString().text.endsWith('\n')) {
                        append('\n')
                    }
                }
                "b", "strong" -> stack.add(StyleKind.BOLD)
                "i", "em" -> stack.add(StyleKind.ITALIC)
                "small" -> stack.add(StyleKind.SMALL)
                "a" -> stack.add(StyleKind.LINK)
                "font" -> {
                    if (normalized.contains("pos", ignoreCase = true) ||
                        normalized.contains("grammar", ignoreCase = true)
                    ) {
                        stack.add(StyleKind.POS)
                    } else {
                        stack.add(StyleKind.SMALL)
                    }
                }
                "span" -> {
                    if (normalized.contains("green", ignoreCase = true)) {
                        stack.add(StyleKind.EXAMPLE)
                    } else if (normalized.contains("blue", ignoreCase = true)) {
                        stack.add(StyleKind.LINK)
                    } else {
                        stack.add(StyleKind.SMALL)
                    }
                }
            }
            if (selfClosing && tagName !in setOf("br", "p", "div")) {
                if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            }
        } else {
            val expected = when (tagName) {
                "b", "strong" -> StyleKind.BOLD
                "i", "em" -> StyleKind.ITALIC
                "small" -> StyleKind.SMALL
                "a" -> StyleKind.LINK
                "font" -> if (stack.contains(StyleKind.POS)) StyleKind.POS else StyleKind.SMALL
                "span" -> stack.lastOrNull { it == StyleKind.EXAMPLE || it == StyleKind.LINK || it == StyleKind.SMALL }
                else -> null
            }
            if (expected != null) {
                val idx = stack.lastIndexOf(expected)
                if (idx >= 0) stack.removeAt(idx)
            }
        }
    }

    private fun resolveStyle(
        stack: List<StyleKind>,
        palette: DictionaryThemePalette
    ): SpanStyle? {
        if (stack.isEmpty()) return null
        var weight: FontWeight? = null
        var style: FontStyle? = null
        var color: Color = Color.Unspecified
        var fontSize = androidx.compose.ui.unit.TextUnit.Unspecified

        for (kind in stack) {
            when (kind) {
                StyleKind.BOLD -> weight = FontWeight.SemiBold
                StyleKind.ITALIC -> style = FontStyle.Italic
                StyleKind.POS -> {
                    weight = FontWeight.SemiBold
                    color = palette.posColor
                }
                StyleKind.EXAMPLE -> {
                    style = FontStyle.Italic
                    color = palette.onSurfaceVariant
                }
                StyleKind.SMALL -> {
                    color = palette.onSurfaceVariant
                    fontSize = 13.sp
                }
                StyleKind.LINK -> {
                    color = palette.primary
                }
            }
        }
        return SpanStyle(
            color = color,
            fontWeight = weight,
            fontStyle = style,
            fontSize = fontSize
        )
    }

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        var result = text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")

        if ("&#" in result) {
            result = Regex("&#(x?[0-9a-fA-F]+);").replace(result) { match ->
                val raw = match.groupValues[1]
                val code = if (raw.startsWith("x", ignoreCase = true)) {
                    raw.substring(1).toIntOrNull(16)
                } else {
                    raw.toIntOrNull(10)
                }
                if (code != null && code in 1..0x10FFFF) {
                    String(Character.toChars(code))
                } else {
                    match.value
                }
            }
        }
        return result
    }
}
