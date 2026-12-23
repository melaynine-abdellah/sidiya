package app.sidiya.data.repo

import androidx.room.withTransaction
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.LabelEventDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.LabelEventEntity
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.entity.TxStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionRepository @Inject constructor(
    private val db: AppDatabase,
    private val txDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val labelDao: LabelEventDao,
) {
    enum class Classified { DONE, NEEDS_AMOUNT, GONE }

    /**
     * Tap on a category = classified (§7.3). The category's kind decides the direction (§4.2).
     * [amountMinor] is what the user typed on the same screen, so one tap saves both.
     * A payment without an amount cannot be classified: it would vanish from every total.
     */
    suspend fun classify(
        txId: Long, categoryId: Long, by: ClassifiedBy, suggested: List<Long> = emptyList(), amountMinor: Long? = null,
    ): Classified = db.withTransaction {
        val tx = txDao.get(txId) ?: return@withTransaction Classified.GONE
        val cat = categoryDao.get(categoryId) ?: return@withTransaction Classified.GONE
        val amount = amountMinor ?: tx.amountMinor ?: return@withTransaction Classified.NEEDS_AMOUNT
        val now = System.currentTimeMillis()
        val repeated = tx.status == TxStatus.CLASSIFIED && tx.categoryId == categoryId && tx.classifiedBy != ClassifiedBy.AUTO
        val corrected = tx.withAmount(amount)
        if (repeated && corrected == tx) return@withTransaction Classified.DONE
        txDao.update(
            corrected.copy(
                categoryId = categoryId,
                direction = directionFor(cat, tx.direction),
                status = TxStatus.CLASSIFIED,
                classifiedBy = by,
                classifiedAt = now,
                updatedAt = now,
            ),
        )
        if (!repeated) {
            labelDao.insert(
                LabelEventEntity(
                    transactionId = txId, categoryId = categoryId, previousCategoryId = tx.categoryId,
                    source = by, suggestedCategoryIds = suggested.joinToString(",").ifEmpty { null }, at = now,
                ),
            )
        }
        Classified.DONE
    }

    /**
     * Edits from the details screen. Marks the row so re-processing never overwrites it (§4.2).
     * Changing the direction against the category's kind drops the category: it no longer fits.
     */
    suspend fun edit(txId: Long, change: (TransactionEntity) -> TransactionEntity) = db.withTransaction {
        val old = txDao.get(txId) ?: return@withTransaction
        var new = change(old)
        if (new == old) return@withTransaction
        if (new.amountMinor != old.amountMinor) new = new.copy(amountConfidence = if (new.amountMinor == null) Confidence.NONE else Confidence.HIGH)
        val cat = new.categoryId?.let { categoryDao.get(it) }
        if (new.direction != old.direction && cat != null && !allowedFor(cat.kind, new.direction)) {
            new = new.copy(
                categoryId = null, classifiedBy = null, classifiedAt = null,
                status = if (new.status == TxStatus.CLASSIFIED) TxStatus.PENDING else new.status,
            )
        }
        txDao.update(new.copy(userEdited = true, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setIgnored(txId: Long, ignored: Boolean) = db.withTransaction {
        val tx = txDao.get(txId) ?: return@withTransaction
        val status = when {
            ignored -> TxStatus.IGNORED
            tx.categoryId != null && tx.amountMinor != null -> TxStatus.CLASSIFIED
            else -> TxStatus.PENDING
        }
        txDao.update(tx.copy(status = status, userEdited = true, updatedAt = System.currentTimeMillis()))
    }

    /** Only hand-added transactions can be deleted; captured ones are ignored instead, so the record stays. */
    suspend fun deleteManual(txId: Long) = db.withTransaction {
        val tx = txDao.get(txId) ?: return@withTransaction
        if (tx.rawNotificationId != null) return@withTransaction
        labelDao.deleteFor(txId)
        txDao.delete(txId)
    }

    /** Spec §8 "manual add": a payment that wasn't captured, cash spending or income. */
    suspend fun addManual(
        account: String, amountMinor: Long, categoryId: Long, occurredAt: Long, note: String?, direction: Direction,
    ): Long = db.withTransaction {
        val cat = requireNotNull(categoryDao.get(categoryId))
        val now = System.currentTimeMillis()
        val id = txDao.insert(
            TransactionEntity(
                rawNotificationId = null,
                sourcePackage = account,
                occurredAt = occurredAt,
                amountMinor = amountMinor,
                direction = directionFor(cat, direction),
                counterpartyRaw = null,
                counterpartyKey = null,
                categoryId = categoryId,
                status = TxStatus.CLASSIFIED,
                classifiedBy = ClassifiedBy.MANUAL,
                classifiedAt = now,
                amountConfidence = Confidence.HIGH,
                userEdited = true,
                note = note?.takeIf { it.isNotBlank() },
                createdAt = now,
                updatedAt = now,
            ),
        )
        labelDao.insert(LabelEventEntity(transactionId = id, categoryId = categoryId, previousCategoryId = null, source = ClassifiedBy.MANUAL, suggestedCategoryIds = null, at = now))
        id
    }

    private fun TransactionEntity.withAmount(minor: Long) =
        if (minor == amountMinor) this else copy(amountMinor = minor, amountConfidence = Confidence.HIGH, userEdited = true)

    private fun directionFor(cat: CategoryEntity, current: Direction) = when (cat.kind) {
        CategoryKind.INCOME -> Direction.IN
        CategoryKind.EXPENSE -> Direction.OUT
        CategoryKind.TRANSFER -> current
    }

    companion object {
        /** Which categories fit money going this way. */
        fun allowedFor(kind: CategoryKind, d: Direction) = when (d) {
            Direction.OUT -> kind != CategoryKind.INCOME
            Direction.IN -> kind != CategoryKind.EXPENSE
            Direction.UNKNOWN -> true
        }
    }
}
