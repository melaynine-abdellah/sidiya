package app.sidiya.classify

import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.TransactionRepository
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** Decides what happens right after a payment is captured: classify it, ask about it, or leave it for the review. */
@Singleton
class PaymentAsker @Inject constructor(
    private val prefs: AppPrefs,
    private val txDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val repo: TransactionRepository,
    private val suggestions: SuggestionEngine,
    private val notifier: ClassifyNotifier,
) {
    suspend fun onNewPayments(ids: List<Long>) {
        for (id in ids) {
            val tx = txDao.get(id) ?: continue
            if (!classifyAutomatically(tx) && shouldAsk(tx)) notifier.ask(id)
        }
    }

    private suspend fun classifyAutomatically(tx: TransactionEntity): Boolean {
        if (!prefs.current().autoClassify) return false
        val category = suggestions.automatic(tx, categoryDao.active()) ?: return false
        return repo.classify(tx.id, category.id, ClassifiedBy.AUTO) == TransactionRepository.Classified.DONE
    }

    private suspend fun shouldAsk(tx: TransactionEntity): Boolean {
        val settings = prefs.current()
        val now = LocalTime.now()
        // A payment found in the shade after a reconnect may be hours old: it waits for the evening review.
        val recent = System.currentTimeMillis() - tx.occurredAt < RECENT_MS
        return settings.askNow && recent && !settings.isQuiet(now.hour * 60 + now.minute)
    }

    private companion object {
        const val RECENT_MS = 60 * 60_000L
    }
}
