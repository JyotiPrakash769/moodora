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
import app.moodora.android.data.AccountRepository
import app.moodora.android.ui.components.PillNavBar
import app.moodora.android.ui.screens.LibraryViewModel
import app.moodora.android.ui.screens.ProfileScreen
import app.moodora.android.ui.screens.ProfileViewModel
import app.moodora.android.ui.screens.SignInScreen
import app.moodora.android.ui.screens.SignInViewModel
import app.moodora.android.ui.screens.TitleLibraryViewModel
import app.moodora.android.ui.screens.WatchlistScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import app.moodora.android.ui.screens.DiscoverScreen
import app.moodora.android.ui.screens.DiscoverViewModel
import app.moodora.android.ui.screens.RecentSearches
import app.moodora.android.ui.screens.ExploreScreen
import app.moodora.android.ui.screens.ExploreViewModel
import app.moodora.android.ui.screens.HomeScreen
import app.moodora.android.ui.screens.HomeViewModel
import app.moodora.android.ui.screens.MoodScreen
import app.moodora.android.ui.screens.MoodViewModel
import app.moodora.android.ui.screens.TitleScreen
import app.moodora.android.ui.screens.TitleViewModel
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import app.moodora.android.ui.theme.LocalReduceMotion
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
        val app = application as MoodoraApp
        setContent {
            // The account's "Reduce motion" setting follows the person across devices; the phone's own setting also counts.
            val reducedMotion by app.account.reducedMotion.collectAsStateWithLifecycle()
            MoodoraTheme(reduceMotion = reducedMotion) { MoodoraRoot(app.repository, app.account) }
        }
    }
}

private const val TRANSITION_MS = 320

private fun push(ms: Int) = slideInHorizontally(tween(ms, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(ms))
private fun pop(ms: Int) = slideOutHorizontally(tween(ms, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(ms / 2))

@Composable
private fun MoodoraRoot(repo: app.moodora.android.data.CatalogRepository, account: AccountRepository) {
    val nav = rememberNavController()
    val ms = if (LocalReduceMotion.current) 0 else TRANSITION_MS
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
    val discoverGrid = rememberLazyGridState()
    val appContext = LocalContext.current.applicationContext
    val factory = remember {
        viewModelFactory {
            initializer { HomeViewModel(repo, account) }
            initializer { ExploreViewModel(repo) }
            initializer { DiscoverViewModel(repo, RecentSearches(appContext)) }
            initializer { MoodViewModel(repo, account) }
            initializer { LibraryViewModel(account) }
            initializer { ProfileViewModel(account, repo) }
        }
    }
    val open: (String) -> Unit = { id -> nav.navigate("title/$id") }
    val signIn: (Boolean) -> Unit = { create -> nav.navigate("signin?create=$create") }

    Box(Modifier.fillMaxSize().nestedScroll(scrollWatcher)) {
        NavHost(
            nav, startDestination = "home",
            enterTransition = { fadeIn(tween(ms)) + scaleIn(tween(ms), initialScale = .98f) },
            exitTransition = { fadeOut(tween(ms / 2)) },
            popEnterTransition = { fadeIn(tween(ms)) },
            popExitTransition = { fadeOut(tween(ms / 2)) + scaleOut(tween(ms), targetScale = .98f) },
        ) {
            composable("home") {
                HomeScreen(viewModel(factory = factory), homeList, open) { nav.navigate("mood") }
            }
            composable("discover") {
                DiscoverScreen(viewModel(factory = factory), discoverGrid, open) { nav.navigate("explore") }
            }
            // Browsing by filters, reached from Discover.
            composable("explore", enterTransition = { push(ms) }, popExitTransition = { pop(ms) }) {
                ExploreScreen(viewModel(factory = factory), exploreGrid, open) { nav.navigate("discover") { launchSingleTop = true } }
            }
            composable("mood") { MoodScreen(viewModel(factory = factory), open) { signIn(false) } }
            composable("watchlist") { WatchlistScreen(viewModel(factory = factory), open, signIn) }
            composable("profile") { ProfileScreen(viewModel(factory = factory), signIn) }
            // Detail pages slide in over the tab they came from, and back out the same way (predictive back follows).
            composable("signin?create={create}", enterTransition = { push(ms) }, popExitTransition = { pop(ms) }) { backStack ->
                val create = backStack.arguments?.getString("create") == "true"
                val vm: SignInViewModel = viewModel(factory = viewModelFactory {
                    initializer { SignInViewModel(account).also { v -> v.edit { it.copy(createAccount = create) } } }
                })
                SignInScreen(vm, onBack = { nav.popBackStack() }, onDone = { nav.popBackStack() })
            }
            composable("title/{id}", enterTransition = { push(ms) }, popExitTransition = { pop(ms) }) { backStack ->
                val id = backStack.arguments?.getString("id").orEmpty()
                val vm: TitleViewModel = viewModel(key = "title-$id", factory = viewModelFactory { initializer { TitleViewModel(repo, id) } })
                val library: TitleLibraryViewModel = viewModel(key = "library-$id",
                    factory = viewModelFactory { initializer { TitleLibraryViewModel(account, id) } })
                TitleScreen(vm, library, onBack = { nav.popBackStack() }, onSignIn = { signIn(false) }, onOpen = open)
            }
        }

        PillNavBar(
            current = route?.substringBefore('/')?.let { if (it == "explore") "discover" else it },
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

