package app.sidiya.ui.transaction

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.classify.SuggestionEngine
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.LabelEventDao
import app.sidiya.data.dao.RawNotificationDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.LabelEventEntity
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.repo.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the user typed on the screen and has not saved yet. */
data class Draft(val amountMinor: Long?, val note: String, val direction: Direction, val occurredAt: Long)

data class TransactionState(
    val item: TransactionListItem,
    /** Those that fit the direction, likeliest first. */
    val categories: List<CategoryEntity>,
    val suggested: Set<Long>,
    val raw: RawNotificationEntity?,
    val history: List<LabelEventEntity>,
    val allCategories: Map<Long, CategoryEntity>,
)

/** One payment, for the details screen and for the sheet opened from a notification (§7.3). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionViewModel @Inject constructor(
    saved: SavedStateHandle,
    txDao: TransactionDao,
    categoryDao: CategoryDao,
    labelDao: LabelEventDao,
    private val rawDao: RawNotificationDao,
    private val suggestions: SuggestionEngine,
    private val repo: TransactionRepository,
) : ViewModel() {
    val id: Long = checkNotNull(saved.get<Long>(ID))

    /** The order first shown for each direction. A choice changes the ranking, but nothing moves under the finger or in a closing window. */
    private val shown = mutableMapOf<Direction, List<Long>>()

    val state: StateFlow<TransactionState?> = combine(txDao.observe(id), categoryDao.observeAll(), labelDao.observeFor(id), ::Triple)
        .mapLatest { (item, all, history) ->
            if (item == null) return@mapLatest null
            // The category it already has stays visible even when it was archived later.
            val usable = all.filter { !it.archived || it.id == item.tx.categoryId }
            val ranked = suggestions.suggest(item.tx, usable, limit = Int.MAX_VALUE)
            val order = shown.getOrPut(item.tx.direction) { ranked.map { it.id } }
            val ordered = ranked.sortedBy { c -> order.indexOf(c.id).let { if (it < 0) order.size else it } }
            TransactionState(
                item, ordered, ordered.take(2).map { it.id }.toSet(),
                item.tx.rawNotificationId?.let { rawDao.get(it) }, history, all.associateBy { it.id },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Saves the draft and the category together, so nothing typed is lost by the tap that closes the screen. */
    fun classify(categoryId: Long, draft: Draft, done: () -> Unit) {
        val suggested = state.value?.suggested.orEmpty().toList()
        viewModelScope.launch {
            save(draft)
            if (repo.classify(id, categoryId, ClassifiedBy.USER_SHEET, suggested) != TransactionRepository.Classified.NEEDS_AMOUNT) done()
        }
    }

    fun saveDraft(draft: Draft, done: () -> Unit = {}) {
        viewModelScope.launch { save(draft); done() }
    }

    private suspend fun save(draft: Draft) = repo.edit(id) {
        it.copy(
            amountMinor = draft.amountMinor ?: it.amountMinor, note = draft.note.trim().ifEmpty { null },
            direction = draft.direction, occurredAt = draft.occurredAt,
        )
    }

    fun setIgnored(ignored: Boolean, done: () -> Unit) {
        viewModelScope.launch { repo.setIgnored(id, ignored); done() }
    }

    fun delete(done: () -> Unit) {
        viewModelScope.launch { repo.deleteManual(id); done() }
    }

    companion object {
        const val ID = "id"
    }
}
