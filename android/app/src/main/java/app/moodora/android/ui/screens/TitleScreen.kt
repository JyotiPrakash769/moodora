package app.moodora.android.ui.screens

import app.moodora.android.ui.components.DetailSkeleton
import app.moodora.android.ui.components.TitleRow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.TitleDetail
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.LibraryActions
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.Poster
import app.moodora.android.ui.components.countryName
import app.moodora.android.ui.components.languageName
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Silver
import app.moodora.android.ui.theme.Violet

private val SHOWN = listOf("comfort", "romance", "hopefulness", "humour", "sadness", "suspense", "intensity", "inspiration")

@Composable
fun TitleScreen(vm: TitleViewModel, library: TitleLibraryViewModel, onBack: () -> Unit, onSignIn: () -> Unit, onOpen: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val similar by vm.similar.collectAsStateWithLifecycle()
    Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 140.dp)) {
        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) { Text("← Back", color = Silver) }
        when (val s = state) {
            Load.Loading -> DetailSkeleton()
            is Load.Failed -> ErrorState(s.message) { vm.load() }
            is Load.Ready -> {
                Detail(s.data) { LibraryActions(library, onSignIn) }
                if (similar.isNotEmpty()) {
                    // Name the feeling most of them share with this title, when there is one.
                    val top = similar.flatMap { it.sharedFeel }.groupingBy { it }.eachCount().maxByOrNull { it.value }
                    val heading = if (top != null && top.value * 2 >= similar.size) "Similar feeling · ${top.key}" else "Similar feeling"
                    Spacer(Modifier.height(28.dp))
                    TitleRow(heading, similar.map { it.title }, onOpen)
                }
            }
        }
    }
}

@Composable
private fun Detail(d: TitleDetail, actions: @Composable () -> Unit) {
    val t = d.summary
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Poster(t, Modifier.width(200.dp).align(Alignment.CenterHorizontally), full = true)
        Text(listOfNotNull(t.year?.toString(), countryName(t.country), languageName(t.language),
            t.runtimeMinutes?.let { "${it / 60}h ${it % 60}m" } ?: t.episodeCount?.let { "$it episodes" },
            d.episodeMinutes?.let { "$it min episodes" })
            .joinToString(" · "), color = Silver, style = MaterialTheme.typography.bodyMedium)
        Text(t.title, style = MaterialTheme.typography.displaySmall)
        if (t.originalTitle != t.title) Text(t.originalTitle, color = Silver, style = MaterialTheme.typography.titleMedium)
        Text(t.genres.joinToString("  ·  ") { it.replace('-', ' ') }, color = Lavender, style = MaterialTheme.typography.labelMedium)
        actions()
        d.synopsis?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        val directors = d.people.filter { it.role == "director" || it.role == "creator" }.map { it.name }
        val cast = d.people.filter { it.role == "cast" }.map { it.name }
        if (directors.isNotEmpty()) Text("Director  ·  " + directors.joinToString(), style = MaterialTheme.typography.bodyMedium)
        if (cast.isNotEmpty()) Text("Cast  ·  " + cast.joinToString(), color = Silver, style = MaterialTheme.typography.bodyMedium)

        d.emotionalProfile?.let { ep ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Graphite).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Emotional profile", style = MaterialTheme.typography.titleMedium)
                    Text(if (ep.verified) "Verified" else "Interpretation", color = Silver, style = MaterialTheme.typography.labelMedium)
                }
                SHOWN.filter { it in ep.scores }.forEachIndexed { i, k -> ScoreBar(k, ep.scores.getValue(k), i) }
                ep.endingTone?.let { EndingTone(it) }
            }
        }

        Text("Where to watch", style = MaterialTheme.typography.titleMedium)
        Text("No verified availability yet for your region. MOODORA only lists authorised services it can confirm.",
            color = Silver, style = MaterialTheme.typography.bodyMedium)
        if (d.sources.isNotEmpty()) {
            val poster = if (t.posterUrl != null && d.sources.any { it.name == "TVmaze" }) " · Poster via TVmaze" else ""
            Text("Data from " + d.sources.joinToString { "${it.name} (${it.licence})" } + poster,
                color = Silver.copy(alpha = .6f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ScoreBar(label: String, score: Int, index: Int) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(score) { p.animateTo(score / 10f, tween(600, delayMillis = 100 + index * 50)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label.replaceFirstChar { it.uppercase() }, color = Silver, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(100.dp))
        Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = .06f))) {
            Box(Modifier.fillMaxWidth(p.value).height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(listOf(Violet, Lavender))))
        }
        Text("$score", color = Silver, modifier = Modifier.width(28.dp).padding(start = 8.dp))
    }
}

/** How a story ends is itself a spoiler, so it stays hidden until asked for. */
@Composable
private fun EndingTone(tone: String) {
    var shown by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    if (shown) Text("Ending tone: $tone", color = Silver, style = MaterialTheme.typography.bodyMedium)
    else TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); shown = true },
        contentPadding = PaddingValues(0.dp)) { Text("Show ending tone (mild spoiler)", color = Silver) }
}
