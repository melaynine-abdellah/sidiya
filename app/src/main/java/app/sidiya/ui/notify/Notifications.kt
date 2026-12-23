package app.sidiya.ui.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.sidiya.R

/** The app's three notification channels (§7.2, §7.4, §9.2). */
object Notifications {
    const val ASK = "classify_tx"
    const val REVIEW = "daily_review"
    const val HEALTH = "health_alerts"

    /** Safe to repeat: it also puts the names in the current language. */
    fun createChannels(context: Context) {
        fun channel(id: String, name: Int, about: Int, importance: Int) =
            NotificationChannel(id, context.getString(name), importance).apply { description = context.getString(about) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(ASK, R.string.channel_ask, R.string.channel_ask_about, NotificationManager.IMPORTANCE_HIGH),
                channel(REVIEW, R.string.channel_review, R.string.channel_review_about, NotificationManager.IMPORTANCE_DEFAULT),
                channel(HEALTH, R.string.channel_health, R.string.channel_health_about, NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun builder(context: Context, channel: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .setAutoCancel(true)

    @SuppressLint("MissingPermission") // checked by allowed()
    fun post(context: Context, tag: String, id: Int, builder: NotificationCompat.Builder) {
        if (allowed(context)) NotificationManagerCompat.from(context).notify(tag, id, builder.build())
    }

    fun cancel(context: Context, tag: String, id: Int) = NotificationManagerCompat.from(context).cancel(tag, id)
}
