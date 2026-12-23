package app.sidiya.parsing

import app.sidiya.data.entity.Confidence

/**
 * Spec §6.2. Works on text from [TextNormalizer.forKeywords].
 * The one error that must never happen: taking the balance after the payment as its amount.
 */
class AmountParser(kw: KeywordLists) {

    enum class Role { AMOUNT, BALANCE, FEE, PHONE, REFERENCE }

    data class Result(
        val amountMinor: Long?,
        val feeMinor: Long?,
        val confidence: Confidence,
        val balanceMinor: Long? = null,
        /** The chosen amount had a currency next to it. */
        val hasCurrency: Boolean = false,
    )

    private class Candidate(val start: Int, val end: Int, val digits: String, val plain: Boolean, val minor: Long?) {
        var score = 0
        var role = Role.AMOUNT
        var hasCurrency = false
        var oldCurrency = false
        /** An explicit "montant" / "مبلغ" stands between the balance word and this number. */
        var labelled = false
        /** Where the words that belong to this number end. */
        var contextEnd = end
        val value: Long? get() = minor?.let { if (oldCurrency) it / 10 else it }?.takeIf { it > 0 }
    }

    private val balance = KeywordMatcher(kw["balance"])
    private val balanceExcept = KeywordMatcher(kw["balance_except"])
    private val balanceChange = KeywordMatcher(kw["balance_change"])
    private val fee = KeywordMatcher(kw["fee"])
    private val feeExcept = KeywordMatcher(kw["fee_except"])
    private val label = KeywordMatcher(kw["amount_label"])

    private val currency = kw["currency"].alternatives()
    private val oldWord = kw["old_word"].alternatives()
    private val oldCurrency = kw["old_currency"].toSet()

    private val currencyAfter = Regex("^\\s*(?:($oldWord)s?\\s+)?($currency)(?!\\p{L})(?:\\s+($oldWord)(?!\\p{L}))?")
    private val currencyBefore = Regex("(?<!\\p{L})($currency)\\s*:?\\s*$")
    private val amountBefore = Regex("(?:(?<!\\p{L})(?:${kw["amount_before"].alternatives()})|(?:${kw["amount_label"].alternatives()}))\\s*:?\\s*$")
    private val referenceBefore = Regex("(?:${kw["reference"].joinToString("|") { if (it.first() in 'a'..'z') "(?<!\\p{L})" + Regex.escape(it) else Regex.escape(it) }})[\\s:#.°º]*$")
    private val balanceAfter = Regex("^\\s*(?:$currency)?\\s*(?:est|هو|هي|is)\\s[^\\n.\\d]{0,20}?(?:solde|رصيد|balance)")
    private val feeAfter = Regex("^\\s*(?:$currency)?\\s*(?:de |en )?(?:${kw["fee"].alternatives()})(?!\\p{L})")
    private val unitAfter = Regex("(?<![\\d.,])\\d+(?:[.,]\\d+)?(?=\\s?(?:${kw["unit"].alternatives()})s?(?!\\p{L}))")
    private val gluedCurrency = Regex("^(?:(?:$currency)[\\d.,]+|[\\d.,]+(?:$currency))$")

    fun parse(text: String): Result {
        val masked = mask(text)
        val candidates = NUMBER.findAll(masked).map(::toCandidate).toList()

        var contextStart = 0
        candidates.forEachIndexed { i, c ->
            val afterEnd = minOf(c.end + AFTER, candidates.getOrNull(i + 1)?.start ?: masked.length)
            assign(c, sentenceBefore(masked, contextStart, c.start), masked.substring(c.end, afterEnd))
            // The next number starts a new context after this one, but a phone or a reference does not break a
            // sentence: "solde du compte 22000000: 4 500 MRU" is still a balance.
            if (c.hasCurrency || c.role == Role.BALANCE || c.role == Role.FEE) contextStart = c.contextEnd
        }

        var amounts = candidates.filter { it.role == Role.AMOUNT && it.value != null }
        var promoted: Candidate? = null
        if (amounts.isEmpty()) {
            // "Paiement des frais de scolarité 5 000 MRU": the only number there is the payment itself.
            promoted = candidates.filter { it.role == Role.FEE && it.value != null }.maxByOrNull { it.value!! }
                ?: candidates.firstOrNull { it.role == Role.BALANCE && it.labelled && it.value != null }
            amounts = listOfNotNull(promoted)
        }
        val feeMinor = candidates.firstOrNull { it.role == Role.FEE && it !== promoted }?.value
        val balanceMinor = candidates.lastOrNull { it.role == Role.BALANCE && it !== promoted }?.value
        val best = amounts.maxByOrNull { it.score } ?: return Result(null, feeMinor, Confidence.NONE, balanceMinor)

        val rivals = amounts.any { it !== best && it.score >= best.score - 1 && it.value != best.value }
        val confidence = if (best.hasCurrency && !rivals && promoted == null) Confidence.HIGH else Confidence.LOW
        return Result(best.value, feeMinor, confidence, balanceMinor, best.hasCurrency)
    }

    private fun assign(c: Candidate, before: String, after: String) {
        val next = currencyAfter.find(after)
        val token = next?.groupValues?.get(2) ?: currencyBefore.find(before)?.groupValues?.get(1)
        c.hasCurrency = token != null
        c.oldCurrency = token in oldCurrency ||
            next != null && (next.groupValues[1].isNotEmpty() || next.groupValues[3].isNotEmpty())

        val balanceAt = balance.lastStart(balanceExcept.blankOut(before))
        val feeAt = fee.lastStart(feeExcept.blankOut(before))
        val labelAt = label.lastStart(before)
        c.labelled = labelAt > balanceAt
        // "15 300 MRU est votre nouveau solde": those words are used up by this number.
        val saidAfter = balanceAfter.find(after) ?: feeAfter.find(after)
        if (saidAfter != null) c.contextEnd = c.end + saidAfter.range.last + 1

        c.role = when {
            !c.hasCurrency && c.plain && c.digits.length == 8 && c.digits[0] in '2'..'4' -> Role.PHONE
            !c.hasCurrency && c.plain && c.digits.length >= 9 -> Role.REFERENCE
            !c.hasCurrency && referenceBefore.containsMatchIn(before) -> Role.REFERENCE
            balanceAfter.containsMatchIn(after) -> Role.BALANCE
            balanceAt >= 0 && balanceChange.lastStart(before) < balanceAt -> Role.BALANCE
            feeAt >= 0 && labelAt < feeAt -> Role.FEE
            feeAfter.containsMatchIn(after) -> Role.FEE
            else -> Role.AMOUNT
        }
        if (c.hasCurrency) c.score += 3
        if (amountBefore.containsMatchIn(before)) c.score += 2
    }

    /** The words before the number, from its own sentence. A label alone on its line still counts: "Solde:\n4 500". */
    private fun sentenceBefore(text: String, from: Int, to: Int): String {
        val s = text.substring(from, to)
        val cut = SENTENCE_END.findAll(s).map { it.range.last + 1 }.lastOrNull { end -> s.substring(end).any(Char::isLetter) }
        return if (cut != null) s.substring(cut) else s
    }

    private fun toCandidate(m: MatchResult): Candidate {
        val raw = m.value
        // A separator followed by 1-2 digits at the very end is a decimal part; every other separator groups thousands.
        val decimal = DECIMAL_TAIL.find(raw)
        val whole = (if (decimal != null) raw.substring(0, decimal.range.first) else raw).filter { it.isDigit() }
        val cents = decimal?.groupValues?.get(1)?.padEnd(2, '0') ?: "00"
        val minor = if (whole.length > 15) null else whole.toLongOrNull()?.let { it * 100 + cents.toLong() }
        return Candidate(m.range.first, m.range.last + 1, raw.filter { it.isDigit() }, raw.all { it.isDigit() }, minor)
    }

    /** Hides numbers that are never money, keeping every position. */
    private fun mask(text: String): String {
        var t = text
        for (r in MASKS) t = r.replace(t) { " ".repeat(it.value.length) }
        t = unitAfter.replace(t) { " ".repeat(it.value.length) }
        return MIXED_TOKEN.replace(t) { if (gluedCurrency.matches(it.value.trimEnd('.', ',', '-'))) it.value else " ".repeat(it.value.length) }
    }

    private companion object {
        const val AFTER = 40
        const val MONTHS = "janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre|" +
            "january|february|march|april|may|june|july|august|september|october|november|december|" +
            "jan|feb|fev|mar|apr|avr|jun|jul|aug|sep|oct|nov|dec|" +
            "يناير|فبراير|مارس|ابريل|مايو|يونيو|يوليو|اغسطس|اغشت|سبتمبر|شتمبر|اكتوبر|نوفمبر|ديسمبر|دجمبر"
        val MASKS = listOf(
            Regex("(?<!\\d)\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}(?!\\d)"),
            Regex("(?<!\\d)\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}(?!\\d)"),
            Regex("(?<!\\d)\\d{1,2}/\\d{1,2}(?!\\d)"),
            Regex("(?<!\\d)\\d{1,2}(?:er)?\\s(?:$MONTHS)(?!\\p{L})(?:\\s\\d{4}(?!\\d))?"),
            Regex("(?<!\\d)\\d{1,2}:\\d{2}(:\\d{2})?(?!\\d)"),
            Regex("(?<!\\d)\\d{1,2}\\s?h\\s?\\d{2}(?!\\d)"),
            Regex("(?<!\\d)\\d{1,2}\\s?[hj]\\s?/\\s?\\d{1,2}(?!\\d)"),
            Regex("(?<!\\d)(\\+|00)222[\\s-]?"),
            Regex("(?<!\\d)[234]\\d(?: \\d{2}){3}(?!\\d)"), // 22 00 00 00
            Regex("(?<![\\p{L}\\d])\\d{0,8}[*•x]{2,}\\d{0,8}(?![\\p{L}\\d])"), // 22****45
            Regex("(?:[*#]\\d+)+#?"), // *888#
            Regex("(?<![\\d.,])\\d+(?:[.,]\\d+)?\\s?[%٪]"),
        )

        /** Transaction ids such as "clk5a1b2c3". */
        val MIXED_TOKEN = Regex("(?<![\\p{L}\\d])(?=[a-z\\d.,-]*[a-z])(?=[a-z\\d.,-]*\\d)[a-z\\d][a-z\\d.,-]{3,}(?![\\p{L}\\d])")
        val NUMBER = Regex("(?<!\\d)(\\d{1,3}(?:[ ,.]\\d{3}(?!\\d))+(?:[.,]\\d{1,2}(?!\\d))?|\\d+(?:[.,]\\d{1,2}(?!\\d))?)(?!\\d)")
        val DECIMAL_TAIL = Regex("[.,](\\d{1,2})$")
        val SENTENCE_END = Regex("[\\n!?؟;]|\\.(?=\\s|$)")

        fun List<String>.alternatives() = sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    }
}
