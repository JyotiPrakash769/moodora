package app.moodora.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.ui.screens.TitleLibraryViewModel
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Silver

/** Save, watched, rating, lists and a private note — the title page's personal controls. */
@Composable
fun LibraryActions(vm: TitleLibraryViewModel, onSignIn: () -> Unit) {
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val ui by vm.state.collectAsStateWithLifecycle()
    when (signedIn) {
        null -> Unit
        false -> PillButton("Sign in to save", onSignIn, style = PillStyle.Primary)
        true -> {
            val s = ui.state
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(if (s?.inWatchlist == true) "✓ Saved" else "Save to watchlist", vm::toggleSaved,
                        style = if (s?.inWatchlist == true) PillStyle.Active else PillStyle.Primary, enabled = s != null && !ui.busy,
                        haptic = if (s?.inWatchlist == true) HapticFeedbackType.ToggleOff else HapticFeedbackType.Confirm)
                    PillButton(if (s?.watched == true) "✓ Watched" else "Mark watched", vm::toggleWatched,
                        style = if (s?.watched == true) PillStyle.Active else PillStyle.Quiet, enabled = s != null && !ui.busy,
                        haptic = if (s?.watched == true) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                }
                AnimatedVisibility(s?.watched == true, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your rating", color = Silver, style = MaterialTheme.typography.bodyMedium)
                        Stars(s?.rating, vm::rate, enabled = !ui.busy)
                    }
                }
                val others = ui.lists.filterNot { it.isDefault }
                if (s != null && others.isNotEmpty()) {
                    Text("Lists", color = Silver, style = MaterialTheme.typography.labelMedium)
                    ChipGroup { others.forEach { l -> val on = l.id in s.lists; Chip(l.name, on) { vm.toggleList(l.id, !on) } } }
                }
                if (s != null) NoteEditor(s.note.orEmpty(), vm::saveNote)
                ui.error?.let { Text(it, color = Lavender, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun NoteEditor(saved: String, onSave: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(saved.isNotEmpty()) }
    var text by remember(saved) { mutableStateOf(saved) }
    if (!open) {
        TextButton(onClick = { open = true }) { Text("+ Add a private note", color = Lavender) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(text, { text = it.take(2000) }, "Private note — only you can see it", singleLine = false)
        if (text.trim() != saved.trim()) {
            PillButton(if (text.isBlank()) "Remove note" else "Save note", { onSave(text) }, haptic = HapticFeedbackType.Confirm)
        }
    }
}
