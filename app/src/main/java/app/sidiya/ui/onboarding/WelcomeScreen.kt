package app.sidiya.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.ui.components.Logo
import app.sidiya.ui.components.PrimaryButton
import app.sidiya.ui.stage.depth
import app.sidiya.ui.stage.mark
import app.sidiya.ui.theme.CardMaterial
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.theme.spaced
import app.sidiya.ui.three.PrepareWaves
import app.sidiya.ui.three.glass
import app.sidiya.ui.three.rememberSwell
import app.sidiya.ui.three.rememberTilt
import app.sidiya.ui.three.waves

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    PrepareWaves(CardMaterial.Amber)
    val tilt = rememberTilt()
    val swell = rememberSwell(CardMaterial.Amber, 2_000)
    Column(
        Modifier.fillMaxSize().background(SidiyaColors.Bg).waves(CardMaterial.Amber, tilt, swell).safeDrawingPadding()
            .padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(30.dp, Modifier.mark())
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.app_name), fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.depth())
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.depth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fact(stringResource(R.string.welcome_automatic))
            Fact(stringResource(R.string.welcome_offline))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color(0xFFC9BDB3))) { append(stringResource(R.string.welcome_title_1) + " ") }
                append(stringResource(R.string.welcome_title_2) + " " + stringResource(R.string.welcome_title_3))
            },
            fontSize = 38.sp, lineHeight = 50.sp, fontWeight = FontWeight.Normal, letterSpacing = spaced(-1.0), modifier = Modifier.depth(),
        )
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, color = SidiyaColors.Muted, modifier = Modifier.depth())
        Spacer(Modifier.height(44.dp))
        PrimaryButton(stringResource(R.string.welcome_start), onStart, Modifier.depth().fillMaxWidth(), arrow = true)
    }
}

@Composable
private fun Fact(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.background(Color(0x66140C06), CircleShape).glass(20.dp, 1.6f).padding(horizontal = 16.dp, vertical = 9.dp))
}
