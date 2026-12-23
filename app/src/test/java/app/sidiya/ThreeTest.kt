package app.sidiya

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.sidiya.ui.theme.CardMaterial
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.SidiyaTheme
import app.sidiya.ui.three.Folds
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.PrepareWaves
import app.sidiya.ui.three.Swell
import app.sidiya.ui.three.Tilt
import app.sidiya.ui.three.WaveCard
import app.sidiya.ui.three.waves
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode


/** The waves on the oldest and the newest Android, and how a key answers a finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThreeTest {
    @get:Rule val rule = createComposeRule()

    @Test @Config(sdk = [35], qualifiers = "en-w412dp-h1000dp-xhdpi") fun `on a new phone`() = sheet("new")
    @Test @Config(sdk = [26], qualifiers = "en-w412dp-h1000dp-xhdpi") fun `on an old phone`() = sheet("old")

    private fun sheet(name: String) {
        rule.setContent {
            SidiyaTheme {
                PrepareWaves(CardMaterial.Amber)
                Column(Modifier.background(SidiyaColors.Bg)) {
                    Box(Modifier.padding(6.dp).size(194.dp, 330.dp).waves(CardMaterial.Amber, Tilt(), Swell(true)))
                    CardMaterial.entries.forEach { m -> WaveCard(m, Tilt(), Modifier.padding(8.dp).size(396.dp, 140.dp)) { Text(m.name, Modifier.padding(14.dp)) } }
                }
            }
        }
        rule.waitUntil(20_000) { painted() && CardMaterial.entries.all { Folds.of(it) != null } }
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screens").apply { mkdirs() }.resolve("three-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val lit = image.getPixel((180 * 2), 60)
        assertTrue("the lit corner is ${Integer.toHexString(lit)}", (lit shr 16 and 255) > 120 && (lit shr 16 and 255) > (lit and 255))
    }

    @Test fun `a key works once per press and not while disabled`() {
        var on = 0
        var off = 0
        rule.setContent { SidiyaTheme { Column { Key({ on++ }) { Text("On") }; Key({ off++ }, look = Look.Off, enabled = false) { Text("Off") } } } }
        rule.onNodeWithText("On").performClick()
        rule.onNodeWithText("Off").performClick()
        assertEquals(1 to 0, on to off)
    }
}
