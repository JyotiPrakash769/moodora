package app.moodora.android.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Violet

enum class OrbState { Idle, Listening, Processing, Responding }

@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** VibeAI orb drawn on a single Canvas — cheap enough for midrange devices. */
@Composable
fun Orb(state: OrbState, size: Dp = 220.dp, modifier: Modifier = Modifier) {
    val reduce = rememberReducedMotion()
    val t = rememberInfiniteTransition(label = "orb")
    val breathe by t.animateFloat(1f, if (reduce) 1f else 1.06f,
        infiniteRepeatable(tween(if (state == OrbState.Listening) 1200 else 4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), "breathe")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (state == OrbState.Processing) 2500 else 14000, easing = LinearEasing)), "spin")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), "ring")

    Canvas(modifier.size(size).semantics { contentDescription = "VibeAI is ${state.name.lowercase()}" }) {
        val r = this.size.minDimension / 2 * 0.62f * breathe
        drawCircle(Brush.radialGradient(listOf(Violet.copy(alpha = .35f), Color.Transparent), center, r * 1.7f), r * 1.7f)
        if (state == OrbState.Listening && !reduce) {
            for (i in 0..2) {
                val p = (ring + i / 3f) % 1f
                drawCircle(Lavender.copy(alpha = (1 - p) * .5f), r * (1f + p * .7f), style = Stroke(2f))
            }
        }
        rotate(if (reduce) 0f else spin) {
            drawCircle(Brush.sweepGradient(listOf(Lavender, Violet, Ivory.copy(alpha = .4f), Lavender), center), r)
        }
        drawCircle(
            Brush.radialGradient(listOf(Ivory.copy(alpha = .85f), Lavender.copy(alpha = .4f), Color(0xFF09090D)),
                center = Offset(center.x - r * .25f, center.y - r * .3f), radius = r),
            r * .82f,
        )
    }
}
