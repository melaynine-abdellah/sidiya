package app.sidiya.capture

import android.util.Log
import app.sidiya.classify.PaymentAsker
import app.sidiya.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles notifications one at a time and in order, because telling old lines from new ones depends on what came
 * before. Lives as long as the process: a payment being saved is not lost when the system stops the service.
 */
@Singleton
class CaptureQueue @Inject constructor(
    private val pipeline: IngestPipeline,
    private val asker: PaymentAsker,
    @ApplicationScope scope: CoroutineScope,
) {
    private val jobs = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (job in jobs) {
                try {
                    job()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) { // One bad notification must not stop the ones after it.
                    Log.e(TAG, "Could not process a notification", e)
                }
            }
        }
    }

    /** [read] runs on the queue and returns what to save, newest last. */
    fun submit(read: suspend () -> List<CapturedNotification>): Deferred<List<Long>> {
        val done = CompletableDeferred<List<Long>>()
        jobs.trySend {
            try {
                val created = read().flatMap { pipeline.ingest(it) }
                asker.onNewPayments(created)
                done.complete(created)
            } finally {
                done.complete(emptyList()) // no effect when already completed
            }
        }
        return done
    }

    /** After an update that improved the parser (§4.2), or when the user asks for it. */
    fun submitReprocessing(rawId: Long? = null) {
        jobs.trySend { if (rawId == null) pipeline.reprocessOutdated() else pipeline.reprocess(rawId) }
    }

    private companion object {
        const val TAG = "Sidiya"
    }
}
