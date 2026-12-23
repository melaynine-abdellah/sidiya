package app.sidiya.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import app.sidiya.data.entity.AccountStats
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.CategoryTotal
import app.sidiya.data.entity.CategoryUse
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.PartyTotal
import app.sidiya.data.entity.PendingSummary
import app.sidiya.data.entity.SpendPoint
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.entity.Unsorted
import kotlinx.coroutines.flow.Flow

private const val LIST_SELECT = """SELECT t.*, s.label AS sourceLabel, c.nameAr AS categoryAr, c.nameEn AS categoryEn,
        c.icon AS categoryIcon, c.kind AS categoryKind, c.countsInTotals AS countsInTotals
    FROM transactions t
    LEFT JOIN source_app s ON s.packageName = t.sourcePackage
    LEFT JOIN category c ON c.id = t.categoryId"""

/** The one definition of "spent": classified, an expense, and counted in totals. Fees are part of it (§14.2). */
private const val IS_SPENDING = "t.status = 'CLASSIFIED' AND c.kind = 'EXPENSE' AND c.countsInTotals = 1"
private const val IS_INCOME = "t.status = 'CLASSIFIED' AND c.kind = 'INCOME' AND c.countsInTotals = 1"
private const val IN_PERIOD = "t.occurredAt >= :start AND t.occurredAt < :end"
private const val WITH_FEE = "t.amountMinor + COALESCE(t.feeMinor, 0)"

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY id")
    suspend fun all(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE rawNotificationId = :rawId ORDER BY id")
    suspend fun forRaw(rawId: Long): List<TransactionEntity>

    @Query("$LIST_SELECT WHERE t.id = :id")
    fun observe(id: Long): Flow<TransactionListItem?>

    @Query("$LIST_SELECT WHERE t.id = :id")
    suspend fun item(id: Long): TransactionListItem?

    /**
     * §5.4: one payment can arrive twice, from the payment app and by SMS. Only such a pair is linked:
     * two payments of the same amount from two apps, or in cash, are two payments.
     */
    @Query(
        """SELECT t.id FROM transactions t JOIN source_app s ON s.packageName = t.sourcePackage
           WHERE t.rawNotificationId IS NOT NULL AND t.amountMinor = :amountMinor AND t.direction = :direction
             AND s.isSmsApp != :fromSms AND t.occurredAt BETWEEN :from AND :to
           LIMIT 1""",
    )
    suspend fun findSamePayment(amountMinor: Long, direction: Direction, fromSms: Boolean, from: Long, to: Long): Long?

    /** The other half of a transfer between two of the user's own accounts. */
    @Query(
        """SELECT COUNT(*) FROM transactions
           WHERE id != :id AND amountMinor = :amountMinor AND direction = :opposite AND status != 'IGNORED'
             AND sourcePackage != :account AND occurredAt BETWEEN :from AND :to""",
    )
    suspend fun countOpposite(id: Long, amountMinor: Long, opposite: Direction, account: String, from: Long, to: Long): Int

    // ---- totals (§4.4)

    @Query("SELECT COALESCE(SUM($WITH_FEE), 0) FROM transactions t JOIN category c ON c.id = t.categoryId WHERE $IS_SPENDING AND $IN_PERIOD")
    fun observeSpending(start: Long, end: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(t.amountMinor), 0) FROM transactions t JOIN category c ON c.id = t.categoryId WHERE $IS_INCOME AND $IN_PERIOD")
    fun observeIncome(start: Long, end: Long): Flow<Long>

    @Query("SELECT t.occurredAt, $WITH_FEE AS amountMinor FROM transactions t JOIN category c ON c.id = t.categoryId WHERE $IS_SPENDING AND $IN_PERIOD AND t.amountMinor IS NOT NULL ORDER BY t.occurredAt")
    fun observeSpendPoints(start: Long, end: Long): Flow<List<SpendPoint>>

    @Query("SELECT t.occurredAt, t.amountMinor FROM transactions t JOIN category c ON c.id = t.categoryId WHERE $IS_INCOME AND $IN_PERIOD AND t.amountMinor IS NOT NULL ORDER BY t.occurredAt")
    fun observeIncomePoints(start: Long, end: Long): Flow<List<SpendPoint>>

    @Query("SELECT COUNT(*) AS count, MIN(occurredAt) AS oldest FROM transactions WHERE status = 'PENDING'")
    fun observePending(): Flow<PendingSummary>

    /** Told apart from the totals, never mixed into them (§8). */
    @Query("SELECT COUNT(*) AS count, COALESCE(SUM(t.amountMinor), 0) AS total FROM transactions t WHERE t.status = 'PENDING' AND $IN_PERIOD")
    fun observeUnsorted(start: Long, end: Long): Flow<Unsorted>

    @Query("SELECT COUNT(*) FROM transactions WHERE status = 'PENDING'")
    suspend fun pendingCount(): Int

    @Query(
        """SELECT t.sourcePackage AS account,
             COALESCE(SUM(CASE WHEN $IS_SPENDING AND $IN_PERIOD THEN $WITH_FEE END), 0) AS spentMinor,
             COALESCE(SUM(CASE WHEN $IS_INCOME AND $IN_PERIOD THEN t.amountMinor END), 0) AS incomeMinor,
             COALESCE(SUM(CASE WHEN t.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingCount,
             (SELECT t2.balanceAfterMinor FROM transactions t2
                WHERE t2.sourcePackage = t.sourcePackage AND t2.balanceAfterMinor IS NOT NULL
                ORDER BY t2.occurredAt DESC, t2.id DESC LIMIT 1) AS balanceMinor
           FROM transactions t LEFT JOIN category c ON c.id = t.categoryId
           WHERE t.sourcePackage IS NOT NULL AND t.status != 'IGNORED'
           GROUP BY t.sourcePackage""",
    )
    fun observeAccountStats(start: Long, end: Long): Flow<List<AccountStats>>

    @Query(
        """SELECT c.id AS categoryId, c.nameAr, c.nameEn, c.icon, c.countsInTotals,
             COALESCE(SUM(CASE WHEN c.kind = 'EXPENSE' THEN $WITH_FEE ELSE t.amountMinor END), 0) AS total, COUNT(*) AS n
           FROM transactions t JOIN category c ON c.id = t.categoryId
           WHERE t.status = 'CLASSIFIED' AND c.kind = :kind AND $IN_PERIOD
           GROUP BY c.id ORDER BY total DESC""",
    )
    fun observeByCategory(kind: CategoryKind, start: Long, end: Long): Flow<List<CategoryTotal>>

    @Query(
        """SELECT t.counterpartyKey AS partyKey, MAX(t.counterpartyRaw) AS label, SUM($WITH_FEE) AS total, COUNT(*) AS n
           FROM transactions t JOIN category c ON c.id = t.categoryId
           WHERE $IS_SPENDING AND t.counterpartyKey IS NOT NULL AND t.counterpartyRaw IS NOT NULL AND $IN_PERIOD
           GROUP BY t.counterpartyKey ORDER BY total DESC LIMIT 10""",
    )
    fun observeTopParties(start: Long, end: Long): Flow<List<PartyTotal>>

    @Query("SELECT MAX(occurredAt) FROM transactions WHERE rawNotificationId IS NOT NULL AND status != 'IGNORED'")
    fun observeLastCaptured(): Flow<Long?>

    // ---- lists

    @Query("$LIST_SELECT WHERE t.status != 'IGNORED' AND (:account IS NULL OR t.sourcePackage = :account) ORDER BY t.occurredAt DESC, t.id DESC LIMIT :limit")
    fun observeRecent(limit: Int, account: String?): Flow<List<TransactionListItem>>

    /** Everything that waits for a category, whatever its month: nothing may be forgotten at a month's end. */
    @Query("$LIST_SELECT WHERE t.status = 'PENDING' ORDER BY t.occurredAt DESC, t.id DESC")
    fun observePendingItems(): Flow<List<TransactionListItem>>

    /**
     * The full list, filtered. Null filters match everything. [query] is matched as typed with its wildcards
     * escaped, [queryKey] against the normalized party name, [amountMinor] against the amount.
     */
    @Query(
        """$LIST_SELECT
           WHERE $IN_PERIOD
             AND (:status IS NULL OR t.status = :status)
             AND (:includeIgnored = 1 OR t.status != 'IGNORED')
             AND (:account IS NULL OR t.sourcePackage = :account)
             AND (:categoryId IS NULL OR t.categoryId = :categoryId)
             AND (:kind IS NULL OR c.kind = :kind OR (c.kind IS NULL AND
                    ((:kind = 'EXPENSE' AND t.direction = 'OUT') OR (:kind = 'INCOME' AND t.direction = 'IN'))))
             AND (:query IS NULL OR t.counterpartyRaw LIKE '%' || :query || '%' ESCAPE '\'
                  OR t.counterpartyKey LIKE '%' || :queryKey || '%' ESCAPE '\'
                  OR t.note LIKE '%' || :query || '%' ESCAPE '\'
                  OR c.nameEn LIKE '%' || :query || '%' ESCAPE '\' OR c.nameAr LIKE '%' || :query || '%' ESCAPE '\'
                  OR s.label LIKE '%' || :query || '%' ESCAPE '\' OR t.amountMinor = :amountMinor)
           ORDER BY t.occurredAt DESC, t.id DESC""",
    )
    fun observeFiltered(
        start: Long, end: Long, status: String?, includeIgnored: Boolean, account: String?, categoryId: Long?,
        kind: String?, query: String?, queryKey: String?, amountMinor: Long?,
    ): Flow<List<TransactionListItem>>

    // ---- §7.1 suggestions

    @Query(
        """SELECT categoryId, COUNT(*) AS uses FROM transactions
           WHERE counterpartyKey = :key AND status = 'CLASSIFIED' AND categoryId IS NOT NULL
           GROUP BY categoryId ORDER BY MAX(occurredAt) DESC LIMIT 2""",
    )
    suspend fun categoriesForParty(key: String): List<CategoryUse>

    @Query(
        """SELECT categoryId, COUNT(*) AS uses FROM transactions
           WHERE sourcePackage = :pkg AND status = 'CLASSIFIED' AND categoryId IS NOT NULL AND occurredAt >= :since
           GROUP BY categoryId ORDER BY uses DESC, MAX(occurredAt) DESC""",
    )
    suspend fun categoriesForSource(pkg: String, since: Long): List<CategoryUse>

    @Query(
        """SELECT categoryId, COUNT(*) AS uses FROM transactions
           WHERE status = 'CLASSIFIED' AND categoryId IS NOT NULL AND occurredAt >= :since
           GROUP BY categoryId ORDER BY uses DESC, MAX(occurredAt) DESC""",
    )
    suspend fun categoriesOverall(since: Long): List<CategoryUse>
}
