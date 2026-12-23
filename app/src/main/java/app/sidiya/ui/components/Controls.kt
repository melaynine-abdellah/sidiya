package app.sidiya.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.SideBySide
import app.sidiya.ui.stage.SidiyaDialog
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.glass
import java.time.YearMonth

@Composable
fun SettingRow(@DrawableRes icon: Int, title: String, body: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val touch = rememberTouch()
    Row(
        modifier.then(touch.place).fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass()
            .clickable(role = Role.Button) { touch(); onClick() }.then(touch.content).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon, size = 20.dp)
        Spacer(Modifier.width(14.dp))
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        LineIcon(R.drawable.ic_chevron, size = 16.dp, tint = SidiyaColors.Muted)
    }
}

@Composable
fun SwitchRow(title: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit, @DrawableRes icon: Int? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            LineIcon(icon, size = 20.dp)
            Spacer(Modifier.width(14.dp))
        }
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(
            checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = SidiyaColors.Ember,
                uncheckedThumbColor = SidiyaColors.Muted, uncheckedTrackColor = SidiyaColors.Surface2, uncheckedBorderColor = SidiyaColors.Muted2,
            ),
        )
    }
}

@Composable
private fun RowText(title: String, body: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (body != null) Text(body, fontSize = 13.sp, lineHeight = 18.sp, color = SidiyaColors.Muted)
    }
}

/** Something the user should know or do. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, second: String? = null, onSecond: () -> Unit = {}) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SidiyaColors.Amber.copy(alpha = 0.11f))
            .border(1.dp, SidiyaColors.Amber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Row {
            Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(SidiyaColors.Amber))
            Spacer(Modifier.width(10.dp))
            Text(text, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
        }
        if (action != null || second != null) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.padding(start = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (action != null) SmallButton(action, onAction, accent = true)
                if (second != null) SmallButton(second, onSecond)
            }
        }
    }
}

@Composable
fun ConfirmDialog(open: Boolean, title: String, body: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit, onCancel: () -> Unit = onDismiss) {
    SidiyaDialog(open, title, confirm, dismiss, onConfirm, onDismiss, onCancel) { Text(body, fontSize = 15.sp, lineHeight = 23.sp, color = SidiyaColors.Muted) }
}

/** Payments cannot be in the future, so the arrow forward stops at the current month. */
@Composable
fun MonthBar(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_back, stringResource(R.string.previous_month), { onChange(month.minusMonths(1)) })
        SideBySide(month, Modifier.weight(1f)) {
            Text(
                LocalFormat.current.monthYear(it), fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
        }
        if (month < YearMonth.now()) {
            RoundButton(R.drawable.ic_chevron, stringResource(R.string.next_month), { onChange(month.plusMonths(1)) })
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinutePicker(open: Boolean, title: String, minuteOfDay: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val clock = remember { arrayOfNulls<TimePickerState>(1) }
    SidiyaDialog(open, title, stringResource(R.string.ok), stringResource(R.string.cancel), { clock[0]?.let { onPick(it.hour * 60 + it.minute) } }, onDismiss) {
        // In here, so that it is a new one each time.
        val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, is24Hour = true)
        SideEffect { clock[0] = state }
        TimePicker(
            state, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            colors = TimePickerDefaults.colors(clockDialColor = Color.White.copy(alpha = 0.07f), timeSelectorContainerColor = Color.White.copy(alpha = 0.07f)),
        )
    }
}
