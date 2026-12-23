package app.sidiya.ui.stage

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.sidiya.R
import app.sidiya.ui.components.Logo
import app.sidiya.ui.theme.CardMaterial
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.spaced
import app.sidiya.ui.three.CardBlack
import app.sidiya.ui.three.Folds
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.PrepareWaves
import app.sidiya.ui.three.Swell
import app.sidiya.ui.three.between
import app.sidiya.ui.three.far
import app.sidiya.ui.three.folds
import app.sidiya.ui.three.near
import app.sidiya.ui.three.pane
import app.sidiya.ui.three.rememberTilt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** As the system shows it while the app starts. */
private val LARGE = 160.dp
private val TITLE = 84.dp

/**
 * The first shot, at a cold start from the launcher. The logo makes room for the waves and the name appears; then the camera
 * draws back until the waves are the first card of the screen beneath, and the logo is the one in its corner. A tap cuts it
 * short. The welcome screen has waves of its own that stay as they are: there is no card to become.
 */
@Composable
fun Opening(stage: Stage, withCard: Boolean, onStart: () -> Unit, onDone: () -> Unit) {
    PrepareWaves(CardMaterial.Amber)
    val tilt = rememberTilt()
    val swell = remember { Swell(false) }
    val title = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var hurry by remember { mutableStateOf(false) }
    val start by rememberUpdatedState(onStart)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        // It takes over from the system's picture of the logo at once, with the same one in the same place: while that stays
        // nothing here is drawn, and nothing finds its place. Then it waits for what the shot needs, but never for long.
        start()
        withTimeoutOrNull(1_200) { snapshotFlow { Folds.of(CardMaterial.Amber) != null && stage.mark != null && (!withCard || stage.card != null) }.first { it } }
        // To draw the screen beneath for the first time takes longer than a frame may: it is done here, while nothing moves yet.
        stage.rehearsing = true
        stage.built = true
        repeat(2) { withFrameNanos { } }
        stage.rehearsing = false
        launch { swell.arrive(CardMaterial.Amber, 1_050) }
        launch { title.animateTo(1f, tween(860, easing = LinearEasing)) }.join() // a tap ends it early
        stage.drawnBack.animateTo(1f, tween(if (hurry) 420 else 780, easing = CubicBezierEasing(0.45f, 0f, 0.08f, 1f))) { if (value > 0.45f) stage.near = true }
        stage.whole = true
        done()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) {
            hurry = true
            scope.launch { title.snapTo(1f) }
        },
    ) {
        val rest = maxHeight * 0.755f
        // Should the first screen still have no card by now, they only fade.
        if (withCard) Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (stage.card == null) 1 - stage.drawnBack.value else 1f }.drawBehind {
            val e = stage.drawnBack.value
            val card = stage.card.place() ?: Rect(Offset.Zero, size)
            drawRect(SidiyaColors.Bg, alpha = 1 - smooth(e / 0.40f))
            val area = lerp(Rect(Offset.Zero, size), card, e)
            val radius = 18.dp * smooth(e / 0.5f)
            clipPath(Path().apply { addRoundRect(RoundRect(area, CornerRadius(radius.toPx()))) }) {
                drawRect(lerp(SidiyaColors.Bg, CardBlack, e), area.topLeft, area.size)
                folds(CardMaterial.Amber, if (stage.card == null) far(size) else between(far(size), near(card.size), e), area, tilt, swell, shade = smooth((e - 0.25f) / 0.70f))
            }
            if (e > 0f) inset(area.left, area.top, size.width - area.right, size.height - area.bottom) { pane(Look.Glass, radius, 0.7f * e) }
        })
        // Two of them: one alone would have to be drawn five times as small as it is, and get ragged edges.
        Flying(LARGE, { stage.drawnBack.value <= 0f }) { w, h ->
            val m = FastOutSlowInEasing.transform((title.value / 0.80f).coerceAtMost(1f))
            Rect(Offset(w / 2, lerp(h / 2, rest.toPx(), m)), lerp(LARGE.toPx(), TITLE.toPx(), m) / 2)
        }
        Flying(TITLE, { stage.drawnBack.value > 0f }) { w, _ ->
            val e = stage.drawnBack.value
            val from = Rect(Offset(w / 2, rest.toPx()), TITLE.toPx() / 2)
            val to = stage.mark.place() ?: from
            // Sideways later than upwards: it flies in a curve.
            Rect(Offset(lerp(from.center.x, to.center.x, smooth(e)), lerp(from.center.y, to.center.y, e)), lerp(from.width, to.width, e) / 2)
        }
        Column(
            Modifier.fillMaxWidth().padding(top = rest + TITLE / 2 + 10.dp).graphicsLayer {
                val shown = smooth((title.value - 0.34f) / 0.46f)
                translationY = (1 - shown) * 26.dp.toPx()
                alpha = shown * (1 - smooth(stage.drawnBack.value / 0.20f))
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.app_name), fontSize = 40.sp, fontWeight = FontWeight.Normal, letterSpacing = spaced(-1.0))
            Text(stringResource(R.string.tagline), fontSize = 15.sp, color = SidiyaColors.Muted)
        }
    }
}

/** The logo, drawn once and then only moved to where [at] says. */
@Composable
private fun Flying(size: Dp, visible: () -> Boolean, at: Density.(Float, Float) -> Rect) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        Logo(size, Modifier.align(Alignment.TopStart).graphicsLayer {
            val place = at(w, h)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = place.width / this.size.width
            scaleY = scaleX
            // In Arabic the start is the right side, but the layer still counts from the left.
            translationX = place.left - if (rtl) w - this.size.width else 0f
            translationY = place.top
            alpha = if (visible()) 1f else 0f
        })
    }
}
