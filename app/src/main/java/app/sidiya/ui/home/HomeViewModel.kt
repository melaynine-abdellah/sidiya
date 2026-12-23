package app.sidiya.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.data.dao.CaptureGapDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.AccountStats
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.data.entity.PendingSummary
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.data.entity.SpendPoint
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.Accounts
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.health.CaptureHealth
import app.sidiya.health.ListenerGuard
import app.sidiya.health.OemSettings
import app.sidiya.ui.format.bounds
import app.sidiya.ui.theme.CardMaterial
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

/** §9.2: green, orange or red. The first problem that applies is the one to solve. */
sealed interface HomeHealth {
    data class Ok(val lastPaymentAt: Long?) : HomeHealth
    data object Starting : HomeHealth
    data object NoSources : HomeHealth
    data object NoAccess : HomeHealth
    data object Failed : HomeHealth
}

/** One card in the pager: all accounts together (key = null), or one payment app or cash. */
data class CardPage(
    val key: String?,
    /** Null for the card of all accounts. */
    val label: String?,
    val material: CardMaterial,
    val spentMinor: Long,
    val incomeMinor: Long,
    val pendingCount: Int,
    val balanceMinor: Long?,
)

data class HomeState(
    val month: YearMonth = YearMonth.now(),
    val pages: List<CardPage> = emptyList(),
    val selected: String? = null,
    val pendingCount: Int = 0,
    val recent: List<TransactionListItem>? = null,
    val health: HomeHealth = HomeHealth.Ok(null),
    val gap: CaptureGapEntity? = null,
    val needsAutostart: Boolean = false,
    /** A messaging app is chosen but no sender: nothing is read from it (§5.6). */
    val needsSenders: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val txDao: TransactionDao,
    private val gapDao: CaptureGapDao,
    private val prefs: AppPrefs,
    sources: SourceAppRepository,
    private val health: CaptureHealth,
    private val guard: ListenerGuard,
) : ViewModel() {
    /** What only the system knows; read again each time the screen comes back. */
    private data class Phone(val month: YearMonth, val access: Boolean, val autostart: Boolean?)

    private fun readPhone() = Phone(YearMonth.now(), health.isListenerEnabled(), OemSettings.isAutostartAllowed(context))

    private val phone = MutableStateFlow(readPhone())
    private val selected = MutableStateFlow<String?>(null)

    private val pages = phone.flatMapLatest { p ->
        val (start, end) = p.month.bounds()
        combine(
            txDao.observeSpendPoints(start, end), txDao.observeIncome(start, end), txDao.observePending(),
            txDao.observeAccountStats(start, end), sources.observeAll(),
        ) { points, income, pending, stats, apps -> cards(points, income, pending, stats, apps) }
    }

    private val capture = combine(phone, health.live, guard.failed, sources.observeAll(), txDao.observeLastCaptured()) { p, live, failed, apps, last ->
        when {
            !p.access -> HomeHealth.NoAccess
            apps.none { it.enabled } -> HomeHealth.NoSources
            live -> HomeHealth.Ok(last)
            failed -> HomeHealth.Failed
            else -> HomeHealth.Starting
        }
    }

    val state: StateFlow<HomeState> = combine(
        pages, selected.flatMapLatest { key -> combine(selected, txDao.observeRecent(20, key)) { s, r -> s to r } },
        capture, gapDao.observeRecent(), combine(phone, prefs.state, sources.observeAll()) { p, s, apps -> Triple(p, s, apps.any { it.enabled && it.isSmsApp }) },
    ) { pages, (sel, recent), h, gaps, (p, settings, sms) ->
        HomeState(
            month = p.month,
            pages = pages,
            selected = sel,
            pendingCount = pages.first().pendingCount,
            recent = recent,
            health = h,
            gap = gaps.firstOrNull { !it.seen },
            // Unknown on many phones: then the user's own answer counts.
            needsAutostart = OemSettings.isXiaomi && settings != null && !(p.autostart ?: settings.autostartConfirmed),
            needsSenders = sms && settings?.smsSenders?.isEmpty() == true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun select(key: String?) {
        selected.value = key
    }

    fun onResume() {
        phone.value = readPhone()
        viewModelScope.launch { guard.ensureConnected() }
    }

    fun dismissGap() {
        viewModelScope.launch { gapDao.markAllSeen() }
    }

    fun confirmAutostart() {
        viewModelScope.launch { prefs.setAutostartConfirmed(true) }
    }

    private fun cards(points: List<SpendPoint>, income: Long, pending: PendingSummary, stats: List<AccountStats>, apps: List<SourceAppEntity>): List<CardPage> {
        val all = CardPage(null, null, CardMaterial.Amber, points.sumOf { it.amountMinor }, income, pending.count, null)
        val byKey = stats.associateBy { it.account }
        val labels = apps.associate { it.packageName to it.label }
        // Every chosen app gets a card, even before its first payment; then any other account with payments; then cash.
        val keys = (apps.filter { it.enabled && !it.isSmsApp }.map { it.packageName } + stats.map { it.account } + Accounts.CASH).distinct()
        return listOf(all) + keys.mapIndexed { i, key ->
            val s = byKey[key]
            CardPage(
                key, labels[key], Accounts.material(key, labels[key].orEmpty(), i),
                s?.spentMinor ?: 0, s?.incomeMinor ?: 0, s?.pendingCount ?: 0, s?.balanceMinor,
            )
        }
    }
}
