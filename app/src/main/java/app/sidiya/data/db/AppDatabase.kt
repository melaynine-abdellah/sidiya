package app.sidiya.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.sidiya.data.dao.CaptureGapDao
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.LabelEventDao
import app.sidiya.data.dao.RawNotificationDao
import app.sidiya.data.dao.SourceAppDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.LabelEventEntity
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.repo.SmsApps

@Database(
    entities = [
        SourceAppEntity::class,
        RawNotificationEntity::class,
        TransactionEntity::class,
        CategoryEntity::class,
        LabelEventEntity::class,
        CaptureGapEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    companion object {
        /** v2: balance reported by the notification, and a note on each transaction. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN balanceAfterMinor INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
            }
        }

        /** v3: notification channel, drawn category icons, periods without capture, and which sources are SMS apps. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE raw_notification ADD COLUMN channel TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_notification_notificationKey ON raw_notification (notificationKey)")
                db.execSQL("ALTER TABLE category ADD COLUMN icon TEXT NOT NULL DEFAULT 'other'")
                DefaultCategories.all.forEach { db.execSQL("UPDATE category SET icon = ? WHERE nameEn = ?", arrayOf<Any>(it.icon, it.nameEn)) }
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS capture_gap (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, " +
                        "endedAt INTEGER NOT NULL, reason TEXT NOT NULL, seen INTEGER NOT NULL)",
                )
                SmsApps.packages.forEach { db.execSQL("UPDATE source_app SET isSmsApp = 1 WHERE packageName = ?", arrayOf<Any>(it)) }
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
    }

    abstract fun sourceAppDao(): SourceAppDao
    abstract fun rawNotificationDao(): RawNotificationDao
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun labelEventDao(): LabelEventDao
    abstract fun captureGapDao(): CaptureGapDao
}
