package uk.jj.psppro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uk.jj.psppro.R

/** PSPPro palette: deep black-navy glass with soft blue light. */
object Pal {
    val Void = Color(0xFF03050B)
    val Night = Color(0xFF070B17)
    val Deep = Color(0xFF0B1226)
    val Bar = Color(0xFF0A0F1E)
    val Glass = Color(0x14FFFFFF)
    val GlassStrong = Color(0x24FFFFFF)
    val Hairline = Color(0x1FFFFFFF)
    val Blue = Color(0xFF3D8BFF)
    val Cyan = Color(0xFF6FD3FF)
    val Violet = Color(0xFF8A7CFF)
    val Gold = Color(0xFFFFC857)
    val Text = Color(0xFFEEF2FF)
    val Muted = Color(0xFF8B95B2)
    val Faint = Color(0xFF59627C)
    val Danger = Color(0xFFFF6B7A)
    val Success = Color(0xFF5BE3A5)
}

/** Accent colours the library waves can take (PSP style colour themes). */
@Immutable
data class Accent(val name: String, val main: Color, val glow: Color, val deep: Color)

val Accents = listOf(
    Accent("Classic blue", Color(0xFF3D8BFF), Color(0xFF6FD3FF), Color(0xFF0B1A3D)),
    Accent("Violet", Color(0xFF8A7CFF), Color(0xFFC3B8FF), Color(0xFF1A1440)),
    Accent("Crimson", Color(0xFFFF4D6D), Color(0xFFFF9BAE), Color(0xFF3A0B17)),
    Accent("Emerald", Color(0xFF2FD39A), Color(0xFF9BF5D3), Color(0xFF07291E)),
    Accent("Amber", Color(0xFFFFA23D), Color(0xFFFFD49B), Color(0xFF3A230B)),
    Accent("Rose", Color(0xFFFF6FB5), Color(0xFFFFB8DB), Color(0xFF3A0B26)),
    Accent("Teal", Color(0xFF22C7D6), Color(0xFF9BEFF7), Color(0xFF062C31)),
    Accent("Silver", Color(0xFFB8C4DC), Color(0xFFFFFFFF), Color(0xFF1C2230)),
)

val LocalAccent = staticCompositionLocalOf { Accents[0] }

@OptIn(ExperimentalTextApi::class)
private fun outfit(weight: Int) = Font(
    R.font.outfit_var,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

@OptIn(ExperimentalTextApi::class)
val Outfit = FontFamily(
    outfit(200), outfit(300), outfit(400), outfit(500), outfit(600), outfit(700), outfit(800)
)

private val Type = Typography(
    displayLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(700), fontSize = 44.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(700), fontSize = 34.sp),
    headlineLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(700), fontSize = 28.sp),
    headlineMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 24.sp),
    headlineSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 20.sp),
    titleLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(400), fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 14.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(600), fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight(500), fontSize = 11.sp, letterSpacing = 0.4.sp),
)

@Composable
fun PspProTheme(accent: Accent = Accents[0], content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = accent.main,
        onPrimary = Color.White,
        primaryContainer = accent.deep,
        onPrimaryContainer = Pal.Text,
        secondary = accent.glow,
        onSecondary = Pal.Void,
        background = Pal.Void,
        onBackground = Pal.Text,
        surface = Pal.Night,
        onSurface = Pal.Text,
        surfaceVariant = Pal.Deep,
        onSurfaceVariant = Pal.Muted,
        surfaceContainer = Pal.Bar,
        surfaceContainerHigh = Pal.Deep,
        surfaceContainerHighest = Color(0xFF121A33),
        outline = Pal.Hairline,
        outlineVariant = Pal.Hairline,
        error = Pal.Danger,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}
