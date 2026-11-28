package app.nirikshak.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.ui.components.GlobalHeader
import app.nirikshak.ui.components.LoadingView
import app.nirikshak.ui.components.OfflineBanner
import app.nirikshak.ui.screens.AboutScreen
import app.nirikshak.ui.screens.EvalScreen
import app.nirikshak.ui.screens.HistoryScreen
import app.nirikshak.ui.screens.InspectScreen
import app.nirikshak.ui.screens.JoinScreen
import app.nirikshak.ui.screens.LIVE_ID
import app.nirikshak.ui.screens.ModelScreen
import app.nirikshak.ui.screens.ResultScreen
import app.nirikshak.ui.screens.SetupScreen
import app.nirikshak.ui.screens.SignInScreen
import app.nirikshak.ui.theme.NirikshakTheme
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

private object Routes {
    const val INSPECT = "inspect"
    const val HISTORY = "history"
    const val SETUP = "setup"
    const val MODEL = "model"
    const val ABOUT = "about"
    const val EVAL = "eval"
    const val RESULT = "result/{id}"
    fun result(id: String) = "result/$id"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.INSPECT, R.string.nav_inspect, Icons.Filled.CameraAlt),
    Tab(Routes.HISTORY, R.string.nav_history, Icons.Filled.History),
    Tab(Routes.SETUP, R.string.nav_setup, Icons.Filled.Tune),
    Tab(Routes.MODEL, R.string.nav_model, Icons.Filled.Memory),
    Tab(Routes.ABOUT, R.string.nav_about, Icons.Filled.Info),
)

@Composable
fun AppRoot(graph: AppGraph) {
    val factory = remember(graph) { VmFactory(graph) }
    val appVm: AppViewModel = viewModel(factory = factory)
    val dark by appVm.darkTheme.collectAsStateWithLifecycle()
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val c = androidx.core.view.WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    NirikshakTheme(dark = dark) {
        val authUser by graph.authUser.collectAsStateWithLifecycle()
        val session by graph.session.collectAsStateWithLifecycle()
        val loading by graph.sessionLoading.collectAsStateWithLifecycle()
        when {
            loading -> Scaffold { p -> LoadingView("Starting", Modifier.padding(p)) }
            authUser == null -> Scaffold { p -> androidx.compose.foundation.layout.Box(Modifier.padding(p)) { SignInScreen(graph) } }
            session == null -> Scaffold { p -> androidx.compose.foundation.layout.Box(Modifier.padding(p)) { JoinScreen(graph) } }
            else -> MainScaffold(graph, appVm, factory, dark)
        }
    }
}

@Composable
private fun MainScaffold(graph: AppGraph, appVm: AppViewModel, factory: VmFactory, dark: Boolean) {
    val nav = rememberNavController()
    val evalVm: EvalViewModel = viewModel(factory = factory)
    val online by graph.online.collectAsStateWithLifecycle()
    val pending by graph.pendingJobs.collectAsStateWithLifecycle()
    val draining by graph.draining.collectAsStateWithLifecycle()
    val run by appVm.run.collectAsStateWithLifecycle()
    val sel by graph.selection.collectAsStateWithLifecycle()
    val start = remember { if (sel != null) Routes.INSPECT else Routes.SETUP }
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showTabs = route in TABS.map { it.route } || route == Routes.EVAL

    fun goTab(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        topBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                GlobalHeader(online, pending, draining, onSync = { scope.launch { runCatching { graph.syncNow() } } })
                if (!online) OfflineBanner(pending)
            }
        },
        bottomBar = {
            if (showTabs) NavigationBar {
                TABS.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route, onClick = { goTab(t.route) },
                        icon = { Icon(t.icon, null) }, label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(pad)) {
            composable(Routes.INSPECT) {
                InspectScreen(
                    graph, busy = run is RunState.Running,
                    onImage = { bmp, ctx ->
                        appVm.startInspect(bmp, ctx)
                        nav.navigate(Routes.result(LIVE_ID))
                    },
                    onGoSetup = { goTab(Routes.SETUP) },
                )
            }
            composable(Routes.HISTORY) { HistoryScreen(graph) { nav.navigate(Routes.result(it)) } }
            composable(Routes.SETUP) { SetupScreen(graph) { goTab(Routes.INSPECT) } }
            composable(Routes.MODEL) { ModelScreen(graph) }
            composable(Routes.ABOUT) {
                AboutScreen(graph, dark, appVm::setDarkTheme) { nav.navigate(Routes.EVAL) }
            }
            composable(Routes.EVAL) { EvalScreen(graph, evalVm) }
            composable(Routes.RESULT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments?.getString("id") ?: LIVE_ID
                val toCamera = {
                    appVm.reset()
                    if (!nav.popBackStack(Routes.INSPECT, false)) goTab(Routes.INSPECT)
                }
                ResultScreen(graph, run, id, onNextPack = toCamera, onRetry = toCamera)
            }
        }
    }
}

