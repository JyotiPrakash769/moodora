package app.moodora.android.ui.screens

import app.moodora.android.ui.components.CardSkeleton
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.Field
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.PillButton
import app.moodora.android.ui.components.PillStyle
import app.moodora.android.ui.components.TitleCard
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Silver

@Composable
fun SignedOutPrompt(heading: String, body: String, onSignIn: () -> Unit, onCreate: () -> Unit) {
    Column(Modifier.statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(heading, style = MaterialTheme.typography.displaySmall)
        Text(body, color = Silver)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Sign in", onSignIn, style = PillStyle.Primary)
            PillButton("Create account", onCreate)
        }
    }
}

@Composable
fun WatchlistScreen(vm: LibraryViewModel, onOpen: (String) -> Unit, onSignIn: (create: Boolean) -> Unit) {
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    when (signedIn) {
        null -> Unit
        false -> SignedOutPrompt("Watchlist",
            "Save films and series, sort them into lists, mark what you've watched and rate it. Everything syncs between web and Android.",
            { onSignIn(false) }, { onSignIn(true) })
        true -> Library(vm, onOpen)
    }
}

@Composable
private fun Library(vm: LibraryViewModel, onOpen: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() } // pick up changes made on the title page or another device

    val tabs = s.lists.map { (if (it.isDefault) null else it.id) to "${it.name}  ${it.count}" } +
        listOf("watched" to ("Watched" + (s.watchedCount?.let { "  $it" } ?: "")))

    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Your library", style = MaterialTheme.typography.displaySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs, key = { it.first ?: "main" }) { (id, label) ->
                        PillButton(label, { if (s.tab != id) vm.select(id) },
                            style = if (s.tab == id) PillStyle.Active else PillStyle.Quiet, haptic = HapticFeedbackType.SegmentTick)
                    }
                    item { PillButton("+ New list", { creating = true }) }
                }
            }
        }
        when {
            s.loading && s.entries.isEmpty() -> items(6) { CardSkeleton() }
            s.error != null && s.entries.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(s.error!!) { vm.refresh() } }
            s.entries.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(when (s.tab) {
                    null -> "Nothing saved yet. Tap “Save to watchlist” on any title."
                    "watched" -> "Nothing marked as watched yet."
                    else -> "This list is empty."
                }, color = Silver)
            }
            else -> items(s.entries, key = { it.title.id }) { e ->
                Column(Modifier.animateItem().animateContentSize()) {
                    TitleCard(e.title, 0, onOpen)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                        if (e.watched) Text("✓ Watched", color = Lavender, style = MaterialTheme.typography.labelMedium)
                        e.rating?.let { Text("★ ${it / 2.0}".removeSuffix(".0"), color = Silver, style = MaterialTheme.typography.labelMedium) }
                    }
                    e.note?.let { Text("✎ $it", color = Silver, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                    if (s.tab != "watched") {
                        TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ToggleOff); vm.remove(e.title.id) },
                            contentPadding = PaddingValues(0.dp)) { Text("Remove", color = Silver) }
                    }
                }
            }
        }
        if (s.tab != null && s.tab != "watched") {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete this list", color = Silver) }
            }
        }
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false }, containerColor = Graphite,
            title = { Text("New list") },
            text = { Field(name, { name = it.take(60) }, "Name, e.g. Rainy Sundays") },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.createList(name); creating = false }) { Text("Create", color = Ivory) } },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel", color = Silver) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Graphite,
            title = { Text("Delete this list?") },
            text = { Text("Titles stay in your other lists.", color = Silver) },
            confirmButton = { TextButton(onClick = { vm.deleteCurrentList(); confirmDelete = false }) { Text("Delete", color = Ivory) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Silver) } },
        )
    }
}
