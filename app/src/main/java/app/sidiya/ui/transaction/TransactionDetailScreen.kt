package app.sidiya.ui.transaction

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.sidiya.R
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.repo.Accounts
import app.sidiya.data.repo.TransactionRepository.Companion.allowedFor
import app.sidiya.ui.components.CategoryGrid
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.ConfirmDialog
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.Pill
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.components.signed
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.Turning
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.theme.Figures
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.WaveCard
import app.sidiya.ui.three.rememberTilt
import java.time.Instant
import java.time.ZoneId

/** Spec §7.3 and §8 "transaction details": one tap on a category saves everything on the screen and closes. */
@Composable
fun TransactionDetailScreen(onClose: () -> Unit, vm: TransactionViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    state?.let {
        TransactionDetailContent(
            it, onClose, onClassify = { c, draft -> vm.classify(c, draft, onClose) }, onSave = vm::saveDraft,
            onIgnore = { ignored -> vm.setIgnored(ignored) { if (ignored) onClose() } }, onDelete = { vm.delete(onClose) },
        )
    } ?: SidiyaBackground { TopBar(stringResource(R.string.payment_title), onBack = onClose) }
}

@Composable
internal fun TransactionDetailContent(
    state: TransactionState,
    onClose: () -> Unit,
    onClassify: (Long, Draft) -> Unit,
    onSave: (Draft, () -> Unit) -> Unit,
    onIgnore: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val format = LocalFormat.current
    val tx = state.item.tx
    var amountText by rememberSaveable(tx.id) { mutableStateOf(AmountInput.fromMinor(tx.amountMinor)) }
    var note by rememberSaveable(tx.id) { mutableStateOf(tx.note.orEmpty()) }
    var direction by rememberSaveable(tx.id) { mutableStateOf(tx.direction) }
    var occurredAt by rememberSaveable(tx.id) { mutableLongStateOf(tx.occurredAt) }
    var amountMissing by rememberSaveable { mutableStateOf(false) }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val amount = AmountInput.toMinor(amountText)?.takeIf { it > 0 }
    val draft = Draft(amount, note, direction, occurredAt)
    val dirty = amount != tx.amountMinor || note.trim() != tx.note.orEmpty() || direction != tx.direction || occurredAt != tx.occurredAt
    val manual = tx.rawNotificationId == null
    val leave = { if (dirty) leaving = true else onClose() }
    BackHandler(enabled = dirty) { leaving = true }

    SidiyaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(stringResource(if (tx.status == TxStatus.PENDING) R.string.what_for else R.string.payment_title), onBack = leave)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                val card = Accounts.material(tx.sourcePackage ?: Accounts.CASH, state.item.sourceLabel.orEmpty(), 0)
                WaveCard(card, rememberTilt(), Modifier.fillMaxWidth().padding(top = 4.dp)) { Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(when (tx.direction) { Direction.IN -> R.string.received; Direction.OUT -> R.string.paid; Direction.UNKNOWN -> R.string.payment }),
                            fontSize = 13.sp, color = SidiyaColors.Muted, modifier = Modifier.weight(1f),
                        )
                        when (tx.status) {
                            TxStatus.PENDING -> Pill(stringResource(R.string.to_review), SidiyaColors.Text, onImage = true)
                            TxStatus.IGNORED -> Pill(stringResource(R.string.not_payment), SidiyaColors.Text, onImage = true)
                            TxStatus.CLASSIFIED -> {
                                if (tx.classifiedBy == ClassifiedBy.AUTO) {
                                    Pill(stringResource(R.string.automatic), SidiyaColors.Text, onImage = true)
                                    Spacer(Modifier.width(6.dp))
                                }
                                format.category(state.item)?.let { Pill(it, SidiyaColors.Text, onImage = true) }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            format.signed(state.item), fontFamily = Figures, fontSize = 40.sp, lineHeight = 46.sp,
                            color = SidiyaColors.Text,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(format.currency, fontSize = 16.sp, color = Color(0xFFD9D1CB), modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        listOfNotNull(tx.counterpartyRaw?.let(format::party), format.account(state.item)).joinToString(" · ") + "\n" + format.dayTime(tx.occurredAt),
                        fontSize = 13.sp, lineHeight = 19.sp, color = Color(0xFFC9C1BB), modifier = Modifier.fillMaxWidth(0.62f),
                    )
                    tx.feeMinor?.let { Text(stringResource(R.string.fee_of, format.moneyWithCurrency(it)), fontSize = 13.sp, color = SidiyaColors.Muted) }
                    tx.balanceAfterMinor?.let { Text(stringResource(R.string.balance_after, format.moneyWithCurrency(it)), fontSize = 13.sp, color = SidiyaColors.Muted) }
                } }
                Spacer(Modifier.height(26.dp))

                AmountField(
                    amountText, { amountText = it; amountMissing = false },
                    unsure = tx.amountMinor == null || tx.amountConfidence != Confidence.HIGH && tx.status == TxStatus.PENDING && amount == tx.amountMinor,
                    missing = amountMissing && amount == null,
                )
                Spacer(Modifier.height(16.dp))

                if (tx.status != TxStatus.IGNORED) {
                    FieldLabel(stringResource(if (tx.status == TxStatus.PENDING) R.string.pick_category else R.string.change_category))
                    Turning(direction) { way ->
                        val shown = state.categories.takeIf { way == tx.direction } ?: state.allCategories.values.filter { !it.archived && allowedFor(it.kind, way) }
                        CategoryGrid(shown, tx.categoryId, state.suggested) { c -> if (amount == null) amountMissing = true else onClassify(c.id, draft) }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                FieldLabel(stringResource(R.string.direction))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.direction_out), direction == Direction.OUT, { direction = Direction.OUT }, Modifier.weight(1f))
                    ChoiceChip(stringResource(R.string.direction_in), direction == Direction.IN, { direction = Direction.IN }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                if (manual) {
                    FieldLabel(stringResource(R.string.date))
                    DateChips(Instant.ofEpochMilli(occurredAt).atZone(ZoneId.systemDefault()).toLocalDate()) { occurredAt = moveToDay(occurredAt, it) }
                    Spacer(Modifier.height(18.dp))
                }
                OutlinedTextField(
                    note, { note = it.take(120) }, label = { Text(stringResource(R.string.note)) },
                    placeholder = { Text(stringResource(R.string.note_hint)) }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        manual -> ActionTile(R.drawable.ic_trash, stringResource(R.string.delete), Modifier.weight(1f)) { deleting = true }
                        tx.status == TxStatus.IGNORED -> ActionTile(R.drawable.ic_check, stringResource(R.string.is_payment), Modifier.weight(1f)) { onIgnore(false) }
                        else -> ActionTile(R.drawable.ic_eye_off, stringResource(R.string.not_payment), Modifier.weight(1f)) { onIgnore(true) }
                    }
                    if (state.raw != null) {
                        ActionTile(R.drawable.ic_log, stringResource(if (showRaw) R.string.hide_original else R.string.original_text), Modifier.weight(1f)) { showRaw = !showRaw }
                    }
                }
                if (state.raw != null) Unfold(showRaw) { RawTextPanel(state.raw, Modifier.padding(top = 12.dp)) }
                if (state.history.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    FieldLabel(stringResource(R.string.history))
                    state.history.forEach { e ->
                        val name = state.allCategories[e.categoryId]?.let(format::category) ?: return@forEach
                        val by = stringResource(if (e.source == ClassifiedBy.AUTO) R.string.by_auto else R.string.by_you)
                        Text(stringResource(R.string.history_line, name, by, format.dayTime(e.at)), fontSize = 13.sp, lineHeight = 22.sp, color = SidiyaColors.Muted)
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
            Unfold(dirty) {
                PrimaryButton(
                    stringResource(R.string.save_changes), { onSave(draft) {} }, enabled = amount != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
    ConfirmDialog(
        leaving, stringResource(R.string.unsaved_title), stringResource(R.string.unsaved_body), stringResource(R.string.save), stringResource(R.string.discard),
        onConfirm = { leaving = false; onSave(draft, onClose) }, onDismiss = { leaving = false; onClose() }, onCancel = { leaving = false },
    )
    ConfirmDialog(
        deleting, stringResource(R.string.delete_title), stringResource(R.string.delete_body), stringResource(R.string.delete), stringResource(R.string.cancel),
        onConfirm = { deleting = false; onDelete() }, onDismiss = { deleting = false },
    )
}

@Composable
private fun ActionTile(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Key(onClick, modifier) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(icon, size = 18.dp, tint = SidiyaColors.Muted)
            Spacer(Modifier.width(10.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
