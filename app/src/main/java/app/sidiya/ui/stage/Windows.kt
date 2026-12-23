package app.sidiya.ui.stage

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.sidiya.ui.theme.CardMaterial
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.PrepareWaves
import app.sidiya.ui.three.folds
import app.sidiya.ui.three.near
import app.sidiya.ui.three.pane
import app.sidiya.ui.three.rememberSwell
import app.sidiya.ui.three.rememberTilt

/** The ground of what opens over the screens, a little lighter than they are. */
private val Ground = Color(0xFF15110F)
private val WindowOpening = tween<Float>(400, delayMillis = 30, easing = Settle)
private val WindowClosing = tween<Float>(240, easing = FastOutSlowInEasing)

/** How far the window around it is open, and at which part of that its content begins to come. */
private class Openness(val part: State<Float>, val from: Float)
private val LocalOpenness = staticCompositionLocalOf<Openness?> { null }

/** What stands in a window comes in one after the other; [order] counts from its top. */
@Composable
fun Modifier.inTurn(order: Int): Modifier {
    val open = LocalOpenness.current ?: return this
    val from = (open.from + 0.09f * order).coerceAtMost(0.55f)
    return graphicsLayer {
        val t = smooth((open.part.value - from) / 0.45f)
        translationY = (1 - t) * 22.dp.toPx()
        alpha = t
    }
}

/** What a window shows stays the same while it closes, although by then there is nothing left to show. */
@Composable
fun <T : Any> lastOf(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}

/** The screens step back behind an open window. */
@Composable
private fun StepBack() {
    val stage = LocalStage.current ?: return
    DisposableEffect(stage) {
        stage.windows++
        onDispose { stage.windows-- }
    }
}

/** Where a window came from, and where it stands. */
private class Origin {
    var open = false
    var touch: Rect? = null
    var place: LayoutCoordinates? = null

    /** What was pressed, seen from the window: that has another root than the screen, and it may lie elsewhere. */
    fun from(screen: View, window: View): Rect? = touch?.translate(screen.onScreen() - window.onScreen())

    private fun View.onScreen() = IntArray(2).also(::getLocationOnScreen).let { Offset(it[0].toFloat(), it[1].toFloat()) }
}

/**
 * A question in the middle of the screen. It comes out of what was pressed and goes back into it. The answer counts at once:
 * whoever asks sets [open] to false and acts, and the closing is only seen. [inset] is the margin of [content].
 */
@Composable
fun SidiyaDialog(
    open: Boolean, title: String?, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit, onCancel: () -> Unit = onDismiss,
    width: Dp = 340.dp, inset: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit,
) {
    // It leaves with the screen it belongs to.
    val open = open && LocalShot.current?.inFront != false
    val there = remember { MutableTransitionState(false) }
    there.targetState = open
    val stage = LocalStage.current
    val origin = remember { Origin() }
    if (open && !origin.open) origin.touch = stage?.touch()
    origin.open = open
    if (!there.currentState && !there.targetState) return
    if (open) StepBack()
    val screen = LocalView.current
    val cancel by rememberUpdatedState(onCancel)
    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, windowTitle = title.orEmpty(), scrimAlpha = 0f)) {
        val view = LocalView.current
        DisposableEffect(view) {
            // It covers the screen and moves by itself: the system must not move it as well.
            (view.parent as? DialogWindowProvider)?.window?.run { setLayout(MATCH_PARENT, MATCH_PARENT); setWindowAnimations(0) }
            onDispose { }
        }
        val part = rememberTransition(there, "window").animateFloat({ if (targetState) WindowOpening else WindowClosing }, "open") { if (it) 1f else 0f }
        fun place() = origin.place.place()
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { cancel() } }.drawBehind { drawRect(Color.Black, alpha = 0.58f * part.value) },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.safeDrawingPadding().padding(20.dp).widthIn(max = width).fillMaxWidth().onPlaced { origin.place = it }.graphicsLayer {
                    val p = part.value
                    if (p >= 1f) return@graphicsLayer
                    val at = place()?.topLeft ?: Offset.Zero
                    val f = framing(origin.from(screen, view)?.translate(-at), Rect(Offset.Zero, size), size, p, lerp(14f, 28f, p).dp.toPx())
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = f.scale
                    scaleY = f.scale
                    translationX = f.shift.x
                    translationY = f.shift.y
                    shape = Window(f.window, f.radius)
                    clip = true
                    alpha = smooth(p / 0.18f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }.background(Ground, RoundedCornerShape(28.dp)).drawBehind { pane(Look.Glass, 28.dp, 0.9f) }.pointerInput(Unit) { detectTapGestures { } },
            ) {
                CompositionLocalProvider(LocalShot provides null, LocalOpenness provides remember(part) { Openness(part, 0.24f) }) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.inTurn(0).padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp))
                    Column(Modifier.weight(1f, fill = false).inTurn(1).verticalScroll(rememberScrollState()).padding(horizontal = inset), content = content)
                    Row(Modifier.inTurn(2).padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Answer(dismiss, Look.Glass, onDismiss)
                        Answer(confirm, Look.Ember, onConfirm)
                    }
                }
            }
            Box(Modifier.matchParentSize().drawBehind {
                val p = part.value
                val at = place() ?: return@drawBehind
                if (p > 0f && p < 1f) edge(lerp(origin.from(screen, view) ?: at.deflate(at.width * 0.06f), at, p), lerp(14f, 28f, p).dp.toPx(), smooth(p / 0.18f) * (1 - p * p))
            })
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Answer(text: String, look: Look, onClick: () -> Unit) {
    Key(onClick, Modifier.weight(1f), look, radius = 25.dp) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.heightIn(min = 50.dp).wrapContentHeight().padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * A window that rises from the lower edge. A payment brings the waves of its account along: [waves]. [onClosed] comes when it
 * is out of sight, in case nothing is left without it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SidiyaSheet(open: Boolean, onDismiss: () -> Unit, waves: CardMaterial? = null, onClosed: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val open = open && LocalShot.current?.inFront != false
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var there by remember { mutableStateOf(false) }
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(open) {
        if (open && there) state.show() // called back on its way out
        else if (open) there = true
        else if (there) {
            state.hide()
            there = false
            closed()
        }
    }
    if (!open && !there) return
    if (open && state.targetValue != SheetValue.Hidden) StepBack()
    ModalBottomSheet(
        onDismiss, sheetState = state, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), containerColor = Ground, tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.58f), dragHandle = { Handle(waves) },
    ) {
        // It comes while the sheet still rises.
        val part = remember { Animatable(0f) }
        LaunchedEffect(Unit) { part.animateTo(1f, tween(560, easing = LinearEasing)) }
        CompositionLocalProvider(LocalShot provides null, LocalOpenness provides remember { Openness(part.asState(), 0.04f) }) { content() }
    }
}

/** To pull a sheet by. The light along the edge of the sheet and its waves are drawn from here, as they lie under all else. */
@Composable
private fun Handle(waves: CardMaterial?) {
    val light = if (waves == null) Modifier else {
        PrepareWaves(waves)
        val tilt = rememberTilt()
        val swell = rememberSwell(waves, 1_200)
        Modifier.drawBehind {
            val area = Rect(Offset.Zero, Size(size.width, 168.dp.toPx()))
            clipRect(bottom = area.bottom) {
                folds(waves, near(area.size), area, tilt, swell, shade = 1f, ground = Ground)
                drawRect(Brush.verticalGradient(0.30f to Color.Transparent, 1f to Ground, endY = area.bottom), area.topLeft, area.size)
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().then(light).drawBehind {
            val line = 1.dp.toPx()
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), endY = 90.dp.toPx()),
                Offset(line / 2, line / 2), Size(size.width - line, 200.dp.toPx()), CornerRadius(28.dp.toPx()), style = Stroke(line),
            )
        }.height(30.dp),
        contentAlignment = Alignment.Center,
    ) { Spacer(Modifier.size(36.dp, 4.dp).background(Color.White.copy(alpha = 0.34f), CircleShape)) }
}
