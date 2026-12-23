package app.sidiya.health

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import app.sidiya.data.dao.CaptureGapDao
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.data.entity.GapReason
import app.sidiya.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §9.2: whether payments are being captured now, and when they were not. */
@Singleton
class CaptureHealth @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DataStore<Preferences>,
    private val gapDao: CaptureGapDao,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _live = MutableStateFlow(false)
    private var heartbeat: Job? = null

    /**
     * True only while the system is connected to the capture service of this process. It is never read from disk:
     * a process that gets killed has no chance to write down that it stopped.
     */
    val live: StateFlow<Boolean> = _live

    fun isListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun onConnected() {
        _live.value = true
        heartbeat?.cancel()
        heartbeat = scope.launch {
            recordGap(System.currentTimeMillis())
            while (true) {
                store.edit { it[ALIVE] = System.currentTimeMillis() }
                delay(HEARTBEAT_MS)
            }
        }
    }

    fun onDisconnected() {
        if (!_live.value) return
        _live.value = false
        heartbeat?.cancel()
        scope.launch { store.edit { it[ALIVE] = System.currentTimeMillis() } }
    }

    /** Since when nothing is captured. Null while capture runs, or before it ever did. */
    suspend fun stoppedSince(): Long? = if (live.value) null else lastAlive()?.let { gapSince(it, exits(), bootedAt()).first }

    private suspend fun recordGap(now: Long) {
        val (since, reason) = gapSince(lastAlive() ?: return, exits(), bootedAt())
        // Without exit records (before Android 11) a sleeping phone looks the same as a stopped app for a while.
        val shortest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) MIN_GAP_MS else MIN_GAP_GUESSED_MS
        if (now - since >= shortest) gapDao.insert(CaptureGapEntity(startedAt = since, endedAt = now, reason = reason))
    }

    private suspend fun lastAlive(): Long? = store.data.first().let { p -> listOfNotNull(p[ALIVE], p[CONNECTED], p[EVENT]).maxOrNull() }

    private fun bootedAt() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    private fun exits(): List<Exit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return runCatching {
            context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 0)
                .map { Exit(it.timestamp, swiped = it.description?.contains("SwipeUpClean") == true) }
        }.getOrDefault(emptyList())
    }

    internal data class Exit(val at: Long, val swiped: Boolean)

    internal companion object {
        private val ALIVE = longPreferencesKey("health_alive_at")

        // Written by version 0.1.0, still the best answer right after the update.
        private val CONNECTED = longPreferencesKey("health_connected_at")
        private val EVENT = longPreferencesKey("health_last_event_at")

        private const val HEARTBEAT_MS = 10 * 60_000L
        private const val MIN_GAP_MS = 30 * 60_000L
        private const val MIN_GAP_GUESSED_MS = 6 * 60 * 60_000L

        /**
         * When capture really stopped: the first time the process died after it was last seen alive.
         * Time during which the phone was off does not count, no payment could arrive.
         */
        fun gapSince(alive: Long, exits: List<Exit>, bootedAt: Long): Pair<Long, GapReason> {
            val exit = exits.filter { it.at > alive }.minByOrNull { it.at }
            return when {
                exit != null -> exit.at to if (exit.swiped) GapReason.SWIPED else GapReason.SYSTEM
                alive < bootedAt -> bootedAt to GapReason.SYSTEM
                else -> alive to GapReason.UNKNOWN
            }
        }
    }
}
