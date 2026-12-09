package app.moodora.android.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.DiscoverHit
import app.moodora.android.data.DiscoverPerson
import app.moodora.android.ui.components.CardSkeleton
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.Poster
import app.moodora.android.ui.components.TitleCard
import app.moodora.android.ui.components.countryName
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.LocalReduceMotion
import app.moodora.android.ui.theme.Silver
import app.moodora.android.ui.theme.Violet

private val EXAMPLES = listOf("intersteller", "dicaprio dream", "man stranded on mars", "kimi no na wa", "hospital k-drama", "miyazaki")
private val TYPE_NAMES = mapOf(
    "movie" to "Film", "series" to "Series", "web_series" to "Web series", "drama" to "Drama", "anime_series" to "Anime",
    "anime_film" to "Anime film", "animated_film" to "Animated film", "animated_series" to "Animated series",
    "documentary" to "Documentary", "short" to "Short",
)
private val ROLES = mapOf("cast" to "Actor", "director" to "Director", "creator" to "Creator", "writer" to "Writer", "producer" to "Producer")

private fun meta(h: DiscoverHit) = listOfNotNull(h.title.year?.toString(), TYPE_NAMES[h.title.type] ?: h.title.type,
    countryName(h.title.country).ifEmpty { null }).joinToString(" · ")

/** Shows the rest of the predicted title, greyed, right after what was typed. The cursor stays in the typed part. */
private class Completion(private val rest: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (rest.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val shown = buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = Silver.copy(alpha = .55f))) { append(rest) }
        }
        val n = text.length
        return TransformedText(shown, object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset
            override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(n)
        })
    }
}

@Composable
fun DiscoverScreen(vm: DiscoverViewModel, gridState: LazyGridState, onOpen: (String) -> Unit, onBrowse: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val reduce = LocalReduceMotion.current
    // The box follows the query when it changes elsewhere (Complete, Clear, a chip), with the cursor at the end.
    var field by remember { mutableStateOf(TextFieldValue(s.draft, TextRange(s.draft.length))) }
    if (field.text != s.draft) field = TextFieldValue(s.draft, TextRange(s.draft.length))

    val search: (String) -> Unit = { q ->
        if (q.isNotBlank()) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            keyboard?.hide()
            vm.search(q)
        }
    }
    val open: (DiscoverHit) -> Unit = { h -> vm.opened(h); keyboard?.hide(); onOpen(h.title.id) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), state = gridState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.statusBarsPadding(),
    ) {
        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Discover", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
                Text("Part of a name, a misspelling, an actor, or what happens in it.", color = Silver,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        item(key = "field", span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = field, onValueChange = { field = it; vm.onDraft(it.text) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Interstellar, an actor, “the one where…”", color = Silver, maxLines = 1) },
                visualTransformation = Completion(s.completion),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { search(s.draft) }),
                trailingIcon = {
                    when {
                        s.completion.isNotEmpty() -> TextButton(onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.complete()
                        }) { Text("Complete", color = Lavender) }
                        s.draft.isNotEmpty() -> TextButton(onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.clearQuery()
                        }) { Text("Clear", color = Silver) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        when {
            // Predictions while typing.
            s.predicting -> {
                s.suggestions.forEachIndexed { i, h ->
                    item(key = "p-${h.title.id}", span = { GridItemSpan(maxLineSpan) }) {
                        Prediction(h, s.draft.trim(), if (reduce) Modifier else Modifier.animateItem(fadeInSpec = tween(160 + i * 30), placementSpec = null)) {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick); open(h)
                        }
                    }
                }
                item(key = "see-all", span = { GridItemSpan(maxLineSpan) }) {
                    Text("See everything for “${s.draft.trim()}” →", color = Lavender,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { search(s.draft) }.padding(vertical = 10.dp, horizontal = 4.dp))
                }
            }
            s.query.isBlank() -> {
                if (s.recent.isNotEmpty()) item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent", style = MaterialTheme.typography.labelLarge, color = Silver, modifier = Modifier.weight(1f))
                            TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ToggleOff); vm.clearRecent() }) {
                                Text("Clear", color = Silver)
                            }
                        }
                        ChipRow(s.recent) { vm.onDraft(it); search(it) }
                    }
                }
                item(key = "try", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Try", style = MaterialTheme.typography.labelLarge, color = Silver)
                        ChipRow(EXAMPLES) { vm.onDraft(it); search(it) }
                    }
                }
                item(key = "browse", span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onBrowse() }) {
                        Text("Browse by country, language or genre", color = Ivory)
                    }
                }
            }
            else -> when (val r = s.result) {
                null, Load.Loading -> items(8, key = { "sk-$it" }) { CardSkeleton() }
                is Load.Failed -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) { ErrorState(r.message) { vm.retry() } }
                is Load.Ready -> {
                    val d = r.data
                    if (d.correction != null && !d.correction.equals(s.query, ignoreCase = true)) {
                        item(key = "correction", span = { GridItemSpan(maxLineSpan) }) {
                            Text(buildAnnotatedString {
                                append("Showing results for ")
                                withStyle(SpanStyle(color = Ivory, fontWeight = FontWeight.SemiBold)) { append(d.correction) }
                            }, color = Silver)
                        }
                    }
                    if (d.best == null && d.results.isEmpty() && d.people.isEmpty()) {
                        item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Text("Nothing found for “${s.query}”.", style = MaterialTheme.typography.titleMedium)
                                Text("Try fewer words, another name it’s known by, or describe what happens in it.", color = Silver)
                            }
                        }
                    }
                    d.best?.let { best ->
                        item(key = "best", span = { GridItemSpan(maxLineSpan) }) {
                            BestMatch(best, if (reduce) Modifier else Modifier.animateItem()) {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick); open(best)
                            }
                        }
                    }
                    if (d.people.isNotEmpty()) item(key = "people", span = { GridItemSpan(maxLineSpan) }) {
                        People(d.people) { name -> vm.onDraft(name); search(name) }
                    }
                    if (d.best != null && d.results.isNotEmpty()) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        Text("More results", style = MaterialTheme.typography.titleMedium)
                    }
                    itemsIndexed(d.results, key = { _, h -> "r-${h.title.id}" }) { i, h ->
                        Column(if (reduce) Modifier else Modifier.animateItem()) {
                            TitleCard(h.title, i % 30, { vm.opened(h); onOpen(it) })
                            if (h.match != "title") {
                                Text(h.why, color = Lavender, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One prediction: small poster, the title with the typed part picked out, and why it was offered. */
@Composable
private fun Prediction(h: DiscoverHit, typed: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Graphite.copy(alpha = .7f))
            .clickable(onClickLabel = "Open ${h.title.title}", role = Role.Button, onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(h.title, Modifier.width(42.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(highlight(h.title.title, typed), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta(h), color = Silver, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            if (h.match != "title") Text(h.why, color = Lavender, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun highlight(text: String, typed: String): AnnotatedString = buildAnnotatedString {
    val i = if (typed.isEmpty()) -1 else text.indexOf(typed, ignoreCase = true)
    if (i < 0) { append(text); return@buildAnnotatedString }
    append(text.substring(0, i))
    withStyle(SpanStyle(color = Lavender, fontWeight = FontWeight.Bold)) { append(text.substring(i, i + typed.length)) }
    append(text.substring(i + typed.length))
}

@Composable
private fun BestMatch(h: DiscoverHit, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Violet.copy(alpha = .28f), Graphite, Graphite.copy(alpha = .6f))))
            .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "Open ${h.title.title}", role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(h.title, Modifier.width(104.dp))
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("BEST MATCH", color = Lavender, style = MaterialTheme.typography.labelMedium)
            Text(h.title.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (h.title.originalTitle != h.title.title) Text(h.title.originalTitle, color = Silver, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(meta(h), color = Silver, style = MaterialTheme.typography.bodySmall)
            if (h.match != "title" && h.match != "spelling") Text(h.why, color = Lavender, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun People(people: List<DiscoverPerson>, onPick: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("People", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(people, key = { it.name }) { p ->
                Column(
                    Modifier.width(220.dp).clip(RoundedCornerShape(18.dp)).background(Graphite)
                        .clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onPick(p.name) }
                        .padding(14.dp),
                ) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.roles.joinToString { ROLES[it] ?: it }} · ${p.titles} ${if (p.titles == 1L) "title" else "titles"}",
                        color = Silver, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    if (p.knownFor.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(p.knownFor.joinToString(), color = Silver.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(items: List<String>, onPick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it }) { q ->
            SuggestionChip(onClick = { onPick(q) }, label = { Text(q) }, shape = RoundedCornerShape(50))
        }
    }
}
