package app.sidiya.data.repo

import androidx.room.withTransaction
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepository @Inject constructor(private val db: AppDatabase, private val dao: CategoryDao) {
    fun observeActive(): Flow<List<CategoryEntity>> = dao.observeActive()
    fun observeAll(): Flow<List<CategoryEntity>> = dao.observeAll()

    suspend fun add(name: String, icon: String, emoji: String, kind: CategoryKind, countsInTotals: Boolean): Long = db.withTransaction {
        dao.insert(
            CategoryEntity(
                nameAr = name.trim(), nameEn = name.trim(), emoji = emoji, icon = icon, kind = kind,
                countsInTotals = countsInTotals, sortOrder = dao.maxOrder() + 1,
            ),
        )
    }

    /**
     * The kind never changes: it decides the direction of every payment already in the category.
     * A default category has one name per language, so only the one on screen is renamed.
     */
    suspend fun edit(id: Long, name: String, arabic: Boolean, icon: String, emoji: String, countsInTotals: Boolean) = db.withTransaction {
        val c = dao.get(id) ?: return@withTransaction
        val new = name.trim().ifEmpty { if (arabic) c.nameAr else c.nameEn }
        val custom = c.nameAr == c.nameEn
        dao.update(
            c.copy(
                nameAr = if (arabic || custom) new else c.nameAr,
                nameEn = if (!arabic || custom) new else c.nameEn,
                icon = icon, emoji = emoji, countsInTotals = countsInTotals,
            ),
        )
    }

    /** Archived categories disappear from the choices but keep their payments. System ones stay. */
    suspend fun setArchived(id: Long, archived: Boolean) = db.withTransaction {
        val c = dao.get(id) ?: return@withTransaction
        if (!c.isSystem) dao.update(c.copy(archived = archived))
    }

    suspend fun reorder(ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { i, id -> dao.setOrder(id, i + 1) }
    }
}
