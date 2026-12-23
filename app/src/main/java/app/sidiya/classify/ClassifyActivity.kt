package app.sidiya.classify

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.sidiya.R
import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.Accounts
import app.sidiya.ui.components.CategoryGrid
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.format.AppLanguage
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.format.MoneyStyle
import app.sidiya.ui.stage.SidiyaSheet
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.inTurn
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.SidiyaTheme
import app.sidiya.ui.transaction.AmountField
import app.sidiya.ui.transaction.AmountInput
import app.sidiya.ui.transaction.Draft
import app.sidiya.ui.transaction.RawTextPanel
import app.sidiya.ui.transaction.TransactionState
import app.sidiya.ui.transaction.TransactionViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Spec §7.3: a sheet over whatever app is open. One tap on a category saves and closes. */
@AndroidEntryPoint
class ClassifyActivity : ComponentActivity() {
    @Inject lateinit var prefs: AppPrefs

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val settings by prefs.state.collectAsState()
            SidiyaTheme(settings?.money ?: MoneyStyle()) { ClassifySheet(onClose = ::finish) }
        }
    }

    /** Another question was tapped while this one is open: start over with the new payment. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        finish()
        startActivity(intent)
    }

    companion object {
        /** Read by TransactionViewModel from the activity's extras. */
        const val TX = TransactionViewModel.ID
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassifySheet(onClose: () -> Unit, vm: TransactionViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    // A payment that no longer exists has nothing to show.
    LaunchedEffect(Unit) { if (withTimeoutOrNull(2_000) { vm.state.map { it != null }.first { it } } == null) onClose() }
    val current = state ?: return
    // Once it is answered it only has to go; the activity ends when it is out of sight.
    var open by rememberSaveable { mutableStateOf(true) }
    val close = { open = false }
    val waves = Accounts.material(current.item.tx.sourcePackage ?: Accounts.CASH, current.item.sourceLabel.orEmpty(), 0)
    SidiyaSheet(open, onDismiss = close, waves, onClosed = onClose) {
        val scope = rememberCoroutineScope()
        // The choice is saved already, and lights up before the window goes.
        val answered = { scope.launch { delay(170); close() }; Unit }
        ClassifyContent(current, onClassify = { c, d -> vm.classify(c, d, answered) }, onIgnore = { vm.setIgnored(true, close) })
    }
}

@Composable
internal fun ClassifyContent(state: TransactionState, onClassify: (Long, Draft) -> Unit, onIgnore: () -> Unit) {
    val format = LocalFormat.current
    val tx = state.item.tx
    var amountText by rememberSaveable(tx.id) { mutableStateOf(AmountInput.fromMinor(tx.amountMinor)) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    val amount = AmountInput.toMinor(amountText)?.takeIf { it > 0 }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
        Text(stringResource(R.string.what_for), fontSize = 20.sp, fontWeight = FontWeight.Normal, modifier = Modifier.inTurn(0))
        Spacer(Modifier.height(4.dp))
        Text(
            listOfNotNull(
                stringResource(when (tx.direction) { Direction.IN -> R.string.received; Direction.OUT -> R.string.paid; Direction.UNKNOWN -> R.string.payment }),
                tx.counterpartyRaw?.let(format::party), format.account(state.item), format.dayTime(tx.occurredAt),
            ).joinToString(" · "),
            fontSize = 13.sp, color = SidiyaColors.Muted, modifier = Modifier.inTurn(0),
        )
        Spacer(Modifier.height(14.dp))
        AmountField(
            amountText, { amountText = it; missing = false },
            unsure = tx.amountConfidence != Confidence.HIGH && amount == tx.amountMinor, missing = missing && amount == null, modifier = Modifier.inTurn(1),
        )
        Spacer(Modifier.height(14.dp))
        CategoryGrid(state.categories, tx.categoryId, state.suggested, order = 2) { c ->
            if (amount == null) missing = true else onClassify(c.id, Draft(amount, tx.note.orEmpty(), tx.direction, tx.occurredAt))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.inTurn(5).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(stringResource(R.string.not_payment), onIgnore)
            if (state.raw != null) SmallButton(stringResource(if (showRaw) R.string.hide_original else R.string.original_text), { showRaw = !showRaw })
        }
        if (state.raw != null) Unfold(showRaw) { RawTextPanel(state.raw, Modifier.padding(top = 12.dp)) }
    }
}
