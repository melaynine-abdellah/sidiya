package app.sidiya.ui.three

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.sidiya.ui.theme.CardMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The folds of glass, each painted once on a sheet of its own; from then on the sheets are only moved over one another.
 * Working out a full screen of them for every frame took the graphics chip of a modest phone 78 ms.
 *
 * All of them are painted in one space, in which 1 is the width of a tall screen, and so is every view of them: a card is
 * the same folds seen from nearer.
 */
internal class Folds(val light: ImageBitmap, val sheets: List<Sheet>, val perUnit: Float) {
    /** [top] is where it begins: above a fold there is nothing to draw. */
    class Sheet(val image: ImageBitmap, val top: Float)

    companion object {
        private const val COUNT = 5

        /** The picture of the light is this much smaller: it has no edges to lose. */
        const val LIGHT = 4f

        /** The painted part of the space. It reaches past every view, so that a sheet can be moved without showing its end. */
        val CORNER = Offset(-0.15f, -0.14f)
        private const val WIDTH = 1.45f

        private val made = mutableStateMapOf<CardMaterial, Folds>()
        private val making = HashSet<CardMaterial>()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val main = Handler(Looper.getMainLooper())
        private val busy = AtomicInteger()
        private var watching = 0
        private val clear = Runnable { made.clear() }

        /** Null until painted; whoever reads it while drawing draws again when it is there. */
        fun of(material: CardMaterial): Folds? = made[material]

        /** For tests: nothing is being painted. */
        val idle get() = busy.get() == 0

        /** Paints them in the background, unless they are there. Call it on the main thread. */
        fun prepare(material: CardMaterial, screenWidth: Int) {
            if (screenWidth <= 0 || material in made || !making.add(material)) return
            busy.incrementAndGet()
            scope.launch {
                // Without the memory for them the cards stay black, and all else works.
                val folds = try { paint(material, screenWidth) } catch (e: OutOfMemoryError) { Log.w("Folds", "No memory for the folds", e); null }
                main.post {
                    if (folds != null) made[material] = folds
                    making -= material
                    busy.decrementAndGet()
                }
            }
        }

        private suspend fun paint(material: CardMaterial, screenWidth: Int): Folds = coroutineScope {
            // Amber also fills whole screens, enlarged: light bears that. Cards see no further down than 1.
            val perUnit = (screenWidth * 0.5f).coerceIn(240f, 720f)
            fun painter(end: Float, perUnit: Float) = Painter(material, perUnit, (WIDTH * perUnit).roundToInt(), ((end - CORNER.y) * perUnit).roundToInt())
            val painter = painter(if (material == CardMaterial.Amber) 1.42f else 1f, perUnit)
            val light = async { painter(1.42f, perUnit / LIGHT).light() }
            val sheets = List(COUNT) { async { painter.sheet(it) } }.awaitAll()
            Folds(light.await(), sheets, perUnit)
        }

        /** The process lives on in the background to read notifications, and then has no use for pictures. */
        fun watched() {
            watching++
            main.removeCallbacks(clear)
        }

        fun left() {
            if (--watching == 0) main.postDelayed(clear, 60_000)
        }
    }
}

/**
 * Paints one sheet at a time. Each fold is a hill with a steep near side and a long far one; what is under its line is a
 * sheet of colored glass, lit from the upper far corner. How a pixel looks depends on two distances only, from the lamp and
 * from the line, so both are looked up in tables.
 */
private class Painter(private val m: CardMaterial, private val perUnit: Float, private val w: Int, private val h: Int) {
    private class Tone(c: Color) { val r = c.red; val g = c.green; val b = c.blue }

    private val glows = 1024
    private val lightR = FloatArray(glows + 1)
    private val lightG = FloatArray(glows + 1)
    private val lightB = FloatArray(glows + 1)
    private val rimLight = FloatArray(glows + 1)

    /** The squares of the distances from the lamp, across and down. */
    private val across = FloatArray(w) { ((x(it) - 0.92f) * 0.95f).let { d -> d * d } }
    private val down = FloatArray(h) { ((y(it) - 0.08f) * 0.80f).let { d -> d * d } }

    /** On a tall screen they are gone before its end. */
    private val low = FloatArray(h) { fall(0.86f, 1.42f, y(it)) }

    /** On the way in a sheet shows its near end, so that is soft. */
    private val near = FloatArray(w) { smooth(Folds.CORNER.x, 0f, x(it)) }

    init {
        val hot = Tone(m.hot)
        val warm = Tone(m.warm)
        val deep = Tone(m.deep)
        for (i in 0..glows) {
            val glow = i * FAR / glows
            val a = smooth(0.05f, 0.62f, glow)
            val b = smooth(0.42f, 1.02f, glow)
            val dim = fall(0.55f, FAR, glow)
            fun mix(h: Float, w: Float, d: Float) = ((h + (w - h) * a).let { it + (d - it) * b }) * dim
            lightR[i] = mix(hot.r, warm.r, deep.r)
            lightG[i] = mix(hot.g, warm.g, deep.g)
            lightB[i] = mix(hot.b, warm.b, deep.b)
            rimLight[i] = 0.62f * fall(0.30f, 1.20f, glow)
        }
    }

    private fun x(i: Int) = (i + 0.5f) / perUnit + Folds.CORNER.x
    private fun y(i: Int) = (i + 0.5f) / perUnit + Folds.CORNER.y

    /** What lies behind all of them. */
    fun light(): ImageBitmap = picture { row, out ->
        for (i in 0 until w) {
            val g = glowAt(i, row)
            val s = 0.95f * low[row]
            out.put(i, lightR[g] * s, lightG[g] * s, lightB[g] * s, low[row])
        }
    }

    fun sheet(fold: Int): Folds.Sheet {
        val px = 1f / perUnit
        val line = FloatArray(w)
        val steep = FloatArray(w)
        for (i in 0 until w) {
            val at = x(i)
            val x = at - (0.70f - 0.145f * fold) + 0.030f * sin(fold * 1.3f)
            val width = if (x < 0) 0.24f else 0.52f
            val hill = exp(-x * x / (width * width))
            line[i] = 0.06f + 0.185f * fold + 0.030f * sin(fold * 0.9f) + 0.74f * (1 - hill) + 0.022f * sin(at * 7 + fold * 1.7f)
            val slope = 1.48f * abs(x) / (width * width) * hill
            steep[i] = 1 / sqrt(1 + slope * slope)
        }
        // By the distance under the line: how much light the sheet gives, how opaque it is, and how strong its edge is.
        val gives = FloatArray(STEPS + 1)
        val covers = FloatArray(STEPS + 1)
        val edge = FloatArray(STEPS + 1)
        for (i in 0..STEPS) {
            val d = ABOVE + i * (BELOW - ABOVE) / STEPS
            val inside = smooth(-px, px, d)
            // The sheet curls away at its edge: dark there, then full color, then it thins out.
            val body = 0.34f + 0.66f * smooth(0f, 0.17f, d) - 0.30f * smooth(0.16f, 0.50f, d)
            val sheen = bell((d - 0.095f) / 0.045f) * 0.20f
            // Some light passes just over the edge.
            val over = 0.27f * exp(d.coerceAtMost(0f) / 0.055f) * (1 - inside)
            gives[i] = inside * 0.90f * (body * (1.06f - 0.07f * fold) + sheen) + over
            covers[i] = inside * 0.90f
            edge[i] = bell(d / (px * 1.2f + 0.0014f))
        }
        val scale = STEPS / (BELOW - ABOVE)
        val first = ((line.min() - 0.28f - Folds.CORNER.y) * perUnit).toInt().coerceAtLeast(0)
        val image = picture(first) { row, out ->
            val down = y(row)
            for (i in 0 until w) {
                val d = (down - line[i]) * steep[i]
                if (d <= ABOVE) continue
                val at = ((d.coerceAtMost(BELOW) - ABOVE) * scale).toInt()
                val g = glowAt(i, row)
                val rim = edge[at] * rimLight[g]
                val s = gives[at] * (1 - rim) + 0.55f * rim
                val dim = low[row] * near[i]
                out.put(
                    i, (lightR[g] * s + 0.45f * rim) * dim, (lightG[g] * s + 0.36f * rim) * dim, (lightB[g] * s + 0.27f * rim) * dim,
                    (1 - (1 - covers[at]) * (1 - rim)) * dim,
                )
            }
        }
        return Folds.Sheet(image, Folds.CORNER.y + first / perUnit)
    }

    private fun glowAt(i: Int, row: Int) = (sqrt(across[i] + down[row]) * (glows / FAR)).toInt().coerceAtMost(glows)

    private class Row(w: Int) {
        val pixels = IntArray(w)
        private var seed = 0x2545F491

        /** The colors come with their opacity in them, and may not outshine it. Grain below one step of color hides the steps. */
        fun put(i: Int, r: Float, g: Float, b: Float, a: Float) {
            seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
            val grain = (seed and 0xFFFF) / 65536f
            val opaque = max(a, max(r, max(g, b))).coerceAtMost(1f)
            if (opaque <= 0f) { pixels[i] = 0; return }
            val scale = 255f / opaque
            val red = (r * scale + grain).toInt().coerceAtMost(255)
            val green = (g * scale + grain).toInt().coerceAtMost(255)
            val blue = (b * scale + grain).toInt().coerceAtMost(255)
            pixels[i] = (opaque * 255f + 0.5f).toInt() shl 24 or (red shl 16) or (green shl 8) or blue
        }
    }

    private inline fun picture(first: Int = 0, paint: (row: Int, out: Row) -> Unit): ImageBitmap {
        val all = IntArray(w * (h - first))
        val out = Row(w)
        for (row in first until h) {
            out.pixels.fill(0)
            paint(row, out)
            out.pixels.copyInto(all, (row - first) * w)
        }
        return Bitmap.createBitmap(all, w, h - first, Bitmap.Config.ARGB_8888).apply { prepareToDraw() }.asImageBitmap()
    }

    private companion object {
        /** Beyond this no light arrives. */
        const val FAR = 1.28f
        const val STEPS = 8192

        /** Over this distance above a line there is nothing, and further than this under it nothing changes. */
        const val ABOVE = -0.45f
        const val BELOW = 0.60f

        fun smooth(from: Float, to: Float, v: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun fall(from: Float, to: Float, v: Float) = 1 - smooth(from, to, v)
        fun bell(v: Float) = exp(-v * v)
    }
}
