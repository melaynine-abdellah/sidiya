package app.sidiya.classify

import app.sidiya.data.dao.LabelEventDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.repo.TransactionRepository.Companion.allowedFor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SuggestionEngine @Inject constructor(private val txDao: TransactionDao, private val labelDao: LabelEventDao) {

    /**
     * Spec §7.1: same party first, then the same app over 60 days, then the last 30 days, then the defaults,
     * all filtered by direction. Before them: when the same sum left one of the user's accounts and entered
     * another within minutes, it is most likely a transfer between the two.
     */
    suspend fun suggest(tx: TransactionEntity, categories: List<CategoryEntity>, limit: Int = 2): List<CategoryEntity> {
        val allowed = categories.filter { allowedFor(it.kind, tx.direction) }.associateBy { it.id }
        val out = LinkedHashSet<Long>()
        if (hasOtherHalf(tx)) categories.filter { it.kind == CategoryKind.TRANSFER }.forEach { out += it.id }
        tx.counterpartyKey?.let { key -> txDao.categoriesForParty(key).forEach { out += it.categoryId } }
        val now = System.currentTimeMillis()
        tx.sourcePackage?.let { pkg -> txDao.categoriesForSource(pkg, now - 60 * DAY).forEach { out += it.categoryId } }
        txDao.categoriesOverall(now - 30 * DAY).forEach { out += it.categoryId }
        val defaults = if (tx.direction == Direction.IN) listOf("received", "transfer") else listOf("groceries", "phone")
        defaults.forEach { icon -> categories.firstOrNull { it.icon == icon }?.let { out += it.id } }
        categories.forEach { out += it.id }
        return out.mapNotNull(allowed::get).take(limit)
    }

    /** §7.5: the category to use without asking, when the user chose the same one three times in a row for this party. */
    suspend fun automatic(tx: TransactionEntity, categories: List<CategoryEntity>): CategoryEntity? {
        val key = tx.counterpartyKey ?: return null
        if (tx.amountMinor == null || tx.amountConfidence != Confidence.HIGH || tx.direction == Direction.UNKNOWN) return null
        val last = labelDao.lastChoices(key, STREAK)
        if (last.size < STREAK || last.distinct().size != 1) return null
        return categories.firstOrNull { it.id == last[0] && allowedFor(it.kind, tx.direction) }
    }

    private suspend fun hasOtherHalf(tx: TransactionEntity): Boolean {
        val amount = tx.amountMinor ?: return false
        val account = tx.sourcePackage ?: return false
        val opposite = when (tx.direction) {
            Direction.OUT -> Direction.IN
            Direction.IN -> Direction.OUT
            Direction.UNKNOWN -> return false
        }
        return txDao.countOpposite(tx.id, amount, opposite, account, tx.occurredAt - TRANSFER_WINDOW, tx.occurredAt + TRANSFER_WINDOW) > 0
    }

    private companion object {
        const val STREAK = 3
        const val DAY = 24 * 60 * 60_000L
        const val TRANSFER_WINDOW = 10 * 60_000L
    }
}
