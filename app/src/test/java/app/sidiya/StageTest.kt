package app.sidiya

import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.junit4.createComposeRule
import app.sidiya.ui.stage.Framing
import app.sidiya.ui.stage.Place
import app.sidiya.ui.stage.Rolling
import app.sidiya.ui.stage.Stage
import app.sidiya.ui.stage.framing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** The shots between screens: where each begins and ends. */
@RunWith(RobolectricTestRunner::class)
class StageTest {
    @get:Rule val rule = createComposeRule()
    private val screen = Size(400f, 900f)
    private val row = Rect(20f, 500f, 380f, 570f)
    private val card = Rect(30f, 100f, 370f, 270f)

    /** Where a part of the growing screen is seen. */
    private fun Framing.seen(r: Rect) = Rect(r.topLeft * scale + shift, r.size * scale)
    private fun same(a: Rect, b: Rect) = listOf(a.left to b.left, a.top to b.top, a.right to b.right, a.bottom to b.bottom).forEach { (x, y) -> assertEquals("$a, $b", x, y, 0.01f) }

    @Test fun `what opens covers what was pressed at first and the screen at last`() {
        val first = framing(row, card, screen, 0f, 14f)
        same(row, first.seen(first.window))
        assertEquals(row.topLeft, first.seen(card).topLeft)
        assertEquals(row.width, first.seen(card).width, 0.01f)
        assertEquals(14f, first.radius * first.scale, 0.01f)
        val last = framing(row, card, screen, 1f, 0f)
        same(Rect(Offset.Zero, screen), last.window)
        same(card, last.seen(card))
    }

    @Test fun `with nothing pressed it only comes nearer`() {
        val first = framing(null, card, screen, 0f, 14f)
        same(Rect(Offset.Zero, screen), first.window)
        assertEquals(Rect(Offset.Zero, screen).center, first.seen(first.window).center)
        assertTrue(first.scale in 0.8f..0.95f)
    }

    @Test fun `a screen goes back into what it came out of`() {
        val stage = Stage()
        stage.touched(row)
        stage.opened("detail")
        stage.cut("list", "detail", back = false)
        assertEquals(Place.Inside(row, false), stage.placeOf("detail"))
        assertEquals(Place.Under(row, false), stage.placeOf("list"))
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        assertNull("the finger is long gone", stage.touch())
        stage.cut("detail", "list", back = true)
        assertEquals(Place.Inside(row, true), stage.placeOf("detail"))
        assertEquals(Place.Under(row, true), stage.placeOf("list"))
        stage.cut("list", "summary", back = false, pan = 1)
        assertEquals(Place.Beside(1) to Place.Beside(-1), stage.placeOf("summary") to stage.placeOf("list"))
    }

    @Test fun `a finger draws the screen away a little, and the rest follows without a jump`() {
        var finger: Float? = null
        val stage = Stage(finger = { finger })
        assertEquals("the back button goes all the way by itself", 0.4f, stage.seen(0.4f), 0f)
        finger = 0.5f
        val held = stage.seen(0.65f)
        assertTrue("$held", held in 0.1f..0.3f)
        finger = null
        val rest = listOf(0.65f, 0.7f, 0.8f, 0.9f, 1f).map(stage::seen)
        assertEquals(held, rest.first(), 1e-4f)
        assertEquals(1f, rest.last(), 1e-4f)
        assertEquals(rest.sorted(), rest)
        val takenBack = listOf(0.65f, 0.4f, 0.1f, 0f).map(stage::seen)
        assertEquals(held, takenBack.first(), 1e-4f)
        assertEquals(0f, takenBack.last(), 0f)
        assertEquals(takenBack.sortedDescending(), takenBack)
        stage.cut("detail", "list", back = true)
        assertEquals("nothing is left of it the next time", 0.4f, stage.seen(0.4f), 0f)
    }

    @Test fun `an amount counts to its new value and ends on it`() {
        fun change(what: () -> Unit) { rule.runOnIdle(what); rule.waitForIdle() } // told to the composition before time goes on
        rule.mainClock.autoAdvance = false
        var amount by mutableLongStateOf(100_000)
        val seen = mutableListOf<Long>()
        rule.setContent { Rolling(amount) { SideEffect { seen += it }; Text("$it") } }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf(100_000L), seen.distinct())
        change { amount = 250_050 }
        rule.mainClock.advanceTimeBy(300)
        assertTrue("on its way: $seen", seen.last() in 100_100L..250_000L)
        change { amount = 90_000 } // changed once more meanwhile: it turns back from where it is
        rule.mainClock.advanceTimeBy(1_500)
        assertEquals(90_000L, seen.last())
        assertTrue(seen.dropLast(1).all { it % 100 == 0L } && seen.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 20_000 })
    }
}
