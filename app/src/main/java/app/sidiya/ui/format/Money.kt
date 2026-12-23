package app.sidiya.ui.format

import kotlin.math.abs

/** §8: how amounts look. [oldOuguiya] multiplies by 10 on screen only; amounts are always saved in new ouguiya. */
data class MoneyStyle(
    val oldOuguiya: Boolean = false,
    val arabicDigits: Boolean = false,
    val separator: Char = ',',
)

object Money {
    /** 250000 minor → "2,500". Shows cents only when there are some (§8). */
    fun format(minor: Long, style: MoneyStyle = MoneyStyle()): String {
        val shown = abs(if (style.oldOuguiya) minor * 10 else minor)
        // A no-break space keeps "2 500" on one line and in order inside Arabic text.
        val separator = if (style.separator == ' ') "\u00A0" else style.separator.toString()
        val major = (shown / 100).toString().reversed().chunked(3).joinToString(separator).reversed()
        val cents = shown % 100
        val text = (if (minor < 0) "-" else "") + major + if (cents == 0L) "" else "." + cents.toString().padStart(2, '0')
        return if (style.arabicDigits) toArabicDigits(text) else text
    }

    fun toArabicDigits(text: String): String = buildString(text.length) {
        for (ch in text) append(
            when (ch) {
                in '0'..'9' -> '\u0660' + (ch - '0')
                ',' -> '\u066C'
                '.' -> '\u066B'
                else -> ch
            },
        )
    }
}
