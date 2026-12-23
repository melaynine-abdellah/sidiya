package app.sidiya.capture

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import app.sidiya.BuildConfig
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.SmsApps
import app.sidiya.data.repo.SourceAppRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §5.2: decides before anything is read or saved. */
@Singleton
class CaptureFilter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sources: SourceAppRepository,
    private val prefs: AppPrefs,
) {
    private val _otherSenders = MutableStateFlow<Set<String>>(emptySet())

    /** Names of SMS senders seen since the app started, offered when choosing senders. Only in memory, never saved. */
    val otherSenders: StateFlow<Set<String>> = _otherSenders

    suspend fun accept(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName
        if (pkg == context.packageName) return false
        val flags = sbn.notification.flags
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) return false
        if (BuildConfig.TOOLS && pkg == SHELL_PACKAGE) return true // adb tests (§11.3)
        val app = sources.enabled.filterNotNull().first()[pkg] ?: return false
        return !app.isSmsApp || acceptSender(sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
    }

    /** §5.6: from a messaging app only the chosen senders are read; every other message is left alone. */
    private suspend fun acceptSender(sender: String?): Boolean {
        if (SmsApps.isFrom(sender, prefs.current().smsSenders)) return true
        if (!sender.isNullOrBlank()) _otherSenders.update { (it + sender).toList().takeLast(MAX_SENDERS).toSet() }
        return false
    }

    private companion object {
        const val SHELL_PACKAGE = "com.android.shell"
        const val MAX_SENDERS = 20
    }
}
