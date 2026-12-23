package app.sidiya.health

import android.content.Context
import app.sidiya.MainActivity
import app.sidiya.R
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.ui.format.FormatFactory
import app.sidiya.ui.notify.Notifications
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Tells the user when payments are not being captured, on the channel health_alerts. */
@Singleton
class HealthNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val formats: FormatFactory,
) {
    suspend fun accessOff() = post(R.string.health_stopped_title) { getString(R.string.health_access_body) }

    suspend fun stopped(since: Long?) = post(R.string.health_stopped_title) {
        if (since == null) getString(R.string.health_stopped_body) else getString(R.string.health_stopped_since_body, formats.create().dayTime(since))
    }

    suspend fun wasStopped(gap: CaptureGapEntity) = post(R.string.health_was_stopped_title) {
        val f = formats.create()
        getString(R.string.health_was_stopped_body, f.dayTime(gap.startedAt), f.dayTime(gap.endedAt))
    }

    fun clear() = Notifications.cancel(context, TAG, ID)

    private suspend fun post(title: Int, body: suspend Context.() -> String) {
        val ctx = formats.localized()
        val text = ctx.body()
        Notifications.post(
            context, TAG, ID,
            Notifications.builder(ctx, Notifications.HEALTH)
                .setContentTitle(ctx.getString(title))
                .setContentText(text)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(MainActivity.open(context, MainActivity.HOME))
                .setOnlyAlertOnce(true),
        )
    }

    private companion object {
        const val TAG = "health"
        const val ID = 1
    }
}
