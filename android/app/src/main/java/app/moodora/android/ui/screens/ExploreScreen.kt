package app.moodora.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.TitleCard
import app.moodora.android.ui.theme.Silver

private val TYPES = listOf(null to "All", "movie" to "Films", "drama" to "Dramas", "anime_film" to "Anime", "animated_film" to "Animated")
private val COUNTRIES = listOf(null to "Everywhere", "IN" to "India", "KR" to "Korea", "JP" to "Japan", "TH" to "Thailand", "FR" to "France", "US" to "USA", "BR" to "Brazil")

@Composable
fun ExploreScreen(vm: ExploreViewModel, gridState: LazyGridState, onOpen: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), state = gridState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.statusBarsPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Text("Explore", style = MaterialTheme.typography.displaySmall) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(s.query, vm::onQuery, singleLine = true, shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Search in any language — Kimi no Na wa, 기생충…", color = Silver) },
                modifier = Modifier.fillMaxWidth())
        }
        if (s.query.isBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Chips(TYPES, s.type, vm::onType) }
            item(span = { GridItemSpan(maxLineSpan) }) { Chips(COUNTRIES, s.country, vm::onCountry) }
        }
        when (val r = s.results) {
            is app.moodora.android.ui.screens.Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }) { LoadingBlock() }
            is app.moodora.android.ui.screens.Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(r.message) { vm.refresh() } }
            is app.moodora.android.ui.screens.Load.Ready ->
                if (r.data.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Nothing matches yet — try another spelling or filter.", color = Silver)
                } else itemsIndexed(r.data, key = { _, t -> t.id }) { i, t -> TitleCard(t, i, onOpen) }
        }
    }
}

@Composable
private fun Chips(options: List<Pair<String?, String>>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 0.dp)) {
        items(options) { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) },
                shape = RoundedCornerShape(50))
        }
    }
}
