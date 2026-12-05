package app.moodora.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.moodora.android.ui.components.PillNavBar
import app.moodora.android.ui.screens.ExploreScreen
import app.moodora.android.ui.screens.ExploreViewModel
import app.moodora.android.ui.screens.HomeScreen
import app.moodora.android.ui.screens.HomeViewModel
import app.moodora.android.ui.screens.MoodScreen
import app.moodora.android.ui.screens.MoodViewModel
import app.moodora.android.ui.screens.TitleScreen
import app.moodora.android.ui.screens.TitleViewModel
import app.moodora.android.ui.theme.MoodoraTheme
import app.moodora.android.ui.theme.Silver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // MOODORA is always dark, so system bar icons stay light whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val repo = (application as MoodoraApp).repository
        setContent { MoodoraTheme { MoodoraRoot(repo) } }
    }
}

private const val TRANSITION_MS = 320

@Composable
private fun MoodoraRoot(repo: app.moodora.android.data.CatalogRepository) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var navVisible by remember { mutableStateOf(true) }

    // Hide the pill on scroll down, bring it back on scroll up (spec §7.3).
    val scrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) navVisible = false else if (available.y > 6f) navVisible = true
                return Offset.Zero
            }
        }
    }
    val homeList = rememberLazyListState()
    val exploreGrid = rememberLazyGridState()
    val factory = remember {
        viewModelFactory {
            initializer { HomeViewModel(repo) }
            initializer { ExploreViewModel(repo) }
            initializer { MoodViewModel(repo) }
        }
    }
    val open: (String) -> Unit = { id -> nav.navigate("title/$id") }

    Box(Modifier.fillMaxSize().nestedScroll(scrollWatcher)) {
        NavHost(
            nav, startDestination = "home",
            enterTransition = { fadeIn(tween(TRANSITION_MS)) + scaleIn(tween(TRANSITION_MS), initialScale = .98f) },
            exitTransition = { fadeOut(tween(TRANSITION_MS / 2)) },
            popEnterTransition = { fadeIn(tween(TRANSITION_MS)) },
            popExitTransition = { fadeOut(tween(TRANSITION_MS / 2)) + scaleOut(tween(TRANSITION_MS), targetScale = .98f) },
        ) {
            composable("home") {
                HomeScreen(viewModel(factory = factory), homeList, open) { nav.navigate("mood") }
            }
            composable("explore") { ExploreScreen(viewModel(factory = factory), exploreGrid, open) }
            composable("mood") { MoodScreen(viewModel(factory = factory), open) }
            composable("watchlist") { Placeholder("Watchlist", "Save titles and sync them across devices. Arrives with accounts in Phase 3.") }
            composable("profile") { Placeholder("Profile", "Preferences, privacy controls and data deletion. Arrives with accounts in Phase 3.") }
            composable("title/{id}") { backStack ->
                val id = backStack.arguments?.getString("id").orEmpty()
                val vm: TitleViewModel = viewModel(key = "title-$id", factory = viewModelFactory { initializer { TitleViewModel(repo, id) } })
                TitleScreen(vm) { nav.popBackStack() }
            }
        }

        PillNavBar(
            current = route?.substringBefore('/'),
            visible = navVisible,
            onSelect = { target ->
                navVisible = true
                nav.navigate(target) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
        )
    }
}

@Composable
private fun Placeholder(title: String, body: String) {
    Column(Modifier.statusBarsPadding().padding(20.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall)
        Text(body, color = Silver, modifier = Modifier.padding(top = 8.dp))
    }
}
