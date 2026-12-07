package app.moodora.android.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.data.Facet
import app.moodora.android.ui.components.Card
import app.moodora.android.ui.components.Chip
import app.moodora.android.ui.components.ChipGroup
import app.moodora.android.ui.components.Field
import app.moodora.android.ui.components.LoadingBlock
import app.moodora.android.ui.components.PillButton
import app.moodora.android.ui.components.PillStyle
import app.moodora.android.ui.components.SwitchRow
import app.moodora.android.ui.components.countryName
import app.moodora.android.ui.components.languageName
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Silver
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val ENDINGS = listOf(null to "Any", "happy" to "Happy", "bittersweet" to "Bittersweet", "tragic" to "Tragic", "ambiguous" to "Open-ended")
private fun date(iso: String) = runCatching {
    OffsetDateTime.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}.getOrDefault(iso.take(10))

@Composable
fun ProfileScreen(vm: ProfileViewModel, onSignIn: (create: Boolean) -> Unit) {
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    when (signedIn) {
        null -> Unit
        false -> SignedOutPrompt("Profile",
            "Tell MOODORA which languages, countries and genres you love, choose what it remembers, and download or erase your data at any time.",
            { onSignIn(false) }, { onSignIn(true) })
        true -> Signed(vm)
    }
}

@Composable
private fun Signed(vm: ProfileViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(s.message, s.error) {
        val text = s.error ?: s.message ?: return@LaunchedEffect
        haptics.performHapticFeedback(if (s.error != null) HapticFeedbackType.Reject else HapticFeedbackType.Confirm)
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        vm.dismissMessage()
    }
    // Export: the person picks where the file goes (Downloads, Drive…); MOODORA needs no storage permission.
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export { json -> context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
    }

    LaunchedEffect(Unit) { vm.refreshTaste() }
    val me = s.me
    val p = s.draft
    if (me == null || p == null) { Column(Modifier.statusBarsPadding()) { LoadingBlock() }; return }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column {
                Text(me.displayName ?: me.username, style = MaterialTheme.typography.displaySmall)
                Text("@${me.username} · member since ${date(me.createdAt)}", color = Silver)
            }

            Card {
                Section("What you love", "Used for your “For you” row and, later, Mood AI.")
                Picker("Languages", s.facets?.languages.orEmpty(), p.preferredLanguages, { languageName(it).ifBlank { null } }) { v ->
                    vm.edit { it.copy(preferredLanguages = v) }
                }
                Picker("Countries", s.facets?.countries.orEmpty(), p.favouriteCountries, { countryName(it).ifBlank { null } }) { v ->
                    vm.edit { it.copy(favouriteCountries = v) }
                }
                Picker("Genres", s.facets?.genres.orEmpty(), p.favouriteGenres, { null }) { v -> vm.edit { it.copy(favouriteGenres = v) } }
                Text("Endings you prefer", color = Silver, style = MaterialTheme.typography.labelLarge)
                ChipGroup {
                    ENDINGS.forEach { (v, label) -> Chip(label, p.endingPreference == v) { vm.edit { it.copy(endingPreference = v) } } }
                }
            }

            Card {
                Section("Personalisation & privacy", "MOODORA only remembers what you allow.")
                SwitchRow("Personalise recommendations", "Learn from your preferences, ratings, saves and reactions to suggest titles.",
                    p.personalisationEnabled) { v -> vm.edit { it.copy(personalisationEnabled = v) } }
                SwitchRow("Keep my Mood AI history", "Off by default. Turning it off also deletes what was kept.",
                    p.saveMoodHistory) { v -> vm.edit { it.copy(saveMoodHistory = v) } }
                SwitchRow("Reduce motion", "Calmer transitions on every device you sign in to.",
                    p.reducedMotion) { v -> vm.edit { it.copy(reducedMotion = v) } }
            }

            s.taste?.let { LearnedCard(it, vm::resetTaste) }

            AccountCard(vm, me.displayName.orEmpty(), s.sessions)

            Card {
                Section("Your data", "Everything MOODORA keeps about you is yours to take or erase.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Download my data", { saveFile.launch("moodora-${me.username}.json") })
                    PillButton("Clear Mood AI history", vm::clearMoodHistory)
                }
                DeleteAccount(vm::deleteAccount)
            }
        }

        // Floating save bar, above the pill nav, only while there are unsaved changes.
        AnimatedVisibility(s.dirty, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp),
            enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Row(
                Modifier.clip(CircleShape).background(Graphite).border(1.dp, Color.White.copy(alpha = .1f), CircleShape)
                    .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Unsaved changes", color = Silver, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::discard) { Text("Discard", color = Silver) }
                PillButton(if (s.saving) "Saving…" else "Save", vm::save, style = PillStyle.Primary, enabled = !s.saving,
                    haptic = HapticFeedbackType.Confirm)
            }
        }
    }
}

@Composable
private fun Section(title: String, hint: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(hint, color = Silver, style = MaterialTheme.typography.bodySmall)
    }
}

/** Chips for one preference. Saved picks lead; the order is fixed while the screen is open so nothing moves under a finger. */
@Composable
private fun Picker(label: String, options: List<Facet>, selected: List<String>, name: (String) -> String?, onChange: (List<String>) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val pinned = remember(options.isEmpty()) { selected.map { it.lowercase() }.toSet() }
    val sorted = remember(options, pinned) {
        options.sortedWith(compareByDescending<Facet> { it.code.trim().lowercase() in pinned }.thenByDescending { it.count })
    }
    val shown = if (all) sorted else sorted.take(maxOf(12, pinned.size))
    fun isOn(code: String) = selected.any { it.equals(code.trim(), ignoreCase = true) }
    Text(label, color = Silver, style = MaterialTheme.typography.labelLarge)
    ChipGroup {
        shown.forEach { f ->
            val code = f.code.trim()
            Chip(name(code) ?: f.name, isOn(code)) {
                onChange(if (isOn(code)) selected.filterNot { it.equals(code, ignoreCase = true) } else selected + code)
            }
        }
        if (sorted.size > shown.size) TextButton(onClick = { all = true }) { Text("+${sorted.size - shown.size} more", color = Lavender) }
    }
}

/** Learning from you, in the open: what the recommender has picked up, in words, and a way to start fresh. */
@Composable
private fun LearnedCard(t: app.moodora.android.data.Taste, onReset: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    Card {
        Section("What MOODORA has learned",
            "Your ratings, saves, watches and Mood AI reactions shape your picks. Recent ones count more. It’s an estimate from what you’ve done, not a judgement about you.")
        when {
            !t.personalisation -> Text("Personalisation is off, so nothing you do shapes your picks.", color = Silver,
                style = MaterialTheme.typography.bodyMedium)
            t.titles == 0 -> Text(
                "Nothing yet" + (if (t.since != null) " since you started fresh" else "") +
                    ". Rate or save titles, or tap “More like this” and “Not my mood” in Mood AI, and your picks will start to follow your taste.",
                color = Silver, style = MaterialTheme.typography.bodyMedium)
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t.stage, color = Ivory, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(CircleShape).background(Lavender.copy(.12f))
                            .border(1.dp, Lavender.copy(.4f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
                    Text("from ${t.titles} title${if (t.titles == 1) "" else "s"}" + (t.since?.let { " since ${date(it)}" } ?: ""),
                        color = Silver, style = MaterialTheme.typography.bodySmall)
                }
                listOf(
                    "You tend to enjoy titles that feel" to t.enjoys, "You tend to steer away from" to t.avoids,
                    "Genres you return to" to t.genres, "Genres you pass on" to t.fewerGenres,
                    "Languages" to t.languages, "Countries" to t.countries,
                ).filter { it.second.isNotEmpty() }.forEach { (label, values) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, color = Silver, style = MaterialTheme.typography.labelLarge)
                        ChipGroup {
                            values.forEach { v ->
                                Text(v.replaceFirstChar { it.uppercase() }, color = Ivory.copy(.9f), style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(.05f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
                TextButton(onClick = { confirming = true }) { Text("Start fresh", color = Lavender) }
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false }, containerColor = Graphite,
            title = { Text("Start fresh?") },
            text = { Text("Your picks will stop using what you’ve done so far. Your lists, ratings and watch history stay.", color = Silver) },
            confirmButton = { TextButton(onClick = { onReset(); confirming = false }) { Text("Start fresh", color = Ivory) } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel", color = Silver) } },
        )
    }
}

@Composable
private fun AccountCard(vm: ProfileViewModel, displayName: String, sessions: List<app.moodora.android.data.DeviceSession>) {
    var name by remember(displayName) { mutableStateOf(displayName) }
    var changingPw by remember { mutableStateOf(false) }
    Card {
        Section("Account", "Signed in on ${sessions.size} device${if (sessions.size == 1) "" else "s"}.")
        Field(name, { name = it.take(60) }, "Display name")
        if (name != displayName) PillButton("Save name", { vm.rename(name) })
        sessions.forEach { d ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text((d.client ?: "unknown").replaceFirstChar { it.uppercase() } + if (d.current) " · this device" else "",
                    color = if (d.current) Lavender else Ivory, style = MaterialTheme.typography.bodyMedium)
                Text("last active ${date(d.lastUsedAt)}", color = Silver, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Sign out", { vm.signOut(false) })
            TextButton(onClick = { vm.signOut(true) }) { Text("Sign out everywhere", color = Silver) }
        }
        TextButton(onClick = { changingPw = true }) { Text("Change password", color = Lavender) }
    }
    if (changingPw) {
        var current by remember { mutableStateOf("") }
        var new by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { changingPw = false }, containerColor = Graphite,
            title = { Text("Change password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(current, { current = it }, "Current password", password = true)
                    Field(new, { new = it }, "New password (8+)", password = true)
                }
            },
            confirmButton = {
                TextButton(enabled = current.isNotEmpty() && new.length >= 8,
                    onClick = { vm.changePassword(current, new) { changingPw = false } }) { Text("Update", color = Ivory) }
            },
            dismissButton = { TextButton(onClick = { changingPw = false }) { Text("Cancel", color = Silver) } },
        )
    }
}

@Composable
private fun DeleteAccount(onDelete: (String) -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    TextButton(onClick = { confirming = true }) { Text("Delete my account", color = Color(0xFFF0A0A8)) }
    if (confirming) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirming = false }, containerColor = Graphite,
            title = { Text("Delete your account?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This permanently erases your account, lists, ratings, notes, preferences and Mood AI history on every device. It can't be undone.",
                        color = Silver)
                    Field(password, { password = it }, "Password", password = true)
                }
            },
            confirmButton = {
                TextButton(enabled = password.isNotEmpty(), onClick = { onDelete(password); confirming = false }) {
                    Text("Erase everything", color = Color(0xFFF0A0A8))
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel", color = Silver) } },
        )
    }
}
