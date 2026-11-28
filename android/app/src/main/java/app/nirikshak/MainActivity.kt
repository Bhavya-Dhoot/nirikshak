package app.nirikshak

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.nirikshak.data.AppGraph
import app.nirikshak.data.AppGraphProvider
import app.nirikshak.ui.AppRoot
import app.nirikshak.ui.FakeAppGraph

class MainActivity : ComponentActivity() {
    private val graph: AppGraph by lazy {
        // Debug builds only: `am start ... --ez fake true` runs on synthetic data for visual checks.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("fake", false)) FakeAppGraph(applicationContext)
        else (application as? AppGraphProvider)?.graph ?: FakeAppGraph(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRoot(graph) }
    }
}
