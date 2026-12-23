package app.sidiya.parsing

import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.RawStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionParserTest {
    private val parser = TransactionParser(KeywordLists.load())

    private data class Fixture(val line: Int, val title: String, val text: String, val amount: Long?, val direction: Direction?, val party: String?, val status: RawStatus)

    private fun fixtures(): List<Fixture> {
        val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/notifications.tsv"))
        return stream.bufferedReader().readLines().mapIndexedNotNull { i, line ->
            if (line.isBlank() || line.startsWith("#")) return@mapIndexedNotNull null
            val c = line.split('\t')
            fun opt(s: String) = s.takeIf { it != "-" }
            Fixture(
                line = i + 1, title = c[1], text = c[2].replace("\\n", "\n"),
                amount = opt(c[3])?.toLong(), direction = opt(c[4])?.let(Direction::valueOf),
                party = opt(c[5]), status = RawStatus.valueOf(c[6]),
            )
        }
    }

    @Test
    fun `every fixture parses as expected`() {
        val failures = fixtures().mapNotNull { f ->
            val r = parser.parse(f.title + "\n" + f.text)
            val got = listOf(r.status, r.amountMinor, if (r.status == RawStatus.PARSED) r.direction else null, r.counterpartyKey)
            val want = listOf(f.status, f.amount, f.direction, f.party)
            if (got != want) "line ${f.line}: \"${f.text}\"\n   want $want\n   got  $got" else null
        }
        assertEquals("Fixture failures:\n" + failures.joinToString("\n"), 0, failures.size)
    }

    @Test
    fun `fee is kept apart from the amount`() {
        val r = parser.parse("Vous avez envoyé 10 000 MRU vers 36123456. Frais: 50 MRU. Nouveau solde: 4 500 MRU")
        assertEquals(1_000_000L, r.amountMinor)
        assertEquals(5_000L, r.feeMinor)
    }

    @Test
    fun `balance after the payment is kept apart`() {
        val r = parser.parse("تم دفع 2500 MRU إلى 22000000. رصيدك الحالي 15 300 MRU")
        assertEquals(250_000L, r.amountMinor)
        assertEquals(1_530_000L, r.balanceMinor)
    }

    @Test
    fun `amount next to a currency with no rival is high confidence`() {
        assertEquals(Confidence.HIGH, parser.parse("تم دفع 2500 MRU إلى 22000000").confidence)
    }

    @Test
    fun `amount with no currency is low confidence`() {
        assertEquals(Confidence.LOW, parser.parse("Paiement 2500 effectué").confidence)
    }

    @Test
    fun `payment word with no amount is still a payment with no amount`() {
        val r = parser.parse("Paiement effectué avec succès")
        assertEquals(RawStatus.PARSED, r.status)
        assertEquals(null, r.amountMinor)
        assertEquals(Confidence.NONE, r.confidence)
    }

    @Test
    fun `blank text is a failure`() {
        assertEquals(RawStatus.FAILED, parser.parse("  ").status)
    }
}
