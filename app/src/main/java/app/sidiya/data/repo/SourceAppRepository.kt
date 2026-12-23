package app.sidiya.data.repo

import android.content.Context
import app.sidiya.data.dao.SourceAppDao
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SourceAppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SourceAppDao,
    @ApplicationScope scope: CoroutineScope,
) {
    /**
     * The chosen apps by package. Kept in memory so the capture filter never queries the database per notification
     * (§5.2). Null until the first database read finishes.
     */
    val enabled: StateFlow<Map<String, SourceAppEntity>?> =
        dao.observeAll().map { apps -> apps.filter { it.enabled }.associateBy { it.packageName } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    fun observeAll(): Flow<List<SourceAppEntity>> = dao.observeAll()

    /** A source that is turned off keeps its row, so its old payments keep their name. */
    suspend fun setEnabled(packageName: String, label: String, enabled: Boolean) {
        val now = System.currentTimeMillis()
        val app = dao.get(packageName) ?: SourceAppEntity(packageName, label, addedAt = now)
        dao.upsert(app.copy(label = label, enabled = enabled, isSmsApp = SmsApps.isSmsApp(context, packageName)))
    }
}
