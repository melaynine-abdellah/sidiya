package app.sidiya.ui.transaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.capture.IngestPipeline.Companion.body
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.ui.components.AsWritten
import app.sidiya.ui.components.Calendar
import app.sidiya.ui.components.ChoiceChip
import app.sidiya.ui.components.Panel
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.SidiyaDialog
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** [missing]: the user tried to pick a category without an amount. */
@Composable
fun AmountField(text: String, onChange: (String) -> Unit, unsure: Boolean, missing: Boolean, modifier: Modifier = Modifier) {
    val hint = when {
        missing -> R.string.amount_missing
        unsure -> R.string.amount_check
        else -> null
    }
    OutlinedTextField(
        text, { onChange(AmountInput.clean(it)) },
        label = { Text(stringResource(R.string.amount)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = hint?.let { { Text(stringResource(it), color = SidiyaColors.Amber) } },
        isError = missing || unsure,
        singleLine = true, suffix = { Text(stringResource(R.string.currency)) }, modifier = modifier.fillMaxWidth(),
    )
}

/** Today, yesterday, or a day before; never the future. */
@Composable
fun DateChips(day: LocalDate, onPick: (LocalDate) -> Unit) {
    val format = LocalFormat.current
    val today = LocalDate.now()
    var picking by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(day) }
    var month by remember { mutableStateOf(YearMonth.from(day)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip(stringResource(R.string.today), day == today, { onPick(today) })
        ChoiceChip(stringResource(R.string.yesterday), day == today.minusDays(1), { onPick(today.minusDays(1)) })
        val older = day < today.minusDays(1)
        val touch = rememberTouch()
        ChoiceChip(if (older) format.day(day) else stringResource(R.string.pick_date), older, { touch(); picked = day; month = YearMonth.from(day); picking = true }, touch.place)
    }
    SidiyaDialog(
        picking, format.weekday(picked), stringResource(R.string.ok), stringResource(R.string.cancel),
        onConfirm = { onPick(picked); picking = false }, onDismiss = { picking = false }, inset = 16.dp,
    ) { Calendar(month, picked, { month = it }, { picked = it }) }
}

@Composable
fun RawTextPanel(raw: RawNotificationEntity, modifier: Modifier = Modifier) {
    Panel(modifier.fillMaxWidth(), padding = 14.dp) {
        raw.title?.takeIf(String::isNotBlank)?.let { Text(it, fontWeight = FontWeight.Medium, fontSize = 14.sp) }
        AsWritten(raw.body()?.takeIf(String::isNotBlank) ?: stringResource(R.string.no_text))
        Spacer(Modifier.height(6.dp))
        Text(raw.packageName + " · " + LocalFormat.current.dayTime(raw.postTime), fontSize = 12.sp, color = SidiyaColors.Muted)
    }
}

/** The same time of day on another day; now, when that would be later than now. */
internal fun moveToDay(at: Long, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(at).atZone(zone).toLocalTime().atDate(day).atZone(zone).toInstant().toEpochMilli().coerceAtMost(System.currentTimeMillis())
