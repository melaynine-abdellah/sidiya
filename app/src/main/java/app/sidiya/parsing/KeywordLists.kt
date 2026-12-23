package app.sidiya.parsing

/** The sections of parsing/keywords.txt, normalized on load. */
class KeywordLists private constructor(private val sections: Map<String, List<String>>) {

    operator fun get(section: String): List<String> =
        requireNotNull(sections[section]) { "Missing section [$section] in $RESOURCE" }

    companion object {
        private const val RESOURCE = "/parsing/keywords.txt"

        fun load(): KeywordLists {
            val text = requireNotNull(KeywordLists::class.java.getResourceAsStream(RESOURCE)) { "Missing $RESOURCE" }
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(text)
        }

        fun parse(text: String): KeywordLists {
            val sections = mutableMapOf<String, MutableList<String>>()
            var current: MutableList<String>? = null
            text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                if (line.startsWith("[") && line.endsWith("]")) {
                    current = sections.getOrPut(line.substring(1, line.length - 1)) { mutableListOf() }
                } else {
                    current?.add(TextNormalizer.forKeywords(line))
                }
            }
            return KeywordLists(sections)
        }
    }
}

/** Finds the phrases of one section. The matching rules are described at the top of keywords.txt. */
internal class KeywordMatcher(words: List<String>) {
    private val patterns = words.map(::pattern)

    fun containsIn(text: String): Boolean = patterns.any { it.containsMatchIn(text) }

    fun ranges(text: String): List<IntRange> = patterns.flatMap { p -> p.findAll(text).map { it.range } }

    /** Where the last match starts, or -1. */
    fun lastStart(text: String): Int = ranges(text).maxOfOrNull { it.first } ?: -1

    /** Replaces every match with spaces, so other lists no longer see it. */
    fun blankOut(text: String): String = patterns.fold(text) { t, p -> p.replace(t) { " ".repeat(it.value.length) } }

    private companion object {
        /** Anything but the end of the sentence. A dot inside a number does not end it. */
        const val GAP = "(?:[^\\n.;!?؟]|\\.(?=\\d)){0,60}?"

        fun pattern(entry: String): Regex {
            val whole = entry.startsWith("=")
            val parts = entry.removePrefix("=").split("...").map { it.trim() }
            return Regex(parts.joinToString(GAP) { part(it, whole) })
        }

        fun part(text: String, whole: Boolean): String {
            val word = Regex.escape(text)
            return when {
                text.any { it in 'a'..'z' } -> "(?<!\\p{L})$word(?:e|s|es)?(?!\\p{L})"
                whole -> "(?<!\\p{L})[وف]?$word(?!\\p{L})"
                else -> word
            }
        }
    }
}
