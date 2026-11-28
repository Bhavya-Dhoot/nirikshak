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
        (application as? AppGraphProvider)?.graph ?: FakeAppGraph(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRoot(graph) }
    }
}
