package app.sidiya

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sidiya.capture.CapturedNotification
import app.sidiya.capture.IngestPipeline
import app.sidiya.capture.Line
import app.sidiya.capture.Redaction
import app.sidiya.classify.SuggestionEngine
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.db.DefaultCategories
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.TransactionRepository
import app.sidiya.parsing.KeywordLists
import app.sidiya.parsing.TransactionParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.robolectric.shadows.ShadowLooper
import app.sidiya.ui.three.Folds
import java.io.File

const val BANKILY = "mr.bpm.digitalbanking.consumer"
const val MASRVI = "com.tagpay.mwallet.masrvi"
const val SMS = "com.google.android.apps.messaging"

/** The real database and rules, in memory. */
class TestData {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val prefs = AppPrefs(
        PreferenceDataStoreFactory.create(scope = scope) { File.createTempFile("test", ".preferences_pb").apply { delete() } }, scope,
    )
    val tx = db.transactionDao()
    val pipeline = IngestPipeline(db, db.rawNotificationDao(), tx, db.sourceAppDao(), TransactionParser(KeywordLists.load()), Redaction(context))
    val repo = TransactionRepository(db, tx, db.categoryDao(), db.labelEventDao())
    val engine = SuggestionEngine(tx, db.labelEventDao())
    val now = System.currentTimeMillis()

    init {
        runBlocking {
            DefaultCategories.all.forEachIndexed { i, s ->
                db.categoryDao().insert(CategoryEntity(nameAr = s.nameAr, nameEn = s.nameEn, emoji = s.emoji, icon = s.icon, kind = s.kind, countsInTotals = s.countsInTotals, sortOrder = i, isSystem = s.isSystem))
            }
            db.sourceAppDao().upsert(SourceAppEntity(BANKILY, "Bankily", addedAt = now))
            db.sourceAppDao().upsert(SourceAppEntity(MASRVI, "Masrvi", addedAt = now))
            db.sourceAppDao().upsert(SourceAppEntity(SMS, "Messages", isSmsApp = true, addedAt = now))
        }
    }

    suspend fun category(icon: String) = db.categoryDao().all().first { it.icon == icon }

    suspend fun notify(
        text: String?, app: String = BANKILY, at: Long = now, title: String? = "Bankily", key: String = "$app|$at", lines: List<Line> = emptyList(), channel: String? = null,
    ): List<Long> = pipeline.ingest(CapturedNotification(app, key, at, at, title, text, null, null, lines, channel))

    fun close() {
        db.close()
        scope.cancel()
    }
}

/** The waves are painted in the background and handed over through the main thread's queue, which nothing empties here by itself. */
fun painted(): Boolean {
    ShadowLooper.idleMainLooper()
    return Folds.idle
}
