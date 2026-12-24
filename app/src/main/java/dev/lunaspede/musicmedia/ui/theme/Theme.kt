package dev.lunaspede.musicmedia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF070B10)
val Ink2 = Color(0xFF0D141C)
val Glass = Color(0x26FFFFFF)
val GlassStrong = Color(0x40FFFFFF)
val GlassBorder = Color(0x33FFFFFF)
val GlassBorderSoft = Color(0x1AFFFFFF)
val Accent = Color(0xFF8ED8FF)
val Accent2 = Color(0xFFC7A6FF)
val AccentWarm = Color(0xFFFFCFA3)
val TextPrimary = Color(0xFFF3F7FB)
val TextSecondary = Color(0xFFB7C4D1)
val TextTertiary = Color(0xFF7F8C99)

private val DarkColors = darkColorScheme(
    primary = Accent,
    secondary = Accent2,
    background = Ink,
    surface = Ink2,
    onPrimary = Color(0xFF06202A),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF18222D),
    onSurfaceVariant = TextSecondary
)

@Composable
fun MusicMediaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}
