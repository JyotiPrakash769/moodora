package app.moodora.android.ui.screens

import app.moodora.android.ui.components.CardSkeleton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.Facet
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.TitleCard
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Silver

private val TYPE_LABELS = mapOf(
    "movie" to "Films", "drama" to "Dramas", "series" to "Series", "anime" to "Anime",
    "animated_film" to "Animated films", "animated_series" to "Animated series", "documentary" to "Documentaries",
)

@Composable
fun ExploreScreen(vm: ExploreViewModel, gridState: LazyGridState, onOpen: (String) -> Unit, onDiscover: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    // Infinite scroll: fetch the next page as the last rows come into view.
    val nearEnd by remember {
        derivedStateOf { (gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= gridState.layoutInfo.totalItemsCount - 6 }
    }
    LaunchedEffect(nearEnd, s.items.size) { if (nearEnd) vm.loadMore() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), state = gridState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.statusBarsPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Explore", style = MaterialTheme.typography.displaySmall)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onDiscover() },
                shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Looking for something specific? Search in Discover →", color = Silver)
            }
        }
        run {
            val types = listOf(Facet("", "All", 0)) + TYPE_LABELS.keys
                .filter { k -> k == "anime" || s.facets?.types?.any { it.code == k } == true }
                .map { Facet(it, TYPE_LABELS.getValue(it), 0) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Chips(types, s.filter.type.orEmpty()) { v -> haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.onFilter { it.copy(type = v) } }
            }
            s.facets?.let { f ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Chips(listOf(Facet("", "Everywhere", 0)) + f.countries.take(25), s.filter.country.orEmpty()) { v ->
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.onFilter { it.copy(country = v) }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Chips(listOf(Facet("", "Any language", 0)) + f.languages.take(30), s.filter.language.orEmpty()) { v ->
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); vm.onFilter { it.copy(language = v) }
                    }
                }
            }
            if (!s.loading && s.error == null) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("${s.total} titles", color = Silver, style = MaterialTheme.typography.labelMedium)
            }
        }
        when {
            s.loading -> items(12) { CardSkeleton() }
            s.error != null -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(s.error!!) { vm.refresh() } }
            s.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Nothing matches yet — try another filter.", color = Silver)
            }
            else -> {
                itemsIndexed(s.items, key = { _, t -> t.id }) { i, t -> TitleCard(t, i % 30, onOpen) }
                if (s.canLoadMore) item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = vm::loadMore, enabled = !s.loadingMore) {
                            Text(if (s.loadingMore) "Loading…" else "Load more", color = Ivory)
                        }
                    }
                }
            }
        }
    }
}

/** Empty code means "any". */
@Composable
private fun Chips(options: List<Facet>, selected: String, onSelect: (String?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 0.dp)) {
        items(options, key = { it.code }) { f ->
            FilterChip(selected = selected == f.code, onClick = { onSelect(f.code.ifEmpty { null }) },
                label = { Text(f.name) }, shape = RoundedCornerShape(50))
        }
    }
}
