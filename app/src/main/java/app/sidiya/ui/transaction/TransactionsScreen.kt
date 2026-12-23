package app.sidiya.ui.transaction

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.repo.Accounts
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.parsing.TextNormalizer
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.MonthBar
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TabBarSpace
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.components.TxRow
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.format.bounds
import app.sidiya.ui.stage.Rolling
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.depth
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.stage.moving
import app.sidiya.ui.theme.Figures
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class TxFilter(@param:StringRes val label: Int) {
    ALL(R.string.filter_all), REVIEW(R.string.to_review), EXPENSES(R.string.filter_expenses), INCOME(R.string.filter_income), IGNORED(R.string.filter_ignored)
}

data class TxQuery(
    val month: YearMonth = YearMonth.now(),
    val filter: TxFilter = TxFilter.ALL,
    val account: String? = null,
    val categoryId: Long? = null,
    val search: String = "",
)

/** Counted exactly like on Home: only sorted payments that count, with their fees. The rest is told apart (§8). */
data class Totals(val spentMinor: Long, val incomeMinor: Long, val waiting: Int)

data class DayGroup(val day: LocalDate, val items: List<TransactionListItem>, val totals: Totals)

data class TxList(val groups: List<DayGroup>, val totals: Totals)

fun totalsOf(items: List<TransactionListItem>): Totals {
    val counted = items.filter { it.tx.status == TxStatus.CLASSIFIED && it.countsInTotals == true && it.tx.amountMinor != null }
    return Totals(
        spentMinor = counted.filter { it.categoryKind == CategoryKind.EXPENSE }.sumOf { it.tx.amountMinor!! + (it.tx.feeMinor ?: 0) },
        incomeMinor = counted.filter { it.categoryKind == CategoryKind.INCOME }.sumOf { it.tx.amountMinor!! },
        waiting = items.count { it.tx.status == TxStatus.PENDING },
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    saved: SavedStateHandle,
    txDao: TransactionDao,
    categoryDao: CategoryDao,
    sources: SourceAppRepository,
) : ViewModel() {
    val query = MutableStateFlow(
        TxQuery(
            month = saved.get<String>("month")?.takeIf { it.isNotEmpty() }?.let(YearMonth::parse) ?: YearMonth.now(),
            account = saved.get<String>("account")?.takeIf { it.isNotEmpty() },
            categoryId = saved.get<Long>("category")?.takeIf { it > 0 },
        ),
    )
    val accounts = sources.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val category = combine(query, categoryDao.observeAll()) { q, all -> all.firstOrNull { it.id == q.categoryId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Null while loading, so "nothing here" never flashes before the list. */
    val list = query.flatMapLatest { q ->
        val (start, end) = q.month.bounds()
        val typed = q.search.trim().ifEmpty { null }
        txDao.observeFiltered(
            start, end,
            status = when (q.filter) { TxFilter.REVIEW -> TxStatus.PENDING.name; TxFilter.IGNORED -> TxStatus.IGNORED.name; else -> null },
            includeIgnored = q.filter == TxFilter.IGNORED,
            account = q.account,
            categoryId = q.categoryId,
            kind = when (q.filter) { TxFilter.EXPENSES -> "EXPENSE"; TxFilter.INCOME -> "INCOME"; else -> null },
            query = typed?.let(::escapeLike),
            queryKey = typed?.let { escapeLike(TextNormalizer.forKeywords(it).trim()) },
            amountMinor = typed?.let(AmountInput::toMinor),
        )
    }.map<List<TransactionListItem>, TxList?> { TxList(group(it), totalsOf(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(f: (TxQuery) -> TxQuery) = query.update(f)

    private fun group(items: List<TransactionListItem>): List<DayGroup> =
        items.groupBy { Instant.ofEpochMilli(it.tx.occurredAt).atZone(ZoneId.systemDefault()).toLocalDate() }
            .map { (day, list) -> DayGroup(day, list, totalsOf(list)) }
}

/** "100%" is text to look for, not a wildcard. */
internal fun escapeLike(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

/**
 * [deeper]: opened from a category of the summary, it is a step further in and leads back there. The main one stands before
 * anyone comes to it, and learns only then that it is for the payments of one [account].
 */
@Composable
fun TransactionsScreen(deeper: Boolean, onBack: () -> Unit, onOpen: (Long) -> Unit, account: String? = null, vm: TransactionsViewModel = hiltViewModel()) {
    val query by vm.query.collectAsStateWithLifecycle()
    val list by vm.list.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(account) {
        if (account == null || account == asked) return@LaunchedEffect
        asked = account
        vm.update { it.copy(account = account) }
    }
    TransactionsContent(query, list, accounts, category, vm::update, onBack, onOpen, deeper)
}

@Composable
internal fun TransactionsContent(
    q: TxQuery, list: TxList?, accounts: List<SourceAppEntity>, category: CategoryEntity?,
    onChange: ((TxQuery) -> TxQuery) -> Unit, onBack: () -> Unit, onOpen: (Long) -> Unit, deeper: Boolean = false,
) {
    val format = LocalFormat.current
    // The field keeps its own text: waiting for it to come back from the query would drop letters while typing.
    var search by rememberSaveable { mutableStateOf(q.search) }
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.payments_title), onBack = onBack.takeIf { deeper }, Modifier.depth())
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = if (deeper) 32.dp else TabBarSpace)) {
                item(key = "head") {
                    Box(Modifier.depth()) { MonthBar(q.month) { m -> onChange { it.copy(month = m) } } }
                    Spacer(Modifier.height(14.dp))
                    val totals = list?.totals ?: Totals(0, 0, 0)
                    Row(Modifier.depth()) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.spent), fontSize = 12.sp, color = SidiyaColors.Muted)
                            Rolling(totals.spentMinor, ready = { list != null }) { Text(format.money(it), fontFamily = Figures, fontSize = 26.sp, lineHeight = 32.sp) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.income), fontSize = 12.sp, color = SidiyaColors.Muted)
                            Rolling(totals.incomeMinor, ready = { list != null }) { Text(format.money(it), fontFamily = Figures, fontSize = 26.sp, lineHeight = 32.sp, color = SidiyaColors.Green) }
                        }
                    }
                    val waiting = lastOf(totals.waiting.takeIf { it > 0 }) ?: 0
                    Unfold(totals.waiting > 0, Modifier.depth()) {
                        Text(
                            stringResource(R.string.unsorted_apart, format.plural(R.plurals.review_waiting, waiting)),
                            fontSize = 12.sp, color = SidiyaColors.Amber, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        search, { s -> search = s.take(40); onChange { it.copy(search = search) } },
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { LineIcon(R.drawable.ic_search, size = 18.dp, tint = SidiyaColors.Muted) },
                        singleLine = true, modifier = Modifier.depth().fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.depth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TxFilter.entries.forEach { f -> ChoiceChip(stringResource(f.label), q.filter == f, { onChange { it.copy(filter = f) } }) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.depth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip(stringResource(R.string.all_accounts), q.account == null, { onChange { it.copy(account = null) } })
                        (accounts.map { it.packageName to it.label } + (Accounts.CASH to null)).forEach { (key, label) ->
                            ChoiceChip(format.account(key, label), q.account == key, { onChange { it.copy(account = key) } })
                        }
                    }
                    val only = lastOf(category)
                    Unfold(category != null) {
                        if (only != null) ChoiceChip(stringResource(R.string.clear_filter, format.category(only)), true, { onChange { it.copy(categoryId = null) } }, Modifier.padding(top = 8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (list != null && list.groups.isEmpty()) {
                    item(key = "empty") { EmptyNote(stringResource(R.string.nothing_here), stringResource(R.string.nothing_here_body), moving().depth()) }
                }
                list?.groups?.forEach { g ->
                    item(key = "day-${g.day}") {
                        Row(moving().depth().fillMaxWidth().padding(top = 16.dp, bottom = 6.dp)) {
                            Text(format.dayTitle(g.day), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = SidiyaColors.Muted, modifier = Modifier.weight(1f))
                            if (g.totals.spentMinor > 0) Text(format.money(g.totals.spentMinor, "-"), fontSize = 13.sp, color = SidiyaColors.Muted)
                            if (g.totals.incomeMinor > 0) {
                                Spacer(Modifier.width(8.dp))
                                Text(format.money(g.totals.incomeMinor, "+"), fontSize = 13.sp, color = SidiyaColors.Green)
                            }
                        }
                    }
                    items(g.items, key = { it.tx.id }) { TxRow(it, moving().depth().padding(vertical = 4.dp)) { onOpen(it.tx.id) } }
                }
            }
        }
    }
}
