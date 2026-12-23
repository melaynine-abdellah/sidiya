package app.sidiya.health

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sidiya.data.dao.CaptureGapDao
import app.sidiya.data.prefs.AppPrefs
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Spec §9.2: every 6 hours, checks that payments are still captured, reconnects if not, and says so if that fails. */
@HiltWorker
class HealthCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val health: CaptureHealth,
    private val guard: ListenerGuard,
    private val gapDao: CaptureGapDao,
    private val prefs: AppPrefs,
    private val notifier: HealthNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!prefs.current().onboarded) return Result.success()
        when {
            !health.isListenerEnabled() -> notifier.accessOff()
            !guard.ensureConnected() -> notifier.stopped(health.stoppedSince())
            else -> gapDao.lastUnseen()?.let { notifier.wasStopped(it) } ?: notifier.clear()
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "health_check", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<HealthCheckWorker>(6, TimeUnit.HOURS).build(),
            )
        }
    }
}
