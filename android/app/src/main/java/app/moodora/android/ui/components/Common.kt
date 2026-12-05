package app.moodora.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.moodora.android.data.TitleSummary
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Silver
import coil3.compose.AsyncImage
import java.util.Locale

fun countryName(code: String?) = code?.let { Locale.Builder().setRegion(it).build().displayCountry } ?: ""
fun languageName(code: String?) = code?.let { Locale.forLanguageTag(it).displayLanguage } ?: ""

/** Licensed artwork when available, otherwise a deterministic violet gradient with the title. */
@Composable
fun Poster(t: TitleSummary, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).aspectRatio(2f / 3f)) {
        if (t.posterUrl != null) {
            AsyncImage(t.posterUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val hue = 220f + (t.id.hashCode().mod(90))
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(Color.hsv(hue, .55f, .45f), Color.hsv((hue + 30) % 360, .5f, .2f), Graphite),
                    ),
                ),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(t.title, style = MaterialTheme.typography.headlineMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = Ivory, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(12.dp))
            }
        }
    }
}

@Composable
fun TitleCard(t: TitleSummary, index: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    // Staggered entrance (spec §7.4); capped so long lists don't wait.
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(350, delayMillis = minOf(index, 8) * 40)) }
    Column(
        modifier
            .graphicsLayer { alpha = anim.value; translationY = (1 - anim.value) * 40f }
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onOpen(t.id) },
    ) {
        Poster(t, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(t.year?.toString(), countryName(t.country)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium, color = Silver, maxLines = 1)
    }
}

@Composable
fun TitleRow(heading: String, items: List<TitleSummary>, onOpen: (String) -> Unit) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(items, key = { _, t -> t.id }) { i, t -> TitleCard(t, i, onOpen, Modifier.width(140.dp)) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(24.dp)).background(Graphite).padding(20.dp)) {
        Text("Can’t reach MOODORA right now.", style = MaterialTheme.typography.titleMedium)
        Text("$message. The server may be offline — try again shortly.", color = Silver,
            style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) { Text("Retry", color = Ivory) }
    }
}

@Composable
fun LoadingBlock() {
    Box(Modifier.fillMaxWidth().padding(20.dp).height(180.dp).clip(RoundedCornerShape(24.dp)).background(Graphite))
}
