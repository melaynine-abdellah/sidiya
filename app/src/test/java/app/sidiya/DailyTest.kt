package app.sidiya

import app.sidiya.data.entity.SpendPoint
import app.sidiya.ui.summary.byDay
import app.sidiya.ui.summary.gridStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The numbers behind the daily chart. */
class DailyTest {
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun `days so far add up, and a finished month has all its days`() {
        val today = LocalDate.of(2026, 12, 5)
        val points = listOf(SpendPoint(at(today.withDayOfMonth(1), 0), 100), SpendPoint(at(today.withDayOfMonth(1), 23), 50), SpendPoint(at(today.withDayOfMonth(4), 12), 700))
        assertEquals(listOf(150L, 0, 0, 700, 0), byDay(YearMonth.of(2026, 12), points, today))
        assertEquals(30, byDay(YearMonth.of(2026, 11), emptyList(), today).size)
    }

    @Test fun `the grid has a few round lines whatever the amounts`() {
        for (max in listOf(1L, 9, 100, 150, 999, 1_000, 1_999, 2_000, 55_500, 96_000, 100_000, 4_999_900, 123_456_700)) {
            val step = gridStep(max)
            assertTrue("$max / $step", step >= 1 && max / step in 1..5)
        }
    }
}
