package app.sidiya.health

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.util.Log
import app.sidiya.capture.CaptureService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Brings capture back when the phone killed the app. Xiaomi does not reconnect the service by itself unless
 * Autostart is on: access stays granted, the app looks fine, and nothing is captured any more.
 */
@Singleton
class ListenerGuard @Inject constructor(
    @ApplicationContext private val context: Context,
    private val health: CaptureHealth,
) {
    private val running = Mutex()
    private val _failed = MutableStateFlow(false)

    /** Reconnecting was tried and did not work: only the user can turn access off and on again. */
    val failed: StateFlow<Boolean> = _failed

    /** Returns whether capture works when done. Takes up to [WAIT_SYSTEM_MS] + [WAIT_REBIND_MS]. */
    suspend fun ensureConnected(): Boolean = running.withLock {
        if (!health.isListenerEnabled()) return@withLock false
        val connected = connectsWithin(WAIT_SYSTEM_MS) || run {
            rebind()
            connectsWithin(WAIT_REBIND_MS)
        }
        _failed.value = !connected
        connected
    }

    private suspend fun connectsWithin(ms: Long): Boolean =
        health.live.value || withTimeoutOrNull(ms) { health.live.first { it } } == true

    /**
     * requestRebind alone does nothing here: the system ignores it unless the service was unbound on request before.
     * Before Android 14 an app cannot ask for that from outside the service, but switching the component off and on
     * makes the system bind it again.
     */
    private fun rebind() {
        val service = ComponentName(context, CaptureService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                NotificationListenerService.requestUnbind(service)
            } else {
                val pm = context.packageManager
                pm.setComponentEnabledSetting(service, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                pm.setComponentEnabledSetting(service, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            NotificationListenerService.requestRebind(service)
        }.onFailure { Log.w("Sidiya", "Could not ask the system to reconnect capture", it) }
    }

    private companion object {
        const val WAIT_SYSTEM_MS = 4_000L
        const val WAIT_REBIND_MS = 8_000L
    }
}
