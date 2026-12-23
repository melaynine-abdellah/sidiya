package app.sidiya.capture

import android.app.NotificationChannel
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.sidiya.health.CaptureHealth
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Spec §5.1. */
@AndroidEntryPoint
class CaptureService : NotificationListenerService() {

    @Inject lateinit var filter: CaptureFilter
    @Inject lateinit var extractor: NotificationTextExtractor
    @Inject lateinit var queue: CaptureQueue
    @Inject lateinit var health: CaptureHealth

    override fun onListenerConnected() {
        health.onConnected()
        // Catch up on what stayed in the shade while disconnected; dedupe prevents doubles.
        queue.submit {
            val waiting = runCatching { activeNotifications }.getOrNull().orEmpty()
            waiting.sortedBy { it.postTime }.filter { filter.accept(it) }.map { extractor.extract(it, channelOf(it, currentRankingOrNull())) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        // Nothing is read before the filter accepts it. The filter waits for the list of chosen apps,
        // so a payment that arrives while the app is starting is not lost.
        queue.submit { if (filter.accept(sbn)) listOf(extractor.extract(sbn, channelOf(sbn, rankingMap))) else emptyList() }
    }

    override fun onListenerDisconnected() = health.onDisconnected()

    override fun onDestroy() {
        health.onDisconnected()
        super.onDestroy()
    }

    private fun currentRankingOrNull(): RankingMap? = runCatching { currentRanking }.getOrNull()

    private fun channelOf(sbn: StatusBarNotification, map: RankingMap?): NotificationChannel? {
        val ranking = Ranking()
        return if (map?.getRanking(sbn.key, ranking) == true) ranking.channel else null
    }
}
