package app.moodora.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Obsidian = Color(0xFF09090D)
val Graphite = Color(0xFF15151C)
val Ivory = Color(0xFFF2F0ED)
val Silver = Color(0xFF92919D)
val Lavender = Color(0xFFA78BFA)
val Violet = Color(0xFF7662C9)

private val Colors = darkColorScheme(
    primary = Lavender, onPrimary = Obsidian, secondary = Violet,
    background = Obsidian, onBackground = Ivory, surface = Graphite, onSurface = Ivory,
    surfaceVariant = Graphite, onSurfaceVariant = Silver, outline = Color(0x1AFFFFFF),
)

// Manrope ships as a downloadable font in a later pass; system sans keeps the APK small for now.
private val Type = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
)

@Composable
fun MoodoraTheme(content: @Composable () -> Unit) {
    // The root Surface sets the default content colour; without it Compose text falls back to black.
    MaterialTheme(colorScheme = Colors, typography = Type) {
        Surface(color = Obsidian, contentColor = Ivory, content = content)
    }
}
