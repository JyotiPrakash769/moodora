package app.moodora.android.ui.screens

import androidx.compose.foundation.layout.height
import app.moodora.android.ui.components.shimmer
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.moodora.android.voice.Speaker
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import app.moodora.android.data.CouplePick
import app.moodora.android.data.Partner
import app.moodora.android.ui.components.rememberReducedMotion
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

/** The second person's colour in Couple Mode; the first is Lavender. */
private val Amber = Color(0xFFFDE68A)

private val COUPLE_EXAMPLES = listOf(
    "Long week. I want something cosy and warm." to "I want to laugh, but nothing silly.",
    "Something romantic, maybe Korean." to "A thriller that keeps me guessing.",
    "We only have about 90 minutes." to "Nothing sad tonight, please.",
)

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
    val context = LocalContext.current
    val level by vm.recorder.level.collectAsStateWithLifecycle()
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    val speaking by speaker.speaking.collectAsStateWithLifecycle()
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startVoice() else vm.voiceDenied()
    }
    val onMic = {
        if (s.voice == Voice.Recording) {
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOff); vm.stopVoice()
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startVoice()
            else askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(s.voiceError) { if (s.voiceError != null) haptics.performHapticFeedback(HapticFeedbackType.Reject) }
    val c = s.couple
    val coupleShown = c != null && c.clarification == null
    val orbState = if (s.together) when {
        s.coupleThinking -> OrbState.Processing
        coupleShown -> OrbState.Responding
        s.first.text.isNotBlank() || s.second.text.isNotBlank() -> OrbState.Listening
        else -> OrbState.Idle
    } else when {
        s.thinking || s.voice == Voice.Transcribing -> OrbState.Processing
        s.voice == Voice.Recording -> OrbState.Listening
        r != null -> OrbState.Responding
        s.text.isNotBlank() -> OrbState.Listening
        else -> OrbState.Idle
    }
    val shrunk = if (s.together) s.coupleThinking || coupleShown else r != null
    val orbSize by animateDpAsState(if (!shrunk) 230.dp else 120.dp, spring(stiffness = Spring.StiffnessLow), label = "orbSize")
    val submit = { text: String -> if (text.isNotBlank()) haptics.performHapticFeedback(HapticFeedbackType.Confirm); vm.submit(text) }

    LaunchedEffect(Unit) { vm.refreshHistory() }
    // A gentle tick when results land, and a firmer one when VibeAI can't be reached.
    LaunchedEffect(r) { if (r != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    LaunchedEffect(s.error) { if (s.error) haptics.performHapticFeedback(HapticFeedbackType.Reject) }
    LaunchedEffect(c) {
        if (c != null) haptics.performHapticFeedback(if (c.clarification != null) HapticFeedbackType.Reject else HapticFeedbackType.SegmentTick)
    }
    LaunchedEffect(s.coupleError) { if (s.coupleError) haptics.performHapticFeedback(HapticFeedbackType.Reject) }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Violet.copy(alpha = .18f), Obsidian), radius = 1400f))) {
        Column(
            Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Orb(orbState, orbSize)
            ModeSwitch(s.together, vm::setTogether)
            AnimatedVisibility(!shrunk, enter = fadeIn(), exit = fadeOut()) {
                Crossfade(s.together, animationSpec = tween(250), label = "intro") { together ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (together) "Watching together?" else "How are you feeling?",
                            style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                        Text(if (together) "Each of you says how you feel. I’ll find something that works for both."
                            else "Or tell me how you’d like to feel. No spoilers, ever.", color = Silver, textAlign = TextAlign.Center)
                    }
                }
            }
            if (s.together) {
                Together(s, vm, signedIn == true, onOpen, onSignIn)
                return@Column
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
                MicButton(s.voice, level, enabled = !s.thinking, onClick = onMic)
                PillButton(if (s.thinking) "…" else if (s.clarifying) "Answer" else "Find", { vm.submit(s.text) },
                    style = PillStyle.Primary, enabled = s.text.isNotBlank() && !s.thinking, haptic = HapticFeedbackType.Confirm)
            }
            val voiceLine = when (s.voice) {
                Voice.Recording -> "Listening… tap ■ when you’re done. Your voice becomes text on MOODORA’s server and is never stored."
                Voice.Transcribing -> "Turning that into words…"
                Voice.Idle -> s.voiceError
            }
            AnimatedVisibility(voiceLine != null, enter = fadeIn(), exit = fadeOut()) {
                Text(voiceLine.orEmpty(), color = Silver, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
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
            if (s.thinking) Placeholders()
            if (r != null && !s.clarifying) {
                r.note?.let { Text(it, color = Silver, textAlign = TextAlign.Center) }
                val shown = r.items.filterNot { it.title.id in s.hidden }
                if (shown.isNotEmpty()) {
                    TextButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        if (speaking) speaker.stop()
                        else speaker.speak(shown.take(3).map { "${it.title.title}. ${it.explanation}" })
                    }) { Text(if (speaking) "■  Stop reading" else "🔊  Read the top picks aloud", color = Silver) }
                }
                Picks(r.items, s, vm, signedIn == true, onOpen, onSignIn)
                if (shown.isEmpty() && r.items.isNotEmpty()) Text("That’s all of them. Try describing it another way.", color = Silver)
                Text(
                    (if (r.personalised) "Shaped by your taste: what you’ve rated, saved and reacted to. " else "") +
                        "A title’s feel is VibeAI’s interpretation unless marked verified. Notes never include spoilers.",
                    color = Silver.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** While VibeAI thinks: three cards the shape of the picks to come. */
@Composable
private fun Placeholders() {
    repeat(3) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Graphite.copy(.5f)).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).shimmer())
            Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth(.6f).height(20.dp).clip(RoundedCornerShape(10.dp)).shimmer())
                Box(Modifier.fillMaxWidth(.4f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
                Box(Modifier.fillMaxWidth(.9f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
            }
        }
    }
}

/** Couple Mode: whom a pick suits, as words and the two people's colours. */
private data class Lean(val label: String, val colours: List<Color>)

/** The picks, staggered in; "Not my mood" slides one away. */
@Composable
private fun ColumnScope.Picks(
    items: List<Recommendation>, s: MoodState, vm: MoodViewModel, signedIn: Boolean, onOpen: (String) -> Unit,
    onSignIn: () -> Unit, lean: (Int) -> Lean? = { null },
) {
    val reduce = rememberReducedMotion()
    items.forEachIndexed { i, item ->
        key(item.title.id) {
            val delay = if (reduce) 0 else 60 * minOf(i, 8)
            AnimatedVisibility(
                item.title.id !in s.hidden,
                enter = if (reduce) fadeIn(tween(200)) else fadeIn(tween(350, delayMillis = delay)) +
                    slideInVertically(tween(450, delayMillis = delay)) { it / 3 },
                exit = if (reduce) fadeOut(tween(150)) + shrinkVertically(tween(150))
                    else slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(200)) + shrinkVertically(tween(250)),
            ) {
                Pick(item, saved = item.title.id in s.saved, liked = item.title.id in s.liked, signedIn = signedIn,
                    onOpen = onOpen, onSave = { vm.toggleSave(item.title.id) }, onSignIn = onSignIn,
                    onLike = { vm.toggleLike(item.title.id) }, onDismiss = { vm.notMyMood(item.title.id) }, lean = lean(i))
            }
        }
    }
}

/** "Just me" or "Together": a sliding pill, with a tick under the finger as it moves. */
@Composable
private fun ModeSwitch(together: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val reduce = rememberReducedMotion()
    val segment = 116.dp
    val x by animateDpAsState(if (together) segment else 0.dp,
        if (reduce) tween(0) else spring(dampingRatio = .78f, stiffness = Spring.StiffnessMediumLow), label = "modePill")
    Box(Modifier.clip(CircleShape).background(Graphite).border(1.dp, Color.White.copy(.08f), CircleShape).padding(4.dp)) {
        Box(Modifier.offset(x = x).width(segment).height(40.dp).clip(CircleShape).background(Ivory))
        Row {
            listOf(false to "Just me", true to "Together").forEach { (v, label) ->
                val selected = together == v
                val colour by animateColorAsState(if (selected) Obsidian else Silver, tween(200), label = "modeText")
                Box(
                    Modifier.width(segment).height(40.dp).clip(CircleShape).selectable(selected, role = Role.Tab) {
                        if (!selected) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onChange(v) }
                    },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = colour, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun clearFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
)

/** Names go into the explanations as written; the server accepts letters, digits, spaces and . ' - */
private fun cleanName(s: String) = s.filter { it.isLetterOrDigit() || it in " .'-" }.take(30)

@Composable
private fun PersonCard(first: Boolean, p: Partner, onChange: (Partner) -> Unit, question: String?, enabled: Boolean) {
    val colour = if (first) Lavender else Amber
    val named = p.name.trim()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Graphite)
            .border(1.dp, Color.White.copy(.08f), RoundedCornerShape(24.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(colour))
            TextField(p.name, { onChange(p.copy(name = cleanName(it))) }, Modifier.weight(1f), singleLine = true, enabled = enabled,
                textStyle = MaterialTheme.typography.labelLarge, colors = clearFieldColors(),
                placeholder = { Text(if (first) "You" else "Your partner", color = Silver, style = MaterialTheme.typography.labelLarge) })
        }
        TextField(p.text, { onChange(p.copy(text = it.take(1000))) },
            Modifier.fillMaxWidth().semantics {
                contentDescription = when { named.isNotEmpty() -> "How $named feels"; first -> "How you feel"; else -> "How your partner feels" }
            },
            minLines = 2, maxLines = 5, enabled = enabled, colors = clearFieldColors(),
            placeholder = { Text(if (first) "I’m tired and want something cosy…" else "I want to laugh, nothing scary…", color = Silver) })
        AnimatedVisibility(question != null, enter = fadeIn() + slideInVertically { -it / 3 }, exit = fadeOut()) {
            Text(question.orEmpty(), color = colour, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
    }
}

/** Couple Mode (spec §5.4): each person says how they feel; the picks are titles that work for both. */
@Composable
private fun ColumnScope.Together(s: MoodState, vm: MoodViewModel, signedIn: Boolean, onOpen: (String) -> Unit, onSignIn: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = s.couple
    val shown = c != null && c.clarification == null && !s.coupleThinking
    fun nameOf(p: Partner, first: Boolean) = p.name.trim().ifEmpty { if (first) "You" else "Your partner" }

    PersonCard(true, s.first, vm::onFirst, c?.clarification?.takeIf { c.clarificationFor == "first" }, !s.coupleThinking)
    PersonCard(false, s.second, vm::onSecond, c?.clarification?.takeIf { c.clarificationFor == "second" }, !s.coupleThinking)
    PillButton(if (s.coupleThinking) "Finding something for both of you…" else "Find picks for both", { vm.submitCouple() },
        style = PillStyle.Primary, enabled = s.coupleReady && !s.coupleThinking, haptic = HapticFeedbackType.Confirm)
    Text("These words are used for this search only and never saved, even if you keep a Mood AI history.",
        color = Silver, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)

    if (c == null && !s.coupleThinking) {
        COUPLE_EXAMPLES.forEach { (x, y) ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.dp, Color.White.copy(.1f), RoundedCornerShape(20.dp))
                    .clickable(onClickLabel = "Try this pair") {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        vm.submitCouple(s.first.copy(text = x), s.second.copy(text = y))
                    }.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text("“$x”", color = Lavender, style = MaterialTheme.typography.bodyMedium)
                Text("+ “$y”", color = Amber, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (shown) {
        listOf(Triple(c!!.first, nameOf(s.first, true), Lavender), Triple(c.second, nameOf(s.second, false), Amber))
            .forEach { (m, name, colour) ->
                if (m != null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
                        Text(name, color = Silver, style = MaterialTheme.typography.labelLarge)
                    }
                    Chips(m, max = 6)
                }
            }
    }
    if (c != null && !s.coupleThinking) {
        TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); vm.startOverCouple() }) {
            Text("Start over", color = Silver)
        }
    }
    if (s.coupleError) {
        Text("VibeAI is offline right now. It runs on the MOODORA server, which may be asleep. Try again shortly.",
            color = Silver, textAlign = TextAlign.Center)
    }
    if (s.coupleThinking) Placeholders()
    if (shown) {
        c!!.note?.let { Text(it, color = Silver, textAlign = TextAlign.Center) }
        fun lean(p: CouplePick) = when (p.suits) {
            "first" -> Lean("Leans towards ${nameOf(s.first, true)}", listOf(Lavender))
            "second" -> Lean("Leans towards ${nameOf(s.second, false)}", listOf(Amber))
            else -> Lean("Suits you both", listOf(Lavender, Amber))
        }
        Picks(c.items.map(CouplePick::asRecommendation), s, vm, signedIn, onOpen, onSignIn) { i -> lean(c.items[i]) }
        Text(
            (if (c.personalised) "Shaped by your taste as well as both of your moods. " else "") +
                "A title’s feel is VibeAI’s interpretation unless marked verified. Notes never include spoilers.",
            color = Silver.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MicButton(voice: Voice, level: Float, enabled: Boolean, onClick: () -> Unit) {
    val recording = voice == Voice.Recording
    val glow by animateDpAsState(if (recording) (4 + level * 12).dp else 0.dp, spring(stiffness = Spring.StiffnessMedium), label = "micGlow")
    Box(
        Modifier.padding(end = 6.dp).size(44.dp + glow * 2).clip(CircleShape).background(Lavender.copy(alpha = if (recording) .2f else 0f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (recording) Lavender else Color.Transparent)
                .clickable(enabled = enabled && voice != Voice.Transcribing, onClickLabel = if (recording) "Stop recording" else "Speak instead", onClick = onClick)
                .semantics { contentDescription = if (recording) "Stop recording" else "Speak instead" },
            contentAlignment = Alignment.Center,
        ) {
            when (voice) {
                Voice.Recording -> Box(Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(Obsidian))
                Voice.Transcribing -> CircularProgressIndicator(Modifier.size(18.dp), color = Silver, strokeWidth = 2.dp)
                Voice.Idle -> MicGlyph(if (enabled) Silver else Silver.copy(.4f))
            }
        }
    }
}

@Composable
private fun MicGlyph(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val stroke = Stroke(width = w * .08f, cap = StrokeCap.Round)
        drawRoundRect(color, topLeft = Offset(w * .37f, w * .12f), size = Size(w * .26f, w * .46f),
            cornerRadius = CornerRadius(w * .13f), style = stroke)
        drawArc(color, 0f, 180f, false, topLeft = Offset(w * .22f, w * .3f), size = Size(w * .56f, w * .46f), style = stroke)
        drawLine(color, Offset(w * .5f, w * .76f), Offset(w * .5f, w * .9f), strokeWidth = w * .08f, cap = StrokeCap.Round)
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
    onSave: () -> Unit, onSignIn: () -> Unit, onLike: () -> Unit, onDismiss: () -> Unit, lean: Lean? = null,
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
            lean?.let { l ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
                        l.colours.forEach { Box(Modifier.size(10.dp).clip(CircleShape).border(2.dp, Graphite, CircleShape).background(it)) }
                    }
                    Text(l.label, color = Ivory.copy(alpha = .9f), style = MaterialTheme.typography.labelMedium)
                }
            }
            Crossfade(r.explanation, animationSpec = tween(350), label = "note") { note ->
                Text(note, style = MaterialTheme.typography.bodyMedium, color = Ivory.copy(alpha = .9f))
            }
            r.because?.let { Text("Because you enjoyed $it", color = Lavender, style = MaterialTheme.typography.labelSmall) }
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
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Here’s what I understood", color = Silver, style = MaterialTheme.typography.bodyMedium)
        Chips(m, centred = true)
        m.clarification?.let { Text(it, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) }
    }
}

private val WISH_VERBS = setOf("laugh", "cry", "relax", "unwind", "smile", "think", "escape", "switch off", "zone out",
    "rest", "chill", "swoon", "be scared", "be moved", "be inspired")

/** "Want to feel hopeful", or "Want to laugh" when the wish is an action rather than a feeling. */
private fun wish(desired: String): String {
    val d = desired.trim().lowercase().removePrefix("to ").removePrefix("feel ")
    return if (d in WISH_VERBS) "Want to $d" else "Want to feel $d"
}

/** The interpretation as chips; past [max], a "+N more". */
@Composable
private fun Chips(m: MoodInterpretation, centred: Boolean = false, max: Int = 99) {
    val chips = listOfNotNull(
        m.currentMood?.let { "Feeling $it" },
        m.desiredMood?.let(::wish),
        m.contentType.takeIf { it != "any" },
    ) + m.genres + m.countries.map(::countryName) +
        listOfNotNull(m.intensity?.let { "$it intensity" }, m.ending.takeIf { it != "any" }?.let { "$it ending" }) + m.avoid.map { "Avoid $it" } +
        listOfNotNull(m.maxMinutes?.let { "Up to $it min" }, "Hidden gems".takeIf { m.hiddenGems })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, if (centred) Alignment.CenterHorizontally else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.take(max).forEach { c ->
            Text(c.replaceFirstChar { it.uppercase() }, color = Ivory, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(CircleShape).background(Lavender.copy(.12f))
                    .border(1.dp, Lavender.copy(.3f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        if (chips.size > max) {
            Text("+${chips.size - max} more", color = Silver, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}
