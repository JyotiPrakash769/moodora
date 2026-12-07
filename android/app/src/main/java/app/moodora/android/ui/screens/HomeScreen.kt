package app.moodora.android.ui.screens

import app.moodora.android.ui.components.RowSkeleton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.ui.components.ErrorState
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.Orb
import app.moodora.android.ui.components.OrbState
import app.moodora.android.ui.components.TitleRow
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Obsidian
import app.moodora.android.ui.theme.Silver

@Composable
fun HomeScreen(vm: HomeViewModel, listState: LazyListState, onOpen: (String) -> Unit, onMood: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val forYou by vm.forYou.collectAsStateWithLifecycle()
    val feelsLike by vm.feelsLike.collectAsStateWithLifecycle()
    val gems by vm.gems.collectAsStateWithLifecycle()
    // Preferences or saves may have changed on another screen or device.
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshForYou() }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(28.dp),
        modifier = Modifier.statusBarsPadding()) {
        item {
            Text("MOODORA", fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp, fontSize = 13.sp,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp))
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(28.dp)).background(Graphite).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VIBEAI", color = Lavender, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Every mood has a story.", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onMood, colors = ButtonDefaults.buttonColors(containerColor = Ivory, contentColor = Obsidian)) {
                        Text("Describe your mood", fontWeight = FontWeight.SemiBold)
                    }
                }
                Orb(OrbState.Idle, size = 110.dp)
            }
        }
        when (val s = state) {
            Load.Loading -> items(3) { RowSkeleton() }
            is Load.Failed -> item { ErrorState(s.message) { vm.load() } }
            is Load.Ready -> {
                forYou?.let { f ->
                    val because = f.because.take(3).joinToString()
                    item(key = "for-you") { TitleRow(if (because.isEmpty()) "For you" else "For you · $because", f.items, onOpen) }
                }
                feelsLike?.let { f ->
                    item(key = "feels-like") { TitleRow("Because you enjoyed ${f.basedOn.title}", f.items.map { it.title }, onOpen) }
                }
                s.data.forEachIndexed { i, row ->
                    item(key = row.heading) { TitleRow(row.heading, row.items, onOpen) }
                    if (i == 0) gems?.let { g ->
                        item(key = "hidden-gems") {
                            TitleRow(if (g.personalised) "Hidden gems for you" else "Hidden gems", g.items.map { it.title }, onOpen)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.fillMaxWidth().height(120.dp)) }
    }
}
