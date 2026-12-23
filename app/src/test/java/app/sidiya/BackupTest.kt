package app.sidiya

import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.repo.Accounts
import app.sidiya.export.BackupCrypto
import app.sidiya.export.BackupFile
import app.sidiya.export.BackupRepository
import app.sidiya.export.NotABackupException
import app.sidiya.export.WrongPasswordException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private lateinit var old: TestData
    private lateinit var new: TestData

    @Before fun open() { old = TestData(); new = TestData() }
    @After fun close() { old.close(); new.close() }

    private fun TestData.backups() = BackupRepository(db, prefs)

    @Test fun `encryption gives back the same text, and only with the password`() {
        val file = BackupCrypto.encrypt("سرّ {1}", "correct horse".toCharArray())
        assertEquals("سرّ {1}", BackupCrypto.decrypt(file, "correct horse".toCharArray()))
        assertThrows(WrongPasswordException::class.java) { BackupCrypto.decrypt(file, "wrong".toCharArray()) }
        val damaged = file.copyOf().also { it[it.size - 5] = (it[it.size - 5] + 1).toByte() }
        assertThrows(WrongPasswordException::class.java) { BackupCrypto.decrypt(damaged, "correct horse".toCharArray()) }
        assertThrows(NotABackupException::class.java) { BackupCrypto.decrypt("hello".toByteArray(), "x".toCharArray()) }
    }

    @Test fun `a new phone gets everything, and a second restore adds nothing`() = runBlocking {
        val custom = old.db.categoryDao().run { insert(all().first().copy(id = 0, nameAr = "سيارة", nameEn = "سيارة", icon = "repair")) }
        val id = old.notify("تم دفع 2500 MRU إلى 22000000").single()
        old.repo.classify(id, custom, ClassifiedBy.USER_SHEET)
        old.notify("تم دفع 900 MRU إلى 33000000", at = old.now + 1)
        old.repo.addManual(Accounts.CASH, 5_000, old.category("food").id, old.now, "قهوة", Direction.OUT)
        old.prefs.setSmsSenders(setOf("Bankily"))

        val file = BackupFile.fromJson(old.backups().create(texts = true).toJson())
        val preview = new.backups().preview(file)
        assertEquals(listOf(3, 0, 0, 1), listOf(preview.new, preview.known, preview.updated, preview.newCategories))
        assertEquals(0, new.tx.all().size) // a preview changes nothing
        assertEquals(preview, new.backups().restore(file))

        fun List<app.sidiya.data.entity.TransactionEntity>.plain() = map { listOf(it.amountMinor, it.status, it.note, it.occurredAt, it.counterpartyKey) }
        assertEquals(old.tx.all().plain(), new.tx.all().plain())
        val restored = new.tx.all().first()
        assertEquals("سيارة", new.db.categoryDao().get(restored.categoryId!!)!!.nameAr)
        assertEquals(old.db.labelEventDao().all().size, new.db.labelEventDao().all().size)

        val again = new.backups().restore(file)
        assertEquals(listOf(0, 3, 0, 0), listOf(again.new, again.known, again.updated, again.newCategories))
        assertEquals(3, new.tx.all().size)
    }

    @Test fun `what was decided here wins, what waits here takes the decision`() = runBlocking {
        val text = "تم دفع 2500 MRU إلى 22000000"
        val a = old.notify(text, at = 1_000_000).single()
        val b = old.notify(text, at = 9_000_000).single()
        old.repo.classify(a, old.category("health").id, ClassifiedBy.USER_SHEET)
        old.repo.classify(b, old.category("health").id, ClassifiedBy.USER_SHEET)
        val here = new.notify(text, at = 1_000_000).single()
        val waiting = new.notify(text, at = 9_000_000).single()
        new.repo.classify(here, new.category("food").id, ClassifiedBy.USER_SHEET)

        val file = BackupFile.fromJson(old.backups().create(texts = false).toJson())
        val done = new.backups().restore(file)
        assertEquals(listOf(0, 1, 1), listOf(done.new, done.known, done.updated))
        assertEquals("food", new.db.categoryDao().get(new.tx.get(here)!!.categoryId!!)!!.icon)
        assertEquals("health", new.db.categoryDao().get(new.tx.get(waiting)!!.categoryId!!)!!.icon)
        assertEquals(TxStatus.CLASSIFIED, new.tx.get(waiting)!!.status)
    }

    @Test fun `without the texts a payment survives a new version of the rules`() = runBlocking {
        old.notify("تم دفع 2500 MRU إلى 22000000")
        new.backups().restore(BackupFile.fromJson(old.backups().create(texts = false).toJson()))
        val raw = new.db.rawNotificationDao().all().single()
        assertEquals(null, raw.text)
        new.pipeline.reprocess(raw.id)
        assertEquals(1, new.tx.all().size)
    }
}
