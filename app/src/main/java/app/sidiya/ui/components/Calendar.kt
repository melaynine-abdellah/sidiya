package app.sidiya.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.SideBySide
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.pane
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import kotlin.math.abs

/** One month to pick a day of, today at the latest. The arrows and a swipe lead to the others. */
@Composable
fun Calendar(month: YearMonth, picked: LocalDate, onMonth: (YearMonth) -> Unit, onPick: (LocalDate) -> Unit) {
    val format = LocalFormat.current
    val today = LocalDate.now()
    val first = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
    val shown by rememberUpdatedState(month)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        Modifier.pointerInput(rtl) {
            var way = 0f
            detectHorizontalDragGestures(onDragStart = { way = 0f }, onDragEnd = {
                if (abs(way) < 40.dp.toPx()) return@detectHorizontalDragGestures
                if (way > 0 != rtl) onMonth(shown.minusMonths(1))
                else if (shown < YearMonth.now()) onMonth(shown.plusMonths(1))
            }) { _, by -> way += by }
        },
    ) {
        MonthBar(month, onMonth)
        Row(Modifier.padding(top = 14.dp, bottom = 4.dp)) {
            repeat(7) { Text(format.letter(first.plus(it.toLong())), fontSize = 12.sp, color = SidiyaColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        SideBySide(month) { m ->
            // Always six weeks, so that the window keeps its height.
            Column(Modifier.fillMaxWidth()) {
                val before = (m.atDay(1).dayOfWeek.value - first.value + 7) % 7
                repeat(6) { week ->
                    Row(Modifier.height(44.dp)) {
                        repeat(7) {
                            val n = week * 7 + it + 1 - before
                            if (n in 1..m.lengthOfMonth()) Day(m.atDay(n), picked, today, onPick) else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Day(day: LocalDate, picked: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val format = LocalFormat.current
    val name = format.weekday(day)
    val chosen = day == picked
    Box(
        Modifier.weight(1f).fillMaxSize().padding(1.dp).clip(CircleShape)
            .selectable(chosen, enabled = day <= today, role = Role.RadioButton) { onPick(day) }
            .semantics { contentDescription = name }
            .drawBehind { if (chosen) pane(Look.Ember, 22.dp) else if (day == today) pane(Look.Suggested, 22.dp) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            format.number(day.dayOfMonth), fontSize = 15.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
            color = if (day > today) SidiyaColors.Muted2.copy(alpha = 0.55f) else SidiyaColors.Text, modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
