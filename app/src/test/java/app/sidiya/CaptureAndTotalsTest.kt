package app.sidiya

import androidx.lifecycle.SavedStateHandle
import app.sidiya.capture.Line
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.RawStatus
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.repo.Accounts
import app.sidiya.data.repo.TransactionRepository.Classified
import app.sidiya.ui.format.bounds
import app.sidiya.ui.transaction.Draft
import app.sidiya.ui.transaction.TransactionState
import app.sidiya.ui.transaction.TransactionViewModel
import app.sidiya.ui.transaction.totalsOf
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class CaptureAndTotalsTest {
    private lateinit var t: TestData
    private val minute = 60_000L

    @Before fun open() { t = TestData() }
    @After fun close() = t.close()

    private val pay = "تم دفع 2500 MRU إلى 22000000"

    @Test fun `a payment is saved once, however often its notification is posted`() = runBlocking {
        assertEquals(1, t.notify(pay, key = "k").size)
        assertEquals(0, t.notify(pay, key = "k").size) // seen again after a reconnect
        assertEquals(0, t.notify(pay, key = "k", at = t.now + minute).size) // posted again
        assertEquals(1, t.tx.all().size)
        assertEquals(1, t.notify(pay, key = "k", at = t.now + 30 * minute).size) // a second identical payment
    }

    @Test fun `messages that pile up in one notification count once each`() = runBlocking {
        val a = Line("تم دفع 100 MRU إلى 22000000", t.now)
        val b = Line("تم دفع 200 MRU إلى 33000000", t.now + minute)
        val c = Line("تم دفع 200 MRU إلى 33000000", t.now + 2 * minute)
        assertEquals(1, t.notify(a.text, SMS, t.now, key = "thread", lines = listOf(a)).size)
        assertEquals(1, t.notify(b.text, SMS, t.now + minute, key = "thread", lines = listOf(a, b)).size)
        assertEquals(1, t.notify(c.text, SMS, t.now + 2 * minute, key = "thread", lines = listOf(a, b, c)).size)
        assertEquals(listOf(10_000L, 20_000L, 20_000L), t.tx.all().map { it.amountMinor })
    }

    @Test fun `the same payment by app and by SMS is one, two apps are two`() = runBlocking {
        assertEquals(1, t.notify(pay).size)
        assertEquals(0, t.notify(pay, SMS, t.now + minute).size)
        assertEquals(1, t.notify(pay, MASRVI, t.now + minute, title = "Masrvi").size)
    }

    @Test fun `cash added by hand never hides a captured payment`() = runBlocking {
        t.repo.addManual(Accounts.CASH, 250_000, t.category("groceries").id, t.now, null, Direction.OUT)
        assertEquals(1, t.notify(pay).size)
    }

    @Test fun `adverts and hidden texts are kept in the log only`() = runBlocking {
        assertEquals(0, t.notify("اربح 5000 MRU مع عرضنا الجديد! اشترك الآن").size)
        assertEquals(0, t.notify("Payez 500 MRU", at = t.now + 1, channel = "2 Promotion News").size)
        assertEquals(0, t.notify("Sensitive notification content hidden", at = t.now + 2).size)
        assertEquals(listOf(RawStatus.NOT_TRANSACTION, RawStatus.NOT_TRANSACTION, RawStatus.FAILED), t.db.rawNotificationDao().all().map { it.status })
    }

    @Test fun `home, list and summary agree`() = runBlocking {
        val food = t.category("groceries")
        val loan = t.category("loan_given")
        t.repo.addManual(Accounts.CASH, 100_000, food.id, t.now, null, Direction.OUT)
        t.repo.addManual(BANKILY, 55_000, t.category("phone").id, t.now, null, Direction.OUT)
        t.repo.addManual(BANKILY, 900_000, loan.id, t.now, null, Direction.OUT) // does not count
        t.repo.addManual(BANKILY, 700_000, t.category("salary").id, t.now, null, Direction.IN)
        t.notify(pay) // not sorted yet
        val withFee = t.notify("تم تحويل 1000 MRU إلى 33000000 الرسوم 10 MRU", at = t.now + minute).single()
        t.repo.classify(withFee, food.id, ClassifiedBy.USER_SHEET)

        val (start, end) = YearMonth.from(Instant.ofEpochMilli(t.now).atZone(ZoneId.systemDefault())).bounds()
        val spent = 100_000L + 55_000 + 101_000
        assertEquals(spent, t.tx.observeSpending(start, end).first())
        assertEquals(spent, t.tx.observeSpendPoints(start, end).first().sumOf { it.amountMinor })
        val list = totalsOf(t.tx.observeFiltered(start, end, null, false, null, null, null, null, null, null).first())
        assertEquals(spent, list.spentMinor)
        assertEquals(700_000, list.incomeMinor)
        assertEquals(1, list.waiting)
        assertEquals(spent, t.tx.observeByCategory(CategoryKind.EXPENSE, start, end).first().filter { it.countsInTotals }.sumOf { it.total })
        assertEquals(spent, t.tx.observeAccountStats(start, end).first().sumOf { it.spentMinor })
        assertEquals(250_000, t.tx.observeUnsorted(start, end).first().total)
    }

    @Test fun `search finds what was typed and nothing by wildcard`() = runBlocking {
        t.repo.addManual(Accounts.CASH, 100_000, t.category("groceries").id, t.now, "خبز 100%", Direction.OUT)
        t.repo.addManual(Accounts.CASH, 200_000, t.category("groceries").id, t.now, "حليب", Direction.OUT)
        suspend fun find(q: String, amount: Long? = null) =
            t.tx.observeFiltered(0, Long.MAX_VALUE, null, false, null, null, null, app.sidiya.ui.transaction.escapeLike(q), app.sidiya.ui.transaction.escapeLike(q), amount).first().size
        assertEquals(1, find("خبز"))
        assertEquals(1, find("%"))
        assertEquals(0, find("_"))
        assertEquals(1, find("2000", 200_000))
    }

    @Test fun `without an amount nothing is classified`() = runBlocking {
        val id = t.notify("تم الدفع بنجاح إلى 22000000").single()
        val food = t.category("groceries").id
        assertEquals(Classified.NEEDS_AMOUNT, t.repo.classify(id, food, ClassifiedBy.USER_REVIEW))
        assertEquals(TxStatus.PENDING, t.tx.get(id)!!.status)
        assertEquals(Classified.DONE, t.repo.classify(id, food, ClassifiedBy.USER_SHEET, amountMinor = 30_000))
        assertEquals(30_000L, t.tx.get(id)!!.amountMinor)
    }

    @Test fun `turning the direction around drops a category that no longer fits`() = runBlocking {
        val id = t.notify(pay).single()
        t.repo.classify(id, t.category("groceries").id, ClassifiedBy.USER_SHEET)
        t.repo.edit(id) { it.copy(direction = Direction.IN) }
        val tx = t.tx.get(id)!!
        assertNull(tx.categoryId)
        assertEquals(TxStatus.PENDING, tx.status)
    }

    @Test fun `ignoring and taking it back restores the category`() = runBlocking {
        val id = t.notify(pay).single()
        t.repo.classify(id, t.category("groceries").id, ClassifiedBy.USER_SHEET)
        t.repo.setIgnored(id, true)
        assertEquals(TxStatus.IGNORED, t.tx.get(id)!!.status)
        t.repo.setIgnored(id, false)
        assertEquals(TxStatus.CLASSIFIED, t.tx.get(id)!!.status)
    }

    @Test fun `suggestions learn, and three equal choices in a row are automatic`() = runBlocking {
        val health = t.category("health")
        val all = t.db.categoryDao().active()
        repeat(3) { i ->
            val id = t.notify(pay, at = t.now + i * 30 * minute).single()
            assertNull(t.engine.automatic(t.tx.get(id)!!, all))
            t.repo.classify(id, health.id, ClassifiedBy.USER_SHEET)
        }
        val next = t.tx.get(t.notify(pay, at = t.now + 200 * minute).single())!!
        assertEquals("health", t.engine.suggest(next, all).first().icon)
        assertEquals("health", t.engine.automatic(next, all)?.icon)
        val incoming = next.copy(direction = Direction.IN)
        assertNull(t.engine.automatic(incoming, all))
        assertTrue(t.engine.suggest(incoming, all, 50).none { it.kind == CategoryKind.EXPENSE })
    }

    @Test fun `a choice does not move the categories of an open payment`() {
        val id = runBlocking { t.notify(pay).single() }
        val vm = TransactionViewModel(
            SavedStateHandle(mapOf(TransactionViewModel.ID to id)), t.tx, t.db.categoryDao(), t.db.labelEventDao(), t.db.rawNotificationDao(), t.engine, t.repo,
        )
        fun state(ready: (TransactionState) -> Boolean): TransactionState {
            repeat(1_000) {
                ShadowLooper.idleMainLooper()
                vm.state.value?.takeIf(ready)?.let { return it }
                Thread.sleep(5)
            }
            error("still waiting")
        }
        val before = state { true }
        val choice = before.categories[4].id
        vm.classify(choice, Draft(250_000, "", Direction.OUT, t.now)) {}
        val after = state { it.item.tx.categoryId == choice }
        assertEquals("learned for the next one", choice, runBlocking { t.engine.suggest(after.item.tx, t.db.categoryDao().active()).first().id })
        assertEquals(before.categories, after.categories)
        assertEquals(before.suggested, after.suggested)
    }

    @Test fun `the user overrules the parser from the log`() = runBlocking {
        t.notify("Votre facture est de 750 MRU")
        val raw = t.db.rawNotificationDao().all().single()
        t.tx.all().forEach { t.tx.delete(it.id) }
        val id = t.pipeline.markAsPayment(raw.id)!!
        assertEquals(id, t.pipeline.markAsPayment(raw.id)) // tapped twice
        assertEquals(1, t.tx.all().size)
        t.pipeline.reprocess(raw.id)
        assertEquals(1, t.tx.all().size) // and a later update of the rules does not undo it
    }
}
