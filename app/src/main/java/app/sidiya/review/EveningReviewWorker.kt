package app.sidiya.review

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.sidiya.MainActivity
import app.sidiya.R
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.ui.format.FormatFactory
import app.sidiya.ui.notify.Notifications
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalTime

/** Spec §7.4: one notification in the evening when payments wait for a category. */
@HiltWorker
class EveningReviewWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val txDao: TransactionDao,
    private val prefs: AppPrefs,
    private val formats: FormatFactory,
    private val scheduler: ReviewScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = prefs.current()
        val now = LocalTime.now()
        val waiting = txDao.pendingCount()
        if (settings.reviewOn && waiting > 0 && !settings.isQuiet(now.hour * 60 + now.minute)) {
            val ctx = formats.localized()
            val f = formats.create()
            Notifications.post(
                context, "review", 0,
                Notifications.builder(ctx, Notifications.REVIEW)
                    .setContentTitle(f.plural(R.plurals.review_waiting, waiting))
                    .setContentText(ctx.getString(R.string.review_body))
                    .setContentIntent(MainActivity.open(context, MainActivity.REVIEW)),
            )
        }
        scheduler.scheduleNext()
        return Result.success()
    }
}
