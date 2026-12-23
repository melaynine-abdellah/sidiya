package app.sidiya.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sidiya.R
import app.sidiya.data.entity.GapReason
import app.sidiya.data.repo.Accounts
import app.sidiya.health.OemSettings
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.Logo
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.Pill
import app.sidiya.ui.components.RoundButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TabBarSpace
import app.sidiya.ui.components.Token
import app.sidiya.ui.components.TxRow
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.LocalStage
import app.sidiya.ui.stage.Rolling
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.depth
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.stage.mark
import app.sidiya.ui.stage.moving
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.spaced
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.PrepareWaves
import app.sidiya.ui.three.Swell
import app.sidiya.ui.three.Tilt
import app.sidiya.ui.three.WaveCard
import app.sidiya.ui.three.rememberTilt
import java.time.YearMonth
import java.util.Calendar

@Composable
fun HomeScreen(
    onOpenTransaction: (Long) -> Unit,
    onOpenAll: (account: String?) -> Unit,
    onOpenReview: () -> Unit,
    onAdd: (account: String?, income: Boolean) -> Unit,
    onChooseApps: () -> Unit,
    onSenders: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var minute by remember { mutableLongStateOf(0L) }
    LifecycleResumeEffect(Unit) {
        minute = System.currentTimeMillis() / 60_000
        vm.onResume()
        onPauseOrDispose { }
    }
    HomeContent(
        state, vm::select, onOpenTransaction, onOpenAll, onOpenReview, onAdd,
        onFixHealth = { if (state.health == HomeHealth.NoSources) onChooseApps() else OemSettings.openNotificationAccess(context) },
        onDismissGap = vm::dismissGap,
        onAutostart = { OemSettings.openAutostart(context) },
        onAutostartDone = vm::confirmAutostart,
        onSenders = onSenders,
        minute = { minute },
    )
}

/** [minute] changes when the time has gone on since one was here last. */
@Composable
internal fun HomeContent(
    state: HomeState,
    onSelect: (String?) -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
    onOpenAll: (String?) -> Unit = {},
    onOpenReview: () -> Unit = {},
    onAdd: (String?, Boolean) -> Unit = { _, _ -> },
    onFixHealth: () -> Unit = {},
    onDismissGap: () -> Unit = {},
    onAutostart: () -> Unit = {},
    onAutostartDone: () -> Unit = {},
    onSenders: () -> Unit = {},
    minute: () -> Long = { 0 },
) {
    val format = LocalFormat.current
    SidiyaBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = TabBarSpace), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "head") {
                Header(state.health, minute, Modifier.depth()) { onOpenAll(null) }
                Notices(state, Modifier.depth().padding(horizontal = 20.dp), onFixHealth, onDismissGap, onAutostart, onAutostartDone, onSenders)
                Spacer(Modifier.height(18.dp))
                Wallet(state, onSelect)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.depth().padding(horizontal = 20.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(R.drawable.ic_out, stringResource(R.string.add_expense)) { onAdd(state.selected, false) }
                    ActionTile(R.drawable.ic_in, stringResource(R.string.add_income)) { onAdd(state.selected, true) }
                    ActionTile(R.drawable.ic_bell, stringResource(R.string.review_title), state.pendingCount, onOpenReview)
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.depth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    val page = state.pages.firstOrNull { it.key == state.selected && it.key != null }
                    Text(
                        if (page != null) stringResource(R.string.last_activity_of, format.account(page.key, page.label)) else stringResource(R.string.last_activity),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val touch = rememberTouch()
                    Text(
                        stringResource(R.string.see_all),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = SidiyaColors.EmberLight,
                        modifier = touch.place.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { touch(); onOpenAll(state.selected) }.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
            val recent = state.recent
            if (recent != null && recent.isEmpty()) {
                item(key = "empty") { EmptyNote(stringResource(R.string.no_payments), stringResource(R.string.no_payments_body), moving().depth().padding(horizontal = 20.dp)) }
            } else {
                items(recent.orEmpty(), key = { it.tx.id }) {
                    TxRow(it, moving().depth().padding(horizontal = 20.dp)) { onOpenTransaction(it.tx.id) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ActionTile(@DrawableRes icon: Int, label: String, count: Int = 0, onClick: () -> Unit) {
    Key(onClick, Modifier.weight(1f).fillMaxHeight()) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                LineIcon(icon, size = 22.dp)
                if (count > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(14.dp, (-8).dp).heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(SidiyaColors.Amber).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val n = LocalFormat.current.number(count.coerceAtMost(99))
                        Text(if (count > 99) "$n+" else n, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = SidiyaColors.Bg)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(label, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}

/** Who is here, and §9.2: one quiet line while capture works. */
@Composable
private fun Header(health: HomeHealth, minute: () -> Long, modifier: Modifier, onSearch: () -> Unit) {
    val format = LocalFormat.current
    val now = remember(health, minute()) { System.currentTimeMillis() }
    val greeting = when (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> R.string.good_morning
        in 12..17 -> R.string.good_afternoon
        else -> R.string.good_evening
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Token(SidiyaColors.Text, 48.dp) { Logo(28.dp, Modifier.mark()) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(greeting), fontSize = 17.sp, fontWeight = FontWeight.Medium)
            val line = when (health) {
                HomeHealth.Starting -> stringResource(R.string.health_starting)
                is HomeHealth.Ok -> health.lastPaymentAt?.let { stringResource(R.string.health_ok_last, format.ago(it, now)) } ?: stringResource(R.string.health_ok)
                else -> null
            }
            if (line != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (health is HomeHealth.Ok) SidiyaColors.Green else SidiyaColors.Amber))
                    Spacer(Modifier.width(7.dp))
                    Text(line, style = MaterialTheme.typography.bodySmall, color = SidiyaColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        RoundButton(R.drawable.ic_search, stringResource(R.string.search_payments), onSearch)
    }
}

/** What needs the user, each with its solution. */
@Composable
private fun Notices(state: HomeState, modifier: Modifier, onFix: () -> Unit, onDismissGap: () -> Unit, onAutostart: () -> Unit, onAutostartDone: () -> Unit, onSenders: () -> Unit) {
    val format = LocalFormat.current
    val problem = when (state.health) {
        HomeHealth.NoAccess -> R.string.health_no_access to R.string.fix
        HomeHealth.NoSources -> R.string.health_no_sources to R.string.setup_choose
        HomeHealth.Failed -> R.string.health_failed to R.string.setup_open_settings
        HomeHealth.Starting, is HomeHealth.Ok -> null
    }
    val autostart = state.needsAutostart && state.health != HomeHealth.NoAccess
    Column(modifier) {
        Part(problem) { (text, action) -> Notice(stringResource(text), action = stringResource(action), onAction = onFix) }
        Part(state.gap) { gap ->
            Notice(
                stringResource(
                    if (gap.reason == GapReason.SWIPED) R.string.health_gap_swiped else R.string.health_gap,
                    format.dayTime(gap.startedAt), format.dayTime(gap.endedAt),
                ),
                action = stringResource(R.string.got_it), onAction = onDismissGap,
            )
        }
        Part(Unit.takeIf { state.needsSenders }) { Notice(stringResource(R.string.health_no_senders), action = stringResource(R.string.setup_choose), onAction = onSenders) }
        Part(Unit.takeIf { autostart }) {
            Notice(
                stringResource(R.string.health_autostart),
                action = stringResource(R.string.open), onAction = onAutostart,
                second = stringResource(R.string.setup_autostart_confirm), onSecond = onAutostartDone,
            )
        }
    }
}

/** One of them. While it goes it still says what it said. */
@Composable
private fun <T : Any> Part(of: T?, content: @Composable (T) -> Unit) {
    val last = lastOf(of)
    Unfold(of != null) { if (last != null) Box(Modifier.padding(top = 10.dp)) { content(last) } }
}

/** One card per account. A wave goes through the first when a payment comes in. */
@Composable
private fun Wallet(state: HomeState, onSelect: (String?) -> Unit) {
    val pages = state.pages
    if (pages.isEmpty()) {
        Spacer(Modifier.height(CARD + 16.dp))
        return
    }
    val tilt = rememberTilt()
    val pager = rememberPagerState { pages.size }
    val latest by rememberUpdatedState(pages)
    LaunchedEffect(pager) {
        snapshotFlow { latest.getOrNull(pager.currentPage)?.key }.collect(onSelect)
    }
    // All of them, so that a payment opens with the waves of its account there.
    PrepareWaves(*pages.map { it.material }.distinct().toTypedArray())
    var newest by rememberSaveable { mutableLongStateOf(0L) }
    val swell = remember { Swell(true) }
    val stage = LocalStage.current
    val last = state.recent?.maxOfOrNull { it.tx.id }
    LaunchedEffect(last) {
        if (last == null || state.selected != null) return@LaunchedEffect
        val before = newest
        newest = last
        if (before in 1 until last) swell.surge()
    }
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    HorizontalPager(pager, Modifier.depth().fillMaxWidth().height(CARD), contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 10.dp) { i ->
        val place = if (i == 0 && stage != null) Modifier.onPlaced { stage.card = it } else Modifier
        // The opening shot draws the waves of the first one itself, until they are in their place.
        AccountCard(pages[i], state.month, tilt, swell, place.fillMaxSize(), waves = { i > 0 || stage == null || stage.whole }) { ((i - pager.currentPage - pager.currentPageOffsetFraction) * side).coerceIn(-1f, 1f) }
    }
    if (pages.size > 1) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
            pages.indices.forEach { i ->
                val active = i == pager.currentPage
                val width by animateDpAsState(if (active) 20.dp else 5.dp, spring(0.8f, 420f), label = "page")
                Box(Modifier.padding(horizontal = 3.dp).size(width, 4.dp).clip(CircleShape).background(if (active) SidiyaColors.Text else SidiyaColors.Muted2))
            }
        }
    }
}

private val CARD = 184.dp

@Composable
private fun AccountCard(page: CardPage, month: YearMonth, tilt: Tilt, swell: Swell, modifier: Modifier, waves: () -> Boolean, away: () -> Float) {
    val format = LocalFormat.current
    val stage = LocalStage.current
    fun told() = stage?.told?.value ?: 1f
    val all = page.key == null
    // Swiping carries the waves along, at a pace of their own.
    WaveCard(page.material, tilt, modifier, swell = swell, slide = away, turn = { away() * -18f }, lean = ::told, waves = waves) {
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = told(); translationY = (1 - told()) * 14.dp.toPx() }.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                if (all) stringResource(R.string.month_spending, format.month(month)) else format.account(page.key, page.label),
                fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFFE9E3DE), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!all) Text(stringResource(R.string.spent_this_month), fontSize = 12.sp, color = SidiyaColors.Muted)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                // A long amount is set smaller, so that it stays whole and clear of the brightest wave.
                val room = when (format.money(page.spentMinor).count(Char::isDigit)) { in 0..6 -> 44; in 7..8 -> 36; else -> 29 }
                Rolling(page.spentMinor, start = 0, ready = { stage == null || stage.whole }) {
                    Text(format.money(it), fontSize = room.sp, lineHeight = 50.sp, fontWeight = FontWeight.Normal, letterSpacing = spaced(-room / 32.0), maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Text(format.currency, fontSize = 17.sp, color = Color(0xFFD9D1CB), modifier = Modifier.padding(bottom = 8.dp))
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val left = when {
                    page.balanceMinor != null -> stringResource(R.string.card_balance, format.money(page.balanceMinor))
                    page.incomeMinor > 0 -> stringResource(R.string.card_income, format.money(page.incomeMinor))
                    all || page.key == Accounts.CASH -> stringResource(R.string.card_no_income)
                    else -> stringResource(R.string.card_no_balance)
                }
                Pill(left, SidiyaColors.Text, onImage = true)
                if (page.pendingCount > 0) Pill(stringResource(R.string.card_to_review, format.number(page.pendingCount)), SidiyaColors.Amber, onImage = true)
            }
        }
    }
}
