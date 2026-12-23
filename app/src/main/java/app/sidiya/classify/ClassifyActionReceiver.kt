package app.sidiya.classify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.repo.TransactionRepository
import app.sidiya.di.ApplicationScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Spec §7.2: one tap on a category in the notification, without opening the app. */
@AndroidEntryPoint
class ClassifyActionReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: TransactionRepository
    @Inject lateinit var notifier: ClassifyNotifier
    @Inject @field:ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val txId = intent.getLongExtra(TX, 0)
        val categoryId = intent.getLongExtra(CATEGORY, 0)
        val suggested = intent.getLongArrayExtra(SUGGESTED)?.toList().orEmpty()
        val pending = goAsync()
        scope.launch {
            try {
                repo.classify(txId, categoryId, ClassifiedBy.USER_QUICK_ACTION, suggested)
                notifier.dismiss(txId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val TX = "tx"
        const val CATEGORY = "category"
        const val SUGGESTED = "suggested"
    }
}
