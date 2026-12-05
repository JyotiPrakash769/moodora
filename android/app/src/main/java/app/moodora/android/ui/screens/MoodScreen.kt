package app.moodora.android.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.MoodInterpretation
import app.moodora.android.data.Recommendation
import app.moodora.android.ui.components.Orb
import app.moodora.android.ui.components.OrbState
import app.moodora.android.ui.components.PillButton
import app.moodora.android.ui.components.PillStyle
import app.moodora.android.ui.components.Poster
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

@Composable
fun MoodScreen(vm: MoodViewModel, onOpen: (String) -> Unit, onSignIn: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val r = s.result
    val m = r?.interpretation
    val orbState = when {
        s.thinking -> OrbState.Processing
        r != null -> OrbState.Responding
        s.text.isNotBlank() -> OrbState.Listening
        else -> OrbState.Idle
    }
    val orbSize by animateDpAsState(if (r == null) 230.dp else 120.dp, spring(stiffness = Spring.StiffnessLow), label = "orbSize")
    val submit = { text: String -> if (text.isNotBlank()) haptics.performHapticFeedback(HapticFeedbackType.Confirm); vm.submit(text) }

    LaunchedEffect(Unit) { vm.refreshHistory() }
    // A gentle tick when results land, and a firmer one when VibeAI can't be reached.
    LaunchedEffect(r) { if (r != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    LaunchedEffect(s.error) { if (s.error) haptics.performHapticFeedback(HapticFeedbackType.Reject) }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Violet.copy(alpha = .18f), Obsidian), radius = 1400f))) {
        Column(
            Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Orb(orbState, orbSize)
            AnimatedVisibility(r == null, exit = fadeOut()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("How are you feeling?", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Text("Or tell me how you’d like to feel. No spoilers, ever.", color = Silver, textAlign = TextAlign.Center)
                }
            }
            AnimatedVisibility(m != null, enter = fadeIn() + slideInVertically { it / 4 }) {
                m?.let { Understanding(it) }
            }
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Graphite).border(1.dp, Color.White.copy(.08f), CircleShape).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    s.text, vm::onText, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text(if (s.clarifying) "Your answer…" else "I’m lonely and want something hopeful…", color = Silver) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit(s.text) }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                PillButton(if (s.thinking) "…" else if (s.clarifying) "Answer" else "Find", { vm.submit(s.text) },
                    style = PillStyle.Primary, enabled = s.text.isNotBlank() && !s.thinking, haptic = HapticFeedbackType.Confirm)
            }
            if (r == null && !s.thinking) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EXAMPLES.forEach { e ->
                        Text(e, color = Silver, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clip(CircleShape).border(1.dp, Color.White.copy(.1f), CircleShape)
                                .clickable { submit(e) }.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                if (s.history.isNotEmpty()) RecentMoods(s.history.take(6).map { it.id to it.text }, { submit(it) }, vm::forget)
            }
            if (r != null && !s.thinking) {
                TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); vm.startOver() }) {
                    Text("Start over", color = Silver)
                }
            }
            if (s.error) {
                Text("VibeAI is offline right now. It runs on the MOODORA server, which may be asleep. Try again shortly.",
                    color = Silver, textAlign = TextAlign.Center)
            }
            if (r != null && !s.clarifying) {
                r.note?.let { Text(it, color = Silver, textAlign = TextAlign.Center) }
                val shown = r.items.filterNot { it.title.id in s.hidden }
                r.items.forEachIndexed { i, item ->
                    key(item.title.id) {
                        AnimatedVisibility(
                            item.title.id !in s.hidden,
                            enter = fadeIn(tween(350, delayMillis = 60 * minOf(i, 8))) + slideInVertically(tween(450, delayMillis = 60 * minOf(i, 8))) { it / 3 },
                            exit = slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(200)) + shrinkVertically(tween(250)),
                        ) {
                            Pick(item, saved = item.title.id in s.saved, liked = item.title.id in s.liked, signedIn = signedIn == true,
                                onOpen = onOpen, onSave = { vm.toggleSave(item.title.id) }, onSignIn = onSignIn,
                                onLike = { vm.toggleLike(item.title.id) }, onDismiss = { vm.notMyMood(item.title.id) })
                        }
                    }
                }
                if (shown.isEmpty() && r.items.isNotEmpty()) Text("That’s all of them. Try describing it another way.", color = Silver)
                Text(
                    (if (r.personalised) "Shaped by your preferences and feedback. " else "") +
                        "A title’s feel is VibeAI’s interpretation unless marked verified. Notes never include spoilers.",
                    color = Silver.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RecentMoods(items: List<Pair<String, String>>, onRun: (String) -> Unit, onForget: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("YOUR RECENT MOODS", color = Silver, style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (id, text) ->
                Row(Modifier.clip(CircleShape).background(Lavender.copy(.06f)).border(1.dp, Lavender.copy(.2f), CircleShape),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(text, color = Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.widthIn(max = 220.dp).clickable { onRun(text) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp))
                    Text("×", color = Silver, modifier = Modifier.semantics { contentDescription = "Forget “$text”" }
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.ToggleOff); onForget(id) }
                        .padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun Pick(
    r: Recommendation, saved: Boolean, liked: Boolean, signedIn: Boolean, onOpen: (String) -> Unit,
    onSave: () -> Unit, onSignIn: () -> Unit, onLike: () -> Unit, onDismiss: () -> Unit,
) {
    val t = r.title
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Graphite.copy(alpha = .75f))
            .border(1.dp, Color.White.copy(.05f), RoundedCornerShape(24.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).clickable { onOpen(t.id) }) {
            Poster(t, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onOpen(t.id) })
            Text(listOfNotNull(t.year?.toString(), countryName(t.country)).joinToString(" · "), color = Silver,
                style = MaterialTheme.typography.bodySmall)
            Crossfade(r.explanation, animationSpec = tween(350), label = "note") { note ->
                Text(note, style = MaterialTheme.typography.bodyMedium, color = Ivory.copy(alpha = .9f))
            }
            if (r.feel.isNotEmpty()) {
                Text("Feels " + r.feel.joinToString(" · ") + if (r.feelVerified) "" else " · interpretation",
                    color = Silver, style = MaterialTheme.typography.labelSmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)) {
                if (signedIn) {
                    PillButton(if (saved) "✓ Saved" else "Save", onSave, style = if (saved) PillStyle.Active else PillStyle.Primary,
                        haptic = if (saved) HapticFeedbackType.ToggleOff else HapticFeedbackType.Confirm)
                } else {
                    PillButton("Save", onSignIn, style = PillStyle.Primary)  // signs in first
                }
                PillButton(if (liked) "♥ More like this" else "♡ More like this", onLike,
                    style = if (liked) PillStyle.Active else PillStyle.Quiet,
                    haptic = if (liked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                PillButton("Not my mood", onDismiss, haptic = HapticFeedbackType.Reject)
            }
        }
    }
}

@Composable
private fun Understanding(m: MoodInterpretation) {
    val chips = listOfNotNull(
        m.currentMood?.let { "Feeling $it" },
        m.desiredMood?.let { "Want to feel $it" },
        m.contentType.takeIf { it != "any" },
    ) + m.genres + m.countries.map(::countryName) +
        listOfNotNull(m.intensity?.let { "$it intensity" }, m.ending.takeIf { it != "any" }?.let { "$it ending" }) + m.avoid.map { "Avoid $it" }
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
