package app.nirikshak.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.dotGrid
import app.nirikshak.ui.doodle.highlighter
import app.nirikshak.ui.doodle.waveLinePath
import app.nirikshak.ui.theme.Nk
import androidx.compose.foundation.background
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
    Tab(Routes.INSPECT, R.string.nav_inspect, DoodleIcons.Camera),
    Tab(Routes.HISTORY, R.string.nav_history, DoodleIcons.Clock),
    Tab(Routes.SETUP, R.string.nav_setup, DoodleIcons.Sliders),
    Tab(Routes.MODEL, R.string.nav_model, DoodleIcons.Chip),
    Tab(Routes.ABOUT, R.string.nav_about, DoodleIcons.Info),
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
            loading -> Scaffold(containerColor = MaterialTheme.colorScheme.background) { p -> LoadingView("Starting", Modifier.padding(p)) }
            authUser == null -> Scaffold(containerColor = MaterialTheme.colorScheme.background) { p -> Box(Modifier.padding(p).dotGrid(Nk.palette.dot)) { SignInScreen(graph) } }
            session == null -> Scaffold(containerColor = MaterialTheme.colorScheme.background) { p -> Box(Modifier.padding(p).dotGrid(Nk.palette.dot)) { JoinScreen(graph) } }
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
            if (showTabs) NotebookTabBar(route) { goTab(it) }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(pad).dotGrid(Nk.palette.dot)) {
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


/** Bottom tabs as a notebook index strip: doodle icon, Kalam label, highlighter swipe on the current one. */
@Composable
private fun NotebookTabBar(route: String?, onTab: (String) -> Unit) {
    val nk = Nk.palette
    Row(
        Modifier.fillMaxWidth().background(nk.paperRaised)
            .drawBehind {
                drawPath(waveLinePath(0f, size.width, 1.5.dp.toPx(), 9, 1.dp.toPx(), 28.dp.toPx()), nk.ink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        TABS.forEach { t ->
            val selected = route == t.route || (route == Routes.EVAL && t.route == Routes.ABOUT)
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp)
                    .selectable(selected, role = Role.Tab) { onTab(t.route) }.padding(top = 8.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.then(if (selected) Modifier.highlighter(t.route.hashCode()) else Modifier).padding(horizontal = 12.dp, vertical = 2.dp)) {
                    Icon(t.icon, null, Modifier.size(26.dp), tint = if (selected) nk.ink else nk.inkSoft)
                }
                Text(stringResource(t.label), style = MaterialTheme.typography.labelSmall, color = if (selected) nk.ink else nk.inkSoft, maxLines = 1)
            }
        }
    }
}
