package app.sidiya.ui.stage

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * One of the main screens. They stand side by side all the time, and only the camera moves: a screen that had to be put up
 * first would hold it up. So each stays when it is left, out of sight and at rest. What one did there is over then, and in the
 * next quiet moment it is put up anew: one finds it as if one came for the first time, and at once.
 */
@Stable
class MainScreen internal constructor(private val stage: Stage, private val times: MutableIntState) {
    internal val shot = Shot(stage, main = true)

    /** How often it was put up. */
    internal val time get() = times.intValue

    /** It stands, seen or not. */
    internal var up by mutableStateOf(false)
        private set
    private var over by mutableStateOf(false)
    private var old = false

    /** Nobody is there, and it is not yet or no longer as one should find it. */
    internal val due get() = shot.take == null && (!up || over)

    /** The place in the navigation that shows it, or did last. */
    val id: String? get() = shot.id

    /** What one was sent here to see, if anything. */
    var wish by mutableStateOf<String?>(null)
        private set

    internal fun putUp() {
        if (up) times.intValue++
        up = true
        over = false
        old = false
        wish = null
        shot.met = false
    }

    /** It comes into view. Who only passes by again soon finds it as it was; who is sent there for something finds it new. */
    internal fun begin(take: Take, wish: String?) {
        if (!up || old || wish != null && shot.met && take.id != shot.id) putUp()
        if (wish != null) this.wish = wish
        over = false
        shot.met = true
        shot.begin(take)
    }

    /** One went away from the place [id], and not only a step further. */
    internal fun left(id: String) {
        if (id == shot.id) over = true
    }

    /** It is out of date, unless one is there or will come back to it. */
    fun expire() {
        if (!up || shot.met && !over) return
        over = true
        old = true
    }
}

@Composable
fun rememberMainScreen(stage: Stage, first: Boolean): MainScreen {
    val times = rememberSaveable { mutableIntStateOf(0) }
    return remember(stage) { MainScreen(stage, times).apply { if (first) putUp() } }
}

/**
 * A main screen comes into view or leaves it. This is all there is of it in the navigation: the screen itself [Stands]
 * beneath. [wish] is what is to be seen there, if something else than the bar leads there.
 */
@Composable
fun AnimatedVisibilityScope.InFront(stage: Stage, screen: MainScreen, id: String, wish: String? = null) {
    val take = rememberTake(stage, id)
    val place = LocalLifecycleOwner.current
    DisposableEffect(screen, take) {
        if (id != screen.id) {
            place.lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) = screen.left(id)
            })
        }
        screen.begin(take, wish)
        onDispose { screen.shot.end(take) }
    }
    Spacer(Modifier.fillMaxSize())
}

/** The place of a main [screen] on the stage. Out of sight it neither answers nor speaks, and reads nothing. */
@Composable
fun Stands(screen: MainScreen, content: @Composable () -> Unit) {
    if (!screen.up) return
    val shot = screen.shot
    val front = shot.take != null
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val focus = LocalFocusManager.current
    var was by remember { mutableStateOf(false) }
    LaunchedEffect(shot.inFront) {
        if (was && !shot.inFront) focus.clearFocus()
        was = shot.inFront
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            framed(shot, rtl)
            // Not only unseen: nothing there may be hit by a finger.
            if (shot.take == null) translationX = size.width * 2
        }.leaving(!shot.inFront).then(if (front) Modifier else Modifier.clearAndSetSemantics { }).onPlaced { shot.space = it }
            // Nor may the keys of a keyboard lead there.
            .focusProperties { onEnter = { if (!shot.inFront) cancelFocusChange() } }.focusGroup(),
    ) {
        key(screen.time) {
            // Just put up, it reads what it shows; then it waits.
            var read by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(1_000)
                read = true
            }
            CompositionLocalProvider(
                LocalShot provides shot,
                LocalLifecycleOwner provides rememberLifecycleOwner(if (front) Lifecycle.State.RESUMED else if (read) Lifecycle.State.CREATED else Lifecycle.State.STARTED),
                LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
                content = content,
            )
        }
    }
}

/**
 * Puts up what does not stand yet or was left, one after the other. That holds up the app for a moment, so it is done when
 * nobody would notice: nothing moves, no finger is down and nobody types.
 */
@Composable
fun KeepReady(stage: Stage, screens: Collection<MainScreen>) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(stage, lifecycle) {
        // What a finger does in a window of its own is not seen here.
        fun next() = if (stage.whole && stage.windows == 0 && keyboard.getBottom(density) == 0 && screens.any { it.up }) screens.firstOrNull { it.due } else null
        // What was put up while the app is away would all have to be drawn on the way back to it.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                snapshotFlow { next() }.filterNotNull().first()
                stage.quiet { Recomposer.runningRecomposers.value.any { it.hasPendingWork } }
                next()?.putUp()
            }
        }
    }
}
