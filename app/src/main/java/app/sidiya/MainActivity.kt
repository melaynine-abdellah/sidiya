package app.sidiya

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigationevent.NavigationEventTransitionState
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.ui.backup.BackupScreen
import app.sidiya.ui.capturelog.CaptureLogScreen
import app.sidiya.ui.categories.CategoriesScreen
import app.sidiya.ui.components.Tab
import app.sidiya.ui.components.TabBar
import app.sidiya.ui.components.night
import app.sidiya.ui.format.AppLanguage
import app.sidiya.ui.format.MoneyStyle
import app.sidiya.ui.home.HomeScreen
import app.sidiya.ui.onboarding.SetupScreen
import app.sidiya.ui.onboarding.WelcomeScreen
import app.sidiya.ui.review.ReviewScreen
import app.sidiya.ui.settings.SettingsScreen
import app.sidiya.ui.sources.SendersScreen
import app.sidiya.ui.sources.SourcesScreen
import app.sidiya.ui.stage.Focus
import app.sidiya.ui.stage.InFront
import app.sidiya.ui.stage.KeepReady
import app.sidiya.ui.stage.LocalStage
import app.sidiya.ui.stage.OnStage
import app.sidiya.ui.stage.Opening
import app.sidiya.ui.stage.Stage
import app.sidiya.ui.stage.Stands
import app.sidiya.ui.stage.rememberMainScreen
import app.sidiya.ui.summary.SummaryScreen
import app.sidiya.ui.theme.SidiyaTheme
import app.sidiya.ui.theme.today
import app.sidiya.ui.three.KeepWaves
import app.sidiya.ui.transaction.AddTransactionScreen
import app.sidiya.ui.transaction.TransactionDetailScreen
import app.sidiya.ui.transaction.TransactionsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var prefs: AppPrefs

    /** Where a notification wants to go; null once done. */
    private var target by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Dark screens: light status and navigation bar icons.
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        // The opening shot begins with the same logo in the same place, so the system's picture goes without a trace.
        var ready = false
        val latest = System.nanoTime() + 1_500_000_000
        splash.setKeepOnScreenCondition { !ready && System.nanoTime() < latest }
        splash.setOnExitAnimationListener { it.remove() }
        // After a rotation or a language change the navigation restores itself.
        if (savedInstanceState == null) target = intent.getStringExtra(TARGET)
        val opening = savedInstanceState == null && target == null
        setContent {
            val settings by prefs.state.collectAsState()
            SidiyaTheme(settings?.money ?: MoneyStyle()) {
                val s = settings ?: return@SidiyaTheme
                if (!opening) SideEffect { ready = true }
                SidiyaNavHost(s.onboarded, opening, target, onReady = { ready = true }) { target = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(TARGET)?.let { target = it }
    }

    companion object {
        const val HOME = "home"
        const val REVIEW = "review"
        private const val TARGET = "target"

        /** For notifications. */
        fun open(context: Context, target: String): PendingIntent = PendingIntent.getActivity(
            context, target.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(TARGET, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

private object Routes {
    const val WELCOME = "welcome"
    const val SETUP = "setup"
    const val CHECK = "check"
    const val HOME = MainActivity.HOME
    const val TRANSACTIONS = "transactions"
    const val REVIEW = MainActivity.REVIEW
    const val SOURCES = "sources"
    const val SENDERS = "senders"
    const val CAPTURE_LOG = "capture_log"
    const val SETTINGS = "settings"
    const val SUMMARY = "summary"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
}

/**
 * Only the screen in front may navigate. While it leaves it could still be tapped, and a double tap would open a screen
 * twice, or go back twice and leave nothing on screen.
 */
private class Navigator(private val nav: NavHostController, private val stage: Stage, /** The place of the screen in the navigation. */ private val from: () -> String?) {
    private val inFront get() = nav.currentBackStackEntry?.id == from()

    fun open(route: String) {
        if (!inFront) return
        nav.navigate(route) { launchSingleTop = true }
        nav.currentBackStackEntry?.let { stage.opened(it.id) }
    }

    fun replaceAll(route: String) {
        if (inFront) nav.navigate(route) { popUpTo(nav.graph.id) { inclusive = true } }
    }

    /** Also called when saving finishes, perhaps while the user is in another app: then only this entry leaves. */
    fun back() {
        if (inFront) nav.popBackStack()
    }
}

/** Which of the main screens it is, if any. The payments of one category are a step deeper than that. */
private val NavBackStackEntry.tab: Tab?
    get() = when (destination.route?.substringBefore('?')) {
        Routes.HOME -> Tab.HOME
        Routes.TRANSACTIONS -> if (deeper) null else Tab.PAYMENTS
        Routes.SUMMARY -> Tab.SUMMARY
        Routes.SETTINGS -> Tab.SETTINGS
        else -> null
    }

private val NavBackStackEntry.deeper get() = (arguments?.getLong("category") ?: 0L) > 0

/** The main screens replace one another: back from any of them leads home. */
private fun NavHostController.show(tab: Tab) {
    if (currentBackStackEntry?.tab == null) return // something has just opened over them
    val route = when (tab) {
        Tab.HOME -> { popBackStack(Routes.HOME, inclusive = false); return }
        Tab.PAYMENTS -> Routes.TRANSACTIONS
        Tab.SUMMARY -> Routes.SUMMARY
        Tab.SETTINGS -> Routes.SETTINGS
    }
    navigate(route) { popUpTo(Routes.HOME); launchSingleTop = true }
}

@Composable
private fun SidiyaNavHost(onboarded: Boolean, withOpening: Boolean, target: String?, onReady: () -> Unit, onTargetDone: () -> Unit) {
    val nav = rememberNavController()
    var opening by rememberSaveable { mutableStateOf(withOpening) }
    val activity = LocalActivity.current as? ComponentActivity
    val stage = remember { Stage(opening) { (activity?.navigationEventDispatcher?.transitionState?.value as? NavigationEventTransitionState.InProgress)?.latestEvent?.progress } }
    val first = remember { if (onboarded) Routes.HOME else Routes.WELCOME }
    val tab = nav.currentBackStackEntryAsState().value?.tab
    val screens = Tab.entries.map { rememberMainScreen(stage, first = it == Tab.HOME && first == Routes.HOME) }
    val mains = remember(stage) { Tab.entries.zip(screens).toMap() } // always the same, or the navigation would build its graph anew
    KeepReady(stage, mains.values)
    KeepWaves()
    DisposableEffect(today()) { onDispose { mains.values.forEach { it.expire() } } } // when that day is over
    // The light hangs elsewhere before each main screen, so that one sees the camera pass it.
    var seen by remember { mutableStateOf(Tab.HOME) }
    if (tab != null) seen = tab
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lamp = animateFloatAsState((0.36f + 0.13f * seen.ordinal).let { if (rtl) 1 - it else it }, tween(700, easing = FastOutSlowInEasing), label = "lamp")
    val back = animateFloatAsState(if (stage.windows > 0) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "back")

    // What the stage lambdas return keeps both screens there until the shot is over; the shot itself is OnStage's.
    fun AnimatedContentTransitionScope<NavBackStackEntry>.cut(back: Boolean) {
        val from = initialState.tab
        val to = targetState.tab
        val pan = when {
            from != null && to != null -> if (to > from) 1 else -1
            // A main screen has no ground to cover another one with.
            to != null && !back -> 1
            else -> 0
        }
        stage.cut(initialState.id, targetState.id, back, pan)
    }
    CompositionLocalProvider(LocalStage provides stage) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).graphicsLayer {
                val b = back.value
                if (b <= 0f) return@graphicsLayer
                scaleX = 1 - 0.07f * b
                scaleY = scaleX
                shape = RoundedCornerShape(30.dp * b)
                clip = true
                compositingStrategy = CompositingStrategy.Offscreen
            }.night { lamp.value }.pointerInput(stage) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        stage.fingers++
                    }
                }
            },
        ) {
            // Behind the first shot there is nothing to see yet, and so nothing to draw.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (opening && first == Routes.HOME && stage.drawnBack.value <= 0f && !stage.rehearsing) 0f else 1f }) {
                mains.forEach { (tab, screen) ->
                    Stands(screen) {
                        val go = remember(screen) { Navigator(nav, stage) { screen.id } }
                        when (tab) {
                            Tab.HOME -> HomeScreen(
                                onOpenTransaction = { go.open("tx/$it") },
                                onOpenAll = { go.open("${Routes.TRANSACTIONS}?account=${it.orEmpty()}") },
                                onOpenReview = { go.open(Routes.REVIEW) },
                                onAdd = { account, income -> go.open("add?account=${account.orEmpty()}&income=$income") },
                                onChooseApps = { go.open(Routes.SOURCES) },
                                onSenders = { go.open(Routes.SENDERS) },
                            )
                            Tab.PAYMENTS -> TransactionsScreen(deeper = false, onBack = go::back, onOpen = { go.open("tx/$it") }, account = screen.wish)
                            Tab.SUMMARY -> SummaryScreen(
                                onOpenCategory = { month, id -> go.open("${Routes.TRANSACTIONS}?month=$month&category=$id") }, onOpenReview = { go.open(Routes.REVIEW) },
                            )
                            Tab.SETTINGS -> SettingsScreen(
                                onSources = { go.open(Routes.SOURCES) }, onSenders = { go.open(Routes.SENDERS) }, onSetup = { go.open(Routes.CHECK) },
                                onCaptureLog = { go.open(Routes.CAPTURE_LOG) }, onCategories = { go.open(Routes.CATEGORIES) }, onBackup = { go.open(Routes.BACKUP) },
                            )
                        }
                    }
                }
                NavHost(
                    nav, startDestination = first, modifier = Modifier.fillMaxSize(),
                    enterTransition = { cut(back = false); EnterTransition.None },
                    exitTransition = { cut(back = false); ExitTransition.KeepUntilTransitionsFinished },
                    popEnterTransition = { cut(back = true); EnterTransition.None },
                    popExitTransition = { cut(back = true); ExitTransition.KeepUntilTransitionsFinished },
                    predictivePopEnterTransition = { cut(back = true); EnterTransition.None },
                    predictivePopExitTransition = { cut(back = true); ExitTransition.KeepUntilTransitionsFinished },
                ) {
                    fun screen(route: String, focus: Focus = Focus.TOP, arguments: List<NamedNavArgument> = emptyList(), content: @Composable (Navigator, NavBackStackEntry) -> Unit) =
                        composable(route, arguments) { entry ->
                            OnStage(stage, entry.id, focus) { content(remember(entry) { Navigator(nav, stage) { entry.id } }, entry) }
                        }
                    fun main(tab: Tab, route: String) = composable(route) { entry -> InFront(stage, mains.getValue(tab), entry.id) }

                    main(Tab.HOME, Routes.HOME)
                    main(Tab.SUMMARY, Routes.SUMMARY)
                    main(Tab.SETTINGS, Routes.SETTINGS)
                    composable(
                        "${Routes.TRANSACTIONS}?account={account}&month={month}&category={category}",
                        listOf(
                            navArgument("account") { type = NavType.StringType; defaultValue = "" },
                            navArgument("month") { type = NavType.StringType; defaultValue = "" },
                            navArgument("category") { type = NavType.LongType; defaultValue = 0L },
                        ),
                    ) { entry ->
                        if (entry.tab != null) {
                            InFront(stage, mains.getValue(Tab.PAYMENTS), entry.id, wish = entry.arguments?.getString("account")?.takeIf { it.isNotEmpty() })
                        } else OnStage(stage, entry.id) {
                            val go = remember(entry) { Navigator(nav, stage) { entry.id } }
                            TransactionsScreen(deeper = true, onBack = go::back, onOpen = { go.open("tx/$it") })
                        }
                    }
                    screen(Routes.WELCOME) { go, _ -> WelcomeScreen(onStart = { go.open(Routes.SETUP) }) }
                    screen(Routes.SETUP) { go, _ -> SetupScreen(onChooseApps = { go.open(Routes.SOURCES) }, onDone = { go.replaceAll(Routes.HOME) }, onBack = null) }
                    screen(Routes.CHECK) { go, _ -> SetupScreen(onChooseApps = { go.open(Routes.SOURCES) }, onDone = {}, onBack = go::back) }
                    screen(Routes.REVIEW) { go, _ -> ReviewScreen(onBack = go::back, onOpen = { go.open("tx/$it") }) }
                    screen("tx/{id}", Focus.CARD, listOf(navArgument("id") { type = NavType.LongType })) { go, _ -> TransactionDetailScreen(onClose = go::back) }
                    screen(
                        "add?account={account}&income={income}",
                        arguments = listOf(navArgument("account") { type = NavType.StringType; defaultValue = "" }, navArgument("income") { type = NavType.BoolType; defaultValue = false }),
                    ) { go, entry ->
                        AddTransactionScreen(
                            initialAccount = entry.arguments?.getString("account")?.takeIf { it.isNotEmpty() }, income = entry.arguments?.getBoolean("income") == true, onClose = go::back,
                        )
                    }
                    screen(Routes.SOURCES) { go, _ -> SourcesScreen(onBack = go::back, onSenders = { go.open(Routes.SENDERS) }) }
                    screen(Routes.SENDERS) { go, _ -> SendersScreen(onBack = go::back, onSources = { go.open(Routes.SOURCES) }) }
                    screen(Routes.CAPTURE_LOG) { go, _ -> CaptureLogScreen(onBack = go::back, onOpen = { go.open("tx/$it") }) }
                    screen(Routes.CATEGORIES) { go, _ -> CategoriesScreen(onBack = go::back) }
                    screen(Routes.BACKUP) { go, _ -> BackupScreen(onBack = go::back) }
                }
            }
            TabBar(tab.takeIf { stage.near }, early = tab != null && stage.built, nav::show)
            if (opening) Opening(stage, withCard = first == Routes.HOME, onReady) { opening = false }
        }
    }
    LaunchedEffect(opening) { if (!opening) stage.told.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        if (onboarded) {
            // Back from there leads home, whatever was open before. Any app may ask for a screen, also for one there is not.
            nav.popBackStack(Routes.HOME, inclusive = false)
            if (nav.currentBackStackEntry?.tab != Tab.HOME) nav.navigate(Routes.HOME) { popUpTo(nav.graph.id) { inclusive = true } }
            if (target != Routes.HOME && nav.graph.findNode(target) != null) nav.navigate(target)
        }
        onTargetDone()
    }
}
