package app.moodora.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.moodora.android.ui.components.Field
import app.moodora.android.ui.components.PillButton
import app.moodora.android.ui.components.PillStyle
import app.moodora.android.ui.theme.Silver

private val ErrorTint = androidx.compose.ui.graphics.Color(0xFFF0A0A8)

@Composable
fun SignInScreen(vm: SignInViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(s.done) { if (s.done) { haptics.performHapticFeedback(HapticFeedbackType.Confirm); onDone() } }
    LaunchedEffect(s.error) { if (s.error != null) haptics.performHapticFeedback(HapticFeedbackType.Reject) }

    Column(
        Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) { Text("← Back", color = Silver) }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (s.createAccount) "Create your account" else "Welcome back", style = MaterialTheme.typography.displaySmall)
            Text(
                if (s.createAccount) "A username and a password are all we need. No email, no real name."
                else "Your watchlist, ratings and preferences, on every device.",
                color = Silver,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Sign in", { vm.edit { it.copy(createAccount = false) } },
                    style = if (!s.createAccount) PillStyle.Active else PillStyle.Quiet, haptic = HapticFeedbackType.SegmentTick)
                PillButton("Create account", { vm.edit { it.copy(createAccount = true) } },
                    style = if (s.createAccount) PillStyle.Active else PillStyle.Quiet, haptic = HapticFeedbackType.SegmentTick)
            }
            Field(s.username, { v -> vm.edit { it.copy(username = v.filterNot(Char::isWhitespace).take(30)) } }, "Username")
            AnimatedVisibility(s.createAccount) {
                Field(s.displayName, { v -> vm.edit { it.copy(displayName = v.take(60)) } }, "Display name (optional)")
            }
            Field(s.password, { v -> vm.edit { it.copy(password = v.take(128)) } }, "Password", password = true,
                supporting = if (s.createAccount) "At least 8 characters. A short phrase works well." else null)
            s.error?.let { Text(it, color = ErrorTint, style = MaterialTheme.typography.bodyMedium) }
            PillButton(
                when { s.busy -> "One moment…"; s.createAccount -> "Create account"; else -> "Sign in" },
                vm::submit, Modifier.fillMaxWidth(), PillStyle.Primary,
                enabled = !s.busy && s.username.length >= 3 && s.password.isNotEmpty(),
            )
        }
    }
}
