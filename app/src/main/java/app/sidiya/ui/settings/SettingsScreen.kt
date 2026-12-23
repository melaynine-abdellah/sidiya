package app.sidiya.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.sidiya.BuildConfig
import app.sidiya.R
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.prefs.Settings
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.review.ReviewScheduler
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.FieldLabel
import app.sidiya.ui.components.MinutePicker
import app.sidiya.ui.components.SettingRow
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.SwitchRow
import app.sidiya.ui.components.TabBarSpace
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.AppLanguage
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.format.MoneyStyle
import app.sidiya.ui.stage.Unfold
import app.sidiya.ui.stage.depth
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: AppPrefs,
    private val reviews: ReviewScheduler,
    sources: SourceAppRepository,
) : ViewModel() {
    val settings = prefs.state
    val chosenApps = sources.observeAll().map { all -> all.count { it.enabled } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private fun change(f: suspend (Settings) -> Unit) {
        viewModelScope.launch { f(prefs.current()) }
    }

    fun setAskNow(on: Boolean) = change { prefs.setAskNow(on) }
    fun setQuiet(on: Boolean, from: Int, to: Int) = change { prefs.setQuiet(on, from, to) }
    fun setAuto(on: Boolean) = change { prefs.setAutoClassify(on) }
    fun setMoney(style: MoneyStyle) = change { prefs.setMoney(style) }
    fun setReview(on: Boolean, at: Int) {
        viewModelScope.launch {
            prefs.setReview(on, at)
            prefs.state.first { it?.reviewOn == on && it.reviewAt == at } // the scheduler reads the new time
            reviews.reschedule()
        }
    }
}

data class SettingsActions(
    val sources: () -> Unit = {}, val senders: () -> Unit = {}, val setup: () -> Unit = {}, val captureLog: () -> Unit = {},
    val categories: () -> Unit = {}, val backup: () -> Unit = {},
    val askNow: (Boolean) -> Unit = {}, val quiet: (Boolean, Int, Int) -> Unit = { _, _, _ -> }, val review: (Boolean, Int) -> Unit = { _, _ -> },
    val auto: (Boolean) -> Unit = {}, val money: (MoneyStyle) -> Unit = {},
)

@Composable
fun SettingsScreen(
    onSources: () -> Unit, onSenders: () -> Unit, onSetup: () -> Unit, onCaptureLog: () -> Unit,
    onCategories: () -> Unit, onBackup: () -> Unit, vm: SettingsViewModel = hiltViewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.chosenApps.collectAsStateWithLifecycle()
    SettingsContent(
        settings ?: return, apps,
        SettingsActions(onSources, onSenders, onSetup, onCaptureLog, onCategories, onBackup, vm::setAskNow, vm::setQuiet, vm::setReview, vm::setAuto, vm::setMoney),
    )
}

private enum class Picking { REVIEW, QUIET_FROM, QUIET_TO }

@Composable
internal fun SettingsContent(s: Settings, apps: Int, on: SettingsActions) {
    val format = LocalFormat.current
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(R.string.settings), onBack = null, Modifier.depth())
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Section(R.string.section_capture) {
                    SettingRow(R.drawable.ic_apps, stringResource(R.string.sources), format.plural(R.plurals.apps_chosen, apps), onClick = on.sources)
                    SettingRow(R.drawable.ic_message, stringResource(R.string.senders), format.plural(R.plurals.senders_chosen, s.smsSenders.size), onClick = on.senders)
                    SettingRow(R.drawable.ic_shield, stringResource(R.string.setup_check), stringResource(R.string.setup_check_body), onClick = on.setup)
                    SettingRow(R.drawable.ic_log, stringResource(R.string.capture_log), stringResource(R.string.capture_log_body), onClick = on.captureLog)
                }
                Section(R.string.section_questions) {
                    Column {
                        SwitchRow(stringResource(R.string.ask_now), stringResource(R.string.ask_now_body), s.askNow, on.askNow, R.drawable.ic_bell)
                        Unfold(s.askNow) {
                            Column(Modifier.padding(top = 10.dp)) {
                                SwitchRow(
                                    stringResource(R.string.quiet_hours), stringResource(R.string.quiet_hours_body, format.time(s.quietFrom), format.time(s.quietTo)),
                                    s.quietOn, { on.quiet(it, s.quietFrom, s.quietTo) }, R.drawable.ic_eye_off,
                                )
                                Unfold(s.quietOn) {
                                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SmallButton(stringResource(R.string.from) + " " + format.time(s.quietFrom), { picking = Picking.QUIET_FROM }, Modifier.weight(1f))
                                        SmallButton(stringResource(R.string.to) + " " + format.time(s.quietTo), { picking = Picking.QUIET_TO }, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    Column {
                        SwitchRow(
                            stringResource(R.string.evening_review), stringResource(R.string.evening_review_body, format.time(s.reviewAt)),
                            s.reviewOn, { on.review(it, s.reviewAt) }, R.drawable.ic_clock,
                        )
                        Unfold(s.reviewOn) {
                            SmallButton(stringResource(R.string.setup_review) + " " + format.time(s.reviewAt), { picking = Picking.REVIEW }, Modifier.padding(top = 10.dp).fillMaxWidth())
                        }
                    }
                    SwitchRow(stringResource(R.string.auto_classify), stringResource(R.string.auto_classify_body), s.autoClassify, on.auto, R.drawable.ic_sparkle)
                }
                Section(R.string.section_display) {
                    LanguageChoice()
                    SwitchRow(stringResource(R.string.old_ouguiya), stringResource(R.string.old_ouguiya_body), s.money.oldOuguiya, { on.money(s.money.copy(oldOuguiya = it)) }, R.drawable.ic_coins)
                    if (format.arabic) {
                        SwitchRow(stringResource(R.string.arabic_digits), "٠١٢٣٤٥٦٧٨٩", s.money.arabicDigits, { on.money(s.money.copy(arabicDigits = it)) })
                    }
                    Text(stringResource(R.string.separator), fontSize = 14.sp, color = SidiyaColors.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(',', ' ').forEach { c ->
                            ChoiceChip("2${if (c == ' ') "\u00A0" else c}500", s.money.separator == c, { on.money(s.money.copy(separator = c)) }, Modifier.weight(1f))
                        }
                    }
                }
                Section(R.string.section_data) {
                    SettingRow(R.drawable.ic_tag, stringResource(R.string.categories), stringResource(R.string.categories_body), onClick = on.categories)
                    SettingRow(R.drawable.ic_save, stringResource(R.string.backup), stringResource(R.string.backup_row_body), onClick = on.backup)
                    Text(stringResource(R.string.about, BuildConfig.VERSION_NAME), fontSize = 12.sp, color = SidiyaColors.Muted, modifier = Modifier.padding(top = 10.dp))
                }
                Spacer(Modifier.height(TabBarSpace - 14.dp))
            }
        }
    }
    val p = lastOf(picking) ?: Picking.REVIEW
    val (title, now) = when (p) {
        Picking.REVIEW -> R.string.setup_review to s.reviewAt
        Picking.QUIET_FROM -> R.string.quiet_hours to s.quietFrom
        Picking.QUIET_TO -> R.string.quiet_hours to s.quietTo
    }
    MinutePicker(picking != null, stringResource(title), now, { picking = null }) { at ->
        when (p) {
            Picking.REVIEW -> on.review(true, at)
            Picking.QUIET_FROM -> on.quiet(true, at, s.quietTo)
            Picking.QUIET_TO -> on.quiet(true, s.quietFrom, at)
        }
        picking = null
    }
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.depth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FieldLabel(stringResource(title))
        content()
    }
}

@Composable
private fun LanguageChoice() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val chosen = remember(LocalFormat.current) { AppLanguage.chosen(context) }
    Text(stringResource(R.string.language), fontSize = 14.sp, color = SidiyaColors.Muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("ar" to "العربية", "en" to "English", null to stringResource(R.string.language_system)).forEach { (tag, name) ->
            ChoiceChip(name, chosen == tag, { activity?.let { AppLanguage.choose(it, tag) } }, Modifier.weight(1f))
        }
    }
}
