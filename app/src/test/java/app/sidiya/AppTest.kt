package app.sidiya

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.sidiya.capture.CapturedNotification
import app.sidiya.classify.ClassifyActivity
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

class AppTest : AppScenarios(EmptyCoroutineContext)

/** The same for those who have turned animations off: everything still opens, does its work and closes. */
class StillAppTest : AppScenarios(object : MotionDurationScale { override val scaleFactor = 0f })

/** The real application, put together by Hilt: from a captured notification to a sorted payment. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = SidiyaApp::class, qualifiers = "en-w412dp-h1000dp-xhdpi")
abstract class AppScenarios(motion: CoroutineContext) {
    @get:Rule val rule = createEmptyComposeRule(motion)
    private val app get() = ApplicationProvider.getApplicationContext<SidiyaApp>()
    private val shade get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before fun allow() = shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun capture(text: String): Long = runBlocking {
        val now = System.currentTimeMillis()
        withTimeout(10_000) {
            app.queue.submit { listOf(CapturedNotification("debug.simulator", "k$now", now, now, null, text, null, null)) }.await()
        }.single()
    }

    /** Opens the app as a notification does, past the splash. */
    private fun open(target: String = MainActivity.HOME, block: () -> Unit) {
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("target", target)).use { s ->
            s.onActivity { a -> runBlocking { a.prefs.setOnboarded() } }
        }
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("target", target)).use { scenario = it; block() }
    }
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun see(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tab(name: String) = rule.onNodeWithContentDescription(name).performClick()
    private fun back() = rule.onNodeWithContentDescription("Back").performClick()

    /** In a window over the screen, which injected touches do not reach here. */
    private fun press(text: String) = rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
    private fun gone(text: String) = rule.waitUntil(10_000) { ShadowLooper.idleMainLooper(); rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    @Test fun `a new user starts at the welcome screen`() {
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            repeat(30) { rule.mainClock.advanceTimeBy(100) }
            rule.mainClock.autoAdvance = true
            see("Get started")
            rule.onNodeWithText("Get started").performClick()
            see("Allow notification access")
        }
    }

    @Test fun `a payment is asked about, and one tap in the sheet sorts it`() {
        val id = capture("تم دفع 2500 MRU إلى 22000000")
        rule.waitUntil(5_000) { shade.size() > 0 }
        val question = shade.allNotifications.first { it.actions?.isNotEmpty() == true }
        assertTrue(question.actions.size in 2..3)
        ActivityScenario.launch<ClassifyActivity>(Intent(app, ClassifyActivity::class.java).putExtra(ClassifyActivity.TX, id)).use { s ->
            lateinit var sheet: ClassifyActivity
            s.onActivity { sheet = it }
            see("What was it for?")
            // The sheet is a window of its own, which injected touches do not reach here.
            rule.onNodeWithText("Groceries").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(10_000) { ShadowLooper.idleMainLooper(); sheet.isFinishing }
        }
        rule.waitUntil(5_000) { shade.allNotifications.none { it.actions?.isNotEmpty() == true } }
        open {
            see("2,500")
            assertEquals(0, rule.onAllNodesWithText("To review").fetchSemanticsNodes().size)
        }
    }

    @Test fun `every screen opens and comes back`() {
        capture("تم دفع 900 MRU إلى 22000000")
        open {
            see("Last activity")
            tab("Payments"); see("All accounts")
            tab("Summary"); see("Net"); see("not counted here"); tab("Home"); see("Last activity")
            rule.onNodeWithText("Review").performClick(); see("1 payment to review"); back()
            tab("Settings"); see("Ask after each payment")
            for ((row, text) in listOf(
                "Payment apps" to "Search apps", "SMS senders" to "No senders chosen", "Setup and permissions" to "Unrestricted battery",
                "Capture log" to "Open payment", "Categories" to "Drag the handle", "Backup" to "Restore a copy",
            )) {
                rule.onNodeWithText(row).performScrollTo().performClick(); see(text); back(); see("Ask after each payment")
            }
            tab("Home")
            see("Last activity")
        }
    }

    @Test fun `the payments of one account are shown once, and all of them the next time`() {
        capture("تم دفع 900 MRU إلى 22000000")
        fun chosen(chip: String) = rule.waitUntil(10_000) { rule.onAllNodes(hasText(chip) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        open {
            see("Spent this month")
            rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and hasAnyDescendant(hasText("Spent this month"))).performTouchInput { swipeLeft() }
            see("Last activity · Cash"); rule.onNodeWithText("See all").performClick()
            chosen("Cash"); see("Nothing here")
            rule.onNode(hasSetTextAction()).performTextInput("rent")
            tab("Home"); see("Last activity")
            rule.mainClock.advanceTimeBy(3_000)
            tab("Payments"); chosen("All accounts"); see("-900")
            assertEquals(0, rule.onAllNodesWithText("rent").fetchSemanticsNodes().size)
        }
    }

    @Test fun `when the phone is turned everything is as it was`() {
        capture("تم دفع 900 MRU إلى 22000000")
        open {
            see("Last activity"); tab("Payments"); see("-900")
            rule.onNode(hasSetTextAction()).performTextInput("rent"); see("Nothing here")
            scenario.recreate()
            see("Nothing here"); rule.onNode(hasSetTextAction()).assertTextContains("rent")
            rule.onNode(hasSetTextAction()).performTextClearance(); see("-900")
            rule.onNodeWithText("-900", substring = true).performClick(); see("What was it for?")
            scenario.recreate()
            see("What was it for?"); back(); see("All accounts"); see("-900")
            tab("Home"); see("Last activity")
        }
    }

    @Test fun `asked for a screen there is not, it shows the first one`() {
        capture("تم دفع 900 MRU إلى 22000000")
        open("nowhere") { see("Last activity") }
    }

    @Test fun `a window goes with its screen when a notification leads elsewhere`() {
        open {
            see("Last activity"); tab("Settings")
            see("Review time 21:00"); rule.onNodeWithText("Review time 21:00").performScrollTo().performClick(); see("OK")
            scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(app, MainActivity::class.java).putExtra("target", MainActivity.REVIEW)) }
            see("Nothing to review"); gone("OK"); back(); see("Last activity")
        }
    }

    @Test fun `windows open over the screens, do their work and close`() {
        capture("تم دفع 900 MRU إلى 22000000")
        capture("تم دفع 400 MRU إلى 33000000")
        open {
            see("Last activity")
            rule.onNodeWithText("Review").performClick(); see("2 payments to review")
            rule.onNodeWithText("Select").performClick()
            rule.onNodeWithText("Select all").performClick()
            rule.onNodeWithText("Sort all as…").performClick(); see("Health"); press("Health")
            see("Nothing to review"); gone("Health"); back()

            see("-900"); rule.onNodeWithText("-900", substring = true).performClick(); see("Change category")
            rule.onNode(hasSetTextAction() and hasText("Amount", substring = true)).performTextReplacement("950")
            back(); see("Unsaved changes"); press("Discard"); gone("Unsaved changes"); see("Last activity"); see("-900")

            tab("Settings")
            see("Review time 21:00"); rule.onNodeWithText("Review time 21:00").performScrollTo().performClick(); see("OK"); press("OK"); gone("OK")
            rule.onNodeWithText("Categories").performScrollTo().performClick(); see("Drag the handle")
            rule.onNodeWithContentDescription("New category").performClick(); see("New category")
            rule.onNode(hasSetTextAction() and hasText("Name", substring = true)).performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("Gym")) }
            press("Save"); gone("New category"); see("Gym")
        }
    }

    @Test fun `quick double taps neither add twice nor leave an empty screen`() {
        open {
            see("Last activity")
            rule.onNodeWithText("Add expense").performClick()
            see("Yesterday")
            rule.onNode(hasSetTextAction() and !hasText("Note", substring = true)).performTextInput("75")
            rule.onNodeWithText("Groceries").performScrollTo().performClick()
            rule.onNodeWithText("Save").run { performSemanticsAction(SemanticsActions.OnClick); performSemanticsAction(SemanticsActions.OnClick) }
            see("Last activity")
            see("-75")
            assertEquals(1, rule.onAllNodesWithText("-75", substring = true).fetchSemanticsNodes().size)
            tab("Settings")
            see("Ask after each payment")
            rule.onNodeWithContentDescription("Home").run {
                rule.mainClock.autoAdvance = false
                performClick()
                runCatching { performClick() }
                rule.mainClock.autoAdvance = true
            }
            see("Last activity")
            rule.onNodeWithText("Last activity").assertIsDisplayed()
        }
    }
}
