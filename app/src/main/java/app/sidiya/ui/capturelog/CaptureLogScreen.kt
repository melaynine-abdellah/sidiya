package app.sidiya.ui.capturelog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.BuildConfig
import app.sidiya.R
import app.sidiya.capture.CaptureQueue
import app.sidiya.capture.CapturedNotification
import app.sidiya.capture.IngestPipeline
import app.sidiya.capture.IngestPipeline.Companion.body
import app.sidiya.data.dao.RawNotificationDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.RawStatus
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.ui.components.AsWritten
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.Panel
import app.sidiya.ui.components.Pill
import app.sidiya.ui.components.RoundButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.SidiyaDialog
import app.sidiya.ui.stage.moving
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class CaptureLogViewModel @Inject constructor(
    rawDao: RawNotificationDao,
    private val txDao: TransactionDao,
    sources: SourceAppRepository,
    private val pipeline: IngestPipeline,
    private val queue: CaptureQueue,
) : ViewModel() {
    val items = rawDao.observeRecent(300).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val labels = sources.observeAll().map { all -> all.associate { it.packageName to it.label } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun open(rawId: Long, onOpen: (Long) -> Unit) {
        viewModelScope.launch { txDao.forRaw(rawId).firstOrNull()?.let { onOpen(it.id) } }
    }

    fun markAsPayment(rawId: Long, onOpen: (Long) -> Unit) {
        viewModelScope.launch { pipeline.markAsPayment(rawId)?.let(onOpen) }
    }

    fun reprocess(rawId: Long) = queue.submitReprocessing(rawId)

    /** Debug builds only (§11.3): the text takes the same way as a real notification, question included. */
    fun simulate(title: String, text: String) {
        val now = System.currentTimeMillis()
        queue.submit {
            listOf(
                CapturedNotification(
                    packageName = "debug.simulator", key = "sim-$now", postTime = now, receivedAt = now,
                    title = title.ifBlank { null }, text = text, bigText = null, subText = null,
                ),
            )
        }
    }
}

/** Spec §8: every raw notification with its status, and a way to correct it. */
@Composable
fun CaptureLogScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, vm: CaptureLogViewModel = hiltViewModel()) {
    val items by vm.items.collectAsState()
    val labels by vm.labels.collectAsState()
    var simulating by rememberSaveable { mutableStateOf(false) }
    CaptureLogContent(
        items, labels, onBack, onOpen = { vm.open(it, onOpen) }, onMark = { vm.markAsPayment(it, onOpen) }, onReprocess = { vm.reprocess(it) },
        onSimulate = if (BuildConfig.TOOLS) ({ simulating = true }) else null,
    )
    if (BuildConfig.TOOLS) SimulateDialog(simulating, onDismiss = { simulating = false }) { t, body -> vm.simulate(t, body); simulating = false }
}

private val RawStatus.label
    get() = when (this) {
        RawStatus.PARSED -> R.string.log_payment
        RawStatus.NOT_TRANSACTION -> R.string.log_other
        RawStatus.DUPLICATE -> R.string.log_duplicate
        RawStatus.FAILED -> R.string.log_hidden
    }

@Composable
internal fun CaptureLogContent(
    items: List<RawNotificationEntity>?, labels: Map<String, String>, onBack: () -> Unit,
    onOpen: (Long) -> Unit, onMark: (Long) -> Unit, onReprocess: (Long) -> Unit, onSimulate: (() -> Unit)?,
) {
    var status by rememberSaveable { mutableStateOf<RawStatus?>(null) }
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.capture_log), onBack = onBack) {
                if (onSimulate != null) RoundButton(R.drawable.ic_plus, stringResource(R.string.simulate), onSimulate)
            }
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (items == null) return@LazyColumn
                if (items.isEmpty()) {
                    item(key = "empty") { EmptyNote(stringResource(R.string.log_empty), stringResource(R.string.log_empty_body), moving()) }
                    return@LazyColumn
                }
                item(key = "filter") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip(stringResource(R.string.filter_all), status == null, { status = null })
                        RawStatus.entries.forEach { s -> ChoiceChip(stringResource(s.label), status == s, { status = s }) }
                    }
                }
                val shown = items.filter { status == null || it.status == status }
                if (shown.isEmpty()) item(key = "none") { EmptyNote(stringResource(R.string.nothing_here), "", moving()) }
                items(shown, key = { it.id }) { RawRow(it, labels[it.packageName], moving(), onOpen, onMark, onReprocess) }
            }
        }
    }
}

@Composable
private fun RawRow(raw: RawNotificationEntity, label: String?, modifier: Modifier, onOpen: (Long) -> Unit, onMark: (Long) -> Unit, onReprocess: (Long) -> Unit) {
    val format = LocalFormat.current
    val color = when (raw.status) {
        RawStatus.PARSED -> SidiyaColors.Green
        RawStatus.FAILED -> SidiyaColors.Amber
        else -> SidiyaColors.Muted
    }
    Panel(modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(raw.title?.takeIf(String::isNotBlank) ?: format.account(raw.packageName, label), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Pill(stringResource(raw.status.label), color)
        }
        Spacer(Modifier.height(6.dp))
        AsWritten(if (raw.status == RawStatus.FAILED) stringResource(R.string.log_hidden_body) else raw.body()?.takeIf(String::isNotBlank) ?: stringResource(R.string.no_text))
        Spacer(Modifier.height(6.dp))
        Text(format.account(raw.packageName, label) + " · " + format.dayTime(raw.postTime), style = MaterialTheme.typography.bodySmall, color = SidiyaColors.Muted)
        if (raw.status != RawStatus.DUPLICATE) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (raw.status == RawStatus.PARSED) SmallButton(stringResource(R.string.open_payment), { onOpen(raw.id) })
                else SmallButton(stringResource(R.string.is_payment), { onMark(raw.id) })
                if (raw.status == RawStatus.NOT_TRANSACTION) SmallButton(stringResource(R.string.reprocess), { onReprocess(raw.id) })
            }
        }
    }
}

@Composable
private fun SimulateDialog(open: Boolean, onDismiss: () -> Unit, onSend: (String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("Bankily") }
    var text by rememberSaveable { mutableStateOf("تم دفع 2500 MRU إلى 22000000") }
    SidiyaDialog(open, stringResource(R.string.simulate), stringResource(R.string.run), stringResource(R.string.cancel), { onSend(title, text) }, onDismiss) {
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.simulate_title)) }, singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.simulate_text)) }, minLines = 3)
    }
}
