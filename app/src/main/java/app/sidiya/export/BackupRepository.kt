package app.sidiya.export

import androidx.room.withTransaction
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.prefs.AppPrefs
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §10: the content of a backup, and merging one into this phone. */
@Singleton
class BackupRepository @Inject constructor(private val db: AppDatabase, private val prefs: AppPrefs) {

    data class Preview(val createdAt: Long, val new: Int, val known: Int, val updated: Int, val newCategories: Int)

    /** Without [texts] the original notifications keep only what is needed to recognize them again. */
    suspend fun create(texts: Boolean): BackupFile = db.withTransaction {
        BackupFile(
            createdAt = System.currentTimeMillis(),
            categories = db.categoryDao().all(),
            sources = db.sourceAppDao().all(),
            raws = db.rawNotificationDao().all().map {
                if (texts) it else it.copy(title = null, text = null, bigText = null, subText = null, textLinesJson = null, parserVersion = NEVER_REPROCESS)
            },
            transactions = db.transactionDao().all(),
            labels = db.labelEventDao().all(),
            smsSenders = prefs.current().smsSenders,
        )
    }

    suspend fun preview(file: BackupFile): Preview = merge(file, write = false)

    suspend fun restore(file: BackupFile): Preview {
        val result = merge(file, write = true)
        prefs.setSmsSenders(prefs.current().smsSenders + file.smsSenders)
        return result
    }

    /**
     * Adds what this phone does not have and deletes nothing. A captured payment is recognized by its notification's
     * content and time, one added by hand by when it was added. What the user decided on this phone wins, except that a
     * payment still waiting here takes the decision made in the backup.
     */
    private suspend fun merge(file: BackupFile, write: Boolean): Preview = db.withTransaction {
        val txDao = db.transactionDao()
        val rawDao = db.rawNotificationDao()
        val mine = txDao.all()
        val categories = mergeCategories(file.categories, untouched = mine.none { it.categoryId != null }, write)
        val manual = mine.filter { it.rawNotificationId == null }.map(::manualKey).toSet()
        val raws = HashMap<Long, Long>()
        val knownRaws = HashSet<Long>()
        for (r in file.raws) {
            val here = rawDao.find(r.contentHash, r.postTime)
            if (here != null) knownRaws += r.id
            raws[r.id] = here ?: if (write) rawDao.insert(r.copy(id = 0)) else 0
        }

        var new = 0
        var updated = 0
        val txIds = HashMap<Long, Long>()
        val order = HashMap<Long, Int>() // which payment of its notification it is
        for (t in file.transactions) {
            val rawId = t.rawNotificationId
            val moved = t.copy(id = 0, rawNotificationId = rawId?.let(raws::get)?.takeIf { it > 0 }, categoryId = t.categoryId?.let(categories.ids::get))
            val here: TransactionEntity? = if (rawId != null && rawId in knownRaws) {
                val i = order.merge(rawId, 1, Int::plus)!! - 1
                txDao.forRaw(raws.getValue(rawId)).getOrNull(i)
            } else {
                null
            }
            when {
                here != null && here.status == TxStatus.PENDING && !here.userEdited && (t.status != TxStatus.PENDING || t.userEdited) -> {
                    updated++
                    if (write) txDao.update(moved.copy(id = here.id))
                    txIds[t.id] = here.id
                }
                here != null || (rawId == null && manualKey(t) in manual) -> Unit
                else -> {
                    new++
                    if (write) txIds[t.id] = txDao.insert(moved)
                }
            }
        }
        if (write) {
            for (l in file.labels) {
                db.labelEventDao().insert(
                    l.copy(
                        id = 0, transactionId = txIds[l.transactionId] ?: continue, categoryId = categories.ids[l.categoryId] ?: continue,
                        previousCategoryId = l.previousCategoryId?.let(categories.ids::get), suggestedCategoryIds = null,
                    ),
                )
            }
            file.sources.forEach { if (db.sourceAppDao().get(it.packageName) == null) db.sourceAppDao().upsert(it) }
        }
        Preview(file.createdAt, new, file.transactions.size - new - updated, updated, categories.added)
    }

    private class Categories(val ids: Map<Long, Long>, val added: Int)

    /** On a phone where nothing was sorted yet, the backup's names, order and "counts in totals" replace the defaults. */
    private suspend fun mergeCategories(theirs: List<CategoryEntity>, untouched: Boolean, write: Boolean): Categories {
        val dao = db.categoryDao()
        val mine = dao.all().toMutableList()
        var order = dao.maxOrder()
        var added = 0
        val ids = theirs.associate { c ->
            val same = mine.firstOrNull { it.kind == c.kind && it.nameAr == c.nameAr && it.nameEn == c.nameEn }
                ?: mine.firstOrNull { it.id == c.id && it.kind == c.kind && it.isSystem == c.isSystem && untouched }
            if (same != null) {
                mine -= same
                if (write && untouched) dao.update(c.copy(id = same.id))
                c.id to same.id
            } else {
                added++
                c.id to if (write) dao.insert(c.copy(id = 0, sortOrder = ++order)) else 0L
            }
        }
        return Categories(ids, added)
    }

    private fun manualKey(t: TransactionEntity) = Triple(t.createdAt, t.sourcePackage, t.amountMinor)

    private companion object {
        /** A notification without its text must not be read again: it would look empty. */
        const val NEVER_REPROCESS = Int.MAX_VALUE
    }
}
