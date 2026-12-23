package app.sidiya.parsing

import app.sidiya.data.entity.Direction

/** Spec §6.4: best effort, null is fine. Works on text from [TextNormalizer.forNumbers]. */
class CounterpartyExtractor {
    data class Result(val raw: String, val key: String)

    fun extract(text: String, direction: Direction = Direction.UNKNOWN): Result? {
        if (direction != Direction.OUT) SENDER_FIRST.find(text)?.let { m -> name(m.groupValues[1])?.let { return it } }
        val to = TO.findAll(text) + UNACCENTED_TO.findAll(text)
        // "من" is a common word: when money went out it only counts in the sentence that names the sum.
        val from = FROM.findAll(text).filter { direction == Direction.IN || sentenceAt(text, it.range.first).any(Char::isDigit) }
        val ordered = if (direction == Direction.IN) from else to.sortedBy { it.range.first } + from
        ordered.forEach { m -> partyAt(text, m.range.last + 1)?.let { return it } }
        // No "to" or "from": a phone number alone is still the other side, unless it is a help line.
        return PHONE.findAll(text).firstOrNull { NOT_A_PARTY.none { r -> r.containsMatchIn(text.substring(0, it.range.first)) } }
            ?.let { phone(it.value) }
    }

    private fun sentenceAt(text: String, at: Int): String {
        val start = SENTENCE_END.findAll(text).lastOrNull { it.range.last < at }?.range?.last?.plus(1) ?: 0
        val end = SENTENCE_END.find(text, at)?.range?.first ?: text.length
        return text.substring(start, end)
    }

    /** Reads a phone, a name, or both ("AHMED (22334455)") starting at [start]. */
    private fun partyAt(text: String, start: Int): Result? {
        var rest = text.substring(start)
        while (true) rest = FILLER.find(rest)?.let { rest.substring(it.range.last + 1) } ?: break
        if (OWN.containsMatchIn(rest)) return null

        PHONE_START.find(rest)?.let { m ->
            val after = rest.substring(m.range.last + 1).trimStart(' ', '-', '(', ':')
            val label = if (after.firstOrNull()?.isUpperCase() == true) name(NAME_START.find(after)?.value.orEmpty()) else null
            return phone(m.value, label?.raw)
        }
        val chunk = NAME_START.find(rest)?.value ?: return null
        val named = name(chunk) ?: return null
        val number = rest.substring(chunk.length).trimStart(' ', '-', '(', ':')
        return if (chunk.trimEnd().endsWith(named.raw)) PHONE_START.find(number)?.let { phone(it.value, named.raw) } ?: named else named
    }

    private fun phone(raw: String, name: String? = null): Result {
        val number = raw.removePrefix("+").removePrefix("00").trim().filter { !it.isWhitespace() && it != '-' }
            .let { if (it.length > 8 && it.startsWith("222")) it.substring(3) else it }
        return Result(name ?: number, "tel:$number")
    }

    private fun name(chunk: String): Result? {
        var n = STOP.find(chunk)?.let { chunk.substring(0, it.range.first) } ?: chunk
        while (true) n = TRAILING.find(n)?.let { n.substring(0, it.range.first) } ?: break
        n = n.trim(' ', '-', '–', '"', '\'', '«', '»', '*').take(MAX)
        if (n.count(Char::isLetter) < 2) return null
        val key = TextNormalizer.forKeywords(n).filter { it.isLetterOrDigit() || it == ' ' }.trim()
        return if (key.length < 2) null else Result(n, "name:$key")
    }

    private companion object {
        const val MAX = 40
        private val I = setOf(RegexOption.IGNORE_CASE)
        const val PHONE_BODY = "(?:(?:\\+|00)222[\\s-]?)?(?:[234]\\d{7}|[234]\\d(?: \\d{2}){3}|[234]\\d[*•xX]{2,6}\\d{2,4})"

        val PHONE = Regex("(?<!\\d)$PHONE_BODY(?!\\d)")
        val PHONE_START = Regex("^$PHONE_BODY(?!\\d)")
        val NAME_START = Regex("^(?:[^\\d\\n.,:;!?،؛()|]|\\.(?=\\p{L})){2,80}")

        val TO = Regex("(?<![\\p{L}\\d])(?:(?:إلى|الى|إلي|الي|لصالح|لفائدة|المستفيد|vers|à|au|aux|chez|en faveur de|b[ée]n[ée]ficiaire|to|at)(?!\\p{L})|لـ+)", I)
        /** "envoye 100 MRU a 45454545": only before a number or a capital, because "a" is also a verb. */
        val UNACCENTED_TO = Regex("(?<![\\p{L}\\d])a(?=\\s+(?:\\+?\\d{8}|[A-Z]{2}))")
        val FROM = Regex(
            "(?<![\\p{L}\\d])(?:من طرف|من قبل|أرسل لك|ارسل لك|أرسل إليك|حول لك|حولت لك|من|المرسل|de la part de|from|exp[ée]diteur|(?<=(?:MRU|UM|MRO|uguiya|uguiyas|أوقية)\\s)de)(?!\\p{L})", I,
        )
        val SENDER_FIRST = Regex("(?:^|[\\n.!:])\\s*([^\\n.,:;!?\\d]{2,40}?)\\s+(?:vous a (?:envoy|transf|pay|vir)|(?:has )?(?:sent|paid) you)", I)

        /** Words between "to" and the name that are not part of it. */
        val FILLER = Regex("^(?:[\\s:،,\\-«\"]+|(?:compte|num[ée]ro|n°|client|marchand|commer[cç]ant|agent|b[ée]n[ée]ficiaire|حساب|الحساب|رقم|الرقم|الهاتف|هاتف|العميل|الزبون|التاجر|الوكيل|السيد|السيدة|محفظة|المحفظة|account|number|merchant|wallet|mme|mr|m\\.)(?!\\p{L})|(?-i:le|la|l'|the)(?!\\p{L}))", I)
        val OWN = Regex("^(?:حسابك|حسابكم|حسابي|رصيدك|رصيدكم|محفظتك|محفظتكم|هاتفك|votre|vos|mon|vous|your|you|my|me)(?!\\p{L})", I)
        val STOP = Regex(
            "\\s(?:via|par|pour|avec|r[ée]f|r[ée]f[ée]rence|effectu[ée]e?|r[ée]ussie?|a [ée]t[ée]|est|votre|nouveau|solde|frais|montant|transaction|date|" +
                "on|has|was|is|for|your|new|balance|fees?|ref|successful|successfully|using|" +
                "بتاريخ|يوم|في|عبر|بمبلغ|مبلغ|المبلغ|بقيمة|قيمة|رصيدك|رصيدكم|الرصيد|رسوم|بنجاح|رقم|الساعة|وقد|تم|تمت|إلى|الى|من|على|لدى|MRU|UM|MRO)(?!\\p{L}).*$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val TRAILING = Regex("[\\s\\-–]+(?:le|la|les|de|du|des|au|à|en|et|n|no|n°|و|عن|at|the|and)?[\\s\\-–]*$", I)
        val SENTENCE_END = Regex("[\\n!?؟;]|\\.(?=\\s|$)")
        private val HELP_LINE = Regex("(?:appelez|contactez|assistance|service client|call|support|اتصل|الاتصال|للاستفسار|للمساعدة|خدمة العملاء)[^\\n]{0,30}$", I)
        private val OWN_LINE = Regex("(?:حسابك|حسابكم|حسابي|رصيدك|رصيدكم|محفظتك|محفظتكم|votre (?:compte|num[ée]ro|wallet)|your (?:account|number|wallet))(?:[\\s:]|رقم|n°|num[ée]ro|number)*$", I)
        val NOT_A_PARTY = listOf(HELP_LINE, OWN_LINE)
    }
}
