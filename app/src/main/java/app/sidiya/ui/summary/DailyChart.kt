package app.sidiya.ui.summary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.LocalShot
import app.sidiya.ui.stage.smooth
import app.sidiya.ui.stage.untilMet
import app.sidiya.ui.theme.Mulish
import app.sidiya.ui.theme.SidiyaColors
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.pow

/** A round step that puts two to five lines under [max]. */
internal fun gridStep(max: Long): Long {
    if (max <= 0) return 100
    var unit = 10.0.pow(max.toString().length - 1).toLong()
    while (max / unit < 2 && unit >= 10) unit /= if (max / (unit / 2) >= 2) 2 else 5
    return if (max / unit > 5) unit * 2 else unit.coerceAtLeast(1)
}

/**
 * One thin bar for each day so far, amber above the daily average and light below it. The line across is the average.
 * A tap or a finger drawn along it reads one day. In Arabic the month runs from right to left.
 */
@Composable
fun DailyChart(month: YearMonth, days: List<Long>, modifier: Modifier = Modifier) {
    val format = LocalFormat.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // To a whole ouguiya: an average is no more exact than that.
    val average = (days.sum() / days.size.coerceAtLeast(1) + 50) / 100 * 100
    val max = days.max().coerceAtLeast(1)
    val step = gridStep(max)
    val slots = month.lengthOfMonth()
    var picked by remember(month, days) { mutableStateOf<Int?>(null) }
    // It rises when it shows something new, not whenever one comes back to it.
    val what = "$month ${days.hashCode()}"
    var risen by rememberSaveable { mutableStateOf("") }
    val grow = remember(what) { Animatable(if (risen == what) 1f else 0f) }
    val shot = LocalShot.current
    LaunchedEffect(grow) {
        shot.untilMet()
        risen = what
        grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val measure = rememberTextMeasurer()
    val small = TextStyle(fontFamily = Mulish, fontSize = 10.sp, color = SidiyaColors.Muted)
    val dark = small.copy(color = SidiyaColors.Bg, fontWeight = FontWeight.Medium)
    val averageText = stringResource(R.string.daily_average, format.moneyWithCurrency(average))
    Column(modifier) {
        val day = picked
        Text(
            if (day == null) averageText else format.day(month.atDay(day + 1)) + " · " + format.moneyWithCurrency(days[day]),
            fontSize = 13.sp, color = if (day == null) SidiyaColors.Muted else SidiyaColors.Text,
        )
        Spacer(Modifier.height(12.dp))
        val gutter = 54.dp
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = averageText }
                .pointerInput(month, days, rtl) {
                    detectTapGestures { at -> dayAt(at.x, size.width.toFloat(), gutter.toPx(), slots, rtl, days.size).let { picked = if (it == picked) null else it } }
                }
                .pointerInput(month, days, rtl) {
                    detectHorizontalDragGestures { change, _ -> picked = dayAt(change.position.x, size.width.toFloat(), gutter.toPx(), slots, rtl, days.size) }
                },
        ) {
            val plot = size.width - gutter.toPx()
            val base = size.height - 22.dp.toPx()
            val top = 8.dp.toPx()
            fun x(fromStart: Float) = if (rtl) size.width - fromStart else fromStart
            fun y(v: Long) = base - (base - top) * v / max
            // Labels stand at the far end, each centered on its line.
            fun label(text: String, at: Float, style: TextStyle, plate: Boolean, alpha: Float = 1f) {
                val t = measure.measure(text, style)
                val left = if (rtl) gutter.toPx() - 8.dp.toPx() - t.size.width else plot + 8.dp.toPx()
                if (plate) {
                    drawRoundRect(Color.White, Offset(left - 5.dp.toPx(), at - t.size.height / 2 - 2.dp.toPx()), Size(t.size.width + 10.dp.toPx(), t.size.height + 4.dp.toPx()), CornerRadius(20.dp.toPx()), alpha = alpha)
                }
                drawText(t, topLeft = Offset(left, at - t.size.height / 2), alpha = alpha)
            }
            var v = 0L
            while (v <= max) {
                drawLine(Color.White.copy(alpha = 0.07f), Offset(x(0f), y(v)), Offset(x(plot), y(v)), 1.dp.toPx())
                if (average == 0L || abs(y(v) - y(average)) > 16.dp.toPx()) label(format.money(v), y(v), small, false)
                v += step
            }
            val slot = plot / slots
            val bar = (slot * 0.5f).coerceAtMost(5.dp.toPx())
            days.forEachIndexed { i, amount ->
                val center = x(slot * (i + 0.5f))
                if (i == picked) drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(center - slot / 2, top), Size(slot, base - top), CornerRadius(4.dp.toPx()))
                if (amount <= 0) return@forEachIndexed
                // The days rise one after the other.
                val up = ((grow.value * 1.6f) - 0.6f * i / slots).coerceIn(0f, 1f)
                val tall = ((base - y(amount)) * up).coerceAtLeast(bar)
                val colors = if (amount > average) listOf(SidiyaColors.Amber, SidiyaColors.Ember) else listOf(Color(0xFFF3EEEA), Color(0xFF9A918A))
                drawRoundRect(Brush.verticalGradient(colors, base - tall, base), Offset(center - bar / 2, base - tall), Size(bar, tall), CornerRadius(bar / 2))
            }
            if (average > 0) {
                // Drawn along the days as they rise, and named at its end.
                val reach = plot * smooth((grow.value - 0.15f) / 0.75f)
                drawLine(Color.White.copy(alpha = 0.75f), Offset(x(0f), y(average)), Offset(x(reach), y(average)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
                label(format.money(average), y(average), dark, true, smooth((grow.value - 0.80f) / 0.20f))
            }
            for (d in listOf(1, 8, 15, 22, 29)) {
                if (d > slots) continue
                val t = measure.measure(format.number(d), small)
                drawText(t, topLeft = Offset(x(slot * (d - 0.5f)) - t.size.width / 2, size.height - t.size.height))
            }
        }
    }
}

private fun dayAt(x: Float, width: Float, gutter: Float, slots: Int, rtl: Boolean, known: Int): Int =
    ((if (rtl) width - x else x) / ((width - gutter) / slots)).toInt().coerceIn(0, known - 1)
