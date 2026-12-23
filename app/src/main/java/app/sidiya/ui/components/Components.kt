package app.sidiya.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.ui.stage.LocalShot
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.glass
import app.sidiya.ui.three.pane
import kotlin.math.max
import kotlin.math.min

/** Black, with a soft white light above and a trace of ember further down. [lamp] is where the light hangs, across the width. */
fun Modifier.night(lamp: () -> Float = { 0.55f }): Modifier = background(SidiyaColors.Bg).drawWithCache {
    val w = size.width
    val r = w * 0.62f
    val white = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f), Color.Transparent), Offset(0f, -w * 0.06f), r)
    val low = Offset(w * 0.5f, size.height * 0.66f)
    val ember = Brush.radialGradient(listOf(SidiyaColors.EmberDeep.copy(alpha = 0.42f), Color.Transparent), low, w * 0.95f)
    onDrawBehind {
        translate(w * lamp()) { drawRect(white, Offset(-r, 0f), Size(r * 2, r)) }
        drawRect(ember, Offset(0f, low.y - w * 0.95f), Size(w, w * 1.9f))
    }
}

/** The ground of a screen. The main screens stand before one common ground, which the stage draws. */
@Composable
fun SidiyaBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val main = LocalShot.current?.main == true
    Box(modifier.fillMaxSize().then(if (main) Modifier else Modifier.night()).safeDrawingPadding(), content = content)
}

@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = modifier.size(size))
}

@Composable
fun LogoTile(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(SidiyaColors.Surface2),
        contentAlignment = Alignment.Center,
    ) { Logo(size * 0.7f) }
}

/** The text of a notification reads from its own side, whatever the language of the app. */
@Composable
fun AsWritten(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = SidiyaColors.Muted)
}

@Composable
fun LineIcon(@DrawableRes id: Int, tint: Color = SidiyaColors.Text, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.glass().padding(padding), content = content)
}

/** [arrow]: it leads to another screen instead of finishing something here. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, arrow: Boolean = false) {
    val ink by animateColorAsState(if (enabled) Color.White else SidiyaColors.Muted2, tween(260), label = "ink")
    Key(onClick, modifier, if (enabled) Look.Ember else Look.Off, enabled, radius = 28.dp) {
        Text(
            text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), textAlign = TextAlign.Center,
            color = ink,
            modifier = Modifier.heightIn(min = 54.dp).wrapContentHeight().padding(horizontal = if (arrow) 56.dp else 20.dp),
        )
        if (arrow) {
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 7.dp).size(40.dp).glass(20.dp, 1.6f), contentAlignment = Alignment.Center) {
                LineIcon(R.drawable.ic_chevron, tint = Color.White, size = 18.dp)
            }
        }
    }
}

@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    Key(onClick, modifier, if (accent) Look.Ember else Look.Glass, radius = 20.dp) {
        Text(
            text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = Color.White,
            modifier = Modifier.heightIn(min = 40.dp).wrapContentHeight().padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun RoundButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Key(onClick, modifier.size(48.dp), radius = 24.dp, label = label) {
        Icon(painterResource(icon), contentDescription = label, tint = SidiyaColors.Text, modifier = Modifier.size(20.dp))
    }
}

/** The four main screens. */
enum class Tab(@param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    HOME(R.drawable.ic_home, R.string.home),
    PAYMENTS(R.drawable.ic_list, R.string.payments_title),
    SUMMARY(R.drawable.ic_stats, R.string.summary),
    SETTINGS(R.drawable.ic_settings, R.string.settings),
}

/** Room for [TabBar] at the end of what scrolls under it. */
val TabBarSpace = 112.dp

/**
 * A small glass bar that floats over the end of the list; what is under it fades out. It belongs to none of the main
 * screens: it stays while they change, and sinks away when another screen opens, which is when [current] is null. An [early]
 * one is there before it is seen, so that it rises without a hitch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.TabBar(current: Tab?, early: Boolean = false, onOpen: (Tab) -> Unit) {
    var shown by remember { mutableStateOf(current ?: Tab.HOME) }
    if (current != null) shown = current
    val up = current != null && !WindowInsets.isImeVisible
    val risen = remember { Animatable(if (up) 1f else 0f) }
    var there by remember { mutableStateOf(up) }
    LaunchedEffect(up) {
        if (up) there = true
        risen.animateTo(if (up) 1f else 0f, if (up) spring(0.82f, 260f) else tween(220, easing = FastOutLinearInEasing))
        there = up
    }
    if (!there && !up && !early) return
    // The light under the chosen key has two ends, and one is faster: on its way it stretches.
    val head = animateFloatAsState(shown.ordinal.toFloat(), spring(0.80f, 520f), label = "light")
    val tail = animateFloatAsState(shown.ordinal.toFloat(), spring(0.90f, 210f), label = "tail")
    Box(
        Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = (1 - risen.value) * size.height }
            .fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.75f to SidiyaColors.Bg.copy(alpha = 0.92f)))
            .navigationBarsPadding().height(TabBarSpace),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier.padding(bottom = 16.dp).clip(CircleShape).background(Color(0xFF1E1B19)).glass(32.dp, 1.3f).padding(6.dp).drawBehind {
                val key = 50.dp.toPx()
                val step = key + 6.dp.toPx()
                val from = min(head.value, tail.value) * step
                val to = max(head.value, tail.value) * step + key
                val rtl = layoutDirection == LayoutDirection.Rtl
                inset(if (rtl) size.width - to else from, 0f, if (rtl) from else size.width - to, 0f) { pane(Look.Ember, 25.dp) }
            }.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Tab.entries.forEach { tab ->
                val on = tab == shown
                val tint by animateColorAsState(if (on) Color.White else Color(0xFFD8D2CD), label = "tint")
                Key({ if (!on) onOpen(tab) }, Modifier.size(50.dp), if (on) Look.Clear else Look.Glass, radius = 25.dp, role = Role.Tab, selected = on) {
                    Icon(painterResource(tab.icon), contentDescription = stringResource(tab.label), tint = tint, modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

/** [onImage]: over the waves, where only a dark ground keeps it readable. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, onImage: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (onImage) Color(0xB3120D0A) else color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundButton(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Spacer(Modifier.width(14.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun EmptyNote(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = SidiyaColors.Muted, textAlign = TextAlign.Center)
        }
    }
}
