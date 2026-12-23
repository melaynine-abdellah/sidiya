package app.sidiya

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.sidiya.ui.stage.InFront
import app.sidiya.ui.stage.KeepReady
import app.sidiya.ui.stage.LocalShot
import app.sidiya.ui.stage.LocalStage
import app.sidiya.ui.stage.MainScreen
import app.sidiya.ui.stage.OnStage
import app.sidiya.ui.stage.Stage
import app.sidiya.ui.stage.Stands
import app.sidiya.ui.stage.rememberMainScreen
import app.sidiya.ui.stage.untilMet
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The main screens stand side by side beneath the navigation, whether one is there or not. */
@RunWith(RobolectricTestRunner::class)
class MainsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val made = mutableListOf<String>()
    private val met = mutableListOf<String>()
    private val touched = mutableListOf<String>()
    private val focused = mutableListOf<String>()
    private lateinit var focus: FocusManager
    private val awake = HashMap<String, Lifecycle>()
    private lateinit var nav: NavHostController
    private lateinit var stage: Stage

    /** A list that still rolls. */
    private var rolling by mutableStateOf({ false })
    private lateinit var mains: Map<String, MainScreen>

    @Before fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            nav = rememberNavController()
            stage = remember { Stage() }
            focus = LocalFocusManager.current
            LaunchedEffect(rolling) { while (rolling()) withFrameNanos { } }
            mains = listOf("home", "summary").associateWith { rememberMainScreen(stage, first = it == "home") }
            KeepReady(stage, mains.values)
            CompositionLocalProvider(LocalStage provides stage) {
                Box(Modifier.fillMaxSize()) {
                    mains.forEach { (name, screen) ->
                        Stands(screen) {
                            remember { made += name }
                            awake[name] = LocalLifecycleOwner.current.lifecycle
                            val shot = LocalShot.current
                            LaunchedEffect(Unit) { shot.untilMet(); met += name }
                            var note by rememberSaveable { mutableStateOf("$name as new") }
                            Box(Modifier.fillMaxSize().clickable { touched += name; note = "$name in use" }) {
                                Text(screen.wish ?: note)
                                var search by remember { mutableStateOf("") }
                                BasicTextField(search, { search = it }, Modifier.align(Alignment.BottomCenter).size(200.dp, 40.dp).testTag("search $name").onFocusChanged { if (it.isFocused) focused += name })
                            }
                        }
                    }
                    NavHost(nav, "home", enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.KeepUntilTransitionsFinished }) {
                        composable("home") { InFront(stage, mains.getValue("home"), it.id) }
                        composable("summary?of={of}") { InFront(stage, mains.getValue("summary"), it.id, wish = it.arguments?.getString("of")) }
                        composable("payment") { OnStage(stage, it.id) { Text("payment") } }
                    }
                }
            }
        }
        pass(300)
    }

    private fun pass(ms: Long) = rule.mainClock.advanceTimeBy(ms)

    /** Told to the composition before time goes on. */
    private fun change(what: () -> Unit) { rule.runOnIdle(what); rule.waitForIdle() }
    private fun go(way: NavHostController.() -> Unit) { change { nav.way() }; pass(700) }
    private fun unseen(text: String) = rule.onAllNodesWithText(text).assertCountEquals(0)
    private fun touch() { rule.onRoot().performTouchInput { click(center) }; change { }; pass(100) }

    @Test fun `each stands ready before one comes, and anew after one has left`() {
        assertEquals(listOf("home"), made)
        pass(1_000)
        assertEquals("in the first quiet moment", listOf("home", "summary"), made)
        assertEquals("nothing plays before anyone looks", listOf("home"), met)
        unseen("summary as new")
        assertEquals(Lifecycle.State.STARTED, awake["summary"]!!.currentState)
        pass(1_000)
        assertEquals("it has read what it shows", Lifecycle.State.CREATED, awake["summary"]!!.currentState)

        go { navigate("summary") }
        rule.onNodeWithText("summary as new").assertIsDisplayed()
        unseen("home as new")
        assertEquals("nothing had to be made", 2, made.size)
        assertEquals(listOf("home", "summary"), met)
        assertEquals(Lifecycle.State.RESUMED to Lifecycle.State.CREATED, awake["summary"]!!.currentState to awake["home"]!!.currentState)
        touch()
        rule.onNodeWithText("summary in use").assertIsDisplayed()

        go { popBackStack() }
        rule.onNodeWithText("home as new").assertIsDisplayed()
        assertEquals("home was never left for good", listOf("home", "summary"), made)
        pass(1_500)
        assertEquals(listOf("home", "summary", "summary"), made)
        go { navigate("summary") }
        rule.onNodeWithText("summary as new").assertIsDisplayed()
        assertEquals(3, made.size)
    }

    @Test fun `who comes back at once finds it as it was, who is sent there finds it new`() {
        pass(2_500)
        go { navigate("summary") }
        touch()
        go { popBackStack(); navigate("summary") }
        rule.onNodeWithText("summary in use").assertIsDisplayed()
        assertEquals(2, made.size)
        go { popBackStack(); navigate("summary?of=rent") }
        rule.onNodeWithText("rent").assertIsDisplayed()
        assertEquals(3, made.size)
        go { popBackStack() }
        pass(1_500)
        go { navigate("summary") }
        rule.onNodeWithText("summary as new").assertIsDisplayed()
    }

    @Test fun `under a screen that opened over it a main screen stays, unseen and out of reach`() {
        touch()
        assertEquals(listOf("home"), touched)
        go { navigate("payment") }
        rule.onNodeWithText("payment").assertIsDisplayed()
        unseen("home in use")
        touch()
        assertEquals("the finger ends on the payment", 1, touched.size)
        assertEquals(Lifecycle.State.CREATED, awake["home"]!!.currentState)
        pass(5_000)
        go { popBackStack() }
        rule.onNodeWithText("home in use").assertIsDisplayed()
        touch()
        assertEquals(listOf("home", "home"), touched)
        assertEquals("made once", 1, made.count { it == "home" })
    }

    @Test fun `on a new day all is made anew but what one is at or comes back to`() {
        pass(2_500)
        touch()
        change { mains.values.forEach { it.expire() } }
        pass(1_500)
        assertEquals("nobody was at the summary", listOf("home", "summary", "summary"), made)

        change { mains.values.forEach { it.expire() } }
        go { navigate("summary") }
        assertEquals("it is not shown as it was yesterday", 4, made.size)
        touch()
        go { navigate("payment") }
        change { mains.values.forEach { it.expire() } }
        pass(2_500)
        go { popBackStack() }
        rule.onNodeWithText("summary in use").assertIsDisplayed()
        go { popBackStack() }
        rule.onNodeWithText("home in use").assertIsDisplayed()
        assertEquals(4, made.size)
    }

    /** As the system tells it when the keyboard comes or goes. */
    private fun keyboard(shown: Boolean) {
        val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, if (shown) 300 else 0)).setVisible(WindowInsetsCompat.Type.ime(), shown).build()
        change { ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0), insets) }
    }

    @Test fun `who types is not disturbed`() {
        rule.onNodeWithTag("search home").performClick()
        keyboard(true)
        pass(5_000)
        assertEquals(listOf("home"), made)
        keyboard(false)
        pass(1_500)
        assertEquals(listOf("home", "summary"), made)
        rule.onNodeWithTag("search home").assertIsFocused()
        go { navigate("summary") }
        go { popBackStack() }
        rule.onNodeWithTag("search home").assertIsNotFocused()
    }

    @Test fun `the keys of a keyboard lead to nothing out of sight`() {
        pass(2_500)
        fun around() { listOf(FocusDirection.Next, FocusDirection.Previous, FocusDirection.Right, FocusDirection.Left, FocusDirection.Down).forEach { way -> repeat(6) { change { focus.moveFocus(way) } } } }
        around()
        assertEquals(setOf("home"), focused.toSet())
        go { navigate("summary") }
        focused.clear()
        around()
        assertEquals(setOf("summary"), focused.toSet())
        go { navigate("payment") }
        focused.clear()
        around()
        assertEquals(emptySet<String>(), focused.toSet())
    }

    @Test fun `nothing is made ready while something moves, a window is open or the app is away`() {
        change { stage.windows++ }
        pass(5_000)
        assertEquals(1, made.size)
        var on by mutableStateOf(true)
        change { rolling = { on } }
        change { stage.windows-- }
        pass(5_000)
        assertEquals(1, made.size)
        change { on = false }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        pass(5_000)
        assertEquals(1, made.size)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        pass(1_500)
        assertEquals(2, made.size)
    }
}
