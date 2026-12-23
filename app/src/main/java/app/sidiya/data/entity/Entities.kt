package app.sidiya.data.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "source_app")
data class SourceAppEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val enabled: Boolean = true,
    val isSmsApp: Boolean = false,
    val addedAt: Long,
)

@Entity(
    tableName = "raw_notification",
    indices = [Index("contentHash"), Index("receivedAt"), Index("notificationKey")],
)
data class RawNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val notificationKey: String,
    val postTime: Long,
    val receivedAt: Long,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val textLinesJson: String?,
    val contentHash: String,
    val status: RawStatus,
    val parserVersion: Int,
    /** Id and name of the notification channel: some apps post adverts on their own channel (v3). */
    val channel: String? = null,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(RawNotificationEntity::class, ["id"], ["rawNotificationId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index("occurredAt"), Index("status"),
        Index("counterpartyKey"), Index("categoryId"), Index("rawNotificationId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawNotificationId: Long?,
    val sourcePackage: String?,
    val occurredAt: Long,
    /** In 1/100 MRU: 2,500.00 MRU = 250000. Never a Double. */
    val amountMinor: Long?,
    val feeMinor: Long? = null,
    val currency: String = "MRU",
    val direction: Direction,
    val counterpartyRaw: String?,
    val counterpartyKey: String?,
    val categoryId: Long?,
    val status: TxStatus,
    val classifiedBy: ClassifiedBy?,
    val classifiedAt: Long?,
    val amountConfidence: Confidence,
    val userEdited: Boolean = false,
    /** Balance the notification reported after this payment, when it said so (v2). */
    val balanceAfterMinor: Long? = null,
    val note: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameAr: String,
    val nameEn: String,
    val emoji: String,
    val kind: CategoryKind,
    val countsInTotals: Boolean = true,
    val sortOrder: Int,
    val archived: Boolean = false,
    val isSystem: Boolean = false,
    /** Key of the drawn icon, see CategoryIcons. The emoji is kept for notifications (v3). */
    @ColumnInfo(defaultValue = "other") val icon: String = "other",
)

/** A stretch of time when nothing could be captured (§9.2, v3). */
@Entity(tableName = "capture_gap")
data class CaptureGapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val reason: GapReason,
    /** The user closed the notice about it. */
    val seen: Boolean = false,
)

/** Every classification decision: training data for auto-classification later. */
@Entity(tableName = "label_event", indices = [Index("transactionId")])
data class LabelEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val categoryId: Long,
    val previousCategoryId: Long?,
    val source: ClassifiedBy,
    val suggestedCategoryIds: String?,
    val at: Long,
)

/** Everything that waits for a category, from any month. */
data class PendingSummary(val count: Int, val oldest: Long?)

/** Per account (payment app or cash): this month's totals and the last balance a notification reported. */
data class AccountStats(
    val account: String,
    val spentMinor: Long,
    val incomeMinor: Long,
    val pendingCount: Int,
    val balanceMinor: Long?,
)

data class CategoryUse(val categoryId: Long, val uses: Int)

/** A classified expense, for the running total of the month. */
data class SpendPoint(val occurredAt: Long, val amountMinor: Long)

/** §4.4: one bar of the monthly summary. */
data class CategoryTotal(
    val categoryId: Long, val nameAr: String, val nameEn: String, val icon: String,
    val countsInTotals: Boolean, val total: Long, val n: Int,
)

data class PartyTotal(val partyKey: String, val label: String, val total: Long, val n: Int)

data class LastSeen(val packageName: String, val at: Long)

data class TransactionListItem(
    @Embedded val tx: TransactionEntity,
    val sourceLabel: String?,
    val categoryAr: String?,
    val categoryEn: String?,
    val categoryIcon: String?,
    val categoryKind: CategoryKind?,
    val countsInTotals: Boolean?,
)

/** Payments of a period that have no category yet. */
data class Unsorted(val count: Int, val total: Long)
