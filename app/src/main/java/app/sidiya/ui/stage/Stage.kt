package app.sidiya.ui.stage

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import app.sidiya.ui.theme.SidiyaColors
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Directs the shots between the screens. One rule holds for all of them: what opens comes out of what was touched, and goes
 * back into it. The main screens stand side by side instead, and the camera pans from one to the other.
 */
@Stable
class Stage(opening: Boolean = false, /** How far a finger has gone that draws the screen away to go back, from 0 to 1. */ private val finger: () -> Float? = { null }) {
    private var touch = Rect.Zero
    private var touchedAt = 0L

    /** What each screen came out of. */
    private val origins = HashMap<String, Rect>()
    private val places = mutableStateMapOf<String, Place>()

    /** How many sheets and dialogs are open: the screens stand back behind them. */
    var windows by mutableIntStateOf(0)

    /** Counts whatever a finger does, wherever it is. */
    var fingers = 0

    /** Waits until no finger has done anything for a while, and nothing [moves] any more. */
    internal suspend fun quiet(moves: () -> Boolean) {
        do {
            val before = fingers
            delay(700)
        } while (fingers != before || moves())
    }

    /** What the opening shot ends on: the logo of the first screen, and the card its waves become if it has one. */
    internal var mark by mutableStateOf<LayoutCoordinates?>(null)
    var card by mutableStateOf<LayoutCoordinates?>(null)

    /** The opening shot: from 0, close to the waves, to 1, when the camera has drawn back and the first screen is whole. */
    val drawnBack = Animatable(if (opening) 0f else 1f)

    /** Marks in that shot, for all that need not follow every step of it. Nothing of the first screen is seen yet, but it is drawn once. */
    internal var rehearsing by mutableStateOf(false)

    /** Nothing moves yet: the time to put up what will be needed. */
    internal var built by mutableStateOf(!opening)

    /** The first screen is so near that its bar rises. */
    internal var near by mutableStateOf(!opening)

    /** The camera rests, and the card has its waves to itself. */
    internal var whole by mutableStateOf(!opening)

    /** From 0 to 1 once the camera rests: what the first card says appears only then. */
    val told = Animatable(if (opening) 0f else 1f)

    /** Whatever is pressed says where it is, just before it acts. */
    fun touched(bounds: Rect) {
        touch = bounds
        touchedAt = SystemClock.uptimeMillis()
    }

    /** What the finger has pressed just now, if anything. */
    fun touch(): Rect? = touch.takeIf { !it.isEmpty && SystemClock.uptimeMillis() - touchedAt < 300 }

    /** The screen [id] has been opened by what was just pressed. */
    fun opened(id: String) {
        touch()?.let { origins[id] = it }
    }

    /** From the screen [from] to [to]. [pan] is the side the new one stands at, or 0 if one lies over the other. */
    fun cut(from: String, to: String, back: Boolean, pan: Int = 0) {
        if (from == to) return
        drawn = 0f
        if (pan != 0) {
            places[to] = Place.Beside(pan)
            places[from] = Place.Beside(-pan)
        } else {
            val over = if (back) from else to
            places[over] = Place.Inside(origins[over], back)
            places[if (back) to else from] = Place.Under(origins[over], back)
        }
    }

    internal fun placeOf(id: String): Place? = places[id]

    /** Where the way back was when the finger let go, and how much of it was seen by then. */
    private var drawn = 0f
    private var followed = 0f

    /**
     * How much is seen of a shot that has come to [way], from 0 to 1. A finger draws a screen away only a little, so that one can still
     * change one's mind. Once it is lifted the rest follows, or the little is taken back.
     */
    internal fun seen(way: Float): Float {
        finger()?.let {
            drawn = way
            followed = 0.3f * (1 - (1 - it) * (1 - it))
            return followed
        }
        return when {
            drawn <= 0f || drawn >= 1f -> way
            way < drawn -> followed * way / drawn
            else -> followed + (1 - followed) * (way - drawn) / (1 - drawn)
        }
    }
}

/** Where a screen is while it is not in front. */
internal sealed interface Place {
    val timing: FiniteAnimationSpec<Float>

    /** Within what was touched to open it. */
    data class Inside(val from: Rect?, val back: Boolean) : Place {
        override val timing get() = if (back) Closing else Opening
    }

    /** Beneath the one that opened. */
    data class Under(val from: Rect?, val back: Boolean) : Place {
        override val timing get() = if (back) Closing else Opening
    }

    /** At one side of the other main screen: 1 where reading goes, -1 where it comes from. */
    data class Beside(val side: Int) : Place {
        override val timing get() = Pan
    }
}

/** It sets off gently and takes its time to settle. */
internal val Settle = CubicBezierEasing(0.28f, 0f, 0.08f, 1f)

/** It waits a moment, in which the new screen reads what it shows: a hitch then goes unseen. */
private val Opening = tween<Float>(480, delayMillis = 60, easing = Settle)
private val Closing = tween<Float>(360, easing = FastOutSlowInEasing)
private val Pan = tween<Float>(420, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))

val LocalStage = staticCompositionLocalOf<Stage?> { null }

/** The part of an opening screen that lies over what was touched when it sets off. */
enum class Focus {
    /** Its title. */
    TOP,

    /** The card under the title: a row of a list becomes this card. */
    CARD;

    internal fun of(size: Size, inset: Float, density: Density): Rect = with(density) {
        when (this@Focus) {
            TOP -> Rect(0f, inset, size.width, inset + 72.dp.toPx())
            CARD -> Rect(20.dp.toPx(), inset + 76.dp.toPx(), size.width - 20.dp.toPx(), inset + 246.dp.toPx())
        }
    }
}

/** One stay of a screen in front, with its ways there and back: [part] goes from 0, away, to 1. [id] is its place in the navigation. */
internal class Take(val id: String, private val part: State<Float>, private val transition: Transition<EnterExitState>) {
    /** Where the way there begins, if the screen was still in view. */
    var from = 0f

    val coming get() = transition.targetState == EnterExitState.Visible
    val landed get() = part.value >= 1f

    fun here(stage: Stage): Float {
        val p = part.value
        return when {
            transition.currentState == transition.targetState -> p
            coming -> from + (1 - from) * stage.seen(p)
            else -> 1 - stage.seen(1 - p)
        }
    }
}

@Composable
internal fun AnimatedVisibilityScope.rememberTake(stage: Stage, id: String): Take {
    val part = transition.animateFloat({ stage.placeOf(id)?.timing ?: Opening }, "shot") { if (it == EnterExitState.Visible) 1f else 0f }
    return remember(stage, id) { Take(id, part, transition) }
}

/** What a screen can know of its own shot. */
@Stable
class Shot internal constructor(private val stage: Stage, /** One of the main screens. */ val main: Boolean, first: Take? = null) {
    /** Null while nothing is seen of it. */
    internal var take by mutableStateOf(first)
        private set
    internal var id by mutableStateOf(first?.id)
        private set

    /** Someone has come to it since it was put up. */
    internal var met by mutableStateOf(!main)

    /** From 0, away, to 1, in front. */
    val here: Float get() = take?.here(stage) ?: 0f

    /** The camera has come to rest on it. */
    val landed by derivedStateOf { take?.landed == true }

    /** It is in front, or on its way there. */
    val inFront: Boolean get() = take?.coming == true

    /** While nothing is seen of it, it stays where it went. */
    internal val place: Place? get() = id?.let(stage::placeOf) ?: if (main) Place.Beside(1) else null

    /** Its own coordinates, in which it neither moves nor grows. */
    internal var space: LayoutCoordinates? = null

    internal fun begin(next: Take) {
        if (take != null) next.from = here
        id = next.id
        take = next
    }

    internal fun end(last: Take) {
        if (take === last) take = null
    }
}

/** What plays once, when one comes to a screen, waits for this: a main screen stands there before anyone looks. */
suspend fun Shot?.untilMet() {
    if (this != null) snapshotFlow { met }.first { it }
}

val LocalShot = staticCompositionLocalOf<Shot?> { null }

/** One screen on the [stage] that opens over the others. While it comes or goes it is one picture that is only moved, so that nothing in it has to be drawn again. */
@Composable
fun AnimatedVisibilityScope.OnStage(stage: Stage, id: String, focus: Focus = Focus.TOP, content: @Composable () -> Unit) {
    val take = rememberTake(stage, id)
    val shot = remember(take) { Shot(stage, main = false, take) }
    val insets = WindowInsets.safeDrawing
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier.fillMaxSize().graphicsLayer { framed(shot, rtl) { focus.of(size, insets.getTop(this).toFloat(), this) } }
            // No finger reaches the main screen that stands beneath it.
            .pointerInput(Unit) { }.leaving(!take.coming).onPlaced { shot.space = it },
    ) {
        CompositionLocalProvider(LocalShot provides shot, content = content)
    }
    // The light that runs along its edge while it grows. By itself, so that the picture stays as it is.
    Box(Modifier.fillMaxSize().drawBehind {
        val p = shot.here
        val place = shot.place
        if (p >= 1f || p <= 0f || place !is Place.Inside) return@drawBehind
        edge(lerp(place.from ?: size.fallback(), Rect(Offset.Zero, size), p), corner(p, 22.dp.toPx()), smooth(p / FREE) * (1 - p * p))
    })
}

/** How a screen is seen while the camera is on its way. [focus] is the part of it that lies over what was touched. */
internal fun GraphicsLayerScope.framed(shot: Shot, rtl: Boolean, focus: GraphicsLayerScope.() -> Rect = { Rect(Offset.Zero, size) }) {
    val p = shot.here
    if (p >= 1f) return
    when (val place = shot.place) {
        is Place.Inside -> {
            val f = framing(place.from, focus(), size, p, corner(p, 22.dp.toPx()))
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = f.scale
            scaleY = f.scale
            translationX = f.shift.x
            translationY = f.shift.y
            shape = Window(f.window, f.radius)
            clip = true
            alpha = smooth((p - FREE) / 0.16f)
            compositingStrategy = CompositingStrategy.Offscreen
        }
        is Place.Under -> {
            val at = place.from?.center ?: size.center
            transformOrigin = TransformOrigin(at.x / size.width, at.y / size.height)
            scaleX = 1f + 0.07f * (1 - p)
            scaleY = scaleX
            alpha = 1f - 0.65f * (1 - p)
            compositingStrategy = CompositingStrategy.Offscreen
        }
        is Place.Beside -> {
            translationX = place.side * (if (rtl) -1 else 1) * (1 - p) * size.width * 0.09f
            alpha = smooth((p - 0.20f) / 0.65f)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        null -> alpha = smooth(p)
    }
}

/** The light along the edge of what is growing. */
internal fun DrawScope.edge(box: Rect, radius: Float, strength: Float) {
    val line = 1.5.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(SidiyaColors.EmberLight, Color.White.copy(alpha = 0.18f)), box.top, box.bottom),
        box.topLeft + Offset(line / 2, line / 2), Size(box.width - line, box.height - line), CornerRadius(radius), alpha = strength, style = Stroke(line),
    )
}

/** Who leaves no longer answers: a second tap would do something the user cannot see any more. */
internal fun Modifier.leaving(yes: Boolean) = if (!yes) this else pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** How a growing screen is seen: enlarged by [scale] and moved by [shift], and of it only [window]. */
internal class Framing(val scale: Float, val shift: Offset, val window: Rect, val radius: Float)

/**
 * [focus] lies over [from] at first; at [p] = 1 the screen, or window, is itself. Without a place to come from it only comes
 * nearer. [radius] is that of its corners as they are seen.
 */
internal fun framing(from: Rect?, focus: Rect, size: Size, p: Float, radius: Float): Framing {
    val full = Rect(Offset.Zero, size)
    val start = from ?: size.fallback()
    val under = if (from == null) full else focus
    val small = start.width / under.width
    val scale = lerp(small, 1f, p)
    val shift = lerp(start.topLeft - under.topLeft * small, Offset.Zero, p)
    val box = lerp(start, full, p)
    return Framing(scale, shift, Rect((box.topLeft - shift) / scale, box.size / scale), radius / scale)
}

private fun Size.fallback() = Rect(Offset(width * 0.06f, height * 0.06f), this * 0.88f)

/** Round until just before the edges of the screen are reached. */
private fun corner(p: Float, full: Float): Float {
    val p4 = p * p * p * p
    return full * (1 - p4 * p4)
}

internal class Window(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius.coerceIn(0f, rect.minDimension / 2))))
}

internal fun smooth(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** For so much of the way what was touched gives up its content; only then the screen that comes out of it shows its own. */
private const val FREE = 0.06f

/**
 * For the parts of a main screen. When the camera passes from one to the other, what is lower moves further, as near things
 * do; when it draws back at the opening they close in from around the card. While they move each is one picture, so that
 * nothing has to be drawn again.
 */
@Composable
fun Modifier.depth(): Modifier {
    val shot = LocalShot.current ?: return this
    val stage = LocalStage.current ?: return this
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val at = remember { Anchor() }
    return onPlaced(at::placed).graphicsLayer {
        val place = shot.place
        val away = 1 - shot.here
        val near = 1 - stage.drawnBack.value
        if (away <= 0f && near <= 0f) return@graphicsLayer at.forget()
        val space = shot.space?.takeIf { it.isAttached } ?: return@graphicsLayer
        val y = at.top(space)
        if (y.isNaN()) return@graphicsLayer
        val tall = space.size.height.toFloat()
        if (away > 0f && place is Place.Beside) {
            translationX = place.side * side * away * space.size.width * (0.02f + 0.42f * (y / tall).coerceIn(0f, 1f))
            compositingStrategy = CompositingStrategy.Offscreen
        }
        if (near > 0f) {
            val from = (y + size.height / 2 - at.card(stage, tall / 3)) / tall
            translationY = near * from * tall * 0.55f
            alpha = smooth((1 - near - 0.20f - 0.35f * abs(from)) / 0.45f)
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

/** Where a part of a screen stands. For the length of a shot that stays as it is, so it is worked out once. */
private class Anchor {
    private var at: LayoutCoordinates? = null
    private var top = Float.NaN
    private var card = Float.NaN

    fun placed(it: LayoutCoordinates) {
        at = it
        forget()
    }

    fun forget() {
        top = Float.NaN
        card = Float.NaN
    }

    /** NaN if it is not there. */
    fun top(space: LayoutCoordinates): Float {
        if (top.isNaN()) at?.takeIf { it.isAttached }?.let { top = space.localPositionOf(it, Offset.Zero).y }
        return top
    }

    fun card(stage: Stage, otherwise: Float): Float {
        if (card.isNaN()) card = stage.card.place()?.center?.y ?: return otherwise
        return card
    }
}

/** Remembers where something lies that can be pressed. */
@Stable
class Touch internal constructor(private val stage: Stage?, private val shot: Shot?) {
    private var at: LayoutCoordinates? = null
    val place = Modifier.onPlaced { at = it }

    /** For what stands on it. While the screen that came out of it is there, it is empty, as if it had become that screen. */
    val content = if (shot == null) Modifier else Modifier.graphicsLayer {
        val covered = 1 - shot.here
        if (covered > 0f && isAt((shot.place as? Place.Under)?.from)) alpha = 1 - smooth(covered / FREE)
    }

    private fun bounds(): Rect? {
        val c = at?.takeIf { it.isAttached } ?: return null
        val space = shot?.space?.takeIf { it.isAttached }
        return Rect(space?.localPositionOf(c, Offset.Zero) ?: c.localToRoot(Offset.Zero), c.size.toSize())
    }

    private fun isAt(place: Rect?): Boolean {
        val b = place?.let { bounds() } ?: return false
        return abs(b.left - place.left) < 2 && abs(b.top - place.top) < 2 && abs(b.width - place.width) < 2
    }

    /** To be called when it is pressed, before anything opens. */
    operator fun invoke() {
        bounds()?.let { stage?.touched(it) }
    }
}

@Composable
fun rememberTouch(): Touch {
    val stage = LocalStage.current
    val shot = LocalShot.current
    return remember(stage, shot) { Touch(stage, shot) }
}

/** The opening shot ends with the logo here. */
@Composable
fun Modifier.mark(): Modifier {
    val stage = LocalStage.current ?: return this
    return onPlaced { stage.mark = it }.graphicsLayer { alpha = if (stage.drawnBack.value < 1f) 0f else 1f }
}

internal fun LayoutCoordinates?.place(): Rect? = this?.takeIf { it.isAttached }?.let { Rect(it.localToRoot(Offset.Zero), it.size.toSize()) }
