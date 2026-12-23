package app.sidiya.ui.sources

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.SmsApps
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.ui.components.EmptyNote
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.Notice
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.review.CheckBoxMark
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.moving
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SourceGroup(val label: Int) {
    CHOSEN(R.string.sources_chosen), LIKELY(R.string.sources_likely), OTHER(R.string.sources_other)
}

/** [group] is decided once, when the screen opens: a row must not jump away under the finger that taps it. */
data class InstalledApp(val packageName: String, val label: String, val isSms: Boolean, val group: SourceGroup)

data class SourcesState(val apps: List<InstalledApp>, val enabled: Set<String>, val hasSenders: Boolean)

@HiltViewModel
class SourcesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: SourceAppRepository,
    prefs: AppPrefs,
) : ViewModel() {
    private val installed = MutableStateFlow<List<InstalledApp>?>(null)

    val state = combine(installed, repo.observeAll(), prefs.state) { list, rows, settings ->
        list?.let { SourcesState(it, rows.filter { r -> r.enabled }.map { r -> r.packageName }.toSet(), settings?.smsSenders?.isNotEmpty() == true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val chosen = repo.observeAll().first().filter { it.enabled }
            installed.value = withContext(Dispatchers.IO) { load(chosen.associate { it.packageName to it.label }) }
        }
    }

    fun toggle(app: InstalledApp, on: Boolean) {
        viewModelScope.launch { repo.setEnabled(app.packageName, app.label, on) }
    }

    private fun load(chosen: Map<String, String>): List<InstalledApp> {
        val pm = context.packageManager
        val launcher = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .associate { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        // An app that was uninstalled stays in the list while it is chosen, so it can be turned off.
        return (chosen + launcher - context.packageName).map { (pkg, label) ->
            val sms = SmsApps.isSmsApp(context, pkg)
            val group = when {
                pkg in chosen -> SourceGroup.CHOSEN
                sms || PAYMENT_HINT.containsMatchIn("$label $pkg") -> SourceGroup.LIKELY
                else -> SourceGroup.OTHER
            }
            InstalledApp(pkg, label, sms, group)
        }.sortedWith(compareBy({ it.group }, { it.label.lowercase() }))
    }

    private companion object {
        /** Highlights likely payment apps by name only; the user decides. */
        val PAYMENT_HINT = Regex("bankily|masrvi|sedad|السداد|\\bbim\\b|\\bclick\\b|moov ?money|mattel|matmoney|gaza ?pay|\\bbpm\\b|bmci|amanty|wallet|\\bbank|بنك", RegexOption.IGNORE_CASE)
    }
}

/** Spec §8, choosing which apps are read. */
@Composable
fun SourcesScreen(onBack: () -> Unit, onSenders: () -> Unit, vm: SourcesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    SourcesContent(state, onBack, onSenders, vm::toggle)
}

@Composable
internal fun SourcesContent(state: SourcesState?, onBack: () -> Unit, onSenders: () -> Unit, onToggle: (InstalledApp, Boolean) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    SidiyaBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
            TopBar(stringResource(R.string.sources), onBack = onBack)
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
                item(key = "head") {
                    Text(stringResource(R.string.sources_body), style = MaterialTheme.typography.bodyMedium, color = SidiyaColors.Muted)
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        search, { search = it.take(40) }, placeholder = { Text(stringResource(R.string.sources_search)) },
                        leadingIcon = { LineIcon(R.drawable.ic_search, size = 18.dp, tint = SidiyaColors.Muted) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state == null) {
                    item(key = "loading") { Text(stringResource(R.string.sources_loading), color = SidiyaColors.Muted, modifier = Modifier.padding(top = 20.dp)) }
                    return@LazyColumn
                }
                val shown = state.apps.filter { it.label.contains(search.trim(), ignoreCase = true) }
                if (shown.isEmpty()) item(key = "none") { EmptyNote(stringResource(R.string.sources_none_found), "", moving()) }
                shown.groupBy { it.group }.forEach { (group, apps) ->
                    item(key = group.name) { FieldLabel(stringResource(group.label), moving().padding(top = 20.dp)) }
                    items(apps, key = { it.packageName }) { app ->
                        val on = app.packageName in state.enabled
                        Column(moving()) {
                            AppRow(app, on) { onToggle(app, it) }
                            if (app.isSms) Unfold(on && !state.hasSenders) {
                                Notice(
                                    stringResource(R.string.sources_sms_none), Modifier.padding(bottom = 8.dp),
                                    action = stringResource(R.string.senders), onAction = onSenders,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, on: Boolean, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    // Reading and drawing an icon takes a few milliseconds each: too long for the thread that scrolls the list.
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Checkbox, onValueChange = onToggle).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        val shape = Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
        icon?.let { Image(it, null, shape) } ?: Box(shape.background(SidiyaColors.Surface2))
        Spacer(Modifier.width(12.dp))
        Text(app.label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        CheckBoxMark(on)
    }
}
