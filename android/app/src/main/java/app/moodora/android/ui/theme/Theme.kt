package app.moodora.android.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.moodora.android.R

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

// Bundled variable fonts (SIL OFL 1.1, see android/FONTS-OFL.txt): the same Manrope and Fraunces as the website.
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variable(res: Int, weight: FontWeight) =
    Font(res, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Manrope = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { variable(R.font.manrope, it) },
)
val Fraunces = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { variable(R.font.fraunces, it) })

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Manrope, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Manrope, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Manrope, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

/** True when movement should be kept to a minimum: the account's setting, or the phone's "Remove animations". */
val LocalReduceMotion = compositionLocalOf { false }

object Motion {
    /** The given spec, or an instant change when motion is reduced. */
    @Composable
    @ReadOnlyComposable
    fun <T> spec(full: AnimationSpec<T>): AnimationSpec<T> = if (LocalReduceMotion.current) snap() else full
}

@Composable
fun MoodoraTheme(reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    // The root Surface sets the default content colour; without it Compose text falls back to black.
    CompositionLocalProvider(LocalReduceMotion provides (reduceMotion || systemOff)) {
        MaterialTheme(colorScheme = Colors, typography = Type) {
            Surface(color = Obsidian, contentColor = Ivory, content = content)
        }
    }
}
