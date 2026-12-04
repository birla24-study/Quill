package com.yugentech.quill.reader.dictionary

/**
 * Cleans selected reader tokens and generates ordered headword candidates so inflected,
 * possessive, or punctuated words in books resolve cleanly to their dictionary lemma.
 */
object EnglishWordNormalizer {

    private val leadingTrailingTrim = charArrayOf(
        ' ', '\t', '\n', '\r',
        '.', ',', ';', ':', '!', '?',
        '"', '\'', '“', '”', '‘', '’',
        '(', ')', '[', ']', '{', '}',
        '«', '»', '—', '–', '-', '*', '/', '\\'
    )

    fun isSingleWord(rawSelection: String): Boolean {
        val trimmed = rawSelection.trim()
        if (trimmed.isEmpty() || trimmed.length > 64) return false
        if (trimmed.any { it.isWhitespace() }) return false
        return trimmed.any { it.isLetter() }
    }

    fun cleanToken(raw: String): String {
        var s = raw.trim().trim(*leadingTrailingTrim)
        if (s.endsWith("'s", ignoreCase = true) || s.endsWith("’s", ignoreCase = true)) {
            s = s.dropLast(2)
        } else if (s.endsWith("s'", ignoreCase = true) || s.endsWith("s’", ignoreCase = true)) {
            s = s.dropLast(1)
        }
        return s.trim(*leadingTrailingTrim)
    }

    fun candidateForms(raw: String): List<String> {
        val cleaned = cleanToken(raw)
        if (cleaned.isEmpty()) return emptyList()

        val lower = cleaned.lowercase()
        val candidates = LinkedHashSet<String>(12)

        fun add(form: String) {
            if (form.isNotBlank()) candidates.add(form)
        }

        add(cleaned)
        add(lower)

        // Irregular forms first (e.g. "ran" -> "run", "children" -> "child")
        irregularMap[lower]?.let { add(it) }

        // Hyphenated fallback: try full token first, then component words if needed
        if ('-' in lower) {
            lower.split('-').filter { it.length > 2 }.forEach { add(it) }
        }

        // Plurals & 3rd-person singular (-ies, -ves, -es, -s)
        if (lower.length > 4 && lower.endsWith("ies")) {
            add(lower.dropLast(3) + "y")
        }
        if (lower.length > 4 && lower.endsWith("ves")) {
            add(lower.dropLast(3) + "f")
            add(lower.dropLast(3) + "fe")
        }
        if (lower.length > 3 && lower.endsWith("es")) {
            add(lower.dropLast(2))
            add(lower.dropLast(1))
        }
        if (lower.length > 2 && lower.endsWith("s") && !lower.endsWith("ss")) {
            add(lower.dropLast(1))
        }

        // Past tense / participle (-ied, -ed)
        if (lower.length > 4 && lower.endsWith("ied")) {
            add(lower.dropLast(3) + "y")
        }
        if (lower.length > 4 && lower.endsWith("ed")) {
            val stem = lower.dropLast(2)
            add(stem)
            add(stem + "e")
            if (stem.length >= 3 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1))
            }
        }

        // Present participle / gerund (-ing)
        if (lower.length > 4 && lower.endsWith("ing")) {
            val stem = lower.dropLast(3)
            add(stem)
            add(stem + "e")
            if (stem.length >= 3 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1))
            }
        }
        if (lower.length > 5 && lower.endsWith("ying")) {
            add(lower.dropLast(4) + "ie")
        }

        // Comparatives & superlatives (-ier, -iest, -er, -est)
        if (lower.length > 4 && lower.endsWith("ier")) {
            add(lower.dropLast(3) + "y")
        }
        if (lower.length > 5 && lower.endsWith("iest")) {
            add(lower.dropLast(4) + "y")
        }
        if (lower.length > 4 && lower.endsWith("er")) {
            val stem = lower.dropLast(2)
            add(stem)
            add(stem + "e")
            if (stem.length >= 3 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1))
            }
        }
        if (lower.length > 5 && lower.endsWith("est")) {
            val stem = lower.dropLast(3)
            add(stem)
            add(stem + "e")
            if (stem.length >= 3 && stem.last() == stem[stem.length - 2]) {
                add(stem.dropLast(1))
            }
        }

        // Adverbs (-ily, -ly)
        if (lower.length > 4 && lower.endsWith("ily")) {
            add(lower.dropLast(3) + "y")
        }
        if (lower.length > 4 && lower.endsWith("ly")) {
            val stem = lower.dropLast(2)
            add(stem)
            add(stem + "le")
        }

        return candidates.toList()
    }

    private val irregularMap = mapOf(
        "am" to "be", "is" to "be", "are" to "be", "was" to "be", "were" to "be", "been" to "be", "being" to "be",
        "has" to "have", "had" to "have", "having" to "have",
        "does" to "do", "did" to "do", "done" to "do",
        "went" to "go", "gone" to "go", "goes" to "go",
        "ran" to "run", "running" to "run",
        "saw" to "see", "seen" to "see",
        "came" to "come", "coming" to "come",
        "took" to "take", "taken" to "take",
        "made" to "make", "making" to "make",
        "knew" to "know", "known" to "know",
        "thought" to "think",
        "bought" to "buy",
        "brought" to "bring",
        "caught" to "catch",
        "taught" to "teach",
        "fought" to "fight",
        "sought" to "seek",
        "wrote" to "write", "written" to "write",
        "spoke" to "speak", "spoken" to "speak",
        "broke" to "break", "broken" to "break",
        "chose" to "choose", "chosen" to "choose",
        "drove" to "drive", "driven" to "drive",
        "rode" to "ride", "ridden" to "ride",
        "rose" to "rise", "risen" to "rise",
        "fell" to "fall", "fallen" to "fall",
        "felt" to "feel",
        "kept" to "keep",
        "slept" to "sleep",
        "wept" to "weep",
        "swept" to "sweep",
        "crept" to "creep",
        "knelt" to "kneel",
        "dealt" to "deal",
        "meant" to "mean",
        "heard" to "hear",
        "held" to "hold",
        "told" to "tell",
        "sold" to "sell",
        "stood" to "stand",
        "understood" to "understand",
        "began" to "begin", "begun" to "begin",
        "drank" to "drink", "drunk" to "drink",
        "sang" to "sing", "sung" to "sing",
        "swam" to "swim", "swum" to "swim",
        "rang" to "ring", "rung" to "ring",
        "sank" to "sink", "sunk" to "sink",
        "shrank" to "shrink", "shrunk" to "shrink",
        "sprang" to "spring", "sprung" to "spring",
        "stole" to "steal", "stolen" to "steal",
        "wore" to "wear", "worn" to "wear",
        "tore" to "tear", "torn" to "tear",
        "swore" to "swear", "sworn" to "swear",
        "bore" to "bear", "born" to "bear", "borne" to "bear",
        "flew" to "fly", "flown" to "fly",
        "grew" to "grow", "grown" to "grow",
        "blew" to "blow", "blown" to "blow",
        "threw" to "throw", "thrown" to "throw",
        "drew" to "draw", "drawn" to "draw",
        "forgave" to "forgive", "forgiven" to "forgive",
        "forgot" to "forget", "forgotten" to "forget",
        "gave" to "give", "given" to "give",
        "ate" to "eat", "eaten" to "eat",
        "bit" to "bite", "bitten" to "bite",
        "hid" to "hide", "hidden" to "hide",
        "froze" to "freeze", "frozen" to "freeze",
        "woke" to "wake", "woken" to "wake",
        "shook" to "shake", "shaken" to "shake",
        "struck" to "strike",
        "stuck" to "stick",
        "dug" to "dig",
        "won" to "win",
        "spun" to "spin",
        "hung" to "hang",
        "swung" to "swing",
        "stung" to "sting",
        "clung" to "cling",
        "flung" to "fling",
        "slung" to "sling",
        "wrung" to "wring",
        "found" to "find",
        "bound" to "bind",
        "wound" to "wind",
        "ground" to "grind",
        "built" to "build",
        "sent" to "send",
        "spent" to "spend",
        "lent" to "lend",
        "bent" to "bend",
        "lost" to "lose",
        "shot" to "shoot",
        "led" to "lead",
        "fed" to "feed",
        "bred" to "breed",
        "bled" to "bleed",
        "fled" to "flee",
        "sped" to "speed",
        "met" to "meet",
        "lit" to "light",
        "slid" to "slide",
        "sat" to "sit",
        "spat" to "spit",
        "laid" to "lay",
        "paid" to "pay",
        "shone" to "shine",
        "left" to "leave",
        "got" to "get", "gotten" to "get",
        "said" to "say",
        "children" to "child",
        "men" to "man",
        "women" to "woman",
        "people" to "person",
        "feet" to "foot",
        "teeth" to "tooth",
        "mice" to "mouse",
        "geese" to "goose",
        "oxen" to "ox",
        "better" to "good", "best" to "good",
        "worse" to "bad", "worst" to "bad",
        "further" to "far", "farther" to "far", "furthest" to "far", "farthest" to "far",
        "elder" to "old", "eldest" to "old",
        "indices" to "index",
        "matrices" to "matrix",
        "vertices" to "vertex",
        "criteria" to "criterion",
        "phenomena" to "phenomenon",
        "analyses" to "analysis",
        "theses" to "thesis",
        "crises" to "crisis",
        "hypotheses" to "hypothesis"
    )
}
