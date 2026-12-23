package app.sidiya.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.sidiya.di.ApplicationScope
import app.sidiya.ui.format.MoneyStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Times are minutes after midnight. */
data class Settings(
    val onboarded: Boolean = false,
    val askNow: Boolean = true,
    val quietOn: Boolean = false,
    val quietFrom: Int = 23 * 60,
    val quietTo: Int = 7 * 60,
    val reviewOn: Boolean = true,
    val reviewAt: Int = 21 * 60,
    /** §7.5, off unless the user turns it on. */
    val autoClassify: Boolean = false,
    /** §5.6: nothing is read from a messaging app until the user names the senders. */
    val smsSenders: Set<String> = emptySet(),
    val money: MoneyStyle = MoneyStyle(),
    /** Xiaomi does not always tell apps whether autostart is on, so the user confirms it. */
    val autostartConfirmed: Boolean = false,
) {
    fun isQuiet(minuteOfDay: Int): Boolean = quietOn && when {
        quietFrom == quietTo -> false
        quietFrom < quietTo -> minuteOfDay in quietFrom until quietTo
        else -> minuteOfDay >= quietFrom || minuteOfDay < quietTo
    }
}

@Singleton
class AppPrefs @Inject constructor(
    private val store: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
) {
    /** Null until the first read finishes. Kept in memory because the capture filter needs it for every SMS. */
    val state: StateFlow<Settings?> = store.data.map(::read).stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun current(): Settings = state.filterNotNull().first()

    suspend fun setOnboarded() = set { it[ONBOARDED] = true }
    suspend fun setAskNow(on: Boolean) = set { it[ASK_NOW] = on }
    suspend fun setQuiet(on: Boolean, from: Int, to: Int) = set { it[QUIET_ON] = on; it[QUIET_FROM] = from; it[QUIET_TO] = to }
    suspend fun setReview(on: Boolean, at: Int) = set { it[REVIEW_ON] = on; it[REVIEW_AT] = at }
    suspend fun setAutoClassify(on: Boolean) = set { it[AUTO] = on }
    suspend fun setSmsSenders(senders: Set<String>) = set { it[SENDERS] = senders }
    suspend fun setAutostartConfirmed(yes: Boolean) = set { it[AUTOSTART] = yes }
    suspend fun setMoney(style: MoneyStyle) = set {
        it[OLD_OUGUIYA] = style.oldOuguiya
        it[ARABIC_DIGITS] = style.arabicDigits
        it[SEPARATOR] = style.separator.toString()
    }

    private suspend fun set(change: (MutablePreferences) -> Unit) {
        store.edit { change(it) }
    }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            onboarded = p[ONBOARDED] ?: d.onboarded,
            askNow = p[ASK_NOW] ?: d.askNow,
            quietOn = p[QUIET_ON] ?: d.quietOn,
            quietFrom = p[QUIET_FROM] ?: d.quietFrom,
            quietTo = p[QUIET_TO] ?: d.quietTo,
            reviewOn = p[REVIEW_ON] ?: d.reviewOn,
            reviewAt = p[REVIEW_AT] ?: d.reviewAt,
            autoClassify = p[AUTO] ?: d.autoClassify,
            smsSenders = p[SENDERS] ?: d.smsSenders,
            money = MoneyStyle(
                oldOuguiya = p[OLD_OUGUIYA] ?: d.money.oldOuguiya,
                arabicDigits = p[ARABIC_DIGITS] ?: d.money.arabicDigits,
                separator = p[SEPARATOR]?.firstOrNull() ?: d.money.separator,
            ),
            autostartConfirmed = p[AUTOSTART] ?: d.autostartConfirmed,
        )
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val ASK_NOW = booleanPreferencesKey("ask_now")
        val QUIET_ON = booleanPreferencesKey("quiet_on")
        val QUIET_FROM = intPreferencesKey("quiet_from")
        val QUIET_TO = intPreferencesKey("quiet_to")
        val REVIEW_ON = booleanPreferencesKey("review_on")
        val REVIEW_AT = intPreferencesKey("review_at")
        val AUTO = booleanPreferencesKey("auto_classify")
        val SENDERS = stringSetPreferencesKey("sms_senders")
        val OLD_OUGUIYA = booleanPreferencesKey("old_ouguiya")
        val ARABIC_DIGITS = booleanPreferencesKey("arabic_digits")
        val SEPARATOR = stringPreferencesKey("separator")
        val AUTOSTART = booleanPreferencesKey("autostart_confirmed")
    }
}
