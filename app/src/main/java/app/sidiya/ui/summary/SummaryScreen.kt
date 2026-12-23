package app.sidiya.ui.summary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.CategoryTotal
import app.sidiya.data.entity.PartyTotal
import app.sidiya.data.entity.SpendPoint
import app.sidiya.data.entity.Unsorted
import app.sidiya.ui.components.CategoryIcons
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.MonthBar
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.Panel
import app.sidiya.ui.components.Pill
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TabBarSpace
import app.sidiya.ui.components.Token
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.format.bounds
import app.sidiya.ui.stage.LocalShot
import app.sidiya.ui.stage.Rolling
import app.sidiya.ui.stage.Settle
import app.sidiya.ui.stage.depth
import app.sidiya.ui.stage.moving
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.stage.untilMet
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.spaced
import app.sidiya.ui.three.glass
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class SummaryState(
    val month: YearMonth,
    val income: Boolean = false,
    val spentMinor: Long = 0,
    val incomeMinor: Long = 0,
    val unsorted: Unsorted = Unsorted(0, 0),
    /** What each day so far came to, from the 1st; the whole month once it is over. */
    val days: List<Long> = emptyList(),
    val categories: List<CategoryTotal> = emptyList(),
    val parties: List<PartyTotal> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SummaryViewModel @Inject constructor(txDao: TransactionDao) : ViewModel() {
    private val choice = MutableStateFlow(YearMonth.now() to false)

    val state = choice.flatMapLatest { (month, income) ->
        val (start, end) = month.bounds()
        combine(
            combine(txDao.observeSpendPoints(start, end), txDao.observeIncomePoints(start, end), txDao.observeUnsorted(start, end), ::Triple),
            txDao.observeByCategory(if (income) CategoryKind.INCOME else CategoryKind.EXPENSE, start, end), txDao.observeTopParties(start, end),
        ) { (spent, earned, waiting), categories, parties ->
            SummaryState(month, income, spent.sumOf { it.amountMinor }, earned.sumOf { it.amountMinor }, waiting, byDay(month, if (income) earned else spent), categories, parties)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setMonth(month: YearMonth) = choice.update { it.copy(first = month) }
    fun setIncome(income: Boolean) = choice.update { it.copy(second = income) }
}

/** One total for each day of [month] up to [today]. */
internal fun byDay(month: YearMonth, points: List<SpendPoint>, today: LocalDate = LocalDate.now()): List<Long> {
    val byDay = points.groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(ZoneId.systemDefault()).dayOfMonth }
    val until = if (month == YearMonth.from(today)) maxOf(today.dayOfMonth, byDay.keys.maxOrNull() ?: 1) else month.lengthOfMonth()
    return (1..until).map { d -> byDay[d].orEmpty().sumOf { it.amountMinor } }
}

/** Spec §8 monthly summary. Tapping a bar opens its payments. */
@Composable
fun SummaryScreen(onOpenCategory: (YearMonth, Long) -> Unit, onOpenReview: () -> Unit, vm: SummaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    state?.let { SummaryContent(it, onOpenCategory, onOpenReview, vm::setMonth, vm::setIncome) }
        ?: SidiyaBackground { TopBar(stringResource(R.string.summary), onBack = null) }
}

@Composable
internal fun SummaryContent(
    s: SummaryState, onOpenCategory: (YearMonth, Long) -> Unit, onOpenReview: () -> Unit,
    onMonth: (YearMonth) -> Unit, onIncome: (Boolean) -> Unit,
) {
    val format = LocalFormat.current
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.summary), onBack = null, Modifier.depth())
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = TabBarSpace), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "month") { Box(Modifier.depth()) { MonthBar(s.month, onMonth) } }
                item(key = "total") {
                    Column(Modifier.depth().padding(top = 4.dp, bottom = 2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(if (s.income) R.string.income else R.string.spent), fontSize = 14.sp, color = SidiyaColors.Muted, modifier = Modifier.weight(1f))
                            val net = s.incomeMinor - s.spentMinor
                            Pill(stringResource(R.string.net) + " " + format.money(net, if (net > 0) "+" else ""), if (net >= 0) SidiyaColors.Green else SidiyaColors.EmberLight)
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Rolling(if (s.income) s.incomeMinor else s.spentMinor) {
                                Text(format.money(it), fontSize = 42.sp, lineHeight = 50.sp, fontWeight = FontWeight.Normal, letterSpacing = spaced(-1.2), maxLines = 1)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(format.currency, fontSize = 17.sp, color = SidiyaColors.Muted, modifier = Modifier.padding(bottom = 8.dp))
                        }
                    }
                }
                item(key = "days") {
                    Panel(Modifier.depth().fillMaxWidth(), padding = 14.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip(stringResource(R.string.filter_expenses), !s.income, { onIncome(false) }, Modifier.weight(1f))
                            ChoiceChip(stringResource(R.string.filter_income), s.income, { onIncome(true) }, Modifier.weight(1f))
                        }
                        if (s.days.any { it > 0 }) {
                            Spacer(Modifier.height(16.dp))
                            DailyChart(s.month, s.days)
                        }
                    }
                }
                if (s.unsorted.count > 0) {
                    item(key = "unsorted") {
                        Notice(
                            stringResource(R.string.unsorted_apart, format.plural(R.plurals.review_waiting, s.unsorted.count) + " · " + format.moneyWithCurrency(s.unsorted.total)),
                            moving().depth(), action = stringResource(R.string.review_title), onAction = onOpenReview,
                        )
                    }
                }
                if (s.categories.isEmpty()) {
                    item(key = "empty") { EmptyNote(stringResource(R.string.no_data_month), "", moving().depth()) }
                } else {
                    // What is left out of the totals comes last, and does not set the scale of what is in them.
                    val (inTotals, leftOut) = s.categories.partition { it.countsInTotals }
                    val largest = inTotals.ifEmpty { leftOut }.maxOf { it.total }.coerceAtLeast(1)
                    val counted = inTotals.sumOf { it.total }
                    items(inTotals + leftOut, key = { it.categoryId }) { c -> CategoryBar(c, largest, counted, moving()) { onOpenCategory(s.month, c.categoryId) } }
                }
                if (!s.income && s.parties.isNotEmpty()) {
                    item(key = "parties") { FieldLabel(stringResource(R.string.top_parties), moving().depth().padding(top = 12.dp)) }
                    items(s.parties, key = { it.partyKey }) { p ->
                        Row(moving().depth().fillMaxWidth().glass(strength = 0.75f).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(format.party(p.label), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(format.plural(R.plurals.payments, p.n), fontSize = 12.sp, color = SidiyaColors.Muted)
                            }
                            Text(format.money(p.total), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

/** The length says how much, the name says which. What does not count in totals is grey and has no bar. */
@Composable
private fun CategoryBar(c: CategoryTotal, largest: Long, counted: Long, modifier: Modifier, onClick: () -> Unit) {
    val format = LocalFormat.current
    val share = (c.total.toFloat() / largest).coerceIn(0.02f, 1f)
    // It grows once, and not again whenever it comes back into view.
    var long by rememberSaveable { mutableFloatStateOf(0f) }
    val length = remember { Animatable(long) }
    val shot = LocalShot.current
    LaunchedEffect(share) {
        shot.untilMet()
        long = share
        length.animateTo(share, tween(760, delayMillis = 80, easing = Settle))
    }
    val touch = rememberTouch()
    Row(modifier.depth().then(touch.place).fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass(strength = 0.75f).clickable(role = Role.Button) { touch(); onClick() }.then(touch.content).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Token(if (c.countsInTotals) SidiyaColors.Text else SidiyaColors.Muted) { LineIcon(CategoryIcons.of(c.icon), tint = it, size = 20.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(format.category(c), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(format.money(c.total), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            if (c.countsInTotals) {
                Spacer(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(4.dp).drawBehind {
                    val round = CornerRadius(size.height / 2)
                    val end = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                    val from = if (end > 0) 0f else size.width
                    val to = from + end * size.width * length.value
                    drawRoundRect(Color.White.copy(alpha = 0.08f), cornerRadius = round)
                    drawRoundRect(Brush.horizontalGradient(listOf(SidiyaColors.Ember, SidiyaColors.Amber), from, to), Offset(min(from, to), 0f), Size(abs(to - from), size.height), round)
                })
            }
            val count = format.plural(R.plurals.payments, c.n)
            Text(
                if (c.countsInTotals && counted > 0) stringResource(R.string.share_n, format.number((c.total * 100f / counted).roundToInt()), count)
                else "$count · " + stringResource(R.string.not_counted),
                fontSize = 12.sp, color = SidiyaColors.Muted,
            )
        }
    }
}
