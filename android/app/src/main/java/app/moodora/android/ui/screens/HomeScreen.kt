package app.moodora.android.ui.screens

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
            Load.Loading -> item { LoadingBlock() }
            is Load.Failed -> item { ErrorState(s.message) { vm.load() } }
            is Load.Ready -> {
                val all = s.data
                item { TitleRow("Popular around the world", all, onOpen) }
                item { TitleRow("Comfort watches", all.filter { it.endingTone == "happy" }, onOpen) }
                item { TitleRow("Korean stories", all.filter { it.country == "KR" }, onOpen) }
                item { TitleRow("From India", all.filter { it.country == "IN" }, onOpen) }
                item { TitleRow("Anime & animation", all.filter { "animation" in it.genres }, onOpen) }
            }
        }
        item { Spacer(Modifier.fillMaxWidth().height(120.dp)) }
    }
}
