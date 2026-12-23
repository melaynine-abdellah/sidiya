package app.sidiya.review

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.sidiya.data.prefs.AppPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §7.4: one piece of work per evening. A periodic one could not keep to an hour. */
@Singleton
class ReviewScheduler @Inject constructor(@ApplicationContext private val context: Context, private val prefs: AppPrefs) {

    /** At every start of the app: only fills in what is missing. */
    suspend fun ensureScheduled() = enqueue(ExistingWorkPolicy.KEEP)

    /** After the time was changed in the settings. */
    suspend fun reschedule() = enqueue(ExistingWorkPolicy.REPLACE)

    /** From inside the running work, where REPLACE would cancel the caller. */
    suspend fun scheduleNext() = enqueue(ExistingWorkPolicy.APPEND_OR_REPLACE)

    private suspend fun enqueue(policy: ExistingWorkPolicy) {
        val settings = prefs.current()
        val work = WorkManager.getInstance(context)
        if (!settings.reviewOn) {
            work.cancelUniqueWork(NAME)
            return
        }
        val request = OneTimeWorkRequestBuilder<EveningReviewWorker>()
            .setInitialDelay(delayUntil(settings.reviewAt, ZonedDateTime.now()).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(NAME, policy, request)
    }

    internal companion object {
        const val NAME = "evening_review"

        /** Until the next time the clock shows [minuteOfDay]; tomorrow when it is less than a minute away or past. */
        fun delayUntil(minuteOfDay: Int, now: ZonedDateTime): Duration {
            val today = now.with(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
            val next = if (today.isAfter(now.plusMinutes(1))) today else today.plusDays(1)
            return Duration.between(now, next)
        }
    }
}
