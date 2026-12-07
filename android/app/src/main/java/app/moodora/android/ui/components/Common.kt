package app.moodora.android.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.moodora.android.ui.theme.LocalReduceMotion
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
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
import androidx.compose.ui.unit.sp
import app.moodora.android.data.TitleSummary
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Silver
import coil3.compose.AsyncImage
import java.util.Locale

fun countryName(code: String?) = code?.let { Locale.Builder().setRegion(it).build().displayCountry } ?: ""
fun languageName(code: String?) = code?.let { Locale.forLanguageTag(it).displayLanguage } ?: ""

/**
 * Licensed artwork when available, otherwise a deterministic violet gradient with the title. The gradient also
 * shows while the image loads, and the image fades in over it. Rows use the card-sized rendition; [full] is for
 * the title page.
 */
@Composable
fun Poster(t: TitleSummary, modifier: Modifier = Modifier, full: Boolean = false) {
    val url = if (full) t.posterUrl else t.posterThumbUrl ?: t.posterUrl
    var state by remember(url) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    val context = LocalPlatformContext.current
    val reduce = LocalReduceMotion.current
    Box(modifier.clip(RoundedCornerShape(18.dp)).aspectRatio(2f / 3f)) {
        if (url == null || state !is AsyncImagePainter.State.Success) {
            val hue = 220f + (t.id.hashCode().mod(90))
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(Color.hsv(hue, .55f, .45f), Color.hsv((hue + 30) % 360, .5f, .2f), Graphite),
                    ),
                ),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (url == null || state is AsyncImagePainter.State.Error) {
                    // Cards are narrow: a smaller serif keeps long single words such as "Interstellar" whole.
                    val style = if (full) MaterialTheme.typography.headlineSmall
                        else MaterialTheme.typography.headlineSmall.copy(fontSize = 17.sp, lineHeight = 22.sp)
                    Text(t.title, style = style, color = Ivory, maxLines = 3,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(12.dp))
                }
            }
        }
        if (url != null) {
            AsyncImage(
                model = remember(url, reduce) { ImageRequest.Builder(context).data(url).crossfade(if (reduce) 0 else 400).build() },
                contentDescription = "Poster for ${t.title}", contentScale = ContentScale.Crop,
                onState = { state = it }, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun TitleCard(t: TitleSummary, index: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    // Staggered entrance (spec §7.4); capped so long lists don't wait.
    val anim = remember { Animatable(0f) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(Unit) { if (reduce) anim.snapTo(1f) else anim.animateTo(1f, tween(350, delayMillis = minOf(index, 8) * 40)) }
    Column(
        modifier
            .graphicsLayer { alpha = anim.value; translationY = (1 - anim.value) * 40f }
            .clickable(onClickLabel = "Open ${t.title}", role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onOpen(t.id)
            }
            .semantics(mergeDescendants = true) {},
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
        Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() })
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
    Box(Modifier.fillMaxWidth().padding(20.dp).height(180.dp).clip(RoundedCornerShape(24.dp)).shimmer())
}

/** A soft light sweep over a placeholder; still under reduced motion. */
@Composable
fun Modifier.shimmer(): Modifier {
    val reduce = LocalReduceMotion.current
    val x = if (reduce) 0f else rememberInfiniteTransition(label = "shimmer")
        .animateFloat(-1f, 2f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "x").value
    return this.background(Graphite).drawWithContent {
        drawContent()
        if (!reduce) {
            val w = size.width
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .05f), Color.Transparent),
                start = Offset(w * x - w / 2, 0f), end = Offset(w * x + w / 2, 0f)))
        }
    }
}

/** Shaped like a row of title cards, so the page doesn't jump when the row arrives. */
@Composable
fun RowSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics { contentDescription = "Loading titles" }) {
        Box(Modifier.padding(horizontal = 20.dp).width(160.dp).height(18.dp).clip(RoundedCornerShape(9.dp)).shimmer())
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Column(Modifier.width(140.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp)).shimmer())
                    Box(Modifier.fillMaxWidth(.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
                    Box(Modifier.fillMaxWidth(.5f).height(12.dp).clip(RoundedCornerShape(6.dp)).shimmer())
                }
            }
        }
    }
}

/** One grid cell placeholder. */
@Composable
fun CardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp)).shimmer())
        Box(Modifier.fillMaxWidth(.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
    }
}

/** Title page placeholder: poster, title and a few lines. */
@Composable
fun DetailSkeleton() {
    Column(Modifier.fillMaxWidth().padding(20.dp).semantics { contentDescription = "Loading title" },
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.width(200.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(24.dp)).shimmer())
        Box(Modifier.fillMaxWidth(.7f).height(30.dp).clip(RoundedCornerShape(10.dp)).shimmer())
        Box(Modifier.fillMaxWidth(.5f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
        repeat(3) { Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer()) }
    }
}
