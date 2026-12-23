package app.sidiya.ui.three

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleStartEffect
import app.sidiya.ui.theme.CardMaterial
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.first

/** The black of a card, a shade above that of the screen. */
internal val CardBlack = Color(0xFF0C0A09)

/** How far the folds are from their place. They come in from the far side once, and a wave can be sent through them. */
@Stable
class Swell internal constructor(arrived: Boolean) {
    private val arrival = Animatable(if (arrived) 1f else 0f)
    private val surge = Animatable(0f)

    /** The folds come in one behind the other. */
    suspend fun arrive(material: CardMaterial, millis: Int = 1_300) {
        snapshotFlow { Folds.of(material) != null }.first { it }
        arrival.animateTo(1f, tween(millis, easing = LinearEasing))
    }

    suspend fun surge() {
        surge.snapTo(0f)
        surge.animateTo(1f, tween(1_700, easing = LinearEasing))
        surge.snapTo(0f)
    }

    /** From 0 to 1; the front folds start later. */
    internal fun arrived(fold: Int): Float {
        val t = (arrival.value * 1.44f - 0.11f * fold).coerceIn(0f, 1f)
        val left = 1 - t
        return 1 - left * left * left * left
    }

    /** Where the wave that passes through has pushed a fold. */
    internal fun push(fold: Int): Offset {
        val s = surge.value
        if (s == 0f || s == 1f) return Offset.Zero
        val strength = sin(PI.toFloat() * s)
        val phase = 2 * PI.toFloat() * (s * 1.5f - 0.09f * fold)
        return Offset(-0.055f * strength * sin(phase), 0.040f * strength * sin(phase + 1.2f))
    }
}

/** The folds arrive when the screen does. */
@Composable
fun rememberSwell(material: CardMaterial, millis: Int = 1_300): Swell {
    val swell = remember { Swell(false) }
    LaunchedEffect(Unit) { swell.arrive(material, millis) }
    return swell
}

/** Has the folds of [material] painted, and lets go of them some time after the last screen that shows any is gone. */
@Composable
fun PrepareWaves(vararg materials: CardMaterial) {
    val width = LocalWindowInfo.current.containerSize.width
    SideEffect { materials.forEach { Folds.prepare(it, width) } }
    LifecycleStartEffect(Unit) {
        Folds.watched()
        materials.forEach { Folds.prepare(it, width) }
        onStopOrDispose { Folds.left() }
    }
}

/** While the app is in front its waves stay painted: the card on the first screen comes back often. */
@Composable
fun KeepWaves() {
    LifecycleStartEffect(Unit) {
        Folds.watched()
        onStopOrDispose { Folds.left() }
    }
}

/** A black card with folds at its far side. It leans with the phone, and the folds slide over one another with it. */
@Composable
fun WaveCard(
    material: CardMaterial, tilt: Tilt, modifier: Modifier = Modifier, radius: Dp = 18.dp, swell: Swell = remember { Swell(true) },
    slide: () -> Float = { 0f }, turn: () -> Float = { 0f }, lean: () -> Float = { 1f }, waves: () -> Boolean = { true }, content: @Composable BoxScope.() -> Unit,
) {
    PrepareWaves(material)
    Box(
        modifier
            .graphicsLayer {
                rotationY = tilt.x * 7f * lean() + turn()
                rotationX = tilt.y * 5f * lean()
                cameraDistance = 14f
            }
            .clip(RoundedCornerShape(radius))
            .background(CardBlack)
            .drawBehind { if (waves()) folds(material, near(size), Rect(Offset.Zero, size), tilt, swell, slide(), shade = 1f) }
            .drawBehind { pane(Look.Glass, radius, 0.7f) },
        content = content,
    )
}

/** A whole screen of them. */
fun Modifier.waves(material: CardMaterial, tilt: Tilt, swell: Swell): Modifier =
    drawBehind { folds(material, far(size), Rect(Offset.Zero, size), tilt, swell) }

/** Where one stands before the folds: [unit] pixels to 1 of their space, whose origin lies at [at]. In a mirrored view, from the other side. */
internal class View(val unit: Float, val at: Offset)

/** A tall screen sees its own width of them, from the top. */
internal fun far(size: Size) = View(size.width, Offset.Zero)

/** A card is as high as 0.8 of the space, and ends a little past the lamp. */
internal fun near(size: Size): View {
    val unit = size.height / 0.80f
    return View(unit, Offset(size.width - 1.12f * unit, -0.10f * unit))
}

internal fun between(a: View, b: View, part: Float) = View(lerp(a.unit, b.unit, part), lerp(a.at, b.at, part))

/**
 * Draws them into [area], which the caller has clipped. [slide] is how far a card is swiped away: the front sheets run ahead
 * of the back ones. [shade] darkens the near side of a card, where its text is, to its [ground].
 */
internal fun DrawScope.folds(material: CardMaterial, view: View, area: Rect, tilt: Tilt, swell: Swell, slide: Float = 0f, shade: Float = 0f, ground: Color = CardBlack) {
    val folds = Folds.of(material) ?: return
    val rtl = layoutDirection == LayoutDirection.Rtl
    withTransform({ if (rtl) scale(-1f, 1f, area.center) }) {
        val side = if (rtl) -1 else 1
        fun put(image: ImageBitmap, top: Float, perUnit: Float, dx: Float, dy: Float, alpha: Float) {
            withTransform({
                translate(area.left + view.at.x + (Folds.CORNER.x + dx) * view.unit, area.top + view.at.y + (top + dy) * view.unit)
                scale(view.unit / perUnit, view.unit / perUnit, Offset.Zero)
            }) { drawImage(image, alpha = alpha) }
        }
        put(folds.light, Folds.CORNER.y, folds.perUnit / Folds.LIGHT, 0f, 0f, swell.arrived(0))
        folds.sheets.forEachIndexed { k, sheet ->
            val here = swell.arrived(k)
            if (here <= 0f) return@forEachIndexed
            val away = 1 - here
            val push = swell.push(k)
            put(
                sheet.image, sheet.top, folds.perUnit,
                dx = away * (0.34f + 0.07f * k) + push.x + slide * side * (0.05f + 0.045f * k) + tilt.x * side * (0.008f + 0.009f * k),
                dy = away * (0.10f + 0.03f * k) + push.y + tilt.y * (0.012f + 0.010f * k),
                alpha = (here * 1.6f).coerceAtMost(1f),
            )
        }
        if (shade > 0f) {
            // They keep to the far part of a card's width, whatever its height: the text has the rest.
            val from = area.left + area.width * 0.34f
            val to = area.left + area.width * 0.78f
            drawRect(
                Brush.horizontalGradient(0f to ground, 0.28f to ground.copy(alpha = 0.80f), 0.62f to ground.copy(alpha = 0.26f), 1f to ground.copy(alpha = 0f), startX = from, endX = to),
                area.topLeft, area.size, alpha = shade,
            )
        }
    }
}
