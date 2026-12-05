package app.moodora.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Obsidian
import app.moodora.android.ui.theme.Silver
import app.moodora.android.ui.theme.Violet
import kotlin.math.cos
import kotlin.math.sin

enum class PillStyle { Primary, Active, Quiet, Danger }

/** The app's button: a pill that dips slightly under the finger. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Quiet,
    enabled: Boolean = true,
    haptic: HapticFeedbackType = HapticFeedbackType.ContextClick,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f, spring(stiffness = Spring.StiffnessHigh), label = "press")
    val (bg, fg, border) = when (style) {
        PillStyle.Primary -> Triple(Ivory, Obsidian, Color.Transparent)
        PillStyle.Active -> Triple(Lavender.copy(alpha = .16f), Ivory, Lavender.copy(alpha = .45f))
        PillStyle.Quiet -> Triple(Color.Transparent, Ivory, Color.White.copy(alpha = .14f))
        PillStyle.Danger -> Triple(Color(0xFFF0A0A8), Obsidian, Color.Transparent)
    }
    val bgAnimated by animateColorAsState(bg, label = "pill-bg")
    Box(
        modifier.scale(scale).clip(CircleShape).background(bgAnimated).border(BorderStroke(1.dp, border), CircleShape)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(haptic); onClick()
            }
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) fg else fg.copy(alpha = .5f), fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(if (on) Lavender.copy(alpha = .16f) else Color.Transparent, label = "chip")
    val border by animateColorAsState(if (on) Lavender.copy(alpha = .5f) else Color.White.copy(alpha = .1f), label = "chip-b")
    Text(
        text, color = if (on) Ivory else Silver, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.clip(CircleShape).background(bg).border(1.dp, border, CircleShape)
            .clickable(role = Role.Checkbox) {
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn); onClick()
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
fun ChipGroup(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** A setting row with a springy switch. */
@Composable
fun SwitchRow(label: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val knob by animateDpAsState(if (on) 22.dp else 2.dp, spring(dampingRatio = .65f, stiffness = 700f), label = "knob")
    val track by animateColorAsState(if (on) Violet else Color.White.copy(alpha = .1f), label = "track")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Switch) {
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn); onChange(!on)
            }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = Silver, style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.width(48.dp).height(28.dp).clip(CircleShape).background(track)) {
            Box(Modifier.offset(x = knob, y = 4.dp).size(20.dp).clip(CircleShape).background(Ivory))
        }
    }
}

/** Five stars with half steps: the left half of a star is an odd score out of ten. */
@Composable
fun Stars(value: Int?, onRate: (Int) -> Unit, enabled: Boolean = true) {
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..5) {
            val fill = ((value ?: 0) - (star - 1) * 2).coerceIn(0, 2)
            val pop by animateFloatAsState(if (fill > 0) 1f else .9f, spring(dampingRatio = .45f, stiffness = 500f), label = "star")
            Box(Modifier.size(40.dp).scale(pop)) {
                StarShape(fill, Modifier.fillMaxWidth().fillMaxHeight().padding(4.dp))
                Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                    for (half in 0..1) {
                        val v = star * 2 - 1 + half
                        Box(Modifier.weight(1f).fillMaxHeight()
                            .semantics { contentDescription = "${v / 2.0} of 5 stars" }
                            .clickable(enabled = enabled, indication = null, interactionSource = null, role = Role.Button) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onRate(v)
                            })
                    }
                }
            }
        }
        value?.let { Text("${it / 2.0}".removeSuffix(".0"), color = Silver, modifier = Modifier.padding(start = 6.dp)) }
    }
}

@Composable
private fun StarShape(fill: Int, modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2 + size.height * .04f)
        val outer = size.minDimension / 2
        val inner = outer * .45f
        val path = Path().apply {
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) outer else inner
                val a = Math.toRadians((-90 + i * 36).toDouble())
                val p = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        if (fill > 0) clipRect(right = size.width * fill / 2f) { drawPath(path, Lavender) }
        drawPath(path, if (fill > 0) Lavender else Silver, style = Stroke(width = 1.3.dp.toPx()))
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = true,
    supporting: String? = null,
) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = singleLine, modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text, autoCorrectEnabled = !password && singleLine.not()),
        supportingText = supporting?.let { { Text(it, color = Silver) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Lavender, unfocusedBorderColor = Color.White.copy(alpha = .12f),
            focusedLabelColor = Lavender, unfocusedLabelColor = Silver, cursorColor = Lavender,
            focusedContainerColor = Graphite, unfocusedContainerColor = Graphite,
        ),
    )
}

@Composable
fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Graphite).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}
