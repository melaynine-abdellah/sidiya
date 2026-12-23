package app.sidiya

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import app.sidiya.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun `every old version arrives at the current one with its data`() {
        for (version in 1..2) {
            val name = "from-$version"
            helper.createDatabase(name, version).use { db ->
                db.execSQL("INSERT INTO category (id,nameAr,nameEn,emoji,kind,countsInTotals,sortOrder,archived,isSystem) VALUES (7,'صحة','Health','x','EXPENSE',1,1,0,0)")
                db.execSQL("INSERT INTO source_app (packageName,label,enabled,isSmsApp,addedAt) VALUES ('com.android.mms','SMS',1,0,1)")
                db.execSQL(
                    "INSERT INTO transactions (id,occurredAt,amountMinor,currency,direction,categoryId,status,amountConfidence,userEdited,createdAt,updatedAt) " +
                        "VALUES (3,5,250000,'MRU','OUT',7,'CLASSIFIED','HIGH',0,5,5)",
                )
            }
            helper.runMigrationsAndValidate(name, 3, true, *AppDatabase.MIGRATIONS).use { db ->
                fun one(sql: String) = db.query(sql).use { it.moveToFirst(); it.getString(0) }
                assertEquals("health", one("SELECT icon FROM category WHERE id = 7"))
                assertEquals("250000", one("SELECT amountMinor FROM transactions WHERE id = 3"))
                assertEquals("1", one("SELECT isSmsApp FROM source_app"))
            }
        }
    }
}
