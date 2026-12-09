package app.moodora.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.moodora.android.ui.theme.Graphite
import app.moodora.android.ui.theme.Ivory
import app.moodora.android.ui.theme.Lavender
import app.moodora.android.ui.theme.Silver
import app.moodora.android.ui.theme.Violet

data class NavItem(val route: String, val label: String, val special: Boolean = false)

val NAV_ITEMS = listOf(
    NavItem("home", "Home"), NavItem("discover", "Discover"), NavItem("mood", "Mood AI", special = true),
    NavItem("watchlist", "Watchlist"), NavItem("profile", "Profile"),
)

/** Floating frosted pill (spec §7.3). `visible` drives the hide-on-scroll slide. */
@Composable
fun PillNavBar(current: String?, visible: Boolean, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val offset by animateFloatAsState(if (visible) 0f else 260f, spring(stiffness = Spring.StiffnessMediumLow), label = "navOffset")
    Row(
        modifier
            .graphicsLayer { translationY = offset }
            .clip(CircleShape)
            .background(Graphite.copy(alpha = .88f))
            .border(1.dp, Color.White.copy(alpha = .08f), CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        NAV_ITEMS.forEach { item -> NavPill(item, selected = current == item.route) { onSelect(item.route) } }
    }
}

@Composable
private fun NavPill(item: NavItem, selected: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .9f else if (item.special) 1.06f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "pillScale")
    val bg by animateColorAsState(if (selected) Color.White.copy(alpha = .1f) else Color.Transparent, label = "pillBg")
    val fg by animateColorAsState(if (selected) Ivory else Silver, label = "pillFg")

    Box(
        Modifier
            .scale(scale)
            .clip(CircleShape)
            .background(if (item.special && !selected) Brush.horizontalGradient(listOf(Violet.copy(.45f), Lavender.copy(.3f)))
                        else Brush.linearGradient(listOf(bg, bg)))
            .selectable(selected, interactionSource = interaction, indication = null, role = Role.Tab) {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(horizontal = if (item.special) 14.dp else 11.dp, vertical = 10.dp),
    ) {
        Text(item.label, color = fg, fontSize = 12.sp, fontWeight = if (item.special || selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}
