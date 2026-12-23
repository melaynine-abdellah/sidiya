package app.sidiya.ui.transaction

import app.sidiya.parsing.TextNormalizer

/** Parses what the user typed ("2500", "2,500.50", "2 500", "٢٥٠٠٫٥") into minor units. Null when empty or invalid. */
object AmountInput {
    private const val MAX_LENGTH = 14

    /** Keeps what can be part of an amount. Keyboards offer a comma or an Arabic separator for the decimals. */
    fun clean(text: String): String =
        TextNormalizer.forNumbers(text).filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }.trimStart().take(MAX_LENGTH)

    fun toMinor(text: String): Long? {
        val t = clean(text).replace(" ", "")
        // The last separator starts the decimals when one or two digits follow it; the others group thousands.
        val decimal = DECIMALS.find(t)
        val major = (if (decimal != null) t.substring(0, decimal.range.first) else t).trimEnd('.', ',')
        if (major.isEmpty() && decimal == null) return null
        if (!GROUPED.matches(major) && !(major.isEmpty() && decimal != null)) return null
        val whole = major.filter(Char::isDigit).ifEmpty { "0" }.toLongOrNull() ?: return null
        return whole * 100 + (decimal?.groupValues?.get(1)?.padEnd(2, '0')?.toLong() ?: 0)
    }

    fun fromMinor(minor: Long?): String {
        if (minor == null) return ""
        val major = minor / 100
        val cents = minor % 100
        return if (cents == 0L) major.toString() else "$major.${cents.toString().padStart(2, '0')}"
    }

    private val DECIMALS = Regex("[.,](\\d{1,2})$")
    private val GROUPED = Regex("\\d+|\\d{1,3}([.,]\\d{3})+")
}
