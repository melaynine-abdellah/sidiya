package app.sidiya.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.classify.SuggestionEngine
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.repo.TransactionRepository
import app.sidiya.data.repo.TransactionRepository.Companion.allowedFor
import app.sidiya.ui.components.CategoryGrid
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.components.signed
import app.sidiya.ui.components.titleOf
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.Settle
import app.sidiya.ui.stage.SidiyaSheet
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.inTurn
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.stage.moving
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.glass
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReviewItem(val item: TransactionListItem, val suggestions: List<CategoryEntity>)

data class ReviewState(val items: List<ReviewItem>, val categories: List<CategoryEntity>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewViewModel @Inject constructor(
    txDao: TransactionDao,
    categoryDao: CategoryDao,
    private val engine: SuggestionEngine,
    private val repo: TransactionRepository,
) : ViewModel() {
    val state = combine(txDao.observePendingItems(), categoryDao.observeActive(), ::Pair)
        .mapLatest<Pair<List<TransactionListItem>, List<CategoryEntity>>, ReviewState?> { (items, categories) ->
            ReviewState(items.map { ReviewItem(it, engine.suggest(it.tx, categories)) }, categories)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How many were left out of the last "sort all" because they have no amount. */
    val withoutAmount = MutableStateFlow(0)

    fun classify(ids: Collection<Long>, categoryId: Long) {
        val suggested = state.value?.items.orEmpty().associate { r -> r.item.tx.id to r.suggestions.map { it.id } }
        viewModelScope.launch {
            withoutAmount.value = ids.count { id ->
                repo.classify(id, categoryId, ClassifiedBy.USER_REVIEW, suggested[id].orEmpty()) == TransactionRepository.Classified.NEEDS_AMOUNT
            }
        }
    }

    fun ignore(id: Long) {
        viewModelScope.launch { repo.setIgnored(id, true) }
    }
}

/** Spec §7.4 and §8: everything that waits for a category, one card each, or several at once. */
@Composable
fun ReviewScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    val without by vm.withoutAmount.collectAsState()
    state?.let { ReviewContent(it, without, onBack, onOpen, vm::classify, vm::ignore) }
        ?: SidiyaBackground { TopBar(stringResource(R.string.review_title), onBack = onBack) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewContent(
    state: ReviewState, withoutAmount: Int, onBack: () -> Unit, onOpen: (Long) -> Unit,
    onClassify: (Collection<Long>, Long) -> Unit, onIgnore: (Long) -> Unit,
) {
    val format = LocalFormat.current
    var selecting by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val ids = state.items.map { it.item.tx.id }
    val chosen = picked.intersect(ids.toSet()) // what was sorted meanwhile is no longer selected
    val stop = { selecting = false; picked = emptySet() }
    val mode = updateTransition(selecting, "mode")
    BackHandler(enabled = selecting) { stop() }

    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                if (selecting) stringResource(R.string.selected_n, format.number(chosen.size)) else stringResource(R.string.review_title),
                onBack = { if (selecting) stop() else onBack() },
            ) {
                if (selecting) SmallButton(stringResource(R.string.select_all), { picked = ids.toSet() })
                else if (state.items.size > 1) SmallButton(stringResource(R.string.select), { selecting = true })
            }
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (withoutAmount > 0) item(key = "without") { Notice(format.plural(R.plurals.need_amount, withoutAmount), moving()) }
                if (state.items.isEmpty()) {
                    item(key = "empty") { EmptyNote(stringResource(R.string.review_done), stringResource(R.string.review_done_body), moving()) }
                } else {
                    item(key = "count") { Text(format.plural(R.plurals.review_waiting, state.items.size), fontSize = 13.sp, color = SidiyaColors.Muted, modifier = moving()) }
                }
                items(state.items, key = { it.item.tx.id }) { r ->
                    val id = r.item.tx.id
                    ReviewCard(
                        r, mode, id in chosen, moving(still = mode.isRunning),
                        onTap = { if (selecting) picked = if (id in picked) picked - id else picked + id else onOpen(id) },
                        onLongPress = { selecting = true; picked = picked + id },
                        onClassify = { onClassify(listOf(id), it) }, onOther = { onOpen(id) }, onIgnore = { onIgnore(id) },
                    )
                }
            }
            mode.Unfold({ it }) {
                PrimaryButton(
                    stringResource(R.string.classify_all), { choosing = true }, enabled = chosen.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }
    }
    // Money that came in and money that went out have different categories: only what fits all is offered.
    val directions = state.items.filter { it.item.tx.id in chosen }.map { it.item.tx.direction }.toSet()
    val fits = lastOf(state.categories.filter { c -> directions.all { allowedFor(c.kind, it) } }.takeIf { choosing }).orEmpty()
    SidiyaSheet(choosing, onDismiss = { choosing = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.classify_all), fontSize = 20.sp, fontWeight = FontWeight.Normal, modifier = Modifier.inTurn(0))
            Spacer(Modifier.height(14.dp))
            CategoryGrid(fits, selected = null, order = 1) { c ->
                onClassify(chosen, c.id)
                choosing = false
                stop()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReviewCard(
    r: ReviewItem, mode: Transition<Boolean>, chosen: Boolean, modifier: Modifier,
    onTap: () -> Unit, onLongPress: () -> Unit, onClassify: (Long) -> Unit, onOther: () -> Unit, onIgnore: () -> Unit,
) {
    val format = LocalFormat.current
    val tx = r.item.tx
    val selecting = mode.targetState
    val edge by animateColorAsState(if (chosen) SidiyaColors.Ember else SidiyaColors.Ember.copy(alpha = 0f), tween(180), label = "edge")
    val touch = rememberTouch()
    Column(
        modifier.then(touch.place).fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass()
            .border(1.dp, edge, RoundedCornerShape(14.dp))
            .combinedClickable(role = if (selecting) Role.Checkbox else Role.Button, onLongClick = onLongPress) { touch(); onTap() }
            .then(touch.content)
            .semantics { if (selecting) selected = chosen }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            mode.AnimatedVisibility({ it }, enter = expandHorizontally(tween(300, easing = Settle)) + fadeIn(tween(200, delayMillis = 80)), exit = shrinkHorizontally(tween(240)) + fadeOut(tween(100))) {
                CheckBoxMark(chosen, Modifier.padding(end = 12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(format.titleOf(r.item), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(format.dayTime(tx.occurredAt) + " · " + format.account(r.item), fontSize = 12.sp, color = SidiyaColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            if (tx.amountMinor == null) Text(stringResource(R.string.no_amount), fontSize = 13.sp, color = SidiyaColors.Amber)
            else Text(format.signed(r.item), fontSize = 18.sp, fontWeight = FontWeight.Normal, color = if (tx.direction == Direction.IN) SidiyaColors.Green else SidiyaColors.Text)
        }
        mode.Unfold({ !it }) {
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tx.amountMinor != null) {
                    r.suggestions.forEachIndexed { i, c -> SmallButton(format.category(c), { onClassify(c.id) }, accent = i == 0) }
                }
                SmallButton(stringResource(R.string.other_choice), onOther)
                SmallButton(stringResource(R.string.not_payment), onIgnore)
            }
        }
    }
}

@Composable
fun CheckBoxMark(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(if (checked) SidiyaColors.Ember else SidiyaColors.Bg)
            .border(1.5.dp, if (checked) SidiyaColors.Ember else SidiyaColors.Muted2, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { if (checked) LineIcon(R.drawable.ic_check, tint = Color.White, size = 16.dp) }
}
