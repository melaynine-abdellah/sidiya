package app.sidiya.parsing

import app.sidiya.data.entity.Direction

/** Spec §6.3. */
class DirectionDetector(kw: KeywordLists) {
    /** [strong]: a phrase that states the direction, not only a noun such as "paiement". */
    data class Result(val direction: Direction, val strong: Boolean, val hasKeyword: Boolean)

    private val out = KeywordMatcher(kw["out"])
    private val incoming = KeywordMatcher(kw["in"])
    private val outWeak = KeywordMatcher(kw["out_weak"])
    private val incomingWeak = KeywordMatcher(kw["in_weak"])

    fun detect(normalized: String): Result {
        val strong = strongIn(normalized)
        if (strong != null) {
            // Two directions in one text: the first sentence that names one is about this payment.
            val direction = if (strong != Direction.UNKNOWN) strong
            else normalized.split(SENTENCE).firstNotNullOfOrNull(::strongIn) ?: Direction.UNKNOWN
            return Result(direction, strong = true, hasKeyword = true)
        }
        val isOut = outWeak.containsIn(normalized)
        val isIn = incomingWeak.containsIn(normalized)
        val direction = when {
            isOut && !isIn -> Direction.OUT
            isIn && !isOut -> Direction.IN
            else -> Direction.UNKNOWN
        }
        return Result(direction, strong = false, hasKeyword = isOut || isIn)
    }

    /** Null when no phrase matches, UNKNOWN when both kinds do. */
    private fun strongIn(text: String): Direction? {
        val o = out.ranges(text)
        val i = incoming.ranges(text)
        val isOut = o.any { a -> i.none { it.covers(a) } }
        val isIn = i.any { a -> o.none { it.covers(a) } }
        return when {
            isOut && isIn -> Direction.UNKNOWN
            isOut -> Direction.OUT
            isIn -> Direction.IN
            else -> null
        }
    }

    private fun IntRange.covers(other: IntRange) =
        first <= other.first && last >= other.last && (last - first) > (other.last - other.first)

    private companion object {
        val SENTENCE = Regex("[\\n!?؟;]|\\.(?!\\d)")
    }
}
