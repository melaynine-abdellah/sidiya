package app.sidiya.parsing

import java.text.Normalizer
import java.util.Locale

/** Spec §6.1. */
object TextNormalizer {

    /** Digits, separators, special spaces and direction marks. Keeps letters as they are. */
    fun forNumbers(input: String): String = buildString(input.length) {
        for (ch in input) {
            when {
                ch in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                ch in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                ch == '\u066C' -> append(',')
                ch == '\u066B' -> append('.')
                ch == '\n' -> append('\n')
                isInvisible(ch) -> Unit
                Character.isSpaceChar(ch) || ch == '\t' -> append(' ')
                else -> append(ch)
            }
        }
    }

    /** For keyword matching only: also unifies Arabic letters, strips accents and diacritics, lower-cases. */
    fun forKeywords(input: String): String {
        val decomposed = Normalizer.normalize(forNumbers(input), Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue // tashkeel, hamza marks, accents
            when (ch) {
                '\u0640' -> Unit // tatweel
                '\u0649' -> sb.append('\u064A') // alef maksura -> yeh
                '\u0629' -> sb.append('\u0647') // teh marbuta -> heh
                '\u2019' -> sb.append('\'')
                else -> sb.append(ch)
            }
        }
        return sb.toString().lowercase(Locale.ROOT).replace(WHITESPACE, " ")
    }

    /** Direction marks, embeddings, isolates and zero-width characters that phones put around numbers. */
    private fun isInvisible(ch: Char): Boolean =
        ch == '\r' || ch == '\u061C' || ch == '\uFEFF' || ch in '\u200B'..'\u200F' ||
            ch in '\u202A'..'\u202E' || ch in '\u2060'..'\u2069'

    private val WHITESPACE = Regex(" +")
}
