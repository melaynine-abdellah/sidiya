package app.sidiya.ui.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import app.sidiya.R
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.SourceAppRepository
import app.sidiya.health.CaptureHealth
import app.sidiya.health.OemSettings
import app.sidiya.review.ReviewScheduler
import app.sidiya.ui.components.LineIcon
import app.sidiya.ui.components.MinutePicker
import app.sidiya.ui.components.Panel
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.SmallButton
import app.sidiya.ui.components.TopBar
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.notify.Notifications
import app.sidiya.ui.theme.SidiyaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SetupState(
    val access: Boolean = false,
    val notifications: Boolean = false,
    val apps: Int = 0,
    val battery: Boolean = false,
    /** Null on phones that have no such setting. */
    val autostart: Boolean? = null,
    val reviewAt: Int = 21 * 60,
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    sources: SourceAppRepository,
    private val health: CaptureHealth,
    private val prefs: AppPrefs,
    private val reviews: ReviewScheduler,
) : ViewModel() {
    private data class Phone(val access: Boolean, val notifications: Boolean, val battery: Boolean, val autostart: Boolean?)

    private fun readPhone() = Phone(
        health.isListenerEnabled(), Notifications.allowed(context), OemSettings.isIgnoringBatteryOptimizations(context), OemSettings.isAutostartAllowed(context),
    )

    private val phone = MutableStateFlow(readPhone())

    val state = combine(phone, sources.observeAll(), prefs.state) { p, apps, s ->
        SetupState(
            p.access, p.notifications, apps.count { it.enabled }, p.battery,
            if (OemSettings.isXiaomi) p.autostart ?: (s?.autostartConfirmed == true) else null, s?.reviewAt ?: SetupState().reviewAt,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SetupState())

    /** The checks run again each time the user comes back from the system settings. */
    fun refresh() {
        phone.value = readPhone()
    }

    fun confirmAutostart() {
        viewModelScope.launch { prefs.setAutostartConfirmed(true) }
    }

    fun setReview(at: Int) {
        viewModelScope.launch {
            prefs.setReview(true, at)
            prefs.state.first { it?.reviewAt == at && it.reviewOn }
            reviews.reschedule()
        }
    }

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            prefs.setOnboarded()
            onDone()
        }
    }
}

class SetupActions(
    val access: () -> Unit = {}, val appInfo: () -> Unit = {}, val notifications: () -> Unit = {}, val apps: () -> Unit = {}, val battery: () -> Unit = {},
    val xiaomiBattery: () -> Unit = {}, val autostart: () -> Unit = {}, val autostartDone: () -> Unit = {}, val review: (Int) -> Unit = {}, val finish: () -> Unit = {},
)

/** Spec §8 first-run setup, also opened from the settings to check the permissions. There [onBack] is set. */
@Composable
fun SetupScreen(onChooseApps: () -> Unit, onDone: () -> Unit, onBack: (() -> Unit)?, vm: SetupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val state by vm.state.collectAsState()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refresh()
        // Refused twice: Android no longer asks, so only its settings page can change it.
        if (!granted && !canAskAgain(activity)) OemSettings.openAppNotifications(context)
    }
    SetupContent(
        state, onBack,
        SetupActions(
            access = { OemSettings.openNotificationAccess(context) },
            appInfo = { OemSettings.openAppDetails(context) },
            notifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else OemSettings.openAppNotifications(context)
            },
            apps = onChooseApps,
            battery = { OemSettings.requestIgnoreBatteryOptimizations(context) },
            xiaomiBattery = { OemSettings.openXiaomiBattery(context) },
            autostart = { OemSettings.openAutostart(context) },
            autostartDone = vm::confirmAutostart,
            review = vm::setReview,
            finish = { vm.finish(onDone) },
        ),
    )
}

private fun canAskAgain(activity: Activity?): Boolean =
    activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)

private class Step(val icon: Int, val done: Boolean, val title: Int, val body: String, val hint: String? = null, val buttons: List<Pair<Int, () -> Unit>>)

@Composable
internal fun SetupContent(s: SetupState, onBack: (() -> Unit)?, on: SetupActions) {
    val format = LocalFormat.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val steps = buildList {
        add(
            Step(
                R.drawable.ic_shield, s.access, R.string.setup_access, stringResource(R.string.setup_access_body),
                hint = if (!s.access && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) stringResource(R.string.setup_access_restricted) else null,
                buttons = listOf(R.string.setup_open_settings to on.access, R.string.setup_app_info to on.appInfo).take(if (s.access) 1 else 2),
            ),
        )
        add(Step(R.drawable.ic_bell, s.notifications, R.string.setup_notify, stringResource(R.string.setup_notify_body), buttons = if (s.notifications) emptyList() else listOf(R.string.setup_allow to on.notifications)))
        add(
            Step(
                R.drawable.ic_apps, s.apps > 0, R.string.setup_apps, if (s.apps > 0) format.plural(R.plurals.apps_chosen, s.apps) else stringResource(R.string.setup_apps_body),
                buttons = listOf((if (s.apps > 0) R.string.change else R.string.setup_choose) to on.apps),
            ),
        )
        add(
            Step(
                R.drawable.ic_battery, s.battery, R.string.setup_battery, stringResource(R.string.setup_battery_body),
                buttons = listOfNotNull((R.string.setup_allow to on.battery).takeIf { !s.battery }, (R.string.setup_battery_xiaomi to on.xiaomiBattery).takeIf { s.autostart != null }),
            ),
        )
        if (s.autostart != null) {
            add(
                Step(
                    R.drawable.ic_sparkle, s.autostart, R.string.setup_autostart, stringResource(R.string.setup_autostart_body),
                    buttons = listOf(R.string.setup_open_settings to on.autostart, R.string.setup_autostart_confirm to on.autostartDone).take(if (s.autostart) 1 else 2),
                ),
            )
        }
        add(Step(R.drawable.ic_clock, true, R.string.setup_review, stringResource(R.string.setup_review_body, format.time(s.reviewAt)), buttons = listOf(R.string.change to { picking = true })))
    }
    SidiyaBackground {
        Column(Modifier.fillMaxSize()) {
            TopBar(stringResource(if (onBack == null) R.string.setup_title else R.string.setup_check), onBack = onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyMedium, color = SidiyaColors.Muted)
                steps.forEachIndexed { i, step -> StepPanel(i + 1, step) }
                Spacer(Modifier.height(20.dp))
            }
            if (onBack == null) {
                PrimaryButton(
                    stringResource(R.string.setup_continue), on.finish, enabled = s.access && s.apps > 0,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }
    }
    MinutePicker(picking, stringResource(R.string.setup_review), s.reviewAt, { picking = false }) { on.review(it); picking = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepPanel(number: Int, step: Step) {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            StepIcon(if (step.done) R.drawable.ic_check else step.icon, step.done)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.setup_step, LocalFormat.current.number(number)) + if (step.done) " · " + stringResource(R.string.done) else "",
                    style = MaterialTheme.typography.labelMedium, color = SidiyaColors.Muted,
                )
                Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium)
                Text(step.body, style = MaterialTheme.typography.bodyMedium, color = SidiyaColors.Muted, modifier = Modifier.padding(top = 4.dp))
                if (step.hint != null) Text(step.hint, style = MaterialTheme.typography.bodySmall, color = SidiyaColors.Amber, modifier = Modifier.padding(top = 6.dp))
                if (step.buttons.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        step.buttons.forEachIndexed { i, (label, action) -> SmallButton(stringResource(label), action, accent = i == 0 && !step.done) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepIcon(@DrawableRes icon: Int, done: Boolean) {
    val ground by animateColorAsState(if (done) SidiyaColors.Green.copy(alpha = 0.14f) else SidiyaColors.Surface2, tween(420), label = "ground")
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(14.dp)).background(ground), contentAlignment = Alignment.Center) {
        Crossfade(icon to done, animationSpec = tween(420), label = "step") { (icon, done) -> LineIcon(icon, tint = if (done) SidiyaColors.Green else SidiyaColors.Text, size = 18.dp) }
    }
}
