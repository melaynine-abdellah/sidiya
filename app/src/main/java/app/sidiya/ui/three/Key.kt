package app.sidiya.ui.three

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sidiya.ui.stage.lastOf
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors

/** [Clear] shows only what lies behind it. */
enum class Look { Glass, Bright, Ember, Suggested, Off, Clear }

/** A pane of glass: the light from above fills it a little and catches its upper edge. */
fun Modifier.glass(radius: Dp = 14.dp, strength: Float = 1f): Modifier = drawBehind { pane(Look.Glass, radius, strength) }

internal fun DrawScope.pane(look: Look, radius: Dp, strength: Float = 1f, focused: Boolean = false) {
    if (look == Look.Clear && !focused || strength <= 0f) return
    val r = CornerRadius(radius.toPx().coerceAtMost(size.minDimension / 2))
    fun white(top: Float, bottom: Float) = Brush.linearGradient(listOf(Color.White.copy(alpha = top), Color(0xFFFFB98A).copy(alpha = bottom)), Offset.Zero, Offset(size.width * 0.35f, size.height))
    val fill = when (look) {
        Look.Glass, Look.Suggested, Look.Clear -> white(0.125f * strength, 0.055f * strength)
        Look.Bright -> white(0.30f * strength, 0.17f * strength)
        Look.Off -> white(0.05f, 0.03f)
        Look.Ember -> Brush.radialGradient(listOf(Color(0xFFCF560F), Color(0xFF98390A), SidiyaColors.EmberDeep), Offset(size.width / 2, size.height * 0.45f), size.width * 0.62f)
    }
    val light = if (look == Look.Ember) strength else 1f
    drawRoundRect(fill, cornerRadius = r, alpha = light)
    val line = if (focused || look == Look.Suggested) 1.5.dp.toPx() else 1.dp.toPx()
    val edge = when {
        focused -> Brush.verticalGradient(listOf(Color.White, Color.White))
        look == Look.Suggested -> Brush.verticalGradient(listOf(SidiyaColors.EmberLight, SidiyaColors.Ember))
        look == Look.Ember -> Brush.verticalGradient(listOf(Color(0xFFFFA05A).copy(alpha = 0.9f), Color(0xFFE06A24).copy(alpha = 0.45f)))
        look == Look.Bright -> white(0.24f * strength, 0.05f * strength)
        else -> white(0.24f * strength, 0.05f)
    }
    drawRoundRect(edge, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), r, alpha = light, style = Stroke(line))
}

/** Anything that can be pressed: it gives way a little under the finger, and is felt. */
@Composable
fun Key(
    onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.Glass, enabled: Boolean = true, radius: Dp = 14.dp,
    role: Role = Role.Button, selected: Boolean? = null, label: String? = null, content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val down = animateFloatAsState(
        if (pressed && enabled) 1f else 0f,
        if (pressed) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "key",
    )
    // Its light goes on and off, it does not jump.
    val lit = animateFloatAsState(if (look == Look.Ember) 1f else 0f, tween(260), label = "lit")
    val unlit = lastOf(look.takeIf { it != Look.Ember }) ?: Look.Glass
    val haptics = LocalHapticFeedback.current
    val touch = rememberTouch()
    Box(
        modifier.then(touch.place)
            .clickable(source, indication = null, enabled = enabled, onClickLabel = label, role = role) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                touch()
                onClick()
            }
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
            .graphicsLayer {
                scaleX = 1f - 0.05f * down.value
                scaleY = scaleX
                alpha = 1f - 0.2f * down.value
            }
            .drawBehind {
                if (lit.value < 1f) pane(unlit, radius, focused = focused)
                pane(Look.Ember, radius, lit.value, focused)
            }
            .then(touch.content),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
