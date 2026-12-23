package app.sidiya.capture

import android.app.Notification
import android.app.NotificationChannel
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import javax.inject.Inject

/** Spec §5.3. Values can be SpannableString, so everything goes through toString(). */
class NotificationTextExtractor @Inject constructor() {

    fun extract(sbn: StatusBarNotification, channel: NotificationChannel? = null): CapturedNotification {
        val n = sbn.notification
        val extras = n.extras
        val inboxLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank)?.let(::Line) }
            .orEmpty()
        val messages = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages
                ?.filter { it.person != null } // no person: the user's own reply
                ?.mapNotNull { m -> m.text?.toString()?.takeIf(String::isNotBlank)?.let { Line(it, m.timestamp.takeIf { t -> t > 0 }) } }
        }.getOrNull().orEmpty()

        return CapturedNotification(
            packageName = sbn.packageName,
            key = sbn.key,
            postTime = sbn.postTime,
            receivedAt = System.currentTimeMillis(),
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            lines = messages.ifEmpty { inboxLines },
            channel = listOfNotNull(n.channelId, channel?.name?.toString()).distinct().joinToString(" · ").ifEmpty { null },
        )
    }
}
