package app.moodora.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.MoodInterpretation
import app.moodora.android.ui.components.Orb
import app.moodora.android.ui.components.OrbState
import app.moodora.android.ui.components.TitleCard
import app.moodora.android.ui.components.countryName
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Obsidian
import app.moodora.android.ui.theme.Silver
import app.moodora.android.ui.theme.Violet

private val EXAMPLES = listOf(
    "I had a terrible day. I want something comforting.",
    "A suspenseful thriller with an unpredictable ending.",
    "A light-hearted Korean drama with a happy ending.",
    "Something that makes me feel motivated.",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodScreen(vm: MoodViewModel, onOpen: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val m = s.interpretation
    val orbState = when {
        s.thinking -> OrbState.Processing
        m != null -> OrbState.Responding
        s.text.isNotBlank() -> OrbState.Listening
        else -> OrbState.Idle
    }
    val orbSize by animateDpAsState(if (m == null) 230.dp else 130.dp, label = "orbSize")
    val submit = { text: String -> haptics.performHapticFeedback(HapticFeedbackType.Confirm); vm.submit(text) }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Violet.copy(alpha = .18f), Obsidian), radius = 1400f))) {
        Column(
            Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Orb(orbState, orbSize)
            AnimatedVisibility(m == null, exit = fadeOut()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("How are you feeling?", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Text("Or tell me how you’d like to feel. No spoilers, ever.", color = Silver, textAlign = TextAlign.Center)
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Graphite).border(1.dp, Color.White.copy(.08f), CircleShape).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    s.text, vm::onText, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("I’m lonely and want something hopeful…", color = Silver) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit(s.text) }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                Button(onClick = { submit(s.text) }, enabled = s.text.isNotBlank() && !s.thinking,
                    colors = ButtonDefaults.buttonColors(containerColor = Ivory, contentColor = Obsidian)) {
                    Text(if (s.thinking) "…" else "Find", fontWeight = FontWeight.SemiBold)
                }
            }
            if (m == null && !s.thinking) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EXAMPLES.forEach { e ->
                        Text(e, color = Silver, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clip(CircleShape).border(1.dp, Color.White.copy(.1f), CircleShape)
                                .clickable { submit(e) }.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            if (s.error) {
                Text("VibeAI is offline right now — it runs on the MOODORA server, which may be asleep. Try again shortly.",
                    color = Silver, textAlign = TextAlign.Center)
            }
            AnimatedVisibility(m != null, enter = fadeIn() + slideInVertically { it / 4 }) {
                m?.let { Understanding(it) }
            }
            if (s.candidates.isNotEmpty()) {
                Text("EARLY PREVIEW · EMOTIONAL RANKING ARRIVES WITH THE VIBEAI MVP", color = Silver,
                    style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
                    maxItemsInEachRow = 2) {
                    s.candidates.forEachIndexed { i, t -> TitleCard(t, i, onOpen, Modifier.width(150.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Understanding(m: MoodInterpretation) {
    val chips = listOfNotNull(
        m.currentMood?.let { "Feeling $it" },
        m.desiredMood?.let { "Want to feel $it" },
        m.contentType.takeIf { it != "any" },
    ) + m.genres + m.countries.map(::countryName) +
        listOfNotNull(m.ending.takeIf { it != "any" }?.let { "$it ending" }) + m.avoid.map { "Avoid $it" }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Here’s what I understood", color = Silver, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { c ->
                Text(c.replaceFirstChar { it.uppercase() }, color = Ivory, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clip(CircleShape).background(Lavender.copy(.12f))
                        .border(1.dp, Lavender.copy(.3f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        m.clarification?.let { Text(it, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) }
    }
}
