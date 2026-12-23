package app.sidiya.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.LabelEventEntity
import app.sidiya.data.entity.LastSeen
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.SourceAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceAppDao {
    @Query("SELECT * FROM source_app ORDER BY label")
    fun observeAll(): Flow<List<SourceAppEntity>>

    @Query("SELECT * FROM source_app ORDER BY label")
    suspend fun all(): List<SourceAppEntity>

    @Query("SELECT * FROM source_app WHERE packageName = :packageName")
    suspend fun get(packageName: String): SourceAppEntity?

    @Upsert
    suspend fun upsert(app: SourceAppEntity)
}

@Dao
interface RawNotificationDao {
    @Insert
    suspend fun insert(raw: RawNotificationEntity): Long

    @Update
    suspend fun update(raw: RawNotificationEntity)

    /** §5.4: same content within a short window = the same notification posted again. */
    @Query("SELECT COUNT(*) FROM raw_notification WHERE contentHash = :hash AND postTime BETWEEN :from AND :to")
    suspend fun countHashInWindow(hash: String, from: Long, to: Long): Int

    /** §5.4: catch-up after a reconnect sees the exact same notification again. */
    @Query("SELECT COUNT(*) FROM raw_notification WHERE notificationKey = :key AND postTime = :postTime AND contentHash = :hash")
    suspend fun countExact(key: String, postTime: Long, hash: String): Int

    /** Earlier versions of one notification, newest first: an inbox that grows repeats its old lines. */
    @Query(
        """SELECT * FROM raw_notification WHERE notificationKey = :key AND postTime BETWEEN :since AND :until AND id < :beforeId
           ORDER BY postTime DESC, id DESC LIMIT 20""",
    )
    suspend fun earlierForKey(key: String, since: Long, until: Long, beforeId: Long = Long.MAX_VALUE): List<RawNotificationEntity>

    @Query("SELECT * FROM raw_notification WHERE id = :id")
    suspend fun get(id: Long): RawNotificationEntity?

    @Query("SELECT * FROM raw_notification WHERE parserVersion < :version AND status != 'DUPLICATE' ORDER BY postTime, id")
    suspend fun outdated(version: Int): List<RawNotificationEntity>

    @Query("SELECT * FROM raw_notification ORDER BY id")
    suspend fun all(): List<RawNotificationEntity>

    @Query("SELECT id FROM raw_notification WHERE contentHash = :hash AND postTime = :postTime LIMIT 1")
    suspend fun find(hash: String, postTime: Long): Long?

    @Query("SELECT * FROM raw_notification ORDER BY receivedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RawNotificationEntity>>

    @Query("SELECT packageName, MAX(postTime) AS at FROM raw_notification GROUP BY packageName")
    fun observeLastSeen(): Flow<List<LastSeen>>
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category WHERE archived = 0 ORDER BY sortOrder, id")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY archived, sortOrder, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE archived = 0 ORDER BY sortOrder, id")
    suspend fun active(): List<CategoryEntity>

    @Query("SELECT * FROM category ORDER BY sortOrder, id")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun get(id: Long): CategoryEntity?

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE category SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: Long, order: Int)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM category")
    suspend fun maxOrder(): Int
}

@Dao
interface LabelEventDao {
    @Insert
    suspend fun insert(event: LabelEventEntity): Long

    @Query("SELECT * FROM label_event WHERE transactionId = :txId ORDER BY at DESC, id DESC")
    fun observeFor(txId: Long): Flow<List<LabelEventEntity>>

    @Query("SELECT * FROM label_event ORDER BY id")
    suspend fun all(): List<LabelEventEntity>

    @Query("DELETE FROM label_event WHERE transactionId = :txId")
    suspend fun deleteFor(txId: Long)

    /** §7.5: the category the user last chose for each of this party's payments, newest first. */
    @Query(
        """SELECT e.categoryId FROM label_event e JOIN transactions t ON t.id = e.transactionId
           WHERE t.counterpartyKey = :key AND e.id =
             (SELECT MAX(id) FROM label_event WHERE transactionId = t.id AND source != 'AUTO')
           ORDER BY e.at DESC, e.id DESC LIMIT :limit""",
    )
    suspend fun lastChoices(key: String, limit: Int): List<Long>
}

@Dao
interface CaptureGapDao {
    @Insert
    suspend fun insert(gap: CaptureGapEntity): Long

    @Query("SELECT * FROM capture_gap ORDER BY startedAt DESC LIMIT 20")
    fun observeRecent(): Flow<List<CaptureGapEntity>>

    @Query("SELECT * FROM capture_gap WHERE seen = 0 ORDER BY startedAt DESC LIMIT 1")
    suspend fun lastUnseen(): CaptureGapEntity?

    @Query("UPDATE capture_gap SET seen = 1")
    suspend fun markAllSeen()
}
