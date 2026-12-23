package app.sidiya.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.repo.CategoryRepository
import app.sidiya.ui.components.CategoryIcons
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.RoundButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.SwitchRow
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.SidiyaSheet
import app.sidiya.ui.stage.inTurn
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.glass
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the edit sheet returns. [id] is null for a new category. */
data class CategoryForm(val id: Long?, val name: String, val icon: String, val kind: CategoryKind, val counts: Boolean)

@HiltViewModel
class CategoriesViewModel @Inject constructor(private val repo: CategoryRepository) : ViewModel() {
    val all = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(f: CategoryForm, arabic: Boolean) {
        val emoji = CategoryIcons.emoji(f.icon)
        viewModelScope.launch {
            if (f.id == null) repo.add(f.name, f.icon, emoji, f.kind, f.counts) else repo.edit(f.id, f.name, arabic, f.icon, emoji, f.counts)
        }
    }

    fun setArchived(id: Long, archived: Boolean) {
        viewModelScope.launch { repo.setArchived(id, archived) }
    }

    fun reorder(ids: List<Long>) {
        viewModelScope.launch { repo.reorder(ids) }
    }
}

private val CategoryKind.title
    get() = when (this) {
        CategoryKind.EXPENSE -> R.string.filter_expenses
        CategoryKind.INCOME -> R.string.filter_income
        CategoryKind.TRANSFER -> R.string.kind_transfers
    }

/** Spec §8 categories: names, icons, order, whether they count, archive. */
@Composable
fun CategoriesScreen(onBack: () -> Unit, vm: CategoriesViewModel = hiltViewModel()) {
    val all by vm.all.collectAsState()
    val arabic = LocalFormat.current.arabic
    CategoriesContent(all.orEmpty(), onBack, { vm.save(it, arabic) }, vm::setArchived, vm::reorder)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoriesContent(
    all: List<CategoryEntity>, onBack: () -> Unit, onSave: (CategoryForm) -> Unit, onArchive: (Long, Boolean) -> Unit, onReorder: (List<Long>) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) } // 0 for a new one
    val active = all.filter { !it.archived }
    val archived = all.filter { it.archived }
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.categories), onBack = onBack) {
                RoundButton(R.drawable.ic_plus, stringResource(R.string.new_category), { editing = 0 })
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.categories_hint), fontSize = 13.sp, color = SidiyaColors.Muted)
                CategoryKind.entries.forEach { kind ->
                    val group = active.filter { it.kind == kind }
                    if (group.isEmpty()) return@forEach
                    FieldLabel(stringResource(kind.title), Modifier.padding(top = 20.dp))
                    SortableGroup(group, onEdit = { editing = it }) { ids ->
                        // One order over all groups; the others keep theirs.
                        onReorder(CategoryKind.entries.flatMap { k -> if (k == kind) ids else active.filter { it.kind == k }.map { it.id } } + archived.map { it.id })
                    }
                }
                if (archived.isNotEmpty()) {
                    FieldLabel(stringResource(R.string.archived), Modifier.padding(top = 20.dp))
                    archived.forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            LineIcon(CategoryIcons.of(c.icon), tint = SidiyaColors.Muted, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(LocalFormat.current.category(c), fontSize = 15.sp, color = SidiyaColors.Muted, modifier = Modifier.weight(1f))
                            SmallButton(stringResource(R.string.unarchive), { onArchive(c.id, false) })
                        }
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
    val id = lastOf(editing)
    SidiyaSheet(editing != null, onDismiss = { editing = null }) {
        val category = all.firstOrNull { it.id == id }
        CategoryEditor(
            category, onSave = { onSave(it); editing = null },
            onArchive = if (category != null && !category.isSystem) ({ onArchive(category.id, true); editing = null }) else null,
        )
    }
}

/** Drag by the handle; the order is saved when the finger lifts. Screen readers get "move up" and "move down". */
@Composable
private fun SortableGroup(group: List<CategoryEntity>, onEdit: (Long) -> Unit, onOrder: (List<Long>) -> Unit) {
    val saved = group.map { it.id }
    var order by remember(saved) { mutableStateOf(saved) }
    var dragged by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    val byId = group.associateBy { it.id }
    val save by rememberUpdatedState(onOrder)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)

    fun move(id: Long, by: Int): Boolean {
        val from = order.indexOf(id)
        val to = from + by
        if (from < 0 || to !in order.indices) return false
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }

    Column {
        order.mapNotNull(byId::get).forEach { c ->
            key(c.id) {
                val moving = dragged == c.id
                Row(
                    Modifier
                        .zIndex(if (moving) 1f else 0f)
                        .offset { IntOffset(0, if (moving) offset.roundToInt() else 0) }
                        .onSizeChanged { rowHeight = it.height }
                        .fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (moving) SidiyaColors.Border else Color.Transparent).glass(strength = 0.75f)
                        .clickable(role = Role.Button) { onEdit(c.id) }
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(up) { move(c.id, -1).also { if (it) save(order) } },
                                CustomAccessibilityAction(down) { move(c.id, 1).also { if (it) save(order) } },
                            )
                        }
                        .heightIn(min = 52.dp).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LineIcon(CategoryIcons.of(c.icon), size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(LocalFormat.current.category(c), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!c.countsInTotals) Text(stringResource(R.string.not_counted), fontSize = 12.sp, color = SidiyaColors.Muted)
                    }
                    Box(
                        Modifier.size(48.dp).pointerInput(c.id) {
                            detectVerticalDragGestures(
                                onDragStart = { dragged = c.id; offset = 0f },
                                onDragEnd = { dragged = null; save(order) },
                                onDragCancel = { dragged = null; save(order) },
                            ) { change, dy ->
                                change.consume()
                                offset += dy
                                while (offset > rowHeight / 2f && move(c.id, 1)) offset -= rowHeight
                                while (offset < -rowHeight / 2f && move(c.id, -1)) offset += rowHeight
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { LineIcon(R.drawable.ic_drag, tint = SidiyaColors.Muted, size = 20.dp) }
                }
            }
        }
    }
}

@Composable
internal fun CategoryEditor(category: CategoryEntity?, onSave: (CategoryForm) -> Unit, onArchive: (() -> Unit)?) {
    val format = LocalFormat.current
    var name by rememberSaveable { mutableStateOf(category?.let(format::category).orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(category?.icon ?: "star") }
    var kind by rememberSaveable { mutableStateOf(category?.kind ?: CategoryKind.EXPENSE) }
    var counts by rememberSaveable { mutableStateOf(category?.countsInTotals ?: true) }
    Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text(stringResource(if (category == null) R.string.new_category else R.string.edit_category), fontSize = 20.sp, fontWeight = FontWeight.Normal, modifier = Modifier.inTurn(0))
        Spacer(Modifier.height(14.dp))
        if (category == null) {
            Row(Modifier.inTurn(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(CategoryKind.EXPENSE to R.string.expense, CategoryKind.INCOME to R.string.income).forEach { (k, label) ->
                    ChoiceChip(stringResource(label), kind == k, { kind = k }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.inTurn(1).fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        FieldLabel(stringResource(R.string.icon), Modifier.inTurn(2))
        val iconLabel = stringResource(R.string.icon)
        CategoryIcons.all.chunked(6).forEachIndexed { n, row ->
            Row(Modifier.inTurn(2 + n).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    val selected = i.key == icon
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) SidiyaColors.Ember.copy(alpha = 0.16f) else SidiyaColors.Surface2)
                            .border(1.dp, if (selected) SidiyaColors.Ember else SidiyaColors.Border, RoundedCornerShape(14.dp))
                            .selectable(selected, role = Role.RadioButton) { icon = i.key }
                            .semantics { contentDescription = "$iconLabel ${i.emoji}" },
                        contentAlignment = Alignment.Center,
                    ) { LineIcon(i.drawable, tint = if (selected) SidiyaColors.Ember else SidiyaColors.Text) }
                }
            }
        }
        if (kind != CategoryKind.TRANSFER) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.inTurn(5)) { SwitchRow(stringResource(R.string.counts_in_totals), stringResource(R.string.counts_in_totals_body), counts, { counts = it }) }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            stringResource(R.string.save), { onSave(CategoryForm(category?.id, name, icon, kind, counts)) },
            Modifier.inTurn(6).fillMaxWidth(), enabled = name.isNotBlank(),
        )
        if (onArchive != null) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.inTurn(6), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.archive_body), fontSize = 13.sp, color = SidiyaColors.Muted, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                SmallButton(stringResource(R.string.archive), onArchive)
            }
        }
    }
}
