package app.sidiya.ui.transaction

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.Direction
import app.sidiya.data.repo.Accounts
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.data.repo.TransactionRepository
import app.sidiya.ui.components.CategoryGrid
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.Panel
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.LocalShot
import app.sidiya.ui.stage.Turning
import app.sidiya.ui.theme.Mulish
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NewTransaction(val account: String, val amountMinor: Long, val categoryId: Long, val at: Long, val note: String, val direction: Direction)

@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    categoryDao: CategoryDao,
    sources: SourceAppRepository,
    private val repo: TransactionRepository,
) : ViewModel() {
    val categories = categoryDao.observeActive().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Payment apps by package and name. A messaging app holds no money, so it is not an account. */
    val apps = sources.observeAll().map { all -> all.filter { it.enabled && !it.isSmsApp }.map { it.packageName to it.label } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var saving = false

    /** A second tap while the first is being saved must not add the payment twice. */
    fun save(new: NewTransaction, done: () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                repo.addManual(new.account, new.amountMinor, new.categoryId, new.at, new.note, new.direction)
                done()
            } catch (e: Exception) {
                saving = false
                throw e
            }
        }
    }
}

/** Spec §8 manual add, extended with income: anything that wasn't captured, so totals stay exact. */
@Composable
fun AddTransactionScreen(initialAccount: String?, income: Boolean, onClose: () -> Unit, vm: AddTransactionViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsState()
    val apps by vm.apps.collectAsState()
    AddTransactionContent(categories, apps, initialAccount, onClose, { vm.save(it, onClose) }, income)
}

@Composable
internal fun AddTransactionContent(
    categories: List<CategoryEntity>, apps: List<Pair<String, String>>, initialAccount: String?, onClose: () -> Unit, onSave: (NewTransaction) -> Unit,
    startWithIncome: Boolean = false,
) {
    val format = LocalFormat.current
    var income by rememberSaveable { mutableStateOf(startWithIncome) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf(initialAccount ?: Accounts.CASH) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }

    fun shown(income: Boolean) = (if (income) CategoryKind.INCOME else CategoryKind.EXPENSE).let { kind -> categories.filter { it.kind == kind || it.kind == CategoryKind.TRANSFER } }
    val amount = AmountInput.toMinor(amountText)?.takeIf { it > 0 }
    val category = shown(income).firstOrNull { it.id == categoryId }
    val focus = remember { FocusRequester() }
    // The keyboard comes when the screen is there: both at once would stutter.
    val landed = LocalShot.current?.landed != false
    LaunchedEffect(landed) { if (landed) runCatching { focus.requestFocus() } }

    SidiyaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(stringResource(if (income) R.string.add_income else R.string.add_expense), onBack = onClose)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.expense), !income, { income = false }, Modifier.weight(1f))
                    ChoiceChip(stringResource(R.string.income), income, { income = true }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.amount), fontSize = 13.sp, color = SidiyaColors.Muted)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    val big = TextStyle(
                        fontFamily = Mulish, fontWeight = FontWeight.Normal, fontSize = 44.sp,
                        color = if (income) SidiyaColors.Green else SidiyaColors.Text,
                    )
                    BasicTextField(
                        value = amountText,
                        onValueChange = { amountText = AmountInput.clean(it) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        cursorBrush = SolidColor(SidiyaColors.Ember),
                        textStyle = big,
                        decorationBox = { inner ->
                            if (amountText.isEmpty()) Text("0", style = big, color = SidiyaColors.Muted2, modifier = Modifier.fillMaxWidth())
                            inner()
                        },
                        modifier = Modifier.weight(1f).focusRequester(focus).testTag("amount"),
                    )
                    Text(stringResource(R.string.currency), fontSize = 18.sp, fontWeight = FontWeight.Normal, color = SidiyaColors.Muted, modifier = Modifier.padding(bottom = 10.dp))
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Opened from the card of an account that is no longer chosen: it stays the account.
                    val all = (listOf(Accounts.CASH to null) + apps + (account to null)).distinctBy { it.first }
                    all.forEach { (key, label) -> ChoiceChip(format.account(key, label), account == key, { account = key }) }
                }
                }
                Spacer(Modifier.height(20.dp))

                FieldLabel(stringResource(R.string.category))
                Turning(income) { way -> CategoryGrid(shown(way), category?.id) { categoryId = it.id } }
                Spacer(Modifier.height(20.dp))

                FieldLabel(stringResource(R.string.date))
                DateChips(LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
                Spacer(Modifier.height(20.dp))

                OutlinedTextField(
                    note, { note = it.take(120) }, label = { Text(stringResource(R.string.note)) },
                    placeholder = { Text(stringResource(R.string.note_hint)) }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
            }
            PrimaryButton(
                stringResource(R.string.save),
                enabled = amount != null && category != null,
                onClick = {
                    if (amount != null && category != null) {
                        val at = moveToDay(System.currentTimeMillis(), LocalDate.ofEpochDay(day))
                        onSave(NewTransaction(account, amount, category.id, at, note, if (income) Direction.IN else Direction.OUT))
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(20.dp),
            )
        }
    }
}
