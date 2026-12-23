package app.sidiya

import app.sidiya.data.entity.GapReason
import app.sidiya.data.prefs.Settings
import app.sidiya.data.repo.SmsApps
import app.sidiya.health.CaptureHealth
import app.sidiya.health.CaptureHealth.Exit
import app.sidiya.review.ReviewScheduler
import app.sidiya.ui.transaction.moveToDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RulesTest {
    @Test fun `quiet hours may cross midnight`() {
        val s = Settings(quietOn = true, quietFrom = 23 * 60, quietTo = 7 * 60)
        assertTrue(s.isQuiet(23 * 60))
        assertTrue(s.isQuiet(3 * 60))
        assertFalse(s.isQuiet(7 * 60))
        assertFalse(s.copy(quietOn = false).isQuiet(3 * 60))
        assertFalse(s.copy(quietTo = 23 * 60).isQuiet(3 * 60)) // same start and end: none
    }

    @Test fun `the review comes at its hour, tomorrow once it has passed`() {
        val at = ZonedDateTime.of(2026, 12, 22, 20, 0, 0, 0, ZoneId.of("Africa/Nouakchott"))
        assertEquals(Duration.ofHours(1), ReviewScheduler.delayUntil(21 * 60, at))
        assertEquals(Duration.ofHours(24), ReviewScheduler.delayUntil(20 * 60, at))
        assertEquals(Duration.ofHours(23), ReviewScheduler.delayUntil(19 * 60, at))
    }

    @Test fun `a gap starts when the process first died`() {
        assertEquals(20L to GapReason.SWIPED, CaptureHealth.gapSince(10, listOf(Exit(50, false), Exit(20, true), Exit(5, false)), 0))
        assertEquals(30L to GapReason.SYSTEM, CaptureHealth.gapSince(10, emptyList(), 30))
        assertEquals(10L to GapReason.UNKNOWN, CaptureHealth.gapSince(10, emptyList(), 0))
    }

    @Test fun `only the chosen sender matches`() {
        val chosen = setOf("Bankily", "22 00 00 00")
        assertTrue(SmsApps.isFrom("BANKILY (2)", chosen))
        assertTrue(SmsApps.isFrom("+222 22000000", chosen))
        assertFalse(SmsApps.isFrom("Bankilyfake", chosen))
        assertFalse(SmsApps.isFrom("أمي", chosen))
        assertFalse(SmsApps.isFrom(null, chosen))
        assertFalse(SmsApps.isFrom("Bankily", emptySet()))
    }

    @Test fun `a day picked for a payment is never later than now`() {
        val now = System.currentTimeMillis()
        assertTrue(moveToDay(now - 60_000, LocalDate.now()) <= now)
        assertTrue(moveToDay(now, LocalDate.now().plusDays(2)) <= now + 1000)
    }
}
