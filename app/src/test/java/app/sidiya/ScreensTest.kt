package app.sidiya

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import app.sidiya.classify.ClassifyContent
import app.sidiya.data.entity.CaptureGapEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.GapReason
import app.sidiya.data.entity.TxStatus
import app.sidiya.data.prefs.Settings
import app.sidiya.data.repo.Accounts
import app.sidiya.export.BackupRepository
import app.sidiya.ui.backup.BackupContent
import app.sidiya.ui.backup.BackupState
import app.sidiya.ui.capturelog.CaptureLogContent
import app.sidiya.ui.categories.CategoriesContent
import app.sidiya.ui.categories.CategoryEditor
import app.sidiya.ui.components.AsWritten
import app.sidiya.ui.components.MinutePicker
import app.sidiya.ui.components.SidiyaBackground
import app.sidiya.ui.components.Tab
import app.sidiya.ui.components.TabBar
import app.sidiya.ui.format.Format
import app.sidiya.ui.format.MoneyStyle
import app.sidiya.ui.format.bounds
import app.sidiya.ui.home.CardPage
import app.sidiya.ui.home.HomeContent
import app.sidiya.ui.home.HomeHealth
import app.sidiya.ui.home.HomeState
import app.sidiya.ui.onboarding.SetupActions
import app.sidiya.ui.onboarding.SetupContent
import app.sidiya.ui.onboarding.SetupState
import app.sidiya.ui.onboarding.WelcomeScreen
import app.sidiya.ui.review.ReviewContent
import app.sidiya.ui.review.ReviewItem
import app.sidiya.ui.review.ReviewState
import app.sidiya.ui.settings.SettingsActions
import app.sidiya.ui.settings.SettingsContent
import app.sidiya.ui.sources.InstalledApp
import app.sidiya.ui.sources.SendersContent
import app.sidiya.ui.sources.SendersState
import app.sidiya.ui.sources.SourceGroup
import app.sidiya.ui.sources.SourcesContent
import app.sidiya.ui.sources.SourcesState
import app.sidiya.ui.summary.SummaryContent
import app.sidiya.ui.summary.SummaryState
import app.sidiya.ui.theme.CardMaterial
import app.sidiya.ui.theme.SidiyaTheme
import app.sidiya.ui.transaction.AddTransactionContent
import app.sidiya.ui.transaction.DateChips
import app.sidiya.ui.transaction.DayGroup
import app.sidiya.ui.transaction.Draft
import app.sidiya.ui.transaction.NewTransaction
import app.sidiya.ui.transaction.TransactionDetailContent
import app.sidiya.ui.transaction.TransactionState
import app.sidiya.ui.transaction.TransactionsContent
import app.sidiya.ui.transaction.TxList
import app.sidiya.ui.transaction.TxQuery
import app.sidiya.ui.transaction.totalsOf
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen in both languages into build/screens, and checks what taps do. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var t: TestData

    @Before fun open() { t = TestData() }
    @After fun close() = t.close()

    @Test @Config(qualifiers = "ar-ldrtl-w412dp-h1000dp-xhdpi") fun arabic() = draw("ar")
    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi") fun english() = draw("en")

    /** A small phone with large text and long amounts. */
    @Test @Config(qualifiers = "ar-ldrtl-w340dp-h680dp-xhdpi")
    fun tight() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        draw("tight", setOf("home", "home-long", "summary", "welcome", "detail-done", "add"))
    }

    private fun draw(language: String, only: Set<String>? = null) {
        val screens = runBlocking { screens() }.filterKeys { only == null || it in only }
        var current by mutableStateOf(screens.keys.first())
        rule.setContent { key(current) { SidiyaTheme(MoneyStyle()) { screens.getValue(current)() } } }
        val dir = File("build/screens/$language").apply { mkdirs() }
        screens.keys.forEach { name ->
            current = name
            rule.waitForIdle()
            rule.waitUntil(20_000) { painted() }
            rule.waitForIdle()
            val image = rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** A main screen under the bar that floats over all of them. */
    @Composable
    private fun UnderBar(tab: Tab, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        content()
        TabBar(tab) {}
    }

    private suspend fun screens(): Map<String, @Composable () -> Unit> {
        val hour = 60 * 60_000L
        val food = t.category("groceries")
        val paid = t.notify("تم دفع 2500 MRU إلى 22334455 رصيدك 14300 MRU", at = t.now - hour).single()
        t.notify("تم دفع 1200 MRU إلى أحمد سالم", at = t.now - 2 * hour)
        t.notify("تم استلام 5000 MRU من 33445566", app = MASRVI, at = t.now - 3 * hour)
        t.notify("تم الدفع بنجاح إلى 22000000", at = t.now - 4 * hour)
        t.notify("اربح 5000 MRU مع عرضنا الجديد! اشترك الآن", at = t.now - 5 * hour)
        t.notify("Sensitive notification content hidden", at = t.now - 6 * hour)
        t.repo.addManual(Accounts.CASH, 45_000, t.category("food").id, t.now - 7 * hour, "غداء مع الأصدقاء", Direction.OUT)
        t.repo.addManual(BANKILY, 320_000, food.id, t.now - 8 * hour, null, Direction.OUT)
        t.repo.addManual(MASRVI, 90_000, t.category("transport").id, t.now - 9 * hour, null, Direction.OUT)
        t.repo.addManual(BANKILY, 500_000, t.category("loan_given").id, t.now - 9 * hour, null, Direction.OUT)
        t.repo.addManual(BANKILY, 3_500_000, t.category("salary").id, t.now - 10 * hour, null, Direction.IN)
        val sorted = t.notify("تم دفع 800 MRU إلى 22334455 الرسوم 10 MRU", at = t.now - 11 * hour).single()
        t.repo.classify(sorted, t.category("utilities").id, ClassifiedBy.USER_SHEET)

        val categories = t.db.categoryDao().active()
        val all = t.tx.observeRecent(50, null).first()
        val pending = t.tx.observePendingItems().first()
        suspend fun detail(id: Long): TransactionState {
            val item = t.tx.item(id)!!
            val ordered = t.engine.suggest(item.tx, categories, 50)
            return TransactionState(item, ordered, ordered.take(2).map { it.id }.toSet(), item.tx.rawNotificationId?.let { t.db.rawNotificationDao().get(it) }, t.db.labelEventDao().observeFor(id).first(), categories.associateBy { it.id })
        }
        val waiting = detail(paid)
        val done = detail(sorted)
        val (start, end) = YearMonth.now().bounds()
        val month = YearMonth.now()
        val summary = SummaryState(
            month, false, t.tx.observeSpending(start, end).first(), t.tx.observeIncome(start, end).first(), t.tx.observeUnsorted(start, end).first(),
            listOf(0L, 42_000, 18_000, 0, 96_000, 31_000, 12_000, 25_000, 0, 54_000, 7_000, 38_000, 15_000, 82_000, 0, 21_000, 47_000, 9_000, 28_000, 63_000, 11_000, 34_000),
            t.tx.observeByCategory(CategoryKind.EXPENSE, start, end).first(), t.tx.observeTopParties(start, end).first(),
        )
        val raws = t.db.rawNotificationDao().observeRecent(50).first()
        val sources = t.db.sourceAppDao().all()
        val review = ReviewState(pending.map { ReviewItem(it, t.engine.suggest(it.tx, categories)) }, categories)
        val home = HomeState(
            month,
            listOf(
                CardPage(null, null, CardMaterial.Amber, summary.spentMinor, summary.incomeMinor, 4, null),
                CardPage(BANKILY, "Bankily", CardMaterial.Ember, 401_000, 0, 3, 1_430_000),
                CardPage(Accounts.CASH, null, CardMaterial.Smoke, 45_000, 0, 0, null),
            ),
            null, 4, all, HomeHealth.Ok(t.now - hour), null, needsAutostart = false,
        )
        val groups = all.groupBy { LocalDate.now() }.map { (d, l) -> DayGroup(d, l, totalsOf(l)) }
        val apps = listOf(
            InstalledApp(BANKILY, "Bankily", false, SourceGroup.CHOSEN), InstalledApp(SMS, "Messages", true, SourceGroup.CHOSEN),
            InstalledApp(MASRVI, "Masrvi", false, SourceGroup.LIKELY), InstalledApp("x.y", "Calculator", false, SourceGroup.OTHER),
        )
        return linkedMapOf(
            "home" to { UnderBar(Tab.HOME) { HomeContent(home) } },
            "home-long" to { UnderBar(Tab.HOME) { HomeContent(home.copy(pages = home.pages.map { it.copy(spentMinor = 123_456_750, incomeMinor = 234_500_000) })) } },
            "home-problem" to {
                HomeContent(home.copy(health = HomeHealth.NoAccess, gap = CaptureGapEntity(1, t.now - 90 * hour, t.now - hour, GapReason.SWIPED), selected = BANKILY, needsAutostart = true))
            },
            "home-empty" to { HomeContent(HomeState(pages = home.pages.take(1).map { it.copy(spentMinor = 0, incomeMinor = 0, pendingCount = 0) }, recent = emptyList(), health = HomeHealth.Ok(null))) },
            "transactions" to { UnderBar(Tab.PAYMENTS) { TransactionsContent(TxQuery(), TxList(groups, totalsOf(all)), sources, null, {}, {}, {}) } },
            "review" to { ReviewContent(review, 1, {}, {}, { _, _ -> }, {}) },
            "review-empty" to { ReviewContent(ReviewState(emptyList(), categories), 0, {}, {}, { _, _ -> }, {}) },
            "detail-pending" to { TransactionDetailContent(waiting, {}, { _, _ -> }, { _, _ -> }, {}, {}) },
            "detail-done" to { TransactionDetailContent(done, {}, { _, _ -> }, { _, _ -> }, {}, {}) },
            "sheet" to { SidiyaBackground { ClassifyContent(waiting, { _, _ -> }, {}) } },
            "add" to { AddTransactionContent(categories, listOf(BANKILY to "Bankily", MASRVI to "Masrvi"), null, {}, {}) },
            "summary" to { UnderBar(Tab.SUMMARY) { SummaryContent(summary, { _, _ -> }, {}, {}, {}) } },
            "categories" to { CategoriesContent(categories, {}, {}, { _, _ -> }, {}) },
            "category-edit" to { SidiyaBackground { CategoryEditor(food, {}, {}) } },
            "sources" to { SourcesContent(SourcesState(apps, setOf(BANKILY, SMS), false), {}, {}, { _, _ -> }) },
            "senders" to { SendersContent(SendersState(listOf("Bankily"), listOf("BMCI", "Mauritel"), false), {}, {}, {}, {}) },
            "log" to { CaptureLogContent(raws, sources.associate { it.packageName to it.label }, {}, {}, {}, {}, {}) },
            "settings" to { UnderBar(Tab.SETTINGS) { SettingsContent(Settings(quietOn = true), 3, SettingsActions()) } },
            "backup" to { BackupContent(BackupState(fileChosen = true, preview = BackupRepository.Preview(t.now, 120, 3, 1, 2)), {}, { _, _ -> }, {}, {}, {}) },
            "setup" to { SetupContent(SetupState(access = false, notifications = true, apps = 2, battery = false, autostart = false), null, SetupActions()) },
            "welcome" to { WelcomeScreen {} },
        )
    }

    // ---- behavior

    private fun detailOf(text: String) = runBlocking {
        val id = t.notify(text).single()
        val categories = t.db.categoryDao().active()
        TransactionState(t.tx.item(id)!!, categories.filter { it.kind != CategoryKind.INCOME }, emptySet(), null, emptyList(), categories.associateBy { it.id })
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `what was typed is saved by the tap on a category`() {
        val state = detailOf("تم دفع 2500 MRU إلى 22000000")
        var saved: Pair<Long, Draft>? = null
        rule.setContent { SidiyaTheme { TransactionDetailContent(state, {}, { c, d -> saved = c to d }, { _, _ -> }, {}, {}) } }
        rule.onNode(hasSetTextAction() and hasText("Amount", substring = true)).performTextReplacement("2600,50")
        rule.onNode(hasSetTextAction() and hasText("Note", substring = true)).performScrollTo().performTextInput("bread")
        rule.onNodeWithText("Groceries").performScrollTo().performClick()
        assertEquals("bread", saved!!.second.note)
        assertEquals(260_050L, saved!!.second.amountMinor)
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `leaving with unsaved edits asks first`() {
        val state = detailOf("تم دفع 2500 MRU إلى 22000000")
        var closed = 0
        var saved: Draft? = null
        rule.setContent { SidiyaTheme { TransactionDetailContent(state, { closed++ }, { _, _ -> }, { d, done -> saved = d; done() }, {}, {}) } }
        rule.onNode(hasSetTextAction() and hasText("Amount", substring = true)).performTextReplacement("99")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Unsaved changes").assertIsDisplayed()
        assertEquals(0, closed)
        rule.onNodeWithText("Save").performClick()
        assertEquals(9_900L, saved!!.amountMinor)
        assertEquals(1, closed)
    }

    @Test @Config(qualifiers = "ar-rMR-ldrtl-w412dp-h1000dp-xhdpi")
    fun `the clock and the calendar write digits and months as the app does`() {
        var arabic by mutableStateOf(false)
        var calendar by mutableStateOf(false)
        rule.setContent {
            key(arabic, calendar) {
                SidiyaTheme(MoneyStyle(arabicDigits = arabic)) { if (calendar) DateChips(LocalDate.of(2026, 1, 7)) {} else MinutePicker(true, "", 21 * 60, {}, {}) }
            }
        }
        fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size
        assertTrue(count("21") > 0 && count("٢١") == 0)
        calendar = true
        rule.onNodeWithText("7 يناير", substring = true).performClick()
        assertTrue(count("الأربعاء، 7 يناير") > 0 && count("يناير 2026") > 0)
        arabic = true
        rule.onNodeWithText("٧ يناير", substring = true).performClick()
        assertTrue(count("الأربعاء، ٧ يناير") > 0 && count("يناير ٢٠٢٦") > 0)
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `a notification reads from its own side`() {
        val texts = listOf("تم دفع 2500 MRU إلى 22334455 رصيدك 14300 MRU" to ResolvedTextDirection.Rtl, "You paid 2500 MRU to أحمد" to ResolvedTextDirection.Ltr)
        rule.setContent { SidiyaTheme { Column { texts.forEach { AsWritten(it.first) } } } }
        for ((text, side) in texts) {
            val laidOut = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laidOut) }
            assertEquals(side, laidOut.single().getParagraphDirection(0))
        }
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `a day is picked from the calendar, but none to come`() {
        val today = LocalDate.now()
        var day by mutableStateOf(today)
        rule.setContent { SidiyaTheme { DateChips(day) { day = it } } }
        rule.onNodeWithText("Pick a date…").performClick()
        if (today.dayOfMonth < today.lengthOfMonth()) rule.onNode(hasContentDescription(name(today.plusDays(1)))).assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous month").performClick()
        val picked = today.minusMonths(1).withDayOfMonth(5)
        rule.onNode(hasContentDescription(name(picked))).performClick()
        assertEquals("not before it is confirmed", today, day)
        rule.onNodeWithText("OK").performClick()
        assertEquals(picked, day)
    }

    private fun name(day: LocalDate) = Format(rule.activity.resources).weekday(day)

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `a payment without an amount asks for it`() {
        val state = detailOf("تم الدفع بنجاح إلى 22000000")
        var saved = 0
        rule.setContent { SidiyaTheme { TransactionDetailContent(state, {}, { _, _ -> saved++ }, { _, _ -> }, {}, {}) } }
        rule.onNodeWithText("Groceries").performScrollTo().performClick()
        rule.onNodeWithText("Type the amount first, then pick a category.").performScrollTo().assertIsDisplayed()
        assertEquals(0, saved)
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `adding a payment keeps cash, amount and direction`() {
        val categories = runBlocking { t.db.categoryDao().active() }
        val saved = mutableListOf<NewTransaction>()
        rule.setContent { SidiyaTheme { AddTransactionContent(categories, listOf(BANKILY to "Bankily"), null, {}, { saved += it }) } }
        rule.onNodeWithText("Income").performClick()
        rule.onNodeWithTag("amount").performTextInput("1.500")
        rule.onNodeWithText("Bankily").performClick()
        rule.onNodeWithText("Salary & work").performScrollTo().performClick()
        rule.onNodeWithText("Yesterday").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        val tx = saved.single()
        assertEquals(listOf(BANKILY, 150_000L, Direction.IN), listOf(tx.account, tx.amountMinor, tx.direction))
        assertEquals(LocalDate.now().minusDays(1), java.time.Instant.ofEpochMilli(tx.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
    }

    @Test @Config(qualifiers = "en-w412dp-h1000dp-xhdpi")
    fun `several payments are sorted together`() {
        val review = runBlocking {
            t.notify("تم دفع 2500 MRU إلى 22000000")
            t.notify("تم دفع 900 MRU إلى 33000000", at = t.now + 1)
            val categories = t.db.categoryDao().active()
            ReviewState(t.tx.observePendingItems().first().map { ReviewItem(it, t.engine.suggest(it.tx, categories)) }, categories)
        }
        var result: Pair<Collection<Long>, Long>? = null
        rule.setContent { SidiyaTheme { ReviewContent(review, 0, {}, {}, { ids, c -> result = ids to c }, {}) } }
        rule.onNodeWithText("Select").performClick()
        rule.onNodeWithText("Select all").performClick()
        rule.onNodeWithText("Sort all as…").performClick()
        rule.onNodeWithText("Health").performClick()
        assertEquals(2, result!!.first.size)
        assertEquals(runBlocking { t.category("health").id }, result!!.second)
        assertEquals(TxStatus.PENDING, review.items.first().item.tx.status)
    }
}
