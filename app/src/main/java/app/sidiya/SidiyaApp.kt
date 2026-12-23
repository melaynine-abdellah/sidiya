package app.sidiya

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.sidiya.capture.CaptureQueue
import app.sidiya.classify.ClassifyNotifier
import app.sidiya.di.ApplicationScope
import app.sidiya.health.HealthCheckWorker
import app.sidiya.health.ListenerGuard
import app.sidiya.review.ReviewScheduler
import app.sidiya.ui.format.AppLanguage
import app.sidiya.ui.notify.Notifications
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class SidiyaApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var queue: CaptureQueue
    @Inject lateinit var guard: ListenerGuard
    @Inject lateinit var reviews: ReviewScheduler
    @Inject lateinit var questions: ClassifyNotifier
    @Inject @field:ApplicationScope lateinit var scope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(AppLanguage.wrap(this))
        queue.submitReprocessing()
        HealthCheckWorker.schedule(this)
        scope.launch { reviews.ensureScheduled() }
        scope.launch { questions.removeAnswered() }
        // Whatever started the process, the app must be capturing afterwards.
        scope.launch { guard.ensureConnected() }
    }
}
