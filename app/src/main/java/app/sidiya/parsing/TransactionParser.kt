package app.sidiya.parsing

import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.RawStatus

data class ParseResult(
    val status: RawStatus,
    val amountMinor: Long? = null,
    val feeMinor: Long? = null,
    val confidence: Confidence = Confidence.NONE,
    val direction: Direction = Direction.UNKNOWN,
    val counterpartyRaw: String? = null,
    val counterpartyKey: String? = null,
    val balanceMinor: Long? = null,
)

/** Plain rules, no AI (§6). Everything it extracts, the user can correct. */
class TransactionParser(kw: KeywordLists) {
    private val amounts = AmountParser(kw)
    private val directions = DirectionDetector(kw)
    private val parties = CounterpartyExtractor()
    private val notDone = KeywordMatcher(kw["not_done"])
    private val notDoneExcept = KeywordMatcher(kw["not_done_except"])
    private val otp = KeywordMatcher(kw["otp"])
    private val otpExcept = KeywordMatcher(kw["otp_except"])
    private val done = KeywordMatcher(kw["done"])
    private val ads = KeywordMatcher(kw["ads"])

    /** [promo]: posted on a channel the app uses for adverts, so only a clearly completed payment counts. */
    fun parse(text: String, promo: Boolean = false): ParseResult {
        if (text.isBlank()) return ParseResult(RawStatus.FAILED)
        val normalized = TextNormalizer.forKeywords(text)
        val direction = directions.detect(normalized)
        val amount = amounts.parse(normalized)
        return if (isPayment(normalized, direction, amount, promo)) result(text, direction.direction, amount)
        else ParseResult(RawStatus.NOT_TRANSACTION)
    }

    /** For "this is a payment" in the capture log: reads what it can without deciding anything. */
    fun extract(text: String): ParseResult {
        val normalized = TextNormalizer.forKeywords(text)
        return result(text, directions.detect(normalized).direction, amounts.parse(normalized))
    }

    private fun isPayment(text: String, direction: DirectionDetector.Result, amount: AmountParser.Result, promo: Boolean): Boolean {
        if (notDone.containsIn(notDoneExcept.blankOut(text))) return false
        val completed = done.containsIn(text)
        val clear = completed && direction.strong
        if (otp.containsIn(otpExcept.blankOut(text)) && !(clear && amount.hasCurrency)) return false
        if ((promo || ads.containsIn(text) || PERCENT.containsMatchIn(text)) && !clear) return false
        return when {
            direction.hasKeyword -> amount.amountMinor != null || completed
            // Unknown wording, but it names a sum of money: better one question too many than a lost payment.
            else -> amount.hasCurrency
        }
    }

    private fun result(text: String, direction: Direction, amount: AmountParser.Result): ParseResult {
        val party = parties.extract(TextNormalizer.forNumbers(text), direction)
        return ParseResult(
            status = RawStatus.PARSED,
            amountMinor = amount.amountMinor,
            feeMinor = amount.feeMinor,
            confidence = amount.confidence,
            direction = direction,
            counterpartyRaw = party?.raw,
            counterpartyKey = party?.key,
            balanceMinor = amount.balanceMinor,
        )
    }

    companion object {
        /** Bump when rules change so old raw notifications are re-processed (§4.2). */
        const val VERSION = 2
        private val PERCENT = Regex("\\d\\s?[%٪]")
    }
}
