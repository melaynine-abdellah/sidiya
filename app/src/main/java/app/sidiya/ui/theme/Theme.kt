package app.sidiya.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sidiya.R
import app.sidiya.ui.format.Format
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.format.MoneyStyle
import java.time.LocalDate
import java.util.Locale

/**
 * Black, and one warm light behind it. Ember is what is chosen or acts, amber is what waits for the user,
 * green is money coming in and all being well; everything else is glass over the black.
 */
object SidiyaColors {
    val Bg = Color(0xFF080706)
    val Surface = Color(0xFF171311)
    val Surface2 = Color(0xFF241E1A)
    val Border = Color(0xFF3B322C)
    val Ember = Color(0xFFE0631A)
    val EmberDeep = Color(0xFF7A2D08)
    val EmberLight = Color(0xFFFFA364)
    val Amber = Color(0xFFFFB02E)
    val Green = Color(0xFF55C873)
    val Text = Color(0xFFFFFFFF)
    val Muted = Color(0xFFABA39D)
    val Muted2 = Color(0xFF857C75)
}

/** The color of the waves on a card, from where the light falls to where it is lost: one for each payment app. */
enum class CardMaterial(val hot: Color, val warm: Color, val deep: Color) {
    Amber(Color(0xFFFFB31A), Color(0xFFE2660F), Color(0xFF4A1803)),
    Ember(Color(0xFFFF8A3C), Color(0xFFC23F0C), Color(0xFF3A0F04)),
    Copper(Color(0xFFFFD3A0), Color(0xFFA8683A), Color(0xFF2E1709)),
    Smoke(Color(0xFFF2EDE8), Color(0xFF8A817A), Color(0xFF1E1A17)),
}

/** Static weights: variation settings on a variable resource font are not applied on every device. */
val Mulish = FontFamily(
    Font(R.font.mulish_regular, FontWeight.Normal),
    Font(R.font.mulish_semibold, FontWeight.SemiBold),
    Font(R.font.mulish_bold, FontWeight.Bold),
    Font(R.font.mulish_extrabold, FontWeight.ExtraBold),
)

/** For the one amount a screen is about: Brunson, or Mulish where that is not at hand (see build.gradle.kts). It is heavy and has a single weight; Arabic digits come from the phone's own font. */
val Figures = FontFamily(Font(R.font.figures))

private val base = Typography()

/**
 * Arabic letters join, and any letter spacing tears them apart: in Arabic every style has none.
 * Mulish has no Arabic letters; the phone's own Arabic font takes over for them.
 */
private fun typography(arabic: Boolean): Typography {
    fun TextStyle.m(spacing: Double = 0.0) = copy(fontFamily = Mulish, letterSpacing = if (arabic) 0.sp else spacing.sp)
    return Typography(
        displayLarge = base.displayLarge.m(),
        displayMedium = base.displayMedium.m(-0.8).copy(fontWeight = FontWeight.Normal, fontSize = 40.sp),
        displaySmall = base.displaySmall.m(-0.6).copy(fontWeight = FontWeight.Normal, fontSize = 34.sp),
        headlineLarge = base.headlineLarge.m().copy(fontWeight = FontWeight.Normal),
        headlineMedium = base.headlineMedium.m().copy(fontWeight = FontWeight.Normal),
        headlineSmall = base.headlineSmall.m().copy(fontWeight = FontWeight.Normal, fontSize = 22.sp),
        titleLarge = base.titleLarge.m().copy(fontWeight = FontWeight.Normal, fontSize = 20.sp),
        titleMedium = base.titleMedium.m(0.15).copy(fontWeight = FontWeight.Medium, fontSize = 16.sp),
        titleSmall = base.titleSmall.m(0.1).copy(fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.m(0.2).copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = base.bodyMedium.m(0.2).copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = base.bodySmall.m(0.2).copy(fontSize = 12.sp),
        labelLarge = base.labelLarge.m(0.1).copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
        labelMedium = base.labelMedium.m(0.2).copy(fontWeight = FontWeight.Medium, fontSize = 12.sp),
        labelSmall = base.labelSmall.m(0.3).copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
    )
}

/** Letter spacing for small capitals, which only Latin text has. */
@Composable
fun spaced(latin: Double): TextUnit = if (LocalFormat.current.arabic) 0.sp else latin.sp

/** Read anew whenever the app comes to the front. */
@Composable
fun today(): LocalDate {
    var day by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        day = LocalDate.now()
        onPauseOrDispose { }
    }
    return day
}

@Composable
fun SidiyaTheme(money: MoneyStyle = MoneyStyle(), content: @Composable () -> Unit) {
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    // The clock of Material takes its digits from the default of the process. On a new day "today" is another one everywhere.
    val format = remember(resources, configuration, money, today()) { Format(resources, money).also { Locale.setDefault(it.clock) } }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SidiyaColors.Ember,
            onPrimary = Color.White,
            secondary = SidiyaColors.Text,
            onSecondary = SidiyaColors.Bg,
            background = SidiyaColors.Bg,
            onBackground = SidiyaColors.Text,
            surface = SidiyaColors.Surface,
            onSurface = SidiyaColors.Text,
            // Menus, sheets, dialogs and pickers use these; left out, they would be grey.
            surfaceContainerLowest = SidiyaColors.Bg,
            surfaceContainerLow = SidiyaColors.Surface,
            surfaceContainer = SidiyaColors.Surface,
            surfaceContainerHigh = SidiyaColors.Surface2,
            surfaceContainerHighest = SidiyaColors.Border,
            secondaryContainer = SidiyaColors.Border,
            onSecondaryContainer = SidiyaColors.Text,
            primaryContainer = SidiyaColors.EmberDeep,
            onPrimaryContainer = SidiyaColors.EmberLight,
            tertiary = SidiyaColors.EmberLight,
            tertiaryContainer = SidiyaColors.EmberDeep,
            onTertiaryContainer = SidiyaColors.EmberLight,
            surfaceVariant = SidiyaColors.Surface2,
            onSurfaceVariant = SidiyaColors.Muted,
            outline = SidiyaColors.Border,
            outlineVariant = SidiyaColors.Border,
            error = SidiyaColors.Amber,
        ),
        typography = remember(format.arabic) { typography(format.arabic) },
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp),
        ),
    ) {
        // Screens draw their own background instead of a Surface, so set the text color here.
        CompositionLocalProvider(LocalContentColor provides SidiyaColors.Text, LocalFormat provides format, content = content)
    }
}
