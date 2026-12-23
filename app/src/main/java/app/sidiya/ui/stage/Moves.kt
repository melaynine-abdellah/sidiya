package app.sidiya.ui.stage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import java.time.YearMonth
import kotlinx.coroutines.flow.first

private val Unfolding: EnterTransition = expandVertically(tween(340, easing = Settle), Alignment.Top) + fadeIn(tween(220, delayMillis = 100))
private val Folding: ExitTransition = shrinkVertically(tween(260, easing = FastOutSlowInEasing), Alignment.Top) + fadeOut(tween(120))

/** What comes or goes in the middle of a screen: the rest moves aside for it and does not jump. */
@Composable
fun Unfold(open: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(open, modifier, Unfolding, Folding) { content() }
}

/** The same as a part of a larger change. */
@Composable
fun <T> Transition<T>.Unfold(open: (T) -> Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(open, enter = Unfolding, exit = Folding) { content() }
}

/** One thing gives way to another of a different size. */
@Composable
fun <T> Turning(to: T, content: @Composable (T) -> Unit) {
    AnimatedContent(
        to, contentAlignment = Alignment.TopStart, label = "turning",
        transitionSpec = {
            fadeIn(tween(240, delayMillis = 100)) togetherWith fadeOut(tween(100)) using SizeTransform(clip = false) { _, _ -> tween(340, easing = Settle) }
        },
    ) { content(it) }
}

/** Months lie side by side, the next one where reading goes. */
@Composable
fun SideBySide(month: YearMonth, modifier: Modifier = Modifier, content: @Composable (YearMonth) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        month, modifier, contentAlignment = Alignment.Center, label = "month",
        transitionSpec = {
            val side = if (targetState > initialState != rtl) 1 else -1
            slideInHorizontally(tween(340, easing = Settle)) { side * it / 3 } + fadeIn(tween(220, delayMillis = 60)) togetherWith
                slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -side * it / 3 } + fadeOut(tween(120))
        },
    ) { content(it) }
}

/** A row of a list comes when the one that stood in its place has gone, and moves aside for a new one unless it is [still]. */
fun LazyItemScope.moving(still: Boolean = false): Modifier = Modifier.animateItem(
    fadeInSpec = tween(240, delayMillis = 120), fadeOutSpec = tween(120),
    placementSpec = if (still) null else spring(0.9f, 380f, IntOffset.VisibilityThreshold),
)

/**
 * An amount that counts to its new value when it changes, and to its first one from [start]. Until it is [ready] it stays
 * what it was.
 */
@Composable
fun Rolling(amount: Long, start: Long = amount, ready: () -> Boolean = { true }, content: @Composable (Long) -> Unit) {
    var from by rememberSaveable { mutableLongStateOf(start) }
    var to by rememberSaveable { mutableLongStateOf(start) }
    val part = remember { Animatable(1f) }
    // Whole ouguiyas on the way: cents would only flicker.
    fun now() = if (part.value >= 1f) to else (from + ((to - from) * part.value.toDouble()).toLong()) / 100 * 100
    val go by rememberUpdatedState(ready)
    val shot = LocalShot.current
    LaunchedEffect(amount) {
        shot.untilMet()
        snapshotFlow { go() }.first { it }
        if (amount == to) return@LaunchedEffect
        from = now()
        to = amount
        part.snapTo(0f)
        part.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    content(now())
}
