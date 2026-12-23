package app.sidiya.ui.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.capture.CaptureFilter
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.SmsApps
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.moving
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.glass
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [seen]: senders whose messages were left unread since the app started. */
data class SendersState(val chosen: List<String>, val seen: List<String>, val hasSmsApp: Boolean)

@HiltViewModel
class SendersViewModel @Inject constructor(filter: CaptureFilter, sources: SourceAppRepository, private val prefs: AppPrefs) : ViewModel() {
    val state = combine(prefs.state, filter.otherSenders, sources.observeAll()) { settings, seen, apps ->
        settings?.let {
            SendersState(
                it.smsSenders.sortedBy(String::lowercase),
                seen.filterNot { s -> SmsApps.isFrom(s, it.smsSenders) }.reversed(),
                apps.any { a -> a.enabled && a.isSmsApp },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String) = change { it + name.trim() }
    fun remove(name: String) = change { it - name }

    private fun change(f: (Set<String>) -> Set<String>) {
        viewModelScope.launch { prefs.setSmsSenders(f(prefs.current().smsSenders)) }
    }
}

/** Spec §5.6: which senders are read in the messaging app. */
@Composable
fun SendersScreen(onBack: () -> Unit, onSources: () -> Unit, vm: SendersViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    SendersContent(state ?: return SidiyaBackground { TopBar(stringResource(R.string.senders), onBack = onBack) }, onBack, onSources, vm::add, vm::remove)
}

@Composable
internal fun SendersContent(s: SendersState, onBack: () -> Unit, onSources: () -> Unit, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val add = { if (typed.isNotBlank()) { onAdd(typed); typed = "" } }
    SidiyaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(stringResource(R.string.senders), onBack = onBack)
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(stringResource(R.string.senders_body), style = MaterialTheme.typography.bodyMedium, color = SidiyaColors.Muted)
                    Unfold(!s.hasSmsApp) { Notice(stringResource(R.string.senders_no_app), Modifier.padding(top = 14.dp), action = stringResource(R.string.sources), onAction = onSources) }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            typed, { typed = it.take(40) }, placeholder = { Text(stringResource(R.string.senders_add), fontSize = 14.sp) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        SmallButton(stringResource(R.string.add), add, accent = typed.isNotBlank())
                    }
                    Spacer(Modifier.height(12.dp))
                    if (s.chosen.isEmpty()) Text(stringResource(R.string.senders_none), fontSize = 14.sp, color = SidiyaColors.Muted)
                }
                items(s.chosen, key = { "chosen-$it" }) { SenderRow(it, stringResource(R.string.remove), moving()) { onRemove(it) } }
                if (s.seen.isNotEmpty()) item(key = "seen") { FieldLabel(stringResource(R.string.senders_seen), moving().padding(top = 16.dp)) }
                items(s.seen, key = { "seen-$it" }) { SenderRow(it, stringResource(R.string.add), moving()) { onAdd(it) } }
            }
        }
    }
}

@Composable
private fun SenderRow(name: String, action: String, modifier: Modifier, onAction: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        SmallButton(action, onAction)
    }
}
